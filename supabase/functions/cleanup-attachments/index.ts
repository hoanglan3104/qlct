// Dọn ảnh không còn dùng — DESIGN 6.1, PLAN P3.5. Gọi bởi pg_cron hằng đêm qua invoke_internal_function.
//   1. Ảnh người dùng chụp rồi bỏ ngang (không gắn vào giao dịch nào) quá 24 giờ.
//   2. Ảnh của sổ đã bị xoá (xoá quỹ chung → bản ghi attachments mất theo, nhưng file trong Storage thì không).
// Phải dùng Storage API: xoá thẳng bảng storage.objects không xoá file thật.
import { adminClient, error, isInternalCall, json } from '../_shared/http.ts';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

Deno.serve(async (req) => {
  if (!isInternalCall(req)) return error(401, 'unauthorized', 'Chỉ database được gọi function này');
  const admin = adminClient();
  const bucket = admin.storage.from('attachments');
  const cutoff = new Date(Date.now() - 24 * 3600e3).toISOString();
  let removed = 0;
  let removedFromDeletedLedgers = 0;

  for (let round = 0; round < 10; round++) {
    const { data: orphans } = await admin
      .from('attachments')
      .select('id, storage_path')
      .is('transaction_id', null)
      .lt('created_at', cutoff)
      .limit(100);
    if (!orphans?.length) break;

    const { error: rmError } = await bucket.remove(orphans.map((o) => o.storage_path));
    if (rmError) return error(500, 'storage_error', rmError.message);
    await admin.from('attachments').delete().in('id', orphans.map((o) => o.id));
    removed += orphans.length;
  }

  // Thư mục cấp đầu của bucket là ledger_id. Thư mục nào không còn sổ tương ứng thì xoá cả thư mục.
  const { data: folders, error: listError } = await bucket.list('', { limit: 1000 });
  if (listError) return error(500, 'storage_error', listError.message);
  const ledgerIds = (folders ?? []).map((f) => f.name).filter((n) => UUID.test(n));
  if (ledgerIds.length) {
    const { data: alive } = await admin.from('ledgers').select('id').in('id', ledgerIds);
    const aliveSet = new Set((alive ?? []).map((l) => l.id));
    for (const ledgerId of ledgerIds.filter((id) => !aliveSet.has(id))) {
      const { data: files } = await bucket.list(ledgerId, { limit: 1000 });
      const paths = (files ?? []).filter((f) => f.id).map((f) => `${ledgerId}/${f.name}`);
      if (!paths.length) continue;
      const { error: rmError } = await bucket.remove(paths);
      if (rmError) return error(500, 'storage_error', rmError.message);
      removedFromDeletedLedgers += paths.length;
    }
  }

  return json({ ok: true, removed, removedFromDeletedLedgers });
});
