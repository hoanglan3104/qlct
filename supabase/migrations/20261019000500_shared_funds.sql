-- Phase 5 — quỹ chung: tạo quỹ, mời, vai trò, rời quỹ, tổng hợp theo thành viên, lịch sử.
-- REQUIREMENTS F3.1–F3.4; DESIGN 4.2, 5.1, 5.2.
-- Mọi thay đổi thành viên đi qua RPC security definer — bảng ledger_members không mở quyền ghi trực tiếp.

create table public.ledger_invites (
  code text primary key check (code ~ '^[A-Z0-9]{8}$'),
  ledger_id uuid not null references public.ledgers (id) on delete cascade,
  created_by uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '7 days',
  revoked_at timestamptz
);

create index ledger_invites_ledger_idx on public.ledger_invites (ledger_id);

alter table public.ledger_invites enable row level security;

create policy ledger_invites_select on public.ledger_invites for select to authenticated
  using (public.member_role(ledger_id) = 'owner');

revoke insert, update, delete on public.ledger_invites from anon, authenticated;

-- ---------------------------------------------------------------------------
-- RPC quản lý quỹ
-- ---------------------------------------------------------------------------

create or replace function public.create_shared_ledger(p_name text, p_description text default null)
returns public.ledgers
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_ledger public.ledgers;
begin
  if auth.uid() is null then
    raise exception 'Chưa đăng nhập' using errcode = '42501';
  end if;
  insert into public.ledgers (kind, name, description, created_by)
  values ('shared', btrim(p_name), nullif(btrim(p_description), ''), auth.uid())
  returning * into v_ledger;
  return v_ledger;
end;
$$;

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
  i int;
begin
  if public.member_role(p_ledger) is distinct from 'owner' then
    raise exception 'Chỉ chủ quỹ được tạo mã mời' using errcode = '42501';
  end if;
  if (select kind from public.ledgers where id = p_ledger) <> 'shared' then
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

create or replace function public.revoke_invite(p_code text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_ledger uuid;
begin
  select ledger_id into v_ledger from public.ledger_invites where code = upper(btrim(p_code));
  if v_ledger is null or public.member_role(v_ledger) is distinct from 'owner' then
    raise exception 'Không tìm thấy mã mời' using errcode = 'P0001';
  end if;
  update public.ledger_invites set revoked_at = now() where code = upper(btrim(p_code));
end;
$$;

-- Tham gia bằng mã (F3.1 AC2–AC3). Người từng rời quỹ được vào lại với vai trò thành viên.
create or replace function public.accept_invite(p_code text)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_invite public.ledger_invites;
begin
  if auth.uid() is null then
    raise exception 'Chưa đăng nhập' using errcode = '42501';
  end if;

  select * into v_invite from public.ledger_invites where code = upper(btrim(p_code));
  if not found or v_invite.revoked_at is not null or v_invite.expires_at < now() then
    raise exception 'Mã mời không hợp lệ hoặc đã hết hạn' using errcode = 'P0001';
  end if;

  insert into public.ledger_members (ledger_id, user_id, role)
  values (v_invite.ledger_id, auth.uid(), 'member')
  on conflict (ledger_id, user_id) do update
    set left_at = null,
        joined_at = case when public.ledger_members.left_at is null then public.ledger_members.joined_at else now() end;

  return v_invite.ledger_id;
end;
$$;

-- Còn ít nhất một chủ quỹ đang hoạt động sau khi bỏ p_user ra.
create or replace function public.has_other_owner(p_ledger uuid, p_user uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.ledger_members
    where ledger_id = p_ledger and role = 'owner' and left_at is null and user_id <> p_user
  )
$$;

-- Rời quỹ: giữ nguyên giao dịch đã tạo (F3.4 AC3).
create or replace function public.leave_ledger(p_ledger uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_kind text;
  v_others int;
begin
  select kind into v_kind from public.ledgers where id = p_ledger;
  if v_kind is distinct from 'shared' or not public.is_member(p_ledger) then
    raise exception 'Không rời được sổ này' using errcode = '22023';
  end if;

  select count(*) into v_others from public.ledger_members
  where ledger_id = p_ledger and left_at is null and user_id <> auth.uid();

  if public.member_role(p_ledger) = 'owner' and v_others > 0 and not public.has_other_owner(p_ledger, auth.uid()) then
    raise exception 'Hãy chuyển quyền chủ quỹ cho người khác trước khi rời' using errcode = '22023';
  end if;

  update public.ledger_members set left_at = now()
  where ledger_id = p_ledger and user_id = auth.uid();
end;
$$;

create or replace function public.remove_member(p_ledger uuid, p_user uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if public.member_role(p_ledger) is distinct from 'owner' then
    raise exception 'Chỉ chủ quỹ được xoá thành viên' using errcode = '42501';
  end if;
  if p_user = auth.uid() then
    raise exception 'Dùng chức năng rời quỹ để tự rời' using errcode = '22023';
  end if;
  update public.ledger_members set left_at = now()
  where ledger_id = p_ledger and user_id = p_user and left_at is null;
end;
$$;

create or replace function public.set_member_role(p_ledger uuid, p_user uuid, p_role text)
returns void
language plpgsql
security definer
set search_path = ''
as $$
begin
  if public.member_role(p_ledger) is distinct from 'owner' then
    raise exception 'Chỉ chủ quỹ được đổi vai trò' using errcode = '42501';
  end if;
  if p_role not in ('owner', 'member') then
    raise exception 'Vai trò không hợp lệ' using errcode = '22023';
  end if;
  if p_role = 'member' and not public.has_other_owner(p_ledger, p_user) then
    raise exception 'Quỹ phải còn ít nhất một chủ quỹ' using errcode = '22023';
  end if;
  update public.ledger_members set role = p_role
  where ledger_id = p_ledger and user_id = p_user and left_at is null;
end;
$$;

-- ---------------------------------------------------------------------------
-- RPC đọc
-- ---------------------------------------------------------------------------

-- Thành viên kèm tổng đóng góp / chi / thu trong kỳ (F3.2 AC2). Gồm cả người đã rời để giữ lịch sử.
create or replace function public.member_summary(p_ledger uuid, p_from date, p_to date)
returns table (user_id uuid, display_name text, role text, joined_at timestamptz, left_at timestamptz,
               contribution bigint, expense bigint, income bigint)
language sql
stable
security definer
set search_path = ''
as $$
  select m.user_id, p.display_name, m.role, m.joined_at, m.left_at,
         coalesce(sum(t.amount) filter (where t.type = 'contribution'), 0)::bigint,
         coalesce(sum(t.amount) filter (where t.type = 'expense'), 0)::bigint,
         coalesce(sum(t.amount) filter (where t.type = 'income'), 0)::bigint
  from public.ledger_members m
  join public.profiles p on p.id = m.user_id
  left join public.transactions t
    on t.ledger_id = m.ledger_id and t.created_by = m.user_id and t.deleted_at is null
   and t.occurred_on between p_from and p_to
  where m.ledger_id = p_ledger and public.is_member(p_ledger)
  group by m.user_id, p.display_name, m.role, m.joined_at, m.left_at
  order by m.left_at is not null, m.role = 'member', p.display_name
$$;

-- Lịch sử một giao dịch, kèm tên người sửa (F3.4 AC2).
create or replace function public.transaction_history(p_tx uuid)
returns table (id bigint, action text, old_row jsonb, new_row jsonb, changed_by uuid, changed_by_name text, changed_at timestamptz)
language sql
stable
security definer
set search_path = ''
as $$
  select r.id, r.action, r.old_row, r.new_row, r.changed_by, p.display_name, r.changed_at
  from public.transaction_revisions r
  left join public.profiles p on p.id = r.changed_by
  where r.transaction_id = p_tx and public.is_member(r.ledger_id)
  order by r.changed_at
$$;

revoke execute on function public.has_other_owner(uuid, uuid) from public, anon, authenticated;
