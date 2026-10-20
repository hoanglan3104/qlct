// Prompt và JSON schema (Structured Outputs) gửi cho OpenAI — DESIGN D6.
// File JavaScript thuần để dùng chung cho Edge Function (Deno) và script spike (Node, spike/ocr/run.mjs):
// spike đo đúng prompt mà app dùng thật.

const nullable = (type) => ({ type: [type, 'null'] });

/**
 * Ghi schema vào cuối prompt hệ thống. OpenAI đã ép schema qua response_format; một số endpoint tương thích
 * OpenAI (router) bỏ qua response_format, khi đó model chỉ biết tên khoá nhờ phần này.
 */
export function withSchema(prompt, schema) {
  return `${prompt}\n\nTrả về đúng một đối tượng JSON theo JSON Schema dưới đây: đủ mọi khoá trong "required", đúng tên khoá, không thêm khoá khác.\n${JSON.stringify(schema)}`;
}

/** Các khoá bắt buộc cấp ngoài cùng mà phản hồi còn thiếu. */
export function missingKeys(value, schema) {
  if (value === null || typeof value !== 'object' || Array.isArray(value)) return [...(schema.required ?? [])];
  return (schema.required ?? []).filter((k) => !(k in value));
}

export function receiptSchema(categoryNames) {
  return {
    type: 'object',
    additionalProperties: false,
    required: ['readable', 'kind', 'amount', 'occurred_on', 'occurred_time', 'merchant_name', 'counterparty',
      'account_number', 'note', 'category', 'items', 'uncertain_fields'],
    properties: {
      readable: { type: 'boolean', description: 'false nếu ảnh không phải hóa đơn / bill hoặc quá mờ để đọc số tiền' },
      kind: { type: 'string', enum: ['receipt', 'transfer_slip'] },
      amount: { ...nullable('integer'), description: 'Tổng tiền thực trả, VND, số nguyên' },
      occurred_on: { ...nullable('string'), description: 'Ngày giao dịch dạng YYYY-MM-DD' },
      occurred_time: { ...nullable('string'), description: 'Giờ giao dịch dạng HH:MM (24h)' },
      merchant_name: { ...nullable('string'), description: 'Tên cửa hàng / nơi bán (hóa đơn)' },
      counterparty: { ...nullable('string'), description: 'Tên người / đơn vị nhận tiền (bill chuyển khoản)' },
      account_number: { ...nullable('string'), description: 'Số tài khoản người nhận nếu có' },
      note: { ...nullable('string'), description: 'Nội dung chuyển khoản, hoặc ghi chú ngắn' },
      category: { type: ['string', 'null'], enum: [...categoryNames, null] },
      items: {
        type: 'array',
        items: {
          type: 'object',
          additionalProperties: false,
          required: ['name', 'quantity', 'unit_price'],
          properties: {
            name: { type: 'string' },
            quantity: { type: 'number' },
            unit_price: { type: 'integer', description: 'Đơn giá VND sau giảm giá của dòng đó' },
          },
        },
      },
      uncertain_fields: {
        type: 'array',
        items: { type: 'string', enum: ['amount', 'occurred_on', 'occurred_time', 'merchant_name', 'counterparty', 'note', 'items', 'category'] },
      },
    },
  };
}

export function receiptPrompt(kindHint, today) {
  return [
    'Bạn đọc ảnh hóa đơn bán lẻ hoặc ảnh chụp màn hình xác nhận chuyển khoản ngân hàng / ví điện tử ở Việt Nam.',
    `Hôm nay là ${today}. Trả về đúng JSON theo schema.`,
    kindHint ? `Người dùng cho biết đây là: ${kindHint === 'receipt' ? 'hóa đơn' : 'bill chuyển khoản'}.` : 'Tự nhận biết loại ảnh.',
    'Quy tắc:',
    '- amount là số tiền thực trả cuối cùng (sau giảm giá, đã gồm VAT), đơn vị VND, số nguyên: "152.000đ" → 152000.',
    '- Ngày dạng dd/mm/yyyy của Việt Nam → YYYY-MM-DD. Thiếu năm thì dùng năm hiện tại.',
    '- items chỉ cho hóa đơn: mỗi món một dòng, unit_price là đơn giá. Bill chuyển khoản thì items rỗng.',
    '- category: chọn một danh mục chi tiêu phù hợp nhất trong danh sách cho phép, không chắc thì null.',
    '- Trường nào đọc không chắc chắn thì đưa tên trường vào uncertain_fields. Không bịa: không thấy thì để null.',
    '- readable = false nếu ảnh không có hóa đơn / bill hoặc không đọc được số tiền.',
  ].join('\n');
}

export function insightPrompt(feedback) {
  return [
    'Bạn là trợ lý tài chính cá nhân. Viết nhận xét ngắn bằng tiếng Việt về chi tiêu tháng dựa trên số liệu JSON.',
    'Yêu cầu:',
    '- content tối đa 150 từ, giọng thân thiện, không phán xét.',
    '- Nêu: danh mục tăng hoặc giảm mạnh nhất so với tháng trước, giao dịch bất thường (nếu có), dự báo tháng tới (nếu có), thói quen nổi bật.',
    '- CHỈ dùng con số có trong dữ liệu. Không tự cộng, trừ, nhân, chia ra số mới. Viết số tiền dạng "1.800.000 đ".',
    '- suggestions: 1 đến 3 đề xuất ngân sách tháng, category_name phải là tên danh mục có trong dữ liệu, suggested_budget là số nguyên VND.',
    '- Không nhắc tới suggested_budget trong content.',
    feedback ? `Lần trước bạn viết sai số: ${feedback}. Hãy viết lại và chỉ dùng số trong dữ liệu.` : '',
  ].filter(Boolean).join('\n');
}

export function insightSchema(categoryNames) {
  return {
    type: 'object',
    additionalProperties: false,
    required: ['content', 'suggestions'],
    properties: {
      content: { type: 'string' },
      suggestions: {
        type: 'array',
        items: {
          type: 'object',
          additionalProperties: false,
          required: ['category_name', 'suggested_budget', 'reason'],
          properties: {
            category_name: categoryNames.length ? { type: 'string', enum: categoryNames } : { type: 'string' },
            suggested_budget: { type: 'integer' },
            reason: { type: 'string' },
          },
        },
      },
    },
  };
}
