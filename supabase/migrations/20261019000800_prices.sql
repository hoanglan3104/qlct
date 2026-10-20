-- Phase 8 — so sánh giá và dữ liệu cho tối ưu lộ trình. REQUIREMENTS F2.3–F2.5; DESIGN 6.5.
-- Thuật toán chọn lộ trình chạy trên app (ShoppingOptimizer); backend chỉ trả giá.

-- Sản phẩm có khớp từ khoá không, và khớp tốt tới đâu (càng nhỏ càng tốt; null = không khớp).
--   Từ khoá có dấu ("trứng") → so khớp giữ dấu, để "trứng" không khớp "tiệt trùng".
--   Từ khoá không dấu ("trung") → so khớp bỏ dấu nhưng phải ở đầu một từ.
--   0 = tên bắt đầu bằng từ khoá, 1 = khớp ở giữa tên.
create or replace function public.product_match_rank(p_product text, p_query text)
returns int
language sql
immutable
set search_path = ''
as $$
  select case
    when btrim(p_query) = '' then null
    when lower(btrim(p_query)) <> public.normalize_text(p_query) then
      case when lower(p_product) like lower(btrim(p_query)) || '%' then 0
           when lower(p_product) like '%' || lower(btrim(p_query)) || '%' then 1 end
    else
      case when public.normalize_text(p_product) like public.normalize_text(p_query) || '%' then 0
           when public.normalize_text(p_product) like '% ' || public.normalize_text(p_query) || '%' then 1 end
  end
$$;

-- Mỗi cửa hàng: giá mới nhất của từng sản phẩm khớp từ khoá (F2.3 AC1), cờ giá cũ > 90 ngày (AC3).
create or replace function public.search_prices(p_query text)
returns table (store_id uuid, store_name text, address text, lat double precision, lng double precision,
               is_sample boolean, product_name text, unit_price bigint, observed_on date, is_stale boolean, match_rank int)
language sql
stable
security invoker
set search_path = ''
as $$
  select * from (
    select distinct on (po.store_id, po.normalized_name)
           s.id as store_id, s.name as store_name, s.address, s.lat, s.lng, s.is_sample,
           po.product_name, po.unit_price, po.observed_on,
           po.observed_on < public.vn_today() - 90 as is_stale,
           public.product_match_rank(po.product_name, p_query) as match_rank
    from public.price_observations po
    join public.stores s on s.id = po.store_id
    where public.product_match_rank(po.product_name, p_query) is not null
    order by po.store_id, po.normalized_name, po.observed_on desc, po.created_at desc
  ) latest
  order by latest.match_rank, latest.unit_price, latest.store_name
$$;

-- Với mỗi món cần mua: giá rẻ nhất của món đó tại từng cửa hàng có toạ độ — đầu vào của ShoppingOptimizer.
create or replace function public.prices_for_items(p_items text[])
returns table (item text, store_id uuid, store_name text, address text, lat double precision, lng double precision,
               product_name text, unit_price bigint, observed_on date, is_stale boolean)
language sql
stable
security invoker
set search_path = ''
as $$
  with offers as (
    select q.item, sp.*
    from (select distinct btrim(i) as item from unnest(p_items) i where btrim(i) <> '') q
    cross join lateral public.search_prices(q.item) sp
    where sp.lat is not null and sp.lng is not null
  ),
  -- Mức khớp tốt nhất của từng món trên mọi cửa hàng. Chỉ giữ sản phẩm khớp tốt bằng mức đó, để cửa hàng
  -- không bán trứng không bị tính là có "trung" chỉ vì có "Sữa tươi tiệt trùng".
  best as (
    select o.item, min(o.match_rank) as rank from offers o group by o.item
  )
  select distinct on (o.item, o.store_id)
         o.item, o.store_id, o.store_name, o.address, o.lat, o.lng,
         o.product_name, o.unit_price, o.observed_on, o.is_stale
  from offers o
  join best b on b.item = o.item and o.match_rank = b.rank
  order by o.item, o.store_id, o.unit_price
$$;
