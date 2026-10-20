-- Dự báo tổng chi 3 mốc cuối tháng (docs/ui-upgrade "Ba tháng tới", UI-UPGRADE-PLAN U3.4).
--   Mốc 1 = tháng hiện tại: chi đến hôm nay × số ngày của tháng / số ngày đã qua (nhịp hiện tại).
--   Mốc 2, 3 = các tháng sau: mức giữa của forecast_next_month() (trung bình trượt 3–2–1);
--   khoảng thấp–cao rộng dần theo √k vì càng xa càng ít chắc.
-- security invoker: chỉ đọc được sổ mình là thành viên (RLS của transactions).
create or replace function public.forecast_months(p_ledger uuid)
returns table (month_end date, low bigint, mid bigint, high bigint, method text)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
  v_today date := public.vn_today();
  v_cur date := date_trunc('month', v_today::timestamp)::date;
  v_days int := extract(day from (v_cur + interval '1 month - 1 day'))::int;
  v_spent numeric;
  v_proj numeric;
  v_mid numeric;
  v_half numeric;
begin
  select coalesce(sum(t.amount), 0) into v_spent
  from public.transactions t
  where t.ledger_id = p_ledger and t.type = 'expense' and t.deleted_at is null
    and t.occurred_on >= v_cur and t.occurred_on <= v_today;

  select f.mid, (f.high - f.mid) into v_mid, v_half
  from public.forecast_next_month(p_ledger) f
  where f.category_id is null;

  if v_spent > 0 then
    v_proj := v_spent * v_days / extract(day from v_today);
    -- Không thấp hơn số đã chi; trần rộng thêm 1/4 phần còn lại của tháng.
    return query select (v_cur + interval '1 month - 1 day')::date,
      (round(v_spent / 1000) * 1000)::bigint,
      (round(v_proj / 1000) * 1000)::bigint,
      (round((v_proj + (v_proj - v_spent) * 0.25) / 1000) * 1000)::bigint,
      'pace'::text;
  end if;

  if v_mid is null then
    return;
  end if;
  for k in 1..2 loop
    return query select (v_cur + make_interval(months => k + 1) - interval '1 day')::date,
      (greatest(0, round((v_mid - v_half * sqrt(k)) / 1000)) * 1000)::bigint,
      (round(v_mid / 1000) * 1000)::bigint,
      (round((v_mid + v_half * sqrt(k)) / 1000) * 1000)::bigint,
      'moving_average'::text;
  end loop;
end;
$$;

grant execute on function public.forecast_months(uuid) to authenticated;
