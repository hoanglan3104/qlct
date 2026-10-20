-- Cửa hàng + bảng giá MẪU cho demo so sánh giá và lộ trình (REQUIREMENTS F2.3–F2.5, PLAN P8.1).
-- Tên cửa hàng và giá là hư cấu, toạ độ quanh khu Cầu Giấy (Hà Nội). is_sample = true: mọi người dùng
-- đều đọc được, không ai sửa được. Chạy được nhiều lần (xoá dữ liệu mẫu cũ trước).

delete from public.stores where is_sample;

with stores(name, address, lat, lng, factor, sells_fresh, sells_household) as (
  values
    ('Siêu thị Mi Mi Xuân Thủy',        'Xuân Thủy, Cầu Giấy (dữ liệu mẫu)',      21.0368, 105.7826, 1.00, true,  true),
    ('Cửa hàng 24h Trần Quốc Hoàn',     'Trần Quốc Hoàn, Cầu Giấy (dữ liệu mẫu)', 21.0410, 105.7880, 1.15, false, true),
    ('Chợ Nghĩa Tân',                   'Nghĩa Tân, Cầu Giấy (dữ liệu mẫu)',      21.0475, 105.7930, 0.88, true,  false),
    ('Siêu thị Gia Đình Dịch Vọng',     'Dịch Vọng, Cầu Giấy (dữ liệu mẫu)',      21.0335, 105.7900, 0.98, true,  true),
    ('Đại siêu thị Thăng Long',         'Trần Duy Hưng, Cầu Giấy (dữ liệu mẫu)',  21.0072, 105.7936, 0.94, true,  true),
    ('Tạp hóa Cô Lan Mai Dịch',         'Mai Dịch, Cầu Giấy (dữ liệu mẫu)',       21.0420, 105.7760, 1.05, false, true),
    ('Cửa hàng thực phẩm sạch Quan Hoa','Quan Hoa, Cầu Giấy (dữ liệu mẫu)',       21.0365, 105.7985, 1.08, true,  false)
),
inserted as (
  insert into public.stores (name, address, lat, lng, is_sample, created_by)
  select name, address, lat, lng, true, null from stores
  returning id, name
),
products(name, base, fresh) as (
  values
    ('Sữa tươi tiệt trùng 1L', 32000, false),
    ('Trứng gà vỉ 10 quả', 35000, true),
    ('Gạo ST25 túi 5kg', 170000, false),
    ('Gạo tẻ túi 5kg', 95000, false),
    ('Mì gói thùng 30 gói', 115000, false),
    ('Mì gói', 4500, false),
    ('Dầu ăn 1L', 52000, false),
    ('Nước mắm 500ml', 38000, false),
    ('Đường trắng 1kg', 25000, false),
    ('Muối i-ốt 500g', 6000, false),
    ('Bột giặt 3kg', 145000, false),
    ('Nước rửa bát 750ml', 28000, false),
    ('Dầu gội 650ml', 125000, false),
    ('Kem đánh răng 180g', 32000, false),
    ('Giấy vệ sinh lốc 10 cuộn', 65000, false),
    ('Nước suối 500ml', 5000, false),
    ('Nước ngọt lon 330ml', 10000, false),
    ('Bánh mì sandwich', 25000, false),
    ('Sữa chua lốc 4 hộp', 26000, false),
    ('Cà phê hòa tan hộp 18 gói', 55000, false),
    ('Thịt lợn ba chỉ 500g', 75000, true),
    ('Thịt gà 1kg', 95000, true),
    ('Cá rô phi 1kg', 60000, true),
    ('Đậu phụ', 5000, true),
    ('Rau muống bó', 10000, true),
    ('Cà chua 1kg', 30000, true),
    ('Khoai tây 1kg', 28000, true),
    ('Hành lá 100g', 5000, true),
    ('Chuối nải', 30000, true),
    ('Táo 1kg', 65000, true)
)
insert into public.price_observations (store_id, product_name, unit_price, observed_on, source, created_by)
select i.id, p.name,
       -- Giá lệch nhau có chủ đích giữa các cửa hàng, làm tròn 500 đ; hash cố định để chạy lại vẫn ra cùng số.
       (round(p.base * s.factor * (0.95 + (abs(hashtext(s.name || p.name)) % 11) / 100.0) / 500) * 500)::bigint,
       public.vn_today() - (abs(hashtext(p.name || s.name)) % 20),
       'sample', null
from inserted i
join stores s on s.name = i.name
cross join products p
where (not p.fresh or s.sells_fresh)
  and (p.fresh or s.sells_household or p.name in ('Sữa tươi tiệt trùng 1L', 'Đường trắng 1kg', 'Muối i-ốt 500g', 'Nước mắm 500ml', 'Dầu ăn 1L'))
  and abs(hashtext(s.name || '#' || p.name)) % 6 <> 0;
