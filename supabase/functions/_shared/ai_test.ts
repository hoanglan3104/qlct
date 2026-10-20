import { assertEquals, assertRejects } from 'jsr:@std/assert@1';
import { AiError, createAiClient, OpenAiClient } from './ai.ts';

/** fetch giả trả lần lượt các phản hồi cho trước, đếm số lần gọi. */
function fakeFetch(responses: (() => Response)[]) {
  let calls = 0;
  const impl = (() => Promise.resolve(responses[Math.min(calls++, responses.length - 1)]())) as unknown as typeof fetch;
  return { impl, calls: () => calls };
}
const chat = (content: string) => () => Response.json({ choices: [{ message: { content } }] });
const fullReceipt = JSON.stringify({
  readable: true, kind: 'receipt', amount: 152000, occurred_on: '2026-10-18', occurred_time: '18:42', merchant_name: 'X',
  counterparty: null, account_number: null, note: null, category: null, items: [], uncertain_fields: [],
});

Deno.test('JSON hỏng → thử lại 1 lần → vẫn hỏng thì AiError 422 (DESIGN 6.1)', async () => {
  const f = fakeFetch([chat('{không phải json'), chat('vẫn hỏng')]);
  const ai = new OpenAiClient('k', 'v', 't', f.impl);
  const err = await assertRejects(() => ai.extractReceipt('AA==', 'receipt', [], '2026-11-24'), AiError);
  assertEquals(err.status, 422);
  assertEquals(f.calls(), 2);
});

Deno.test('JSON hỏng lần đầu, đúng lần hai → trả kết quả', async () => {
  const f = fakeFetch([chat('hỏng'), chat(fullReceipt)]);
  const ai = new OpenAiClient('k', 'v', 't', f.impl);
  assertEquals((await ai.extractReceipt('AA==', null, [], '2026-11-24')).readable, true);
});

Deno.test('OpenAI 429 → 503, không thử lại', async () => {
  const f = fakeFetch([() => new Response('rate', { status: 429 })]);
  const ai = new OpenAiClient('k', 'v', 't', f.impl);
  const err = await assertRejects(() => ai.extractReceipt('AA==', null, [], '2026-11-24'), AiError);
  assertEquals(err.status, 503);
  assertEquals(f.calls(), 1);
});

Deno.test('OpenAI 500 → thử lại → 502', async () => {
  const f = fakeFetch([() => new Response('x', { status: 500 })]);
  const ai = new OpenAiClient('k', 'v', 't', f.impl);
  const err = await assertRejects(() => ai.extractReceipt('AA==', null, [], '2026-11-24'), AiError);
  assertEquals(err.status, 502);
  assertEquals(f.calls(), 2);
});

Deno.test('Model từ chối → 422 ngay', async () => {
  const f = fakeFetch([() => Response.json({ choices: [{ message: { refusal: 'no' } }] })]);
  const ai = new OpenAiClient('k', 'v', 't', f.impl);
  const err = await assertRejects(() => ai.extractReceipt('AA==', null, [], '2026-11-24'), AiError);
  assertEquals(err.status, 422);
  assertEquals(f.calls(), 1);
});

Deno.test('OPENAI_BASE_URL đổi endpoint (router / dịch vụ tương thích OpenAI); mặc định là OpenAI', async () => {
  const urls: string[] = [];
  const impl = ((url: string) => {
    urls.push(url);
    return Promise.resolve(Response.json({ choices: [{ message: { content: fullReceipt } }] }));
  }) as unknown as typeof fetch;
  await new OpenAiClient('k', 'v', 't', impl).extractReceipt('AA==', null, [], '2026-11-24');
  await new OpenAiClient('k', 'v', 't', impl, 'https://router.example.com/v1/').extractReceipt('AA==', null, [], '2026-11-24');
  assertEquals(urls, ['https://api.openai.com/v1/chat/completions', 'https://router.example.com/v1/chat/completions']);

  const env = (vars: Record<string, string>) => ({ get: (k: string) => vars[k] });
  const ai = createAiClient(env({ OPENAI_API_KEY: 'k', OPENAI_MODEL_VISION: 'v', OPENAI_MODEL_TEXT: '' }));
  assertEquals(ai.model('text'), 'v');
});

Deno.test('Endpoint bỏ qua response_format: schema nằm trong prompt; thiếu khoá → thử lại → 422', async () => {
  const bodies: any[] = [];
  const wrongKeys = JSON.stringify({ readable: true, type: 'receipt', amount: 152000, date: '2026-10-18' });
  const impl = ((_url: string, init: RequestInit) => {
    bodies.push(JSON.parse(init.body as string));
    return Promise.resolve(Response.json({ choices: [{ message: { content: wrongKeys } }] }));
  }) as unknown as typeof fetch;
  const err = await assertRejects(() => new OpenAiClient('k', 'v', 't', impl).extractReceipt('AA==', null, [], '2026-11-24'), AiError);
  assertEquals(err.status, 422);
  assertEquals(bodies.length, 2);
  const system = bodies[0].messages[0].content as string;
  assertEquals(system.includes('"occurred_on"') && system.includes('"merchant_name"'), true);
});
