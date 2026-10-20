import { assertEquals, assertRejects } from 'jsr:@std/assert@1';
import { AiError, OpenAiClient } from './ai.ts';

/** fetch giả trả lần lượt các phản hồi cho trước, đếm số lần gọi. */
function fakeFetch(responses: (() => Response)[]) {
  let calls = 0;
  const impl = (() => Promise.resolve(responses[Math.min(calls++, responses.length - 1)]())) as unknown as typeof fetch;
  return { impl, calls: () => calls };
}
const chat = (content: string) => () => Response.json({ choices: [{ message: { content } }] });

Deno.test('JSON hỏng → thử lại 1 lần → vẫn hỏng thì AiError 422 (DESIGN 6.1)', async () => {
  const f = fakeFetch([chat('{không phải json'), chat('vẫn hỏng')]);
  const ai = new OpenAiClient('k', 'v', 't', f.impl);
  const err = await assertRejects(() => ai.extractReceipt('AA==', 'receipt', [], '2026-11-24'), AiError);
  assertEquals(err.status, 422);
  assertEquals(f.calls(), 2);
});

Deno.test('JSON hỏng lần đầu, đúng lần hai → trả kết quả', async () => {
  const f = fakeFetch([chat('hỏng'), chat('{"readable":true}')]);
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
