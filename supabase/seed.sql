-- Dữ liệu chỉ cho môi trường local (`supabase db reset`). Không chạy trên project thật.
-- Dữ liệu mẫu cho demo trên project thật: xem scripts/seed-demo.mjs và README.

-- Edge Function nội bộ: trong mạng Docker của Supabase local, API gateway tên là "kong".
-- Giá trị internal_secret phải trùng INTERNAL_SECRET trong supabase/functions/.env.
select vault.create_secret('http://kong:8000', 'project_url');
select vault.create_secret('local-dev-internal-secret', 'internal_secret');

