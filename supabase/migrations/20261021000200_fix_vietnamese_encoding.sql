-- Sửa lỗi mã hoá ký tự tiếng Việt (UTF-8 bị đọc nhầm dạng Windows-1252 / latin1 khi import ban đầu).

-- 1. Sửa toàn bộ danh mục mặc định và danh mục người dùng bị lỗi font:
UPDATE public.categories SET name = 'Ăn uống' WHERE icon = 'restaurant' OR name LIKE '%uá»‘ng%' OR name LIKE '%Ä%n%';
UPDATE public.categories SET name = 'Mua sắm' WHERE icon = 'shopping_bag' OR name LIKE '%sáº¯m%';
UPDATE public.categories SET name = 'Đi lại' WHERE icon = 'directions_car' OR name LIKE '%Ä%i l%';
UPDATE public.categories SET name = 'Sinh hoạt' WHERE icon = 'bolt' OR name LIKE '%Sinh hoá%';
UPDATE public.categories SET name = 'Nhà ở' WHERE icon = 'home' OR name LIKE '%NhÃ%' OR name LIKE '%á»Ÿ%';
UPDATE public.categories SET name = 'Sức khỏe' WHERE icon = 'favorite' OR name LIKE '%Sá»©c%';
UPDATE public.categories SET name = 'Học tập' WHERE icon = 'school' OR name LIKE '%Há»%c táº­p%';
UPDATE public.categories SET name = 'Giải trí' WHERE icon = 'sports_esports' OR name LIKE '%Giáº£i%';
UPDATE public.categories SET name = 'Hiếu hỉ' WHERE icon = 'redeem' OR name LIKE '%Hiáº¿u%';
UPDATE public.categories SET name = 'Khác' WHERE icon = 'more_horiz' AND type = 'expense';
UPDATE public.categories SET name = 'Lương' WHERE icon = 'payments' OR name LIKE '%LÆ°Æ¡ng%';
UPDATE public.categories SET name = 'Thưởng' WHERE icon = 'emoji_events' OR name LIKE '%ThÆ°á»Ÿng%';
UPDATE public.categories SET name = 'Được cho / tặng' WHERE icon = 'card_giftcard' OR name LIKE '%cho%táº·ng%';
UPDATE public.categories SET name = 'Thu khác' WHERE icon = 'more_horiz' AND type = 'income';
UPDATE public.categories SET name = 'Đóng góp quỹ' WHERE icon = 'savings' OR type = 'contribution';

-- 2. Sửa toàn bộ tên sổ (ledgers) bị lỗi font:
UPDATE public.ledgers SET name = 'Sổ cá nhân' WHERE kind = 'personal' AND (name LIKE '%SÁ%' OR name LIKE '%Sá»•%' OR name LIKE '%nhÃ¢n%');

-- 3. Cập nhật lại trigger handle_new_user để tài khoản mới tạo luôn có tên sổ chuẩn UTF-8:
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
