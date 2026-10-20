-- Nhịp chi 7 ngày (docs/ui-upgrade "Nếp AI", UI-UPGRADE-PLAN U4.2).
-- Trả 7 dòng kind = 'day' (chi từng ngày, 6 ngày trước → hôm nay) và các dòng kind = 'category'
-- (chi theo danh mục 7 ngày này so với 7 ngày liền trước) để app chọn "nhóm tăng nhanh nhất".
-- security invoker: chỉ đọc được sổ mình là thành viên (RLS của transactions).
create or replace function public.weekly_rhythm(p_ledger uuid)
returns table (kind text, day date, category_id uuid, category_name text, amount bigint, prev_amount bigint)
language sql
stable
security invoker
set search_path = ''
as $$
  with bounds as (
    select public.vn_today() as today, public.vn_today() - 6 as week_start, public.vn_today() - 13 as prev_start
  ),
  days as (
    select (b.week_start + g)::date as d from bounds b, generate_series(0, 6) g
  ),
  tx as (
    select t.occurred_on, t.category_id, t.amount
    from public.transactions t, bounds b
    where t.ledger_id = p_ledger and t.type = 'expense' and t.deleted_at is null
      and t.occurred_on between b.prev_start and b.today
  )
  select 'day'::text, d.d, null::uuid, null::text,
         coalesce((select sum(x.amount) from tx x where x.occurred_on = d.d), 0)::bigint, null::bigint
  from days d
  union all
  select 'category'::text, null::date, x.category_id, c.name,
         coalesce(sum(x.amount) filter (where x.occurred_on >= b.week_start), 0)::bigint,
         coalesce(sum(x.amount) filter (where x.occurred_on < b.week_start), 0)::bigint
  from tx x
  cross join bounds b
  left join public.categories c on c.id = x.category_id
  group by x.category_id, c.name
  order by 1 desc, 2, 5 desc;
$$;

grant execute on function public.weekly_rhythm(uuid) to authenticated;
