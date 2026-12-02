-- Migration: Gửi thông báo biến động số dư qua email khi có giao dịch
alter table public.notifications drop constraint if exists notifications_kind_check;
alter table public.notifications add constraint notifications_kind_check check (kind in (
  'budget_80', 'budget_100', 'anomaly', 'fund_tx', 'monthly_digest', 'weekly_digest', 'approval_request', 'approval_result', 'balance_change'
));

create or replace function public.tx_notify_balance_change()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_user_id uuid;
  v_ledger_name text;
  v_cat_name text;
  v_sign text;
  v_title text;
  v_body text;
  v_current_bal bigint;
  v_wants_email boolean;
begin
  if new.deleted_at is not null then
    return new;
  end if;

  select name into v_ledger_name from public.ledgers where id = new.ledger_id;
  select name into v_cat_name from public.categories where id = new.category_id;
  
  v_user_id := coalesce(new.created_by, auth.uid());
  if v_user_id is null then
    select user_id into v_user_id from public.ledger_members where ledger_id = new.ledger_id limit 1;
  end if;
  
  if v_user_id is null then
    return new;
  end if;

  -- Kiểm tra xem người dùng có muốn nhận thông báo biến động số dư không
  v_wants_email := coalesce((select (notify_prefs ->> 'balance_change')::boolean from public.profiles where id = v_user_id), true);
  if not v_wants_email then
    return new;
  end if;

  v_sign := case when new.type = 'income' then '+' else '-' end;
  v_title := 'Biến động số dư: ' || v_sign || public.format_vnd(new.amount);
  
  -- Tính số dư hiện tại của sổ
  select coalesce(sum(case when type = 'income' then amount else -amount end), 0)
    into v_current_bal
    from public.transactions
    where ledger_id = new.ledger_id and deleted_at is null;

  v_body := 'Giao dịch: ' || coalesce(new.merchant_name, new.note, v_cat_name, 'Chi tiêu')
    || E'\n' || 'Số tiền: ' || v_sign || public.format_vnd(new.amount)
    || E'\n' || 'Danh mục: ' || coalesce(v_cat_name, 'Khác')
    || E'\n' || 'Thời gian: ' || to_char(coalesce(new.occurred_at, now()), 'HH24:MI DD/MM/YYYY')
    || E'\n' || 'Số dư hiện tại: ' || public.format_vnd(v_current_bal)
    || case when v_ledger_name is not null then ' (' || v_ledger_name || ')' else '' end;

  insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
  values (
    v_user_id,
    new.ledger_id,
    'balance_change',
    'balance_change:' || new.id,
    v_title,
    v_body,
    jsonb_build_object(
      'transaction_id', new.id,
      'amount', new.amount,
      'type', new.type,
      'balance', v_current_bal
    )
  )
  on conflict (dedupe_key) do nothing;

  return new;
end;
$$;

drop trigger if exists tx_notify_balance_change on public.transactions;
create trigger tx_notify_balance_change
  after insert on public.transactions
  for each row execute function public.tx_notify_balance_change();

