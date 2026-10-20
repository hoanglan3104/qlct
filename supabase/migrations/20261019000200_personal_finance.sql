-- Phase 2 — thu chi cá nhân: cửa hàng, dòng hàng, bảng giá, ảnh đính kèm, luật phân loại, số dư.
-- REQUIREMENTS F1.1, F1.3, F1.4; DESIGN 4.1, 5.1, 6.2.

create table public.stores (
  id uuid primary key default gen_random_uuid(),
  name text not null check (char_length(name) between 1 and 200),
  normalized_name text generated always as (public.normalize_text(name)) stored,
  address text check (char_length(address) <= 300),
  lat double precision check (lat between -90 and 90),
  lng double precision check (lng between -180 and 180),
  is_sample boolean not null default false,
  created_by uuid default auth.uid() references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now()
);

create index stores_normalized_idx on public.stores (normalized_name);

alter table public.transactions add column store_id uuid references public.stores (id) on delete set null;

create table public.transaction_items (
  id uuid primary key default gen_random_uuid(),
  transaction_id uuid not null references public.transactions (id) on delete cascade,
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  name text not null check (char_length(name) between 1 and 200),
  normalized_name text generated always as (public.normalize_text(name)) stored,
  quantity numeric(12, 3) not null default 1 check (quantity > 0),
  unit_price bigint not null check (unit_price >= 0),
  created_at timestamptz not null default now()
);

create index transaction_items_tx_idx on public.transaction_items (transaction_id);

create table public.price_observations (
  id uuid primary key default gen_random_uuid(),
  store_id uuid not null references public.stores (id) on delete cascade,
  product_name text not null,
  normalized_name text generated always as (public.normalize_text(product_name)) stored,
  unit_price bigint not null check (unit_price > 0),
  observed_on date not null default public.vn_today(),
  source text not null check (source in ('receipt_item', 'product_photo', 'sample')),
  transaction_item_id uuid references public.transaction_items (id) on delete cascade,
  created_by uuid default auth.uid() references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now()
);

create index price_observations_name_idx on public.price_observations (normalized_name, store_id, observed_on desc);

-- Đường dẫn ảnh cố định "<ledger_id>/<attachment_id>.jpg" để policy Storage suy ra sổ từ thư mục đầu.
create table public.attachments (
  id uuid primary key default gen_random_uuid(),
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  transaction_id uuid references public.transactions (id) on delete set null,
  kind text not null check (kind in ('receipt', 'transfer_slip', 'product_photo')),
  storage_path text not null unique,
  created_by uuid default auth.uid() references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  constraint attachments_path_matches check (storage_path = ledger_id::text || '/' || id::text || '.jpg')
);

create index attachments_tx_idx on public.attachments (transaction_id);
create index attachments_orphan_idx on public.attachments (created_at) where transaction_id is null;

-- Luật người dùng tự dạy cho bộ phân loại (F1.4 AC2). pattern đã chuẩn hoá bằng normalize_text.
create table public.category_rules (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  match_type text not null check (match_type in ('merchant', 'keyword')),
  pattern text not null check (char_length(pattern) between 1 and 100),
  category_id uuid not null references public.categories (id) on delete cascade,
  created_at timestamptz not null default now(),
  unique (user_id, match_type, pattern)
);

-- ---------------------------------------------------------------------------
-- Trigger
-- ---------------------------------------------------------------------------

-- Dòng hàng luôn cùng sổ với giao dịch cha.
create or replace function public.item_set_ledger()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  select t.ledger_id into new.ledger_id from public.transactions t where t.id = new.transaction_id;
  if new.ledger_id is null then
    raise exception 'Giao dịch không tồn tại' using errcode = '23503';
  end if;
  return new;
end;
$$;

create trigger item_set_ledger
  before insert or update of transaction_id on public.transaction_items
  for each row execute function public.item_set_ledger();

-- Giao dịch có cửa hàng → mỗi dòng hàng thành một quan sát giá (F2.3 AC2, F1.3 AC2).
create or replace function public.item_to_price()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_tx record;
begin
  select t.store_id, t.occurred_on, t.source, t.created_by into v_tx
  from public.transactions t where t.id = new.transaction_id;

  if v_tx.store_id is null or new.unit_price <= 0 then
    return new;
  end if;

  insert into public.price_observations (store_id, product_name, unit_price, observed_on, source, transaction_item_id, created_by)
  values (
    v_tx.store_id,
    new.name,
    new.unit_price,
    v_tx.occurred_on,
    case when v_tx.source = 'product_photo' then 'product_photo' else 'receipt_item' end,
    new.id,
    v_tx.created_by
  );
  return new;
end;
$$;

create trigger item_to_price
  after insert on public.transaction_items
  for each row execute function public.item_to_price();

-- ---------------------------------------------------------------------------
-- RLS
-- ---------------------------------------------------------------------------

alter table public.stores enable row level security;
alter table public.transaction_items enable row level security;
alter table public.price_observations enable row level security;
alter table public.attachments enable row level security;
alter table public.category_rules enable row level security;

create policy stores_select on public.stores for select to authenticated
  using (is_sample or created_by = auth.uid()
         or exists (select 1 from public.transactions t where t.store_id = stores.id and public.is_member(t.ledger_id)));
create policy stores_insert on public.stores for insert to authenticated
  with check (created_by = auth.uid() and not is_sample);
create policy stores_update on public.stores for update to authenticated
  using (created_by = auth.uid() and not is_sample) with check (created_by = auth.uid() and not is_sample);
create policy stores_delete on public.stores for delete to authenticated
  using (created_by = auth.uid() and not is_sample);

-- Sửa dòng hàng theo cùng luật với sửa giao dịch cha.
create or replace function public.can_edit_transaction(p_tx uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.transactions t
    where t.id = p_tx
      and public.is_member(t.ledger_id)
      and (t.created_by = auth.uid() or public.member_role(t.ledger_id) = 'owner')
  )
$$;

create policy transaction_items_select on public.transaction_items for select to authenticated
  using (public.is_member(ledger_id));
create policy transaction_items_insert on public.transaction_items for insert to authenticated
  with check (public.can_edit_transaction(transaction_id));
create policy transaction_items_update on public.transaction_items for update to authenticated
  using (public.can_edit_transaction(transaction_id)) with check (public.can_edit_transaction(transaction_id));
create policy transaction_items_delete on public.transaction_items for delete to authenticated
  using (public.can_edit_transaction(transaction_id));

create policy price_observations_select on public.price_observations for select to authenticated
  using (source = 'sample' or created_by = auth.uid());
create policy price_observations_insert on public.price_observations for insert to authenticated
  with check (created_by = auth.uid() and source <> 'sample');
create policy price_observations_delete on public.price_observations for delete to authenticated
  using (created_by = auth.uid() and source <> 'sample');

create policy attachments_select on public.attachments for select to authenticated
  using (public.is_member(ledger_id));
create policy attachments_insert on public.attachments for insert to authenticated
  with check (public.is_member(ledger_id) and created_by = auth.uid());
create policy attachments_update on public.attachments for update to authenticated
  using (public.is_member(ledger_id) and created_by = auth.uid())
  with check (public.is_member(ledger_id) and created_by = auth.uid()
              and (transaction_id is null or public.can_edit_transaction(transaction_id)));
create policy attachments_delete on public.attachments for delete to authenticated
  using (created_by = auth.uid() and transaction_id is null);

create policy category_rules_all on public.category_rules for all to authenticated
  using (user_id = auth.uid()) with check (user_id = auth.uid());

revoke update on public.attachments from anon, authenticated;
grant update (transaction_id) on public.attachments to authenticated;

-- ---------------------------------------------------------------------------
-- Storage: bucket private, quyền theo thư mục sổ (NFR-6)
-- ---------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('attachments', 'attachments', false, 1048576, array['image/jpeg'])
on conflict (id) do nothing;

-- Lấy ledger_id từ "<ledger_id>/<file>"; tên không đúng dạng → false thay vì lỗi ép kiểu.
create or replace function public.can_access_attachment_object(p_name text)
returns boolean
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_folder text := split_part(p_name, '/', 1);
begin
  if v_folder !~ '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$' then
    return false;
  end if;
  return public.is_member(v_folder::uuid);
end;
$$;

create policy attachments_object_select on storage.objects for select to authenticated
  using (bucket_id = 'attachments' and public.can_access_attachment_object(name));
create policy attachments_object_insert on storage.objects for insert to authenticated
  with check (bucket_id = 'attachments' and public.can_access_attachment_object(name));
create policy attachments_object_delete on storage.objects for delete to authenticated
  using (bucket_id = 'attachments' and owner_id = auth.uid()::text);

-- ---------------------------------------------------------------------------
-- RPC
-- ---------------------------------------------------------------------------

-- Số dư theo BR-4. security invoker: RLS tự lọc, người ngoài sổ nhận toàn 0.
create or replace function public.ledger_balance(p_ledger uuid)
returns table (income bigint, expense bigint, contribution bigint, balance bigint)
language sql
stable
security invoker
set search_path = ''
as $$
  select
    coalesce(sum(amount) filter (where type = 'income'), 0)::bigint,
    coalesce(sum(amount) filter (where type = 'expense'), 0)::bigint,
    coalesce(sum(amount) filter (where type = 'contribution'), 0)::bigint,
    (coalesce(sum(amount) filter (where type in ('income', 'contribution')), 0)
      - coalesce(sum(amount) filter (where type = 'expense'), 0))::bigint
  from public.transactions
  where ledger_id = p_ledger and deleted_at is null
$$;
