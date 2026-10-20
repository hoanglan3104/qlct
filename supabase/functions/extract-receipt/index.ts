// POST /functions/v1/extract-receipt — đọc ảnh hóa đơn / bill chuyển khoản thành bản nháp giao dịch.
// Contract: docs/DESIGN.md 5.3. Luồng: DESIGN 6.1. Không bao giờ tự lưu giao dịch (BR-3).
import { AiError, createAiClient } from '../_shared/ai.ts';
import { classify, type Category, type CategoryRule } from '../_shared/categorize.ts';
import { adminClient, base64FromBytes, error, json, requireUser, vnToday } from '../_shared/http.ts';
import { validateExtraction, type ReceiptKind } from '../_shared/receipt.ts';

const DAILY_QUOTA = Number(Deno.env.get('AI_DAILY_QUOTA') ?? '30');

Deno.serve(async (req) => {
  if (req.method !== 'POST') return error(405, 'method_not_allowed', 'Chỉ nhận POST');

  const { client, user } = await requireUser(req);
  if (!user) return error(401, 'unauthorized', 'Cần đăng nhập');

  let body: { attachmentId?: string; kindHint?: ReceiptKind | null };
  try {
    body = await req.json();
  } catch {
    return error(400, 'bad_request', 'Body phải là JSON');
  }
  const kindHint = body.kindHint === 'receipt' || body.kindHint === 'transfer_slip' ? body.kindHint : null;
  if (!body.attachmentId) return error(400, 'bad_request', 'Thiếu attachmentId');

  // Đọc bằng quyền người gọi: không phải thành viên sổ thì không thấy ảnh.
  const { data: attachment } = await client.from('attachments').select('id, ledger_id, kind, storage_path').eq('id', body.attachmentId).maybeSingle();
  if (!attachment) return error(404, 'not_found', 'Không tìm thấy ảnh');

  const { data: profile } = await client.from('profiles').select('ai_consent_at').eq('id', user.id).single();
  if (!profile?.ai_consent_at) return error(403, 'consent_required', 'Cần đồng ý gửi ảnh cho dịch vụ AI trước');

  const admin = adminClient();
  const { data: used } = await admin.rpc('ai_extractions_today', { p_user: user.id });
  if ((used ?? 0) >= DAILY_QUOTA) return error(429, 'ai_quota', `Đã dùng hết ${DAILY_QUOTA} lượt đọc ảnh hôm nay`);

  const { data: file, error: dlError } = await admin.storage.from('attachments').download(attachment.storage_path);
  if (dlError || !file) return error(404, 'not_found', 'Ảnh chưa được tải lên');

  const [{ data: categories }, { data: rules }] = await Promise.all([
    client.from('categories').select('id, name, type').or(`ledger_id.is.null,ledger_id.eq.${attachment.ledger_id}`),
    client.from('category_rules').select('match_type, pattern, category_id'),
  ]);
  const expenseNames = (categories ?? []).filter((c) => c.type === 'expense').map((c) => c.name);

  let ai;
  try {
    ai = createAiClient();
  } catch (e) {
    return error(500, 'ai_not_configured', (e as Error).message);
  }

  const today = vnToday();
  const started = Date.now();
  const extractionBase = {
    attachment_id: attachment.id,
    created_by: user.id,
    provider: ai.provider,
    model: ai.model('vision'),
  };

  let raw;
  try {
    const bytes = new Uint8Array(await file.arrayBuffer());
    // kindHint null = người dùng chọn "để AI tự nhận" (F1.2 AC1): không đoán theo loại ảnh đã lưu.
    raw = await ai.extractReceipt(base64FromBytes(bytes), kindHint, expenseNames, today);
  } catch (e) {
    const status = e instanceof AiError ? e.status : 502;
    await admin.from('extractions').insert({ ...extractionBase, status: 'error', error: String((e as Error).message).slice(0, 500), latency_ms: Date.now() - started });
    if (status === 422) return error(422, 'unreadable', 'AI không đọc được ảnh này, hãy nhập tay');
    if (status === 503) return error(503, 'ai_unavailable', 'Dịch vụ AI đang bận, thử lại sau');
    return error(502, 'ai_error', 'Không đọc được ảnh lúc này, hãy thử lại hoặc nhập tay');
  }
  const latency = Date.now() - started;

  if (!raw.readable) {
    await admin.from('extractions').insert({ ...extractionBase, status: 'unreadable', kind: raw.kind, latency_ms: latency });
    return error(422, 'unreadable', 'Ảnh quá mờ hoặc không phải hóa đơn / bill, không đọc được số tiền');
  }

  const { draft, lowConfidence } = validateExtraction(raw, today);
  const classified = classify(
    { type: 'expense', merchantName: draft.merchantName ?? draft.counterparty, note: draft.note, itemNames: draft.items.map((i) => i.name), aiCategoryName: raw.category },
    (categories ?? []) as Category[],
    (rules ?? []) as CategoryRule[],
  );
  draft.suggestedCategoryId = classified.categoryId;

  const { data: extraction } = await admin
    .from('extractions')
    .insert({ ...extractionBase, status: 'ok', kind: raw.kind, draft, low_confidence: lowConfidence, latency_ms: latency })
    .select('id')
    .single();

  return json({ extractionId: extraction?.id ?? null, kind: raw.kind, draft, lowConfidence, categorySource: classified.source, latencyMs: latency });
});
