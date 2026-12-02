// Script đồng bộ cấu hình từ file trung tâm local.properties sang các thành phần khác trong dự án
// Chạy: npm run config:sync  hoặc  node scripts/sync-config.mjs
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const ROOT = path.resolve(path.dirname(__filename), '..');

const LOCAL_PROPS = path.join(ROOT, 'local.properties');
const ADMIN_RUNTIME_CONFIG = path.join(ROOT, 'admin', 'runtime-config.js');
const SUPABASE_ENV_PROD = path.join(ROOT, 'supabase', 'functions', '.env.production');

function parseLocalProperties() {
  const props = {
    SUPABASE_URL: '',
    SUPABASE_ANON_KEY: '',
    SUPABASE_SERVICE_ROLE_KEY: '',
    GEMINI_API_KEY: '',
    OPENAI_API_KEY: '',
    OPENAI_MODEL_VISION: 'gpt-4o-mini',
    OPENAI_MODEL_TEXT: 'gpt-4o-mini',
    ADMIN_EMAIL: 'dqlgamer@gmail.com',
    ADMIN_PASSWORD: '123456'
  };

  if (!fs.existsSync(LOCAL_PROPS)) {
    console.error(`❌ Không tìm thấy file cấu hình trung tâm: ${LOCAL_PROPS}`);
    process.exit(1);
  }

  const content = fs.readFileSync(LOCAL_PROPS, 'utf8');
  content.split('\n').forEach(line => {
    const trimmed = line.trim();
    if (trimmed && !trimmed.startsWith('#')) {
      const idx = trimmed.indexOf('=');
      if (idx !== -1) {
        const key = trimmed.substring(0, idx).trim();
        const val = trimmed.substring(idx + 1).trim();
        props[key] = val;
      }
    }
  });

  return props;
}

async function main() {
  console.log(`\n======================================================`);
  console.log(`🔄 ĐỒNG BỘ CẤU HÌNH TẬP TRUNG TỪ local.properties`);
  console.log(`======================================================\n`);

  const props = parseLocalProperties();
  const projectRef = (props.SUPABASE_URL || '').replace(/^https?:\/\//, '').split('.')[0] || '';

  console.log(`📋 Thông tin cấu hình hiện tại:`);
  console.log(`  • Supabase URL:       ${props.SUPABASE_URL || '(Chưa điền ⚠️)'}`);
  console.log(`  • Project Ref:        ${projectRef || '(Trống)'}`);
  console.log(`  • Supabase Anon Key:  ${props.SUPABASE_ANON_KEY ? '✓ Đã có (' + props.SUPABASE_ANON_KEY.slice(0, 15) + '...)' : '(Chưa điền ⚠️)'}`);
  console.log(`  • Gemini API Key:     ${props.GEMINI_API_KEY ? '✓ Đã có (' + props.GEMINI_API_KEY.slice(0, 10) + '...)' : '(Chưa điền ⚠️)'}`);
  console.log(`  • Admin Account:      ${props.ADMIN_EMAIL} (Mật khẩu: ${props.ADMIN_PASSWORD ? '******' : 'Chưa có'})`);

  // 1. Ghi ra admin/runtime-config.js (Dành cho Web Admin Portal)
  try {
    const adminConfig = `// Tự động sinh từ local.properties - Không cần sửa file này
window.RUNTIME_CONFIG = ${JSON.stringify({
      supabaseUrl: props.SUPABASE_URL,
      supabaseAnonKey: props.SUPABASE_ANON_KEY,
      supabaseServiceRoleKey: props.SUPABASE_SERVICE_ROLE_KEY,
      projectRef: projectRef,
      geminiApiKey: props.GEMINI_API_KEY,
      adminEmail: props.ADMIN_EMAIL,
      adminPassword: props.ADMIN_PASSWORD
    }, null, 2)};
`;
    fs.writeFileSync(ADMIN_RUNTIME_CONFIG, adminConfig, 'utf8');
    console.log(`\n✅ [1/3] Đã đồng bộ sang Web Admin: admin/runtime-config.js`);
  } catch (err) {
    console.error(`❌ Lỗi ghi admin/runtime-config.js:`, err.message);
  }

  // 2. Ghi/Cập nhật supabase/functions/.env.production (Dành cho Edge Functions)
  try {
    const envDir = path.dirname(SUPABASE_ENV_PROD);
    if (!fs.existsSync(envDir)) fs.mkdirSync(envDir, { recursive: true });

    let existingEnv = '';
    if (fs.existsSync(SUPABASE_ENV_PROD)) {
      existingEnv = fs.readFileSync(SUPABASE_ENV_PROD, 'utf8');
    } else {
      const exampleFile = path.join(ROOT, 'supabase', 'functions', '.env.example');
      if (fs.existsSync(exampleFile)) {
        existingEnv = fs.readFileSync(exampleFile, 'utf8');
      }
    }

    // Thay thế hoặc thêm các biến từ local.properties
    const updates = {
      OPENAI_API_KEY: props.OPENAI_API_KEY,
      OPENAI_MODEL_VISION: props.OPENAI_MODEL_VISION,
      OPENAI_MODEL_TEXT: props.OPENAI_MODEL_TEXT
    };

    let newEnv = existingEnv;
    for (const [key, val] of Object.entries(updates)) {
      if (val !== undefined && val !== '') {
        const regex = new RegExp(`^${key}=.*$`, 'm');
        if (regex.test(newEnv)) {
          newEnv = newEnv.replace(regex, `${key}=${val}`);
        } else {
          newEnv += `\n${key}=${val}`;
        }
      }
    }

    fs.writeFileSync(SUPABASE_ENV_PROD, newEnv, 'utf8');
    console.log(`✅ [2/3] Đã đồng bộ sang Supabase Cloud: supabase/functions/.env.production`);
  } catch (err) {
    console.error(`❌ Lỗi cập nhật supabase/functions/.env.production:`, err.message);
  }

  // 3. Kiểm tra kết nối Supabase REST API
  console.log(`\n🔍 [3/3] Đang kiểm tra kết nối tới Supabase...`);
  if (!props.SUPABASE_URL || !props.SUPABASE_ANON_KEY) {
    console.log(`⚠️  Bỏ qua kiểm tra: Chưa điền SUPABASE_URL hoặc SUPABASE_ANON_KEY.`);
  } else {
    try {
      const pingUrl = props.SUPABASE_URL.replace(/\/$/, '') + '/auth/v1/settings';
      const res = await fetch(pingUrl, {
        method: 'GET',
        headers: {
          apikey: props.SUPABASE_ANON_KEY
        }
      });
      if (res.ok && res.status === 200) {
        console.log(`🎉 KẾT NỐI SUPABASE THÀNH CÔNG! (Project URL và Anon Key hợp lệ)`);
      } else {
        console.log(`⚠️  Supabase phản hồi mã ${res.status}. Vui lòng kiểm tra lại URL hoặc Anon Key.`);
      }
    } catch (err) {
      console.log(`⚠️  Không thể kết nối tới ${props.SUPABASE_URL}: ${err.message}`);
    }
  }

  console.log(`\n======================================================`);
  console.log(`✨ ĐỒNG BỘ HOÀN TẤT!`);
  console.log(`👉 Bạn chỉ cần sửa duy nhất file: local.properties`);
  console.log(`👉 Build app Android: ./gradlew assembleRelease`);
  console.log(`👉 Chạy Web Admin:    npm run admin:serve`);
  console.log(`======================================================\n`);
}

main().catch(err => {
  console.error("Lỗi:", err);
  process.exit(1);
});
