// Đọc URL và key của Supabase từ local.properties hoặc biến môi trường, nếu thiếu thì lấy từ `supabase status` (local).
import { execSync } from 'node:child_process';
import { existsSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

function readLocalProperties() {
  const rootDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
  const localPropsPath = path.join(rootDir, 'local.properties');
  const props = {};
  if (existsSync(localPropsPath)) {
    const lines = readFileSync(localPropsPath, 'utf8').split('\n');
    for (const line of lines) {
      const trimmed = line.trim();
      if (trimmed && !trimmed.startsWith('#')) {
        const idx = trimmed.indexOf('=');
        if (idx !== -1) {
          props[trimmed.slice(0, idx).trim()] = trimmed.slice(idx + 1).trim();
        }
      }
    }
  }
  return props;
}

export function loadEnv() {
  const localProps = readLocalProperties();
  let url = process.env.SUPABASE_URL || localProps.SUPABASE_URL;
  let anonKey = process.env.SUPABASE_ANON_KEY || localProps.SUPABASE_ANON_KEY;
  let serviceKey = process.env.SUPABASE_SERVICE_ROLE_KEY || localProps.SUPABASE_SERVICE_ROLE_KEY;

  if (!url || !anonKey || !serviceKey) {
    try {
      const status = JSON.parse(execSync('npx supabase status -o json', { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }));
      url ??= status.API_URL;
      anonKey ??= status.ANON_KEY;
      serviceKey ??= status.SERVICE_ROLE_KEY;
    } catch (_) {
      // Bỏ qua nếu không chạy Supabase local
    }
  }
  return { url: (url || '').replace(/\/$/, ''), anonKey, serviceKey };
}

/** Client REST tối giản, giống cách app Android gọi (DESIGN D11). */
export function createClient({ url, anonKey }) {
  async function request(method, path, { token, body, headers = {} } = {}) {
    const res = await fetch(url + path, {
      method,
      headers: {
        apikey: anonKey,
        Authorization: `Bearer ${token ?? anonKey}`,
        'Content-Type': 'application/json',
        ...headers,
      },
      body: body === undefined ? undefined : typeof body === 'string' || body instanceof Uint8Array ? body : JSON.stringify(body),
    });
    const text = await res.text();
    let data = text;
    try { data = text ? JSON.parse(text) : null; } catch { /* để nguyên text */ }
    return { status: res.status, data };
  }

  return {
    request,
    async signUp(email, password, displayName) {
      const r = await request('POST', '/auth/v1/signup', { body: { email, password, data: { display_name: displayName } } });
      if (r.status !== 200 || !r.data.access_token) throw new Error(`signup ${email} lỗi: ${r.status} ${JSON.stringify(r.data)}`);
      return { token: r.data.access_token, id: r.data.user.id, refresh: r.data.refresh_token };
    },
    select: (token, path) => request('GET', `/rest/v1/${path}`, { token }),
    insert: (token, table, body) => request('POST', `/rest/v1/${table}`, { token, body, headers: { Prefer: 'return=representation' } }),
    update: (token, path, body) => request('PATCH', `/rest/v1/${path}`, { token, body, headers: { Prefer: 'return=representation' } }),
    remove: (token, path) => request('DELETE', `/rest/v1/${path}`, { token, headers: { Prefer: 'return=representation' } }),
    rpc: (token, fn, args = {}) => request('POST', `/rest/v1/rpc/${fn}`, { token, body: args }),
  };
}
