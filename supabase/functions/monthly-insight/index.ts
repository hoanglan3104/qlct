// POST /functions/v1/monthly-insight { ledgerId, month: "YYYY-MM-01", refresh?: boolean }
// Nhận xét AI cho một tháng — DESIGN 6.4, REQUIREMENTS F2.1, F2.2, F4.4.
import { createAiClient } from '../_shared/ai.ts';
import { adminClient, error, json, requireUser } from '../_shared/http.ts';
import { buildInsight, MIN_TX_FOR_INSIGHT, statsHash } from '../_shared/insight.ts';

Deno.serve(async (req) => {
  if (req.method !== 'POST') return error(405, 'method_not_allowed', 'Chỉ nhận POST');
  const { client, user } = await requireUser(req);
  if (!user) return error(401, 'unauthorized', 'Cần đăng nhập');

  let body: { ledgerId?: string; month?: string };
  try {
    body = await req.json();
  } catch {
    return error(400, 'bad_request', 'Body phải là JSON');
  }
  if (!body.ledgerId || !/^\d{4}-\d{2}-01$/.test(body.month ?? '')) {
    return error(400, 'bad_request', 'Cần ledgerId và month dạng YYYY-MM-01');
  }

  // Số liệu lấy bằng quyền người gọi: không phải thành viên → lỗi 42501.
  const { data: stats, error: statsError } = await client.rpc('monthly_stats', { p_ledger: body.ledgerId, p_month: body.month });
  if (statsError) return error(statsError.code === '42501' ? 403 : 400, 'stats_error', statsError.message);

  if ((stats.tx_count ?? 0) < MIN_TX_FOR_INSIGHT) {
    return json({ status: 'insufficient_data', minTransactions: MIN_TX_FOR_INSIGHT, stats });
  }

  const hash = await statsHash(stats);
  const { data: cached } = await client.from('insights').select('*').eq('ledger_id', body.ledgerId).eq('month', body.month).maybeSingle();
  if (cached && cached.data_hash === hash) {
    return json({ status: 'ok', cached: true, insight: cached });
  }

  let ai;
  try {
    ai = createAiClient();
  } catch (e) {
    return error(500, 'ai_not_configured', (e as Error).message);
  }

  const result = await buildInsight(ai, stats);
  const { data: saved, error: saveError } = await adminClient()
    .from('insights')
    .upsert({
      ledger_id: body.ledgerId,
      month: body.month,
      data_hash: hash,
      stats,
      content: result.content,
      suggestions: result.suggestions,
      source: result.source,
      model: result.source === 'ai' ? ai.model('text') : null,
      created_at: new Date().toISOString(),
    }, { onConflict: 'ledger_id,month' })
    .select('*')
    .single();
  if (saveError) return error(500, 'save_error', saveError.message);

  return json({ status: 'ok', cached: false, insight: saved });
});
