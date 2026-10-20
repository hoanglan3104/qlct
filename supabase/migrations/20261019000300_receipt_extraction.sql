-- Phase 3 — đọc hóa đơn / bill chuyển khoản bằng AI (F1.2). DESIGN D6, 5.3, 6.1.
-- Edge Function extract-receipt ghi bảng này bằng service role; người dùng chỉ đọc được của mình.

create table public.extractions (
  id uuid primary key default gen_random_uuid(),
  attachment_id uuid not null references public.attachments (id) on delete cascade,
  created_by uuid not null references public.profiles (id) on delete cascade,
  status text not null check (status in ('ok', 'unreadable', 'error')),
  kind text check (kind in ('receipt', 'transfer_slip')),
  provider text not null,
  model text not null,
  draft jsonb,
  low_confidence text[] not null default '{}',
  error text,
  latency_ms int,
  created_at timestamptz not null default now()
);

create index extractions_user_day_idx on public.extractions (created_by, created_at);
create index extractions_attachment_idx on public.extractions (attachment_id, created_at desc);

alter table public.extractions enable row level security;

create policy extractions_select on public.extractions for select to authenticated
  using (created_by = auth.uid());

revoke insert, update, delete on public.extractions from anon, authenticated;

-- Số lượt đọc ảnh hôm nay (giờ Việt Nam) — Edge Function dùng để chặn quota (PLAN R2).
create or replace function public.ai_extractions_today(p_user uuid)
returns int
language sql
stable
security definer
set search_path = ''
as $$
  select count(*)::int
  from public.extractions e
  where e.created_by = p_user
    and (e.created_at at time zone 'Asia/Ho_Chi_Minh')::date = public.vn_today()
$$;

revoke execute on function public.ai_extractions_today(uuid) from public, anon, authenticated;
