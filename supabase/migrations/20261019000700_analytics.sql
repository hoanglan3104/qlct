-- Phase 7 — AI phân tích: chi tiêu bất thường, dự báo, thói quen, số liệu cho nhận xét AI.
-- REQUIREMENTS F2.1, F2.2, F4.4, F4.5, F5.1b; DESIGN D10, 6.3, 6.4.
-- Con số do SQL tính; Edge Function monthly-insight chỉ nhờ LLM diễn giải các số này.

-- Modified z-score trên các khoản chi 90 ngày trước của cùng sổ + danh mục (DESIGN 6.3).
create or replace function public.anomaly_check(p_ledger uuid, p_category uuid, p_amount bigint, p_on date, p_exclude uuid)
returns table (is_anomaly boolean, sample_size int, median bigint, ratio numeric)
language sql
stable
security invoker
set search_path = ''
as $$
  with base as (
    select t.amount::numeric as x
    from public.transactions t
    where t.ledger_id = p_ledger and t.category_id = p_category and t.type = 'expense'
      and t.deleted_at is null and t.id <> coalesce(p_exclude, '00000000-0000-0000-0000-000000000000'::uuid)
      and t.occurred_on between p_on - 90 and p_on
  ),
  med as (
    select count(*)::int as n, (percentile_cont(0.5) within group (order by x))::numeric as m from base
  ),
  mad as (
    select (percentile_cont(0.5) within group (order by abs(b.x - med.m)))::numeric as d from base b, med
  )
  select
    coalesce(med.n >= 5 and p_amount >= 100000 and (
      (mad.d > 0 and 0.6745 * (p_amount - med.m) / mad.d > 3.5)
      or (mad.d = 0 and p_amount > 3 * med.m)
    ), false),
    med.n,
    round(med.m)::bigint,
    case when med.m > 0 then round(p_amount / med.m, 1) end
  from med, mad
$$;

-- Giao dịch bất thường trong một khoảng ngày, kèm lý do (F4.4, F5.1b).
create or replace function public.detect_anomalies(p_ledger uuid, p_from date, p_to date)
returns table (transaction_id uuid, occurred_on date, category_id uuid, category_name text, amount bigint,
               median bigint, ratio numeric, reason text, note text, merchant_name text)
language sql
stable
security invoker
set search_path = ''
as $$
  select t.id, t.occurred_on, t.category_id, c.name, t.amount, a.median, a.ratio,
         'Cao gấp ' || replace(a.ratio::text, '.', ',') || ' lần mức thường chi cho ' || c.name,
         t.note, t.merchant_name
  from public.transactions t
  join public.categories c on c.id = t.category_id
  cross join lateral public.anomaly_check(t.ledger_id, t.category_id, t.amount, t.occurred_on, t.id) a
  where t.ledger_id = p_ledger and t.type = 'expense' and t.deleted_at is null
    and t.occurred_on between p_from and p_to
    and a.is_anomaly
  order by t.occurred_on desc
$$;

create or replace function public.evaluate_anomaly(p_tx public.transactions)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_check record;
  v_cat text;
  v_member record;
begin
  -- Chỉ cảnh báo giao dịch gần đây; nhập bù giao dịch cũ không bắn thông báo.
  if p_tx.type <> 'expense' or p_tx.deleted_at is not null or p_tx.occurred_on < public.vn_today() - 7 then
    return;
  end if;

  select * into v_check from public.anomaly_check(p_tx.ledger_id, p_tx.category_id, p_tx.amount, p_tx.occurred_on, p_tx.id);
  if not v_check.is_anomaly then
    return;
  end if;
  select name into v_cat from public.categories where id = p_tx.category_id;

  for v_member in
    select m.user_id from public.ledger_members m where m.ledger_id = p_tx.ledger_id and m.left_at is null
  loop
    continue when not public.wants_notification(v_member.user_id, 'anomaly');
    insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
    values (
      v_member.user_id, p_tx.ledger_id, 'anomaly', 'anomaly:' || p_tx.id || ':' || v_member.user_id,
      'Khoản chi bất thường',
      public.format_vnd(p_tx.amount) || ' cho ' || v_cat || ' — cao gấp ' || replace(v_check.ratio::text, '.', ',')
        || ' lần mức thường chi (' || public.format_vnd(v_check.median) || ')',
      jsonb_build_object('transaction_id', p_tx.id, 'ratio', v_check.ratio, 'median', v_check.median)
    )
    on conflict (dedupe_key) do nothing;
  end loop;
end;
$$;

revoke execute on function public.evaluate_anomaly(public.transactions) from public, anon, authenticated;

create or replace function public.tx_evaluate_alerts()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform public.evaluate_budget(new);
  perform public.evaluate_anomaly(new);
  return new;
end;
$$;

-- Dự báo chi tháng tới theo danh mục + tổng, chỉ dùng các tháng đã kết thúc (F4.5, DESIGN 6.3).
-- Không trả dòng nào khi chưa có đủ 2 tháng dữ liệu (F4.5 AC2).
create or replace function public.forecast_next_month(p_ledger uuid)
returns table (category_id uuid, category_name text, low bigint, mid bigint, high bigint, months_used int)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
  v_cur date := date_trunc('month', public.vn_today()::timestamp)::date;
  v_first date;
  v_n int;
begin
  select date_trunc('month', min(t.occurred_on)::timestamp)::date into v_first
  from public.transactions t
  where t.ledger_id = p_ledger and t.type = 'expense' and t.deleted_at is null;

  if v_first is null or v_first >= v_cur then
    return;
  end if;

  v_n := least(6, ((extract(year from age(v_cur, v_first)) * 12) + extract(month from age(v_cur, v_first)))::int);
  if v_n < 2 then
    return;
  end if;

  return query
  with months as (
    select i, (v_cur - make_interval(months => i))::date as m from generate_series(1, v_n) i
  ),
  cats as (
    select distinct t.category_id
    from public.transactions t
    where t.ledger_id = p_ledger and t.type = 'expense' and t.deleted_at is null
      and t.occurred_on >= (v_cur - make_interval(months => v_n))::date and t.occurred_on < v_cur
  ),
  grid as (
    select c.category_id, mo.i, coalesce(sum(t.amount), 0)::numeric as total
    from cats c
    cross join months mo
    left join public.transactions t
      on t.ledger_id = p_ledger and t.category_id = c.category_id and t.type = 'expense' and t.deleted_at is null
     and t.occurred_on >= mo.m and t.occurred_on < (mo.m + interval '1 month')::date
    group by c.category_id, mo.i
  ),
  grid_all as (
    select g.category_id, g.i, g.total from grid g
    union all
    select null::uuid, g.i, sum(g.total) from grid g group by g.i
  ),
  agg as (
    select ga.category_id,
           max(ga.total) filter (where ga.i = 1) as t1,
           max(ga.total) filter (where ga.i = 2) as t2,
           max(ga.total) filter (where ga.i = 3) as t3,
           stddev_samp(ga.total) as sd
    from grid_all ga
    group by ga.category_id
  ),
  calc as (
    select a.category_id,
           case when v_n >= 3 then (3 * a.t1 + 2 * a.t2 + a.t3) / 6 else (a.t1 + a.t2) / 2 end as mid,
           a.sd
    from agg a
  )
  -- Làm tròn tới nghìn đồng: dự báo không cần chính xác tới từng đồng.
  select ca.category_id, coalesce(c.name, 'Tổng chi tiêu'),
         (greatest(0, round((ca.mid - case when v_n >= 3 then coalesce(ca.sd, 0) else ca.mid * 0.2 end) / 1000)) * 1000)::bigint,
         (round(ca.mid / 1000) * 1000)::bigint,
         (round((ca.mid + case when v_n >= 3 then coalesce(ca.sd, 0) else ca.mid * 0.2 end) / 1000) * 1000)::bigint,
         v_n
  from calc ca
  left join public.categories c on c.id = ca.category_id
  where ca.mid > 0
  order by ca.category_id is not null, ca.mid desc;
end;
$$;

-- Thói quen mua sắm trong p_months tháng gần nhất (F2.1 AC1).
create or replace function public.spending_habits(p_ledger uuid, p_months int default 3)
returns jsonb
language sql
stable
security invoker
set search_path = ''
as $$
  with tx as (
    select t.*, coalesce(s.name, t.merchant_name) as place
    from public.transactions t
    left join public.stores s on s.id = t.store_id
    where t.ledger_id = p_ledger and t.type = 'expense' and t.deleted_at is null
      and t.occurred_on > public.vn_today() - make_interval(months => p_months)
  ),
  total as (select coalesce(sum(amount), 0)::bigint as amount, count(*)::int as n from tx)
  select jsonb_build_object(
    'months', p_months,
    'total_expense', (select amount from total),
    'tx_count', (select n from total),
    'by_weekday', coalesce((
      select jsonb_agg(jsonb_build_object('dow', d, 'amount', a, 'count', n) order by d)
      from (select extract(isodow from occurred_on)::int as d, sum(amount)::bigint as a, count(*)::int as n from tx group by 1) w
    ), '[]'::jsonb),
    'by_hour', coalesce((
      select jsonb_agg(jsonb_build_object('hour', h, 'amount', a, 'count', n) order by h)
      from (select extract(hour from occurred_at at time zone 'Asia/Ho_Chi_Minh')::int as h, sum(amount)::bigint as a, count(*)::int as n
            from tx where occurred_at is not null group by 1) hr
    ), '[]'::jsonb),
    'top_places', coalesce((
      select jsonb_agg(jsonb_build_object('name', place, 'count', n, 'amount', a) order by n desc, a desc)
      from (select place, count(*)::int as n, sum(amount)::bigint as a from tx where place is not null
            group by place order by count(*) desc, sum(amount) desc limit 3) p
    ), '[]'::jsonb),
    'top_categories', coalesce((
      select jsonb_agg(jsonb_build_object('name', name, 'amount', a, 'percent', pct) order by a desc)
      from (select c.name, sum(tx.amount)::bigint as a,
                   round(sum(tx.amount) * 100.0 / nullif((select amount from total), 0), 1) as pct
            from tx join public.categories c on c.id = tx.category_id
            group by c.name order by sum(tx.amount) desc limit 3) tc
    ), '[]'::jsonb)
  )
$$;

-- ---------------------------------------------------------------------------
-- Nhận xét AI (F4.4) — cache theo (sổ, tháng, hash số liệu).
-- ---------------------------------------------------------------------------

create table public.insights (
  id uuid primary key default gen_random_uuid(),
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  month date not null check (month = date_trunc('month', month::timestamp)::date),
  data_hash text not null,
  stats jsonb not null,
  content text not null,
  suggestions jsonb not null default '[]'::jsonb,
  source text not null check (source in ('ai', 'template')),
  model text,
  created_at timestamptz not null default now(),
  unique (ledger_id, month)
);

alter table public.insights enable row level security;

create policy insights_select on public.insights for select to authenticated
  using (public.is_member(ledger_id));

revoke insert, update, delete on public.insights from anon, authenticated;

-- Toàn bộ số liệu của một tháng gửi cho LLM. Cùng nguồn với các biểu đồ (D10).
create or replace function public.monthly_stats(p_ledger uuid, p_month date)
returns jsonb
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
  v_s date := date_trunc('month', p_month::timestamp)::date;
  v_e date := (date_trunc('month', p_month::timestamp) + interval '1 month - 1 day')::date;
  v_ps date := (v_s - interval '1 month')::date;
  v_pe date := (v_s - interval '1 day')::date;
  v_cur record;
  v_prev record;
begin
  if not public.is_member(p_ledger) then
    raise exception 'Không có quyền với sổ này' using errcode = '42501';
  end if;

  select coalesce(sum(amount) filter (where type = 'income'), 0)::bigint as income,
         coalesce(sum(amount) filter (where type = 'expense'), 0)::bigint as expense,
         count(*)::int as n
    into v_cur
  from public.transactions where ledger_id = p_ledger and deleted_at is null and occurred_on between v_s and v_e;

  select coalesce(sum(amount) filter (where type = 'income'), 0)::bigint as income,
         coalesce(sum(amount) filter (where type = 'expense'), 0)::bigint as expense
    into v_prev
  from public.transactions where ledger_id = p_ledger and deleted_at is null and occurred_on between v_ps and v_pe;

  return jsonb_build_object(
    'month', to_char(v_s, 'MM/YYYY'),
    'ledger_name', (select name from public.ledgers where id = p_ledger),
    'tx_count', v_cur.n,
    'income', v_cur.income,
    'expense', v_cur.expense,
    'balance', v_cur.income - v_cur.expense,
    'prev_month', to_char(v_ps, 'MM/YYYY'),
    'prev_income', v_prev.income,
    'prev_expense', v_prev.expense,
    'expense_change_pct', case when v_prev.expense = 0 then null
                               else round((v_cur.expense - v_prev.expense) * 100.0 / v_prev.expense, 0) end,
    'categories', coalesce((
      select jsonb_agg(jsonb_build_object('category_id', cm.category_id, 'name', cm.category_name, 'amount', cm.amount2,
                                          'prev_amount', cm.amount1, 'diff', cm.diff, 'change_pct', round(cm.pct, 0)))
      from public.compare_months(p_ledger, v_ps, v_s) cm
    ), '[]'::jsonb),
    'anomalies', coalesce((
      select jsonb_agg(jsonb_build_object('date', to_char(a.occurred_on, 'DD/MM'), 'category', a.category_name,
                                          'amount', a.amount, 'usual', a.median, 'ratio', a.ratio))
      from (select * from public.detect_anomalies(p_ledger, v_s, v_e) limit 5) a
    ), '[]'::jsonb),
    'forecast', coalesce((
      select jsonb_agg(jsonb_build_object('category_id', f.category_id, 'name', f.category_name,
                                          'low', f.low, 'mid', f.mid, 'high', f.high))
      from (select * from public.forecast_next_month(p_ledger) limit 4) f
    ), '[]'::jsonb),
    'budgets', coalesce((
      select jsonb_agg(jsonb_build_object('category_id', b.category_id, 'name', b.category_name, 'amount', b.amount,
                                          'spent', b.spent, 'percent', round(b.percent, 0)))
      from public.budget_status(p_ledger, v_s) b
    ), '[]'::jsonb),
    'habits', public.spending_habits(p_ledger, 3)
  );
end;
$$;
