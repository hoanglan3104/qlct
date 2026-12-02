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
    required: ['readable', 'kind', 'transaction_type', 'amount', 'occurred_on', 'occurred_time', 'merchant_name', 'address', 'counterparty',
      'account_number', 'note', 'category', 'items', 'uncertain_fields'],
    properties: {
      readable: { type: 'boolean', description: 'false nếu ảnh không phải hóa đơn / bill hoặc quá mờ để đọc số tiền' },
      kind: { type: 'string', enum: ['receipt', 'transfer_slip'] },
      transaction_type: { type: 'string', enum: ['expense', 'income'], description: 'expense nếu là khoản chi, hóa đơn mua hàng, chuyển tiền đi (-); income nếu là khoản thu, nhận tiền (+), bảng lương, phiếu lương, tiền thưởng, hoa hồng' },
      amount: { ...nullable('integer'), description: 'Tổng tiền thực trả, VND, số nguyên' },
      occurred_on: { ...nullable('string'), description: 'Ngày giao dịch dạng YYYY-MM-DD' },
      occurred_time: { ...nullable('string'), description: 'Giờ giao dịch dạng HH:MM (24h)' },
      merchant_name: { ...nullable('string'), description: 'Tên cửa hàng / nơi bán (hóa đơn)' },
      address: { ...nullable('string'), description: 'Địa chỉ / chi nhánh / địa điểm cửa hàng (hóa đơn)' },
      counterparty: { ...nullable('string'), description: 'Tên người / đơn vị nhận tiền (bill chuyển khoản)' },
      account_number: { ...nullable('string'), description: 'Số tài khoản người nhận nếu có' },
      note: { ...nullable('string'), description: 'Nội dung chuyển khoản, hoặc câu mô tả tóm tắt mặt hàng đã mua' },
      category: { type: ['string', 'null'], enum: [...categoryNames, null] },
      items: {
        type: 'array',
        items: {
          type: 'object',
          additionalProperties: false,
          required: ['name', 'quantity', 'unit_price'],
          properties: {
            name: { type: 'string', description: 'Tên sản phẩm thành phần (bỏ mã vạch, SKU thừa)' },
            quantity: { type: 'number', description: 'Số lượng món hàng, tối thiểu 1 (hỗ trợ số thập phân như 0.5 kg)' },
            unit_price: { type: 'integer', description: 'Đơn giá VND sau giảm giá của dòng đó' },
          },
        },
      },
      uncertain_fields: {
        type: 'array',
        items: { type: 'string', enum: ['amount', 'occurred_on', 'occurred_time', 'merchant_name', 'address', 'counterparty', 'note', 'items', 'category'] },
      },
    },
  };
}

export function receiptPrompt(kindHint, today) {
  return [
    'Bạn là chuyên gia OCR & trích xuất hóa đơn bán lẻ, bill siêu thị, nhà hàng, quán ăn, chuyển khoản ngân hàng Việt Nam.',
    `Hôm nay là ${today}. Trả về đúng JSON theo schema.`,
    kindHint ? `Người dùng cho biết đây là: ${kindHint === 'receipt' ? 'hóa đơn' : 'bill chuyển khoản'}.` : 'Tự nhận biết loại ảnh.',
    'Quy tắc trích xuất thông minh:',
    '- transaction_type: Tự động nhận diện là KHOẢN CHI (expense) hay KHOẢN THU (income). Nếu ảnh là bảng lương (salary), phiếu lương, thông báo nhận lương, tiền thưởng (bonus), hoa hồng, nhận tiền, biến động số dư có dấu (+), tiền vào tài khoản -> "income". Nếu là hóa đơn bán lẻ mua sắm, siêu thị, ăn uống, chuyển tiền đi, biến động số dư có dấu (-) -> "expense".\n- amount: Tổng tiền thực trả/thực nhận cuối cùng (sau chiết khấu/khuyến mãi, đã gồm VAT), đơn vị VND, số nguyên: "152.000đ" → 152000.',
    '- merchant_name: Tên cửa hàng, thương hiệu, siêu thị (WinMart, Circle K, Highlands, Co.opmart...) hoặc người nhận.',
    '- address: Địa chỉ cụ thể, số nhà, đường, chi nhánh hoặc khu vực của cửa hàng in trên hóa đơn nếu có, không có thì null.',
    '- items: Bóc tách TOÀN BỘ từng sản phẩm thành phần trên hóa đơn. Tên món làm sạch (bỏ mã SKU, ký tự [KM]), quantity là số lượng (số nguyên hoặc số thực nếu cân kg), unit_price là đơn giá thực trả. Bill chuyển khoản thì items rỗng.',
    '- Ngày dạng dd/mm/yyyy của Việt Nam → YYYY-MM-DD. Thiếu năm thì dùng năm hiện tại.',
    '- category: Phân loại chi tiêu chuẩn xác dựa theo bản chất các sản phẩm mua trong danh sách cho phép, không chắc thì null.',
    '- note: Tự động tổng hợp 1 câu mô tả ngắn gọn về các mặt hàng chính đã mua hoặc nội dung chuyển tiền.',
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
