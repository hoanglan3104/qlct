-- Phase 1 — nền tảng: người dùng, sổ, thành viên, danh mục, giao dịch, lịch sử.
-- Thiết kế: docs/DESIGN.md mục 4 (dữ liệu) và 5.1 (RLS). Quyết định D4, D5, D8.

create extension if not exists unaccent with schema extensions;

-- Chữ thường, bỏ dấu tiếng Việt, gộp khoảng trắng. Dùng cho so khớp tên cửa hàng / sản phẩm / từ khoá.
-- Khai báo immutable để dùng được trong generated column; unaccent với từ điển cố định cho kết quả ổn định.
create or replace function public.normalize_text(t text)
returns text
language sql
immutable
parallel safe
set search_path = ''
as $$
  select btrim(regexp_replace(lower(extensions.unaccent('extensions.unaccent'::regdictionary, coalesce(t, ''))), '\s+', ' ', 'g'))
$$;

-- Ngày hiện tại theo giờ Việt Nam (BR-6).
create or replace function public.vn_today()
returns date
language sql
stable
set search_path = ''
as $$
  select (now() at time zone 'Asia/Ho_Chi_Minh')::date
$$;

-- "1500000" → "1.500.000 đ" — dùng trong nội dung thông báo.
create or replace function public.format_vnd(amount bigint)
returns text
language sql
immutable
set search_path = ''
as $$
  select replace(to_char(amount, 'FM999,999,999,999,990'), ',', '.') || ' đ'
$$;

-- ---------------------------------------------------------------------------
-- Bảng
-- ---------------------------------------------------------------------------

create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  display_name text not null,
  email text,
  ai_consent_at timestamptz,
  notify_prefs jsonb not null default '{"budget": true, "anomaly": true, "fund_tx": true, "monthly_digest": true, "push": true, "email": true}'::jsonb,
  created_at timestamptz not null default now()
);

create table public.ledgers (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('personal', 'shared')),
  name text not null check (char_length(name) between 1 and 100),
  description text check (char_length(description) <= 500),
  -- Chủ quỹ xoá tài khoản → quỹ chung vẫn còn cho thành viên khác. Sổ cá nhân bị xoá theo (trigger bên dưới).
  created_by uuid default auth.uid() references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);

create table public.ledger_members (
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  role text not null check (role in ('owner', 'member')),
  joined_at timestamptz not null default now(),
  left_at timestamptz,
  primary key (ledger_id, user_id)
);

create index ledger_members_user_idx on public.ledger_members (user_id) where left_at is null;

-- ledger_id null = danh mục mặc định dùng chung (BR-7), không ai sửa / xoá được.
create table public.categories (
  id uuid primary key default gen_random_uuid(),
  ledger_id uuid references public.ledgers (id) on delete cascade,
  type text not null check (type in ('income', 'expense', 'contribution')),
  name text not null check (char_length(name) between 1 and 50),
  icon text,
  sort_order int not null default 100,
  created_at timestamptz not null default now()
);

create unique index categories_unique_name on public.categories (coalesce(ledger_id, '00000000-0000-0000-0000-000000000000'::uuid), type, lower(name));

create table public.transactions (
  id uuid primary key default gen_random_uuid(),
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  type text not null check (type in ('income', 'expense', 'contribution')),
  amount bigint not null check (amount > 0),
  category_id uuid not null references public.categories (id),
  occurred_on date not null default public.vn_today(),
  occurred_at timestamptz,
  note text check (char_length(note) <= 500),
  merchant_name text check (char_length(merchant_name) <= 200),
  counterparty text check (char_length(counterparty) <= 200),
  account_last4 text check (account_last4 ~ '^[0-9]{4}$'),
  source text not null default 'manual' check (source in ('manual', 'receipt', 'transfer_slip', 'product_photo')),
  -- Người tạo xoá tài khoản → giao dịch vẫn ở lại trong quỹ chung, người tạo thành null (F3.4 AC3).
  created_by uuid default auth.uid() references public.profiles (id) on delete set null,
  updated_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  version int not null default 1
);

create index transactions_ledger_date_idx on public.transactions (ledger_id, occurred_on desc) where deleted_at is null;
create index transactions_ledger_updated_idx on public.transactions (ledger_id, updated_at);
create index transactions_category_idx on public.transactions (ledger_id, category_id, occurred_on) where deleted_at is null;

create table public.transaction_revisions (
  id bigint generated always as identity primary key,
  transaction_id uuid not null references public.transactions (id) on delete cascade,
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  action text not null check (action in ('update', 'delete', 'restore')),
  old_row jsonb not null,
  new_row jsonb not null,
  changed_by uuid references public.profiles (id) on delete set null,
  changed_at timestamptz not null default now()
);

create index transaction_revisions_tx_idx on public.transaction_revisions (transaction_id, changed_at);

-- ---------------------------------------------------------------------------
-- Helper phân quyền (DESIGN 5.1). security definer để policy không tự gọi đệ quy RLS của ledger_members.
-- ---------------------------------------------------------------------------

create or replace function public.is_member(p_ledger uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.ledger_members m
    where m.ledger_id = p_ledger and m.user_id = auth.uid() and m.left_at is null
  )
$$;

create or replace function public.member_role(p_ledger uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select m.role from public.ledger_members m
  where m.ledger_id = p_ledger and m.user_id = auth.uid() and m.left_at is null
$$;

-- Hai người có cùng ở một sổ không — để hiện tên thành viên quỹ.
create or replace function public.shares_ledger_with(p_user uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.ledger_members a
    join public.ledger_members b on b.ledger_id = a.ledger_id
    where a.user_id = auth.uid() and a.left_at is null and b.user_id = p_user
  )
$$;

-- ---------------------------------------------------------------------------
-- Trigger (DESIGN 4.3)
-- ---------------------------------------------------------------------------

-- Đăng ký xong có sẵn profile + sổ cá nhân (F0.1 AC2).
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (id, display_name, email)
  values (
    new.id,
    coalesce(nullif(btrim(new.raw_user_meta_data ->> 'display_name'), ''), split_part(new.email, '@', 1)),
    new.email
  );
  insert into public.ledgers (kind, name, created_by) values ('personal', 'Sổ cá nhân', new.id);
  return new;
end;
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

create or replace function public.handle_new_ledger()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.ledger_members (ledger_id, user_id, role) values (new.id, new.created_by, 'owner');
  return new;
end;
$$;

-- Xoá tài khoản: xoá luôn sổ cá nhân; giao dịch trong quỹ chung giữ lại (created_by → null).
create or replace function public.handle_profile_deleted()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  delete from public.ledgers where kind = 'personal' and created_by = old.id;
  return old;
end;
$$;

create trigger on_profile_deleted
  before delete on public.profiles
  for each row execute function public.handle_profile_deleted();

create trigger on_ledger_created
  after insert on public.ledgers
  for each row execute function public.handle_new_ledger();

-- Kiểm tra trước khi ghi giao dịch: người tạo, danh mục đúng loại và thuộc sổ, đóng góp chỉ ở quỹ chung (BR-2).
create or replace function public.tx_validate()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_cat record;
  v_kind text;
begin
  if tg_op = 'INSERT' then
    -- Từ app thì người tạo luôn là người đang đăng nhập; service role (seed dữ liệu) thì giữ giá trị truyền vào.
    if auth.uid() is not null then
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

  if new.type = 'contribution' then
    select l.kind into v_kind from public.ledgers l where l.id = new.ledger_id;
    if v_kind <> 'shared' then
      raise exception 'Khoản đóng góp chỉ có trong quỹ chung' using errcode = '23514';
    end if;
  end if;

  return new;
end;
$$;

create trigger tx_validate
  before insert or update on public.transactions
  for each row execute function public.tx_validate();

-- Ghi lịch sử mỗi lần sửa / xoá mềm / khôi phục (D8, BR-5, F3.4 AC2).
create or replace function public.tx_audit()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_action text;
begin
  -- Thay đổi do xoá tài khoản (xem tx_validate) không phải là một lần "sửa" của người dùng.
  if (old.created_by is not null and new.created_by is null) or (old.updated_by is not null and new.updated_by is null) then
    return new;
  end if;
  if old.deleted_at is null and new.deleted_at is not null then
    v_action := 'delete';
  elsif old.deleted_at is not null and new.deleted_at is null then
    v_action := 'restore';
  else
    v_action := 'update';
  end if;

  insert into public.transaction_revisions (transaction_id, ledger_id, action, old_row, new_row, changed_by)
  values (new.id, new.ledger_id, v_action, to_jsonb(old), to_jsonb(new), coalesce(auth.uid(), new.updated_by));
  return new;
end;
$$;

create trigger tx_audit
  after update on public.transactions
  for each row execute function public.tx_audit();

-- ---------------------------------------------------------------------------
-- RLS (DESIGN 5.1)
-- ---------------------------------------------------------------------------

alter table public.profiles enable row level security;
alter table public.ledgers enable row level security;
alter table public.ledger_members enable row level security;
alter table public.categories enable row level security;
alter table public.transactions enable row level security;
alter table public.transaction_revisions enable row level security;

create policy profiles_select on public.profiles for select to authenticated
  using (id = auth.uid() or public.shares_ledger_with(id));
create policy profiles_update on public.profiles for update to authenticated
  using (id = auth.uid()) with check (id = auth.uid());

-- Tạo quỹ chung và quản lý thành viên đi qua RPC (migration quỹ chung), nên bảng chỉ mở quyền đọc / sửa tên.
create policy ledgers_select on public.ledgers for select to authenticated
  using (public.is_member(id));
create policy ledgers_update on public.ledgers for update to authenticated
  using (public.member_role(id) = 'owner') with check (public.member_role(id) = 'owner');
create policy ledgers_delete on public.ledgers for delete to authenticated
  using (public.member_role(id) = 'owner' and kind = 'shared');

create policy ledger_members_select on public.ledger_members for select to authenticated
  using (public.is_member(ledger_id));

create policy categories_select on public.categories for select to authenticated
  using (ledger_id is null or public.is_member(ledger_id));
create policy categories_insert on public.categories for insert to authenticated
  with check (ledger_id is not null and public.is_member(ledger_id));
create policy categories_update on public.categories for update to authenticated
  using (ledger_id is not null and public.is_member(ledger_id))
  with check (ledger_id is not null and public.is_member(ledger_id));
create policy categories_delete on public.categories for delete to authenticated
  using (ledger_id is not null and public.is_member(ledger_id));

create policy transactions_select on public.transactions for select to authenticated
  using (public.is_member(ledger_id));
create policy transactions_insert on public.transactions for insert to authenticated
  with check (public.is_member(ledger_id) and created_by = auth.uid());
create policy transactions_update on public.transactions for update to authenticated
  using (public.is_member(ledger_id) and (created_by = auth.uid() or public.member_role(ledger_id) = 'owner'))
  with check (public.is_member(ledger_id));

create policy transaction_revisions_select on public.transaction_revisions for select to authenticated
  using (public.is_member(ledger_id));

-- Không ai xoá cứng giao dịch (D8); lịch sử chỉ trigger ghi.
revoke delete on public.transactions from anon, authenticated;
revoke insert, update, delete on public.transaction_revisions from anon, authenticated;
revoke insert, delete on public.ledger_members from anon, authenticated;
revoke update on public.ledger_members from anon, authenticated;
revoke insert, delete on public.profiles from anon, authenticated;
-- Người dùng chỉ đổi được tên hiển thị, thời điểm đồng ý AI và cài đặt thông báo.
revoke update on public.profiles from anon, authenticated;
grant update (display_name, ai_consent_at, notify_prefs) on public.profiles to authenticated;
revoke insert on public.ledgers from anon, authenticated;
revoke update on public.ledgers from anon, authenticated;
grant update (name, description) on public.ledgers to authenticated;

-- ---------------------------------------------------------------------------
-- Danh mục mặc định (BR-7). Nằm trong migration vì là dữ liệu bắt buộc, không phải dữ liệu mẫu.
-- ---------------------------------------------------------------------------

insert into public.categories (ledger_id, type, name, icon, sort_order) values
  (null, 'expense', 'Ăn uống', 'restaurant', 10),
  (null, 'expense', 'Mua sắm', 'shopping_bag', 20),
  (null, 'expense', 'Đi lại', 'directions_car', 30),
  (null, 'expense', 'Sinh hoạt', 'bolt', 40),
  (null, 'expense', 'Nhà ở', 'home', 50),
  (null, 'expense', 'Sức khỏe', 'favorite', 60),
  (null, 'expense', 'Học tập', 'school', 70),
  (null, 'expense', 'Giải trí', 'sports_esports', 80),
  (null, 'expense', 'Hiếu hỉ', 'redeem', 90),
  (null, 'expense', 'Khác', 'more_horiz', 999),
  (null, 'income', 'Lương', 'payments', 10),
  (null, 'income', 'Thưởng', 'emoji_events', 20),
  (null, 'income', 'Được cho / tặng', 'card_giftcard', 30),
  (null, 'income', 'Thu khác', 'more_horiz', 999),
  (null, 'contribution', 'Đóng góp quỹ', 'savings', 10);
