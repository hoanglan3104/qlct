-- Phase 6 — thông báo: outbox notifications, token thiết bị, cảnh báo ngân sách, thông báo quỹ chung,
-- gọi Edge Function gửi push / email, tóm tắt cuối tháng. REQUIREMENTS F5.1a, F5.2; DESIGN D9, mục 7.

create extension if not exists pg_net with schema extensions;
create extension if not exists pg_cron;

create table public.notifications (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles (id) on delete cascade,
  ledger_id uuid references public.ledgers (id) on delete cascade,
  kind text not null check (kind in ('budget_80', 'budget_100', 'anomaly', 'fund_tx', 'monthly_digest')),
  dedupe_key text not null unique,
  title text not null,
  body text not null,
  payload jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  read_at timestamptz,
  pushed_at timestamptz,
  emailed_at timestamptz
);

create index notifications_user_idx on public.notifications (user_id, created_at desc);

create table public.device_tokens (
  token text primary key,
  user_id uuid not null references public.profiles (id) on delete cascade,
  platform text not null default 'android',
  updated_at timestamptz not null default now()
);

create index device_tokens_user_idx on public.device_tokens (user_id);

alter table public.notifications enable row level security;
alter table public.device_tokens enable row level security;

create policy notifications_select on public.notifications for select to authenticated
  using (user_id = auth.uid());
create policy notifications_update on public.notifications for update to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());

revoke insert, delete, update on public.notifications from anon, authenticated;
grant update (read_at) on public.notifications to authenticated;

create policy device_tokens_select on public.device_tokens for select to authenticated
  using (user_id = auth.uid());
create policy device_tokens_delete on public.device_tokens for delete to authenticated
  using (user_id = auth.uid());
revoke insert, update on public.device_tokens from anon, authenticated;

-- Token FCM có thể chuyển chủ khi đăng nhập tài khoản khác trên cùng máy → upsert qua RPC.
create or replace function public.register_device_token(p_token text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if auth.uid() is null then
    raise exception 'Chưa đăng nhập' using errcode = '42501';
  end if;
  insert into public.device_tokens (token, user_id) values (p_token, auth.uid())
  on conflict (token) do update set user_id = auth.uid(), updated_at = now();
end;
$$;

create or replace function public.mark_all_notifications_read()
returns void
language sql
security invoker
set search_path = ''
as $$
  update public.notifications set read_at = now() where user_id = auth.uid() and read_at is null
$$;

-- Người dùng có bật loại thông báo này không (F5.2 AC3). Thiếu khoá = bật.
create or replace function public.wants_notification(p_user uuid, p_pref text)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select coalesce((select (notify_prefs ->> p_pref)::boolean from public.profiles where id = p_user), true)
$$;

-- ---------------------------------------------------------------------------
-- Gọi Edge Function nội bộ qua pg_net. URL và secret lấy từ Vault để migration không phụ thuộc môi trường:
--   select vault.create_secret('<https://xxx.supabase.co hoặc http://kong:8000>', 'project_url');
--   select vault.create_secret('<chuỗi ngẫu nhiên, trùng INTERNAL_SECRET của Edge Function>', 'internal_secret');
-- Chưa có secret → bỏ qua, không làm hỏng việc ghi dữ liệu.
-- ---------------------------------------------------------------------------

create or replace function public.invoke_internal_function(p_name text, p_body jsonb)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_url text;
  v_secret text;
begin
  select decrypted_secret into v_url from vault.decrypted_secrets where name = 'project_url';
  select decrypted_secret into v_secret from vault.decrypted_secrets where name = 'internal_secret';
  if v_url is null or v_secret is null then
    return;
  end if;
  perform net.http_post(
    url := rtrim(v_url, '/') || '/functions/v1/' || p_name,
    body := p_body,
    headers := jsonb_build_object('Content-Type', 'application/json', 'x-internal-secret', v_secret),
    timeout_milliseconds := 10000
  );
exception when others then
  raise warning 'invoke_internal_function(%) lỗi: %', p_name, sqlerrm;
end;
$$;

revoke execute on function public.invoke_internal_function(text, jsonb) from public, anon, authenticated;

create or replace function public.notification_dispatch()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform public.invoke_internal_function('dispatch-notification', jsonb_build_object('id', new.id));
  return new;
end;
$$;

create trigger notification_dispatch
  after insert on public.notifications
  for each row execute function public.notification_dispatch();

-- ---------------------------------------------------------------------------
-- Cảnh báo ngân sách (F5.1a AC2): mỗi ngưỡng 80% / 100% một lần mỗi tháng, chỉ cho tháng hiện tại.
-- ---------------------------------------------------------------------------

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
    v_kind := case when v_pct >= 100 then 'budget_100' when v_pct >= 80 then 'budget_80' else null end;
    continue when v_kind is null;

    for v_member in
      select m.user_id from public.ledger_members m where m.ledger_id = p_tx.ledger_id and m.left_at is null
    loop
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

-- Bất thường được thêm ở migration AI phân tích; ở đây mới chỉ có ngân sách.
create or replace function public.tx_evaluate_alerts()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  perform public.evaluate_budget(new);
  return new;
end;
$$;

create trigger tx_evaluate_alerts
  after insert or update of amount, category_id, occurred_on, deleted_at on public.transactions
  for each row execute function public.tx_evaluate_alerts();

-- Thành viên khác trong quỹ được báo khi có giao dịch mới (F5.2 AC4).
create or replace function public.tx_notify_members()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_ledger record;
  v_actor text;
  v_cat text;
  v_member record;
  v_verb text;
begin
  select kind, name into v_ledger from public.ledgers where id = new.ledger_id;
  if v_ledger.kind <> 'shared' then
    return new;
  end if;
  select display_name into v_actor from public.profiles where id = new.created_by;
  select name into v_cat from public.categories where id = new.category_id;
  v_verb := case new.type when 'expense' then 'đã chi' when 'income' then 'đã ghi khoản thu' else 'đã đóng góp' end;

  for v_member in
    select m.user_id from public.ledger_members m
    where m.ledger_id = new.ledger_id and m.left_at is null and m.user_id <> new.created_by
  loop
    continue when not public.wants_notification(v_member.user_id, 'fund_tx');
    insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
    values (
      v_member.user_id, new.ledger_id, 'fund_tx', 'fund_tx:' || new.id || ':' || v_member.user_id,
      'Quỹ ' || v_ledger.name,
      coalesce(v_actor, 'Thành viên') || ' ' || v_verb || ' ' || public.format_vnd(new.amount) || ' (' || coalesce(v_cat, '') || ')',
      jsonb_build_object('transaction_id', new.id)
    )
    on conflict (dedupe_key) do nothing;
  end loop;
  return new;
end;
$$;

create trigger tx_notify_members
  after insert on public.transactions
  for each row execute function public.tx_notify_members();

-- ---------------------------------------------------------------------------
-- Tóm tắt cuối tháng (F5.2 AC2): ngày 1 hằng tháng, tổng thu chi tháng trước của sổ cá nhân.
-- ---------------------------------------------------------------------------

create or replace function public.generate_monthly_digest(p_month date default null)
returns int
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_month date := coalesce(date_trunc('month', p_month::timestamp)::date,
                           (date_trunc('month', public.vn_today()::timestamp) - interval '1 month')::date);
  v_end date := (v_month + interval '1 month')::date;
  v_count int := 0;
  r record;
begin
  for r in
    select l.id as ledger_id, m.user_id,
           coalesce(sum(t.amount) filter (where t.type = 'income'), 0)::bigint as income,
           coalesce(sum(t.amount) filter (where t.type = 'expense'), 0)::bigint as expense,
           count(t.id) as tx_count
    from public.ledgers l
    join public.ledger_members m on m.ledger_id = l.id and m.left_at is null
    left join public.transactions t on t.ledger_id = l.id and t.deleted_at is null
      and t.occurred_on >= v_month and t.occurred_on < v_end
    where l.kind = 'personal'
    group by l.id, m.user_id
  loop
    continue when r.tx_count = 0 or not public.wants_notification(r.user_id, 'monthly_digest');
    insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
    values (
      r.user_id, r.ledger_id, 'monthly_digest', 'monthly_digest:' || r.user_id || ':' || to_char(v_month, 'YYYY-MM'),
      'Tóm tắt tháng ' || to_char(v_month, 'MM/YYYY'),
      'Thu ' || public.format_vnd(r.income) || ', chi ' || public.format_vnd(r.expense)
        || ', còn lại ' || public.format_vnd(r.income - r.expense) || '.',
      jsonb_build_object('month', v_month, 'income', r.income, 'expense', r.expense)
    )
    on conflict (dedupe_key) do nothing;
    v_count := v_count + 1;
  end loop;
  return v_count;
end;
$$;

revoke execute on function public.generate_monthly_digest(date) from public, anon, authenticated;
revoke execute on function public.evaluate_budget(public.transactions) from public, anon, authenticated;
revoke execute on function public.wants_notification(uuid, text) from public, anon, authenticated;

-- Lịch (giờ UTC): 01:00 ngày 1 = 08:00 giờ Việt Nam; dọn ảnh bỏ ngang lúc 19:00 UTC = 02:00 giờ Việt Nam.
select cron.schedule('qlct-monthly-digest', '0 1 1 * *', $$ select public.generate_monthly_digest() $$);
select cron.schedule('qlct-cleanup-attachments', '0 19 * * *',
  $$ select public.invoke_internal_function('cleanup-attachments', '{}'::jsonb) $$);
