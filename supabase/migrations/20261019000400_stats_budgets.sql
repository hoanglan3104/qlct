-- Phase 4 — thống kê và ngân sách. REQUIREMENTS F4.1–F4.3, F5.1a; DESIGN D10, 5.2.
-- Mọi RPC thống kê là security invoker: RLS của transactions tự giới hạn theo sổ người gọi là thành viên.

-- Chuỗi (mốc, thu, chi, đóng góp) theo ngày / tuần / tháng / năm, có cả mốc không phát sinh (F4.1).
create or replace function public.stats_by_period(p_ledger uuid, p_granularity text, p_from date, p_to date)
returns table (bucket date, income bigint, expense bigint, contribution bigint)
language plpgsql
stable
security invoker
set search_path = ''
as $$
begin
  if p_granularity not in ('day', 'week', 'month', 'year') then
    raise exception 'granularity phải là day | week | month | year' using errcode = '22023';
  end if;
  if p_to < p_from then
    raise exception 'p_to phải sau p_from' using errcode = '22023';
  end if;

  return query
  with buckets as (
    select gs::date as b
    from generate_series(date_trunc(p_granularity, p_from::timestamp), p_to::timestamp, ('1 ' || p_granularity)::interval) gs
  ),
  agg as (
    select date_trunc(p_granularity, t.occurred_on::timestamp)::date as b,
           sum(t.amount) filter (where t.type = 'income') as inc,
           sum(t.amount) filter (where t.type = 'expense') as exp,
           sum(t.amount) filter (where t.type = 'contribution') as con
    from public.transactions t
    where t.ledger_id = p_ledger and t.deleted_at is null
      and t.occurred_on between p_from and p_to
    group by 1
  )
  select bk.b, coalesce(a.inc, 0)::bigint, coalesce(a.exp, 0)::bigint, coalesce(a.con, 0)::bigint
  from buckets bk left join agg a on a.b = bk.b
  order by bk.b;
end;
$$;

-- Cơ cấu theo danh mục cho một khoảng ngày (F4.2).
create or replace function public.stats_by_category(p_ledger uuid, p_from date, p_to date, p_type text default 'expense')
returns table (category_id uuid, category_name text, icon text, amount bigint, percent numeric, tx_count int)
language sql
stable
security invoker
set search_path = ''
as $$
  with agg as (
    select t.category_id, sum(t.amount)::bigint as amount, count(*)::int as tx_count
    from public.transactions t
    where t.ledger_id = p_ledger and t.deleted_at is null and t.type = p_type
      and t.occurred_on between p_from and p_to
    group by t.category_id
  )
  select a.category_id, c.name, c.icon, a.amount,
         round(a.amount * 100.0 / nullif(sum(a.amount) over (), 0), 1),
         a.tx_count
  from agg a join public.categories c on c.id = a.category_id
  order by a.amount desc
$$;

-- So sánh khoản chi theo danh mục giữa 2 tháng (F4.3). p_m1, p_m2 là ngày bất kỳ trong tháng.
create or replace function public.compare_months(p_ledger uuid, p_m1 date, p_m2 date)
returns table (category_id uuid, category_name text, amount1 bigint, amount2 bigint, diff bigint, pct numeric)
language sql
stable
security invoker
set search_path = ''
as $$
  with m as (
    select date_trunc('month', p_m1::timestamp)::date as s1,
           (date_trunc('month', p_m1::timestamp) + interval '1 month - 1 day')::date as e1,
           date_trunc('month', p_m2::timestamp)::date as s2,
           (date_trunc('month', p_m2::timestamp) + interval '1 month - 1 day')::date as e2
  ),
  agg as (
    select t.category_id,
           coalesce(sum(t.amount) filter (where t.occurred_on between m.s1 and m.e1), 0)::bigint as a1,
           coalesce(sum(t.amount) filter (where t.occurred_on between m.s2 and m.e2), 0)::bigint as a2
    from public.transactions t, m
    where t.ledger_id = p_ledger and t.deleted_at is null and t.type = 'expense'
      and (t.occurred_on between m.s1 and m.e1 or t.occurred_on between m.s2 and m.e2)
    group by t.category_id
  )
  select a.category_id, c.name, a.a1, a.a2, a.a2 - a.a1,
         case when a.a1 = 0 then null else round((a.a2 - a.a1) * 100.0 / a.a1, 1) end
  from agg a join public.categories c on c.id = a.category_id
  order by greatest(a.a1, a.a2) desc
$$;

-- ---------------------------------------------------------------------------
-- Ngân sách (F5.1a). category_id null = ngân sách tổng. Áp dụng cho mọi tháng.
-- ---------------------------------------------------------------------------

create table public.budgets (
  id uuid primary key default gen_random_uuid(),
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  category_id uuid references public.categories (id) on delete cascade,
  amount bigint not null check (amount > 0),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint budgets_unique unique nulls not distinct (ledger_id, category_id)
);

alter table public.budgets enable row level security;

create policy budgets_select on public.budgets for select to authenticated
  using (public.is_member(ledger_id));
create policy budgets_insert on public.budgets for insert to authenticated
  with check (public.member_role(ledger_id) = 'owner');
create policy budgets_update on public.budgets for update to authenticated
  using (public.member_role(ledger_id) = 'owner') with check (public.member_role(ledger_id) = 'owner');
create policy budgets_delete on public.budgets for delete to authenticated
  using (public.member_role(ledger_id) = 'owner');

-- Đã chi / ngân sách trong một tháng (F5.1a AC3).
create or replace function public.budget_status(p_ledger uuid, p_month date)
returns table (budget_id uuid, category_id uuid, category_name text, amount bigint, spent bigint, percent numeric)
language sql
stable
security invoker
set search_path = ''
as $$
  with m as (
    select date_trunc('month', p_month::timestamp)::date as s,
           (date_trunc('month', p_month::timestamp) + interval '1 month - 1 day')::date as e
  )
  select b.id, b.category_id, coalesce(c.name, 'Tổng chi tiêu'), b.amount,
         coalesce(sp.spent, 0)::bigint,
         round(coalesce(sp.spent, 0) * 100.0 / b.amount, 1)
  from public.budgets b
  cross join m
  left join public.categories c on c.id = b.category_id
  left join lateral (
    select sum(t.amount) as spent
    from public.transactions t
    where t.ledger_id = b.ledger_id and t.deleted_at is null and t.type = 'expense'
      and t.occurred_on between m.s and m.e
      and (b.category_id is null or t.category_id = b.category_id)
  ) sp on true
  where b.ledger_id = p_ledger
  order by b.category_id is not null, c.sort_order, c.name
$$;
