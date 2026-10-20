// Gửi email giao dịch — PLAN P6.6. Nhà cung cấp chọn bằng EMAIL_PROVIDER:
//   "brevo" (mặc định khi có BREVO_API_KEY): free tier, chỉ cần xác minh một địa chỉ người gửi.
//   "log": chỉ in ra log — dùng khi dev local.
// Secret: BREVO_API_KEY, EMAIL_FROM (địa chỉ đã xác minh trên Brevo), EMAIL_FROM_NAME.

export function emailProvider(): 'brevo' | 'log' | null {
  const configured = Deno.env.get('EMAIL_PROVIDER');
  if (configured === 'log') return 'log';
  if (Deno.env.get('BREVO_API_KEY') && Deno.env.get('EMAIL_FROM')) return 'brevo';
  return null;
}

function escapeHtml(s: string): string {
  return s.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]!));
}

export async function sendEmail(to: string, subject: string, text: string): Promise<boolean> {
  const provider = emailProvider();
  if (provider === 'log') {
    console.log(`[email] to=${to} subject=${subject}\n${text}`);
    return true;
  }
  if (provider !== 'brevo') return false;

  const res = await fetch('https://api.brevo.com/v3/smtp/email', {
    method: 'POST',
    headers: { 'api-key': Deno.env.get('BREVO_API_KEY')!, 'Content-Type': 'application/json', Accept: 'application/json' },
    body: JSON.stringify({
      sender: { email: Deno.env.get('EMAIL_FROM'), name: Deno.env.get('EMAIL_FROM_NAME') ?? 'Quản lý chi tiêu' },
      to: [{ email: to }],
      subject,
      textContent: text,
      htmlContent: `<p>${escapeHtml(text).replace(/\n/g, '<br>')}</p><p style="color:#888">Bạn nhận email này vì đã bật thông báo qua email trong app Quản lý chi tiêu.</p>`,
    }),
  });
  if (!res.ok) console.warn('Gửi email lỗi', res.status, await res.text());
  return res.ok;
}
