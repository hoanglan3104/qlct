-- Backend cho giao diện Nếp mới (docs/NEW-DESIGN-PLAN.md mục 3, N4):
--   1. Duyệt chi trong quỹ chung: khoản chi của thành viên từ ngưỡng ledgers.approval_threshold trở lên không ghi thẳng
--      vào transactions mà thành yêu cầu trong expense_requests; chủ quỹ duyệt thì mới thành giao dịch. Nhờ vậy số dư,
--      thống kê, ngân sách, dự báo, bất thường (đều đọc transactions) tự động không tính khoản đang chờ.
--   2. ledgers.members_can_invite: chủ quỹ cho phép thành viên tạo mã mời.
--   3. Tóm tắt tuần (khoá weekly_digest trong notify_prefs), chạy sáng thứ Hai.
--   4. profiles.notify_email: địa chỉ nhận email thông báo, khác email đăng nhập.

-- ---------------------------------------------------------------------------
-- Cột mới
-- ---------------------------------------------------------------------------

alter table public.ledgers
  add column if not exists approval_threshold bigint check (approval_threshold is null or approval_threshold > 0),
  add column if not exists members_can_invite boolean not null default false;
-- policy ledgers_update đã giới hạn chủ quỹ.
grant update (approval_threshold, members_can_invite) on public.ledgers to authenticated;

alter table public.profiles
  add column if not exists notify_email text
    check (notify_email is null or notify_email ~* '^[^@\s]+@[^@\s]+\.[^@\s]+$');
grant update (notify_email) on public.profiles to authenticated;

alter table public.profiles alter column notify_prefs set default
  '{"budget": true, "anomaly": true, "fund_tx": true, "monthly_digest": true, "weekly_digest": true, "push": true, "email": true}'::jsonb;

alter table public.notifications drop constraint if exists notifications_kind_check;
alter table public.notifications add constraint notifications_kind_check check (kind in (
  'budget_80', 'budget_100', 'anomaly', 'fund_tx', 'monthly_digest', 'weekly_digest', 'approval_request', 'approval_result'));

-- ---------------------------------------------------------------------------
-- 1. Yêu cầu duyệt chi
-- ---------------------------------------------------------------------------

create table if not exists public.expense_requests (
  id uuid primary key default gen_random_uuid(),
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  requested_by uuid references public.profiles (id) on delete set null default auth.uid(),
  amount bigint not null check (amount > 0),
  category_id uuid not null references public.categories (id),
  occurred_on date not null,
  occurred_at timestamptz,
  note text check (note is null or char_length(note) <= 500),
  merchant_name text check (merchant_name is null or char_length(merchant_name) <= 200),
  -- Danh sách món từ hoá đơn: [{"name": "...", "quantity": 1, "unit_price": 10000}]
  items jsonb not null default '[]'::jsonb check (jsonb_typeof(items) = 'array'),
  attachment_id uuid references public.attachments (id) on delete set null,
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  reviewed_by uuid references public.profiles (id) on delete set null,
  reviewed_at timestamptz,
  review_note text check (review_note is null or char_length(review_note) <= 500),
  transaction_id uuid references public.transactions (id) on delete set null,
  created_at timestamptz not null default now()
);

create index if not exists expense_requests_ledger_idx on public.expense_requests (ledger_id, status, created_at desc);

alter table public.expense_requests enable row level security;

create policy expense_requests_select on public.expense_requests for select to authenticated
  using (public.is_member(ledger_id));
-- Thành viên gửi yêu cầu cho chính mình, chỉ ở quỹ chung, trạng thái chờ.
create policy expense_requests_insert on public.expense_requests for insert to authenticated
  with check (
    public.is_member(ledger_id) and requested_by = auth.uid() and status = 'pending'
    and (select l.kind from public.ledgers l where l.id = ledger_id) = 'shared'
  );
-- Người gửi huỷ được yêu cầu còn chờ. Duyệt / từ chối chỉ qua review_expense_request().
create policy expense_requests_delete on public.expense_requests for delete to authenticated
  using (requested_by = auth.uid() and status = 'pending');

grant select, insert, delete on public.expense_requests to authenticated;

create or replace function public.expense_request_validate()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_cat record;
begin
  new.requested_by := coalesce(auth.uid(), new.requested_by);
  new.status := 'pending';
  new.reviewed_by := null;
  new.reviewed_at := null;
  new.review_note := null;
  new.transaction_id := null;
  new.created_at := now();
  select c.type, c.ledger_id into v_cat from public.categories c where c.id = new.category_id;
  if not found or v_cat.type <> 'expense' then
    raise exception 'Danh mục không hợp lệ cho khoản chi' using errcode = '23514';
  end if;
  if v_cat.ledger_id is not null and v_cat.ledger_id <> new.ledger_id then
    raise exception 'Danh mục không thuộc sổ này' using errcode = '23514';
  end if;
  return new;
end;
$$;

drop trigger if exists expense_requests_validate on public.expense_requests;
create trigger expense_requests_validate before insert on public.expense_requests
  for each row execute function public.expense_request_validate();

-- Báo cho chủ quỹ khi có yêu cầu mới.
create or replace function public.expense_request_notify()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_name text;
  v_ledger text;
  r record;
begin
  select coalesce(p.display_name, 'Một thành viên') into v_name from public.profiles p where p.id = new.requested_by;
  select l.name into v_ledger from public.ledgers l where l.id = new.ledger_id;
  for r in
    select m.user_id from public.ledger_members m
    where m.ledger_id = new.ledger_id and m.role = 'owner' and m.left_at is null and m.user_id <> new.requested_by
  loop
    insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
    values (
      r.user_id, new.ledger_id, 'approval_request', 'approval_request:' || new.id || ':' || r.user_id,
      'Chờ duyệt: ' || public.format_vnd(new.amount),
      coalesce(v_name, 'Một thành viên') || ' muốn chi ' || public.format_vnd(new.amount)
        || coalesce(' cho "' || coalesce(new.merchant_name, new.note) || '"', '') || ' từ quỹ ' || coalesce(v_ledger, '') || '.',
      jsonb_build_object('request_id', new.id)
    )
    on conflict (dedupe_key) do nothing;
  end loop;
  return null;
end;
$$;

drop trigger if exists expense_requests_notify on public.expense_requests;
create trigger expense_requests_notify after insert on public.expense_requests
  for each row execute function public.expense_request_notify();

-- Chủ quỹ duyệt / từ chối. Duyệt thì tạo giao dịch đứng tên người gửi (kèm món, ảnh), rồi báo kết quả cho người gửi.
create or replace function public.review_expense_request(p_id uuid, p_approve boolean, p_note text default null)
returns public.expense_requests
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_req public.expense_requests;
  v_tx uuid;
  v_item jsonb;
begin
  select * into v_req from public.expense_requests where id = p_id for update;
  if not found then
    raise exception 'Không tìm thấy yêu cầu' using errcode = 'P0002';
  end if;
  if public.member_role(v_req.ledger_id) is distinct from 'owner' then
    raise exception 'Chỉ chủ quỹ được duyệt chi' using errcode = '42501';
  end if;
  if v_req.status <> 'pending' then
    raise exception 'Yêu cầu đã được xử lý' using errcode = 'P0001';
  end if;

  if p_approve then
    -- Cho tx_validate giữ người tạo là người gửi và bỏ qua kiểm ngưỡng (yêu cầu đã được duyệt).
    perform set_config('qlct.approved_request', 'on', true);
    insert into public.transactions (ledger_id, type, amount, category_id, occurred_on, occurred_at, note, merchant_name,
                                     source, created_by)
    values (v_req.ledger_id, 'expense', v_req.amount, v_req.category_id, v_req.occurred_on, v_req.occurred_at,
            v_req.note, v_req.merchant_name, case when v_req.attachment_id is null then 'manual' else 'receipt' end,
            v_req.requested_by)
    returning id into v_tx;
    perform set_config('qlct.approved_request', 'off', true);

    for v_item in select * from jsonb_array_elements(v_req.items) loop
      insert into public.transaction_items (transaction_id, ledger_id, name, quantity, unit_price)
      values (v_tx, v_req.ledger_id, v_item ->> 'name', coalesce((v_item ->> 'quantity')::numeric, 1),
              coalesce((v_item ->> 'unit_price')::bigint, 0));
    end loop;
    if v_req.attachment_id is not null then
      update public.attachments set transaction_id = v_tx where id = v_req.attachment_id;
    end if;
  end if;

  update public.expense_requests
  set status = case when p_approve then 'approved' else 'rejected' end,
      reviewed_by = auth.uid(), reviewed_at = now(), review_note = nullif(trim(p_note), ''), transaction_id = v_tx
  where id = p_id
  returning * into v_req;

  if v_req.requested_by is not null then
    insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
    values (
      v_req.requested_by, v_req.ledger_id, 'approval_result', 'approval_result:' || v_req.id,
      case when p_approve then 'Khoản chi đã được duyệt' else 'Khoản chi bị từ chối' end,
      public.format_vnd(v_req.amount) || coalesce(' · ' || coalesce(v_req.merchant_name, v_req.note), '')
        || coalesce(' · ' || v_req.review_note, '') || '.',
      jsonb_build_object('request_id', v_req.id, 'transaction_id', v_tx)
    )
    on conflict (dedupe_key) do nothing;
  end if;
  return v_req;
end;
$$;

revoke execute on function public.review_expense_request(uuid, boolean, text) from public, anon;
grant execute on function public.review_expense_request(uuid, boolean, text) to authenticated;
revoke execute on function public.expense_request_notify() from public, anon, authenticated;
revoke execute on function public.expense_request_validate() from public, anon, authenticated;

-- tx_validate: như bản cũ (20261019000100_core) + chặn thành viên ghi thẳng khoản chi từ ngưỡng duyệt trở lên.
create or replace function public.tx_validate()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_cat record;
  v_kind text;
  v_threshold bigint;
  v_approved boolean := coalesce(current_setting('qlct.approved_request', true), '') = 'on';
begin
  if tg_op = 'INSERT' then
    -- Từ app thì người tạo luôn là người đang đăng nhập; service role (seed dữ liệu) và khoản chi vừa được duyệt
    -- thì giữ giá trị truyền vào.
    if auth.uid() is not null and not (v_approved and new.created_by is not null) then
      new.created_by := auth.uid();
    elsif new.created_by is null then
      raise exception 'Thiếu người tạo giao dịch' using errcode = '23502';
    end if;
    new.version := 1;
    new.created_at := now();
    new.updated_at := now();
    new.updated_by := null;
  else
    -- Khoá ngoại tự đặt người tạo / người sửa thành null khi họ xoá tài khoản: giữ nguyên mọi thứ khác.
    if (old.created_by is not null and new.created_by is null) or (old.updated_by is not null and new.updated_by is null) then
      return new;
    end if;
    if new.ledger_id <> old.ledger_id or new.created_by is distinct from old.created_by or new.created_at <> old.created_at then
      raise exception 'Không được đổi sổ, người tạo hoặc thời điểm tạo của giao dịch' using errcode = '42501';
    end if;
    new.version := old.version + 1;
    new.updated_at := now();
    new.updated_by := coalesce(auth.uid(), new.updated_by);
  end if;

  select c.type, c.ledger_id into v_cat from public.categories c where c.id = new.category_id;
  if not found then
    raise exception 'Danh mục không tồn tại' using errcode = '23503';
  end if;
  if v_cat.type <> new.type then
    raise exception 'Danh mục không khớp loại giao dịch' using errcode = '23514';
  end if;
  if v_cat.ledger_id is not null and v_cat.ledger_id <> new.ledger_id then
    raise exception 'Danh mục không thuộc sổ này' using errcode = '23514';
  end if;

  select l.kind, l.approval_threshold into v_kind, v_threshold from public.ledgers l where l.id = new.ledger_id;
  if new.type = 'contribution' and v_kind <> 'shared' then
    raise exception 'Khoản đóng góp chỉ có trong quỹ chung' using errcode = '23514';
  end if;

  -- Duyệt chi: chỉ áp cho người dùng app (auth.uid() có giá trị), không áp cho service role / seed.
  if new.type = 'expense' and v_kind = 'shared' and v_threshold is not null and not v_approved
     and auth.uid() is not null and public.member_role(new.ledger_id) is distinct from 'owner'
     and new.amount >= v_threshold and new.deleted_at is null
     and (tg_op = 'INSERT' or new.amount > old.amount) then
    raise exception 'Khoản chi từ % cần chủ quỹ duyệt', public.format_vnd(v_threshold)
      using errcode = 'P0001', hint = 'approval_required';
  end if;

  return new;
end;
$$;

-- ---------------------------------------------------------------------------
-- 2. Thành viên được tạo mã mời khi chủ quỹ cho phép
-- ---------------------------------------------------------------------------

create or replace function public.create_invite(p_ledger uuid)
returns public.ledger_invites
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_invite public.ledger_invites;
  v_alphabet text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  v_code text;
  v_role text := public.member_role(p_ledger);
  v_ledger record;
  i int;
begin
  select l.kind, l.members_can_invite into v_ledger from public.ledgers l where l.id = p_ledger;
  if v_role is null or (v_role <> 'owner' and not coalesce(v_ledger.members_can_invite, false)) then
    raise exception 'Chỉ chủ quỹ được tạo mã mời' using errcode = '42501';
  end if;
  if v_ledger.kind <> 'shared' then
    raise exception 'Sổ cá nhân không mời thành viên được' using errcode = '22023';
  end if;

  loop
    v_code := '';
    for i in 1..8 loop
      v_code := v_code || substr(v_alphabet, 1 + floor(random() * length(v_alphabet))::int, 1);
    end loop;
    exit when not exists (select 1 from public.ledger_invites where code = v_code);
  end loop;

  insert into public.ledger_invites (code, ledger_id, created_by)
  values (v_code, p_ledger, auth.uid())
  returning * into v_invite;
  return v_invite;
end;
$$;

-- ---------------------------------------------------------------------------
-- 3. Tóm tắt tuần (thứ Hai → Chủ nhật tuần trước, sổ cá nhân)
-- ---------------------------------------------------------------------------

create or replace function public.generate_weekly_digest(p_week_start date default null)
returns int
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_start date := coalesce(date_trunc('week', p_week_start::timestamp)::date,
                           (date_trunc('week', public.vn_today()::timestamp) - interval '7 days')::date);
  v_end date := v_start + 7;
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
      and t.occurred_on >= v_start and t.occurred_on < v_end
    where l.kind = 'personal'
    group by l.id, m.user_id
  loop
    continue when r.tx_count = 0 or not public.wants_notification(r.user_id, 'weekly_digest');
    insert into public.notifications (user_id, ledger_id, kind, dedupe_key, title, body, payload)
    values (
      r.user_id, r.ledger_id, 'weekly_digest', 'weekly_digest:' || r.user_id || ':' || v_start,
      'Tóm tắt tuần ' || to_char(v_start, 'DD/MM') || ' – ' || to_char(v_end - 1, 'DD/MM'),
      'Chi ' || public.format_vnd(r.expense) || ', thu ' || public.format_vnd(r.income)
        || ' trong ' || r.tx_count || ' giao dịch.',
      jsonb_build_object('week_start', v_start, 'income', r.income, 'expense', r.expense)
    )
    on conflict (dedupe_key) do nothing;
    v_count := v_count + 1;
  end loop;
  return v_count;
end;
$$;

revoke execute on function public.generate_weekly_digest(date) from public, anon, authenticated;
grant execute on function public.generate_weekly_digest(date) to service_role;

-- 01:00 UTC thứ Hai = 08:00 giờ Việt Nam.
select cron.unschedule('qlct-weekly-digest') where exists (select 1 from cron.job where jobname = 'qlct-weekly-digest');
select cron.schedule('qlct-weekly-digest', '0 1 * * 1', $$ select public.generate_weekly_digest() $$);
