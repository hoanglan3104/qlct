-- Quỹ chung + thông báo (docs/ui-upgrade, UI-UPGRADE-PLAN U5.1, U5.5).
--   ledgers.monthly_goal: mục tiêu số dư quỹ mỗi tháng; chỉ chủ quỹ sửa (policy ledgers_update đã giới hạn chủ quỹ).
--   profiles.budget_alert_pct: ngưỡng "sắp chạm ngân sách" của từng người (50–95%, mặc định 80%).
--   evaluate_budget(): dùng ngưỡng của từng thành viên thay cho 80% cố định. Mã thông báo vẫn là budget_80 / budget_100.

alter table public.ledgers add column if not exists monthly_goal bigint check (monthly_goal is null or monthly_goal > 0);
grant update (monthly_goal) on public.ledgers to authenticated;

alter table public.profiles add column if not exists budget_alert_pct int not null default 80
  check (budget_alert_pct between 50 and 95);
grant update (budget_alert_pct) on public.profiles to authenticated;

create or replace function public.evaluate_budget(p_tx public.transactions)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_month date := date_trunc('month', public.vn_today()::timestamp)::date;
  v_b record;
  v_spent bigint;
  v_pct numeric;
  v_kind text;
  v_member record;
begin
  if p_tx.type <> 'expense' or p_tx.deleted_at is not null
     or date_trunc('month', p_tx.occurred_on::timestamp)::date <> v_month then
    return;
  end if;

  for v_b in
    select b.id, b.amount, b.category_id, coalesce(c.name, 'Tổng chi tiêu') as cat_name, l.name as ledger_name, l.kind
    from public.budgets b
    join public.ledgers l on l.id = b.ledger_id
    left join public.categories c on c.id = b.category_id
    where b.ledger_id = p_tx.ledger_id and (b.category_id is null or b.category_id = p_tx.category_id)
  loop
    select coalesce(sum(t.amount), 0) into v_spent
    from public.transactions t
    where t.ledger_id = p_tx.ledger_id and t.deleted_at is null and t.type = 'expense'
      and t.occurred_on >= v_month and t.occurred_on < (v_month + interval '1 month')::date
      and (v_b.category_id is null or t.category_id = v_b.category_id);

    v_pct := v_spent * 100.0 / v_b.amount;
    continue when v_pct < 50;  -- dưới ngưỡng thấp nhất có thể đặt

    for v_member in
      select m.user_id, coalesce(p.budget_alert_pct, 80) as alert_pct
      from public.ledger_members m
      left join public.profiles p on p.id = m.user_id
      where m.ledger_id = p_tx.ledger_id and m.left_at is null
    loop
      -- Ngưỡng "sắp chạm" theo từng người (profiles.budget_alert_pct, mặc định 80%); 100% luôn báo.
      v_kind := case when v_pct >= 100 then 'budget_100' when v_pct >= v_member.alert_pct then 'budget_80' else null end;
      continue when v_kind is null;
      continue when not public.wants_notification(v_member.user_id, 'budget');
      insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
      values (
        v_member.user_id, p_tx.ledger_id, v_kind,
        v_kind || ':' || v_b.id || ':' || to_char(v_month, 'YYYY-MM') || ':' || v_member.user_id,
        case when v_kind = 'budget_100' then 'Đã vượt ngân sách' else 'Sắp chạm ngân sách' end,
        v_b.cat_name || ': đã chi ' || round(v_pct)::int || '% ngân sách tháng ' || to_char(v_month, 'MM/YYYY')
          || ' (' || public.format_vnd(v_spent) || ' / ' || public.format_vnd(v_b.amount) || ')'
          || case when v_b.kind = 'shared' then ' — quỹ ' || v_b.ledger_name else '' end,
        jsonb_build_object('budget_id', v_b.id, 'percent', round(v_pct, 1), 'spent', v_spent, 'amount', v_b.amount)
      )
      on conflict (dedupe_key) do nothing;
    end loop;
  end loop;
end;
$$;
