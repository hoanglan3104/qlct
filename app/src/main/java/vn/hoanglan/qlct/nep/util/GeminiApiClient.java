package vn.hoanglan.qlct.nep.util;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Gọi trực tiếp API Gemini của Google để trả lời câu hỏi của người dùng.
 * Không tự format, nhận nguyên văn câu trả lời tự nhiên từ AI về để hiển thị.
 */
public class GeminiApiClient {
    private static final String TAG = "GeminiApiClient";

    // Cấu hình tập trung qua local.properties -> BuildConfig.GEMINI_API_KEY
    public static String API_KEY = (vn.hoanglan.qlct.BuildConfig.GEMINI_API_KEY != null && !vn.hoanglan.qlct.BuildConfig.GEMINI_API_KEY.trim().isEmpty())
            ? vn.hoanglan.qlct.BuildConfig.GEMINI_API_KEY.trim()
            : "AQ.Ab8RN6K9GpP-3_QAm2mTmJHeZSzrO4IfJpQ6zTNN-DyGgTxoEg";

    // Endpoint Gemini 3.5 Flash Lite (Phản hồi siêu nhanh 2-3s, tối ưu cho ứng dụng di động)
    private static final String GEMINI_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=";

    private static final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build();

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface ResponseCallback {
        void onSuccess(String rawAnswer);
        void onError(String errorMessage);
    }

    public static class FinancialContext {
        public long budget;
        public long spent;
        public long forecast;
        public String topCategory;
        public int topCategoryPercent;
        public String recentAnomalies;
        public long previousWeekSpent;
        public long thisWeekSpent;
        public String topPlaces;
        public String spendingHabitsSummary;

        public FinancialContext() {}

        public FinancialContext(long budget, long spent, long forecast, String topCategory, int topCategoryPercent) {
            this.budget = budget;
            this.spent = spent;
            this.forecast = forecast;
            this.topCategory = topCategory;
            this.topCategoryPercent = topCategoryPercent;
        }

        public String toPromptString() {
            StringBuilder sb = new StringBuilder();
            sb.append("Dữ liệu tài chính tháng hiện tại của người dùng:\n");
            if (budget > 0) {
                sb.append("- Ngân sách tháng: ").append(Money.format(budget)).append("\n");
                sb.append("- Đã chi tiêu: ").append(Money.format(spent)).append(" (khoảng ").append(Math.round(spent * 100d / budget)).append("% ngân sách)\n");
                sb.append("- Số tiền còn lại: ").append(Money.format(Math.max(0, budget - spent))).append("\n");
                sb.append("- Dự báo chi tiêu cả tháng theo nhịp hiện tại: ").append(Money.format(forecast));
                if (forecast > budget) {
                    sb.append(" (Nguy cơ VƯỢT ngân sách ").append(Money.format(forecast - budget)).append(")\n");
                } else {
                    sb.append(" (Dự kiến TIẾT KIỆM được ").append(Money.format(budget - forecast)).append(")\n");
                }
            } else {
                sb.append("- Đã chi tiêu tháng này: ").append(Money.format(spent)).append(" (Chưa đặt hạn mức ngân sách)\n");
            }
            if (topCategory != null && !topCategory.isEmpty()) {
                sb.append("- Nhóm chi nhiều nhất: ").append(topCategory).append(" (chiếm ").append(topCategoryPercent).append("% tổng chi)\n");
            }
            if (thisWeekSpent > 0 || previousWeekSpent > 0) {
                sb.append("- Chi tuần này: ").append(Money.format(thisWeekSpent))
                  .append(" (so với tuần trước: ").append(Money.format(previousWeekSpent)).append(")\n");
            }
            if (topPlaces != null && !topPlaces.isEmpty()) {
                sb.append("- Địa điểm / cửa hàng mua sắm quen thuộc: ").append(topPlaces).append("\n");
            }
            if (spendingHabitsSummary != null && !spendingHabitsSummary.isEmpty()) {
                sb.append("- Thói quen sinh hoạt và tiêu dùng: ").append(spendingHabitsSummary).append("\n");
            }
            if (recentAnomalies != null && !recentAnomalies.isEmpty()) {
                sb.append("- Khoản chi bất thường gần đây: ").append(recentAnomalies).append("\n");
            }
            return sb.toString();
        }
    }

    public static class ReceiptData {
        public long amount;
        public String type = "expense"; // "income" nếu bill +, "expense" nếu bill -
        public String merchantName;
        public String address = "";
        public String description = "";
        public String category = "Sinh hoạt";
        public String date = Dates.today();
        public String time;
        public int confidencePercent = 96;
        public java.util.List<ReceiptItem> items = new java.util.ArrayList<>();
    }

    public static class ReceiptItem {
        public String name;
        public double quantity;
        public long unitPrice;

        public ReceiptItem(String name, double quantity, long unitPrice) {
            this.name = name != null ? name.trim() : "Món";
            this.quantity = quantity <= 0 ? 1 : quantity;
            this.unitPrice = Math.max(0, unitPrice);
        }

        public long total() {
            return Math.round(quantity * unitPrice);
        }
    }

    public interface ReceiptCallback {
        void onSuccess(ReceiptData data);
        void onError(String errorMessage);
    }

    /**
     * Tư vấn tài chính và thói quen sinh hoạt chuyên sâu với đầy đủ dữ liệu thực tế của người dùng.
     */
    public static void askFinancialAdvisor(String question, FinancialContext context, ResponseCallback callback) {
        String systemInstruction = "Bạn là Nếp AI - Trợ lý tài chính và tiêu dùng thông minh dành cho người Việt.\n"
                + "Phong cách tư vấn: Thân thiện, thực tế, nói thẳng vào trọng tâm, có số liệu dẫn chứng cụ thể.\n"
                + "Quy tắc:\n"
                + "1. Luôn dựa trên số liệu chi tiêu thực tế và địa điểm/thói quen mua sắm được cung cấp để đưa ra lời khuyên sát sườn nhất.\n"
                + "2. Khi người dùng hỏi về ăn uống, đi chợ, nấu nướng: phân tích thói quen mua sắm, gợi ý thực đơn ngon bổ rẻ, định giá sát thị trường Việt Nam.\n"
                + "3. Khi hỏi về tiết kiệm hoặc điều chỉnh ngân sách: chỉ ra danh mục hoặc địa điểm đang tiêu tốn nhiều tiền và đưa ra giải pháp khả thi ngay hôm nay.\n"
                + (context != null ? "\n" + context.toPromptString() : "");

        askGeminiRaw(systemInstruction, question, null, null, callback);
    }

    /**
     * Tự động nhận diện danh mục chi tiêu từ tên hàng quán hoặc ghi chú.
     */
    public static void predictCategory(String text, ResponseCallback callback) {
        String prompt = "Dựa vào tên quán hoặc mô tả chi tiêu sau: \"" + text + "\", hãy chọn 1 danh mục phù hợp nhất trong các danh mục: "
                + "[Ăn uống, Mua sắm, Đi lại, Sinh hoạt, Y tế, Giải trí, Giáo dục, Tiền nhà, Khác]. "
                + "Chỉ trả về duy nhất tên danh mục đó (không giải thích thêm).";
        askGemini(prompt, callback);
    }

    /**
     * Trích xuất thông tin hóa đơn / bill chuyển khoản bằng Gemini Multimodal Vision API,
     * tự động bóc tách địa điểm/địa chỉ, TOÀN BỘ sản phẩm thành phần và tạo câu mô tả chi tiết chính xác.
     */
    public static void extractReceiptWithGemini(byte[] imageBytes, ReceiptCallback callback) {
        if (imageBytes == null || imageBytes.length == 0) {
            callback.onError("Dữ liệu ảnh trống.");
            return;
        }

        String base64Image = android.util.Base64.encodeToString(imageBytes, android.util.Base64.NO_WRAP);
        String prompt = "Bạn là chuyên gia AI Vision số 1 về OCR hóa đơn bán lẻ, bill siêu thị, quán ăn, nhà hàng, chuyển khoản Việt Nam.\n"
                + "Nhiệm vụ của bạn là đọc kỹ TOÀN BỘ nội dung hóa đơn trong ảnh và trích xuất thành định dạng JSON chuẩn xác 100%:\n"
                + "{\n"
                + "  \"amount\": <TỔNG TIỀN (VND, số nguyên dương, ví dụ 152000)>,\n"
                + "  \"type\": \"<'income' nếu là KHOẢN THU NHẬP / NHẬN TIỀN (bill/ảnh có dấu '+', ví dụ +5.000.000, hoặc bảng lương, phiếu lương, thông báo nhận lương, tiền thưởng KPI/dự án, hoa hồng, nhận chuyển khoản, tiền vào, hoàn tiền); 'expense' nếu là KHOẢN CHI TIÊU / TRỪ TIỀN (bill có dấu '-', ví dụ -150.000, hóa đơn mua hàng, siêu thị, ăn uống, chuyển tiền đi)>\",\n"
                + "  \"merchantName\": \"<Tên THƯƠNG HIỆU / CỬA HÀNG / QUÁN ĂN / NGƯỜI GỬI / NGƯỜI NHẬN (ví dụ: WinMart, Highlands Coffee, Nguyễn Văn A...)>\",\n"
                + "  \"address\": \"<ĐỊA CHỈ hoặc CHI NHÁNH của cửa hàng (ví dụ: '120 Cầu Giấy, Hà Nội' hoặc 'Chi nhánh Landmark 81')>\",\n"
                + "  \"description\": \"<câu tóm tắt ngắn các món đã mua, ví dụ: 'Mua tại WinMart: Sữa chua, Bánh mì'>\",\n"
                + "  \"category\": \"<Ăn uống / Mua sắm / Đi lại / Sinh hoạt / Y tế / Giải trí / Giáo dục / Khác>\",\n"
                + "  \"date\": \"<định dạng YYYY-MM-DD, nếu không có lấy " + Dates.today() + ">\",\n"
                + "  \"items\": [\n"
                + "    {\"name\": \"<tên sản phẩm thành phần sạch, bỏ mã SKU/barcode thừa>\", \"quantity\": <số lượng, ví dụ 1 hoặc 0.5>, \"unitPrice\": <đơn giá VND thực trả>}\n"
                + "  ]\n"
                + "}\n"
                + "QUY TẮC BẮT BUỘC ĐỂ TRÁNH NHẦM LẪN:\n"
                + "1. VỀ TỔNG TIỀN (amount):\n"
                + "   - BẮT BUỘC là số tiền thanh toán thực tế cuối cùng (sau khi trừ chiết khấu, voucher, giảm giá và đã gồm VAT). Thường ở dòng: 'TỔNG CỘNG', 'TỔNG TIỀN PHẢI TRẢ', 'KHÁCH PHẢI TRẢ', 'TỔNG THANH TOÁN', 'TOTAL', 'PAYMENT'.\n"
                + "   - CẤM TUYỆT ĐỐI không được lấy các con số: 'Tiền khách đưa' (Cash/Tien dua), 'Tiền mặt', 'Tiền thừa trả khách' (Change/Tien tra lai), 'Tổng tiền hàng chưa giảm giá', 'Điểm tích lũy'!\n"
                + "   - NẾU HÓA ĐƠN KHÔNG CÓ GIẢM GIÁ: Số tiền này PHẢI BẰNG tổng thành tiền của các sản phẩm trong 'items' (sum of quantity * unitPrice).\n"
                + "2. VỀ PHÂN BIỆT TÊN CỬA HÀNG (merchantName) VÀ ĐỊA ĐIỂM (address) - TUYỆT ĐỐI KHÔNG ĐẢO LỘN HOẶC NHẦM VỚI TÊN HÓA ĐƠN:\n"
                + "   - merchantName: Là tên thương hiệu, tên công ty hoặc tên quán (ví dụ: 'WinMart+', 'Bách Hóa Xanh', 'Highlands Coffee', 'Phở Gia Truyền', 'Cơm Tấm Phúc Lộc Thọ').\n"
                + "     * CẤM TUYỆT ĐỐI không lấy các từ tiêu đề hóa đơn làm merchantName: 'HÓA ĐƠN BÁN LẺ', 'HÓA ĐƠN GTGT', 'PHIẾU THANH TOÁN', 'HÓA ĐƠN TÍNH TIỀN', 'HÓA ĐƠN VAT', 'RECEIPT', 'INVOICE', 'BIÊN LAI', 'PHIẾU THU', 'ORDER'.\n"
                + "     * CẤM lấy địa chỉ số nhà/tên đường làm merchantName!\n"
                + "   - address: Chỉ ghi ĐỊA CHỈ chi nhánh, số nhà, đường, phường, quận, thành phố (ví dụ: 'Số 45 Lê Văn Sỹ, P. 13, Q. 3, TP. HCM'). Không chứa tên thương hiệu hay tên loại hóa đơn.\n"
                + "3. VỀ SẢN PHẨM THÀNH PHẦN (items):\n"
                + "   - Trích xuất ĐẦY ĐỦ từng món có trên hóa đơn.\n"
                + "   - Tên sản phẩm: Viết hoa chữ cái đầu, có dấu tiếng Việt, bỏ tiền tố SKU hoặc mã vạch vô nghĩa (như '893...').\n"
                + "   - Số lượng (quantity) và Đơn giá (unitPrice): Đơn giá là số tiền của 1 đơn vị sản phẩm (unitPrice = thành tiền / quantity). Đơn vị VND.\n"
                + "4. Chỉ trả về JSON duy nhất, không thêm bất kỳ văn bản nào khác.";

        askGeminiRaw(null, prompt, "image/jpeg", base64Image, new ResponseCallback() {
            @Override
            public void onSuccess(String rawAnswer) {
                try {
                    String cleanJson = rawAnswer.trim();
                    if (cleanJson.startsWith("```json")) {
                        cleanJson = cleanJson.substring(7);
                    } else if (cleanJson.startsWith("```")) {
                        cleanJson = cleanJson.substring(3);
                    }
                    if (cleanJson.endsWith("```")) {
                        cleanJson = cleanJson.substring(0, cleanJson.length() - 3);
                    }
                    cleanJson = cleanJson.trim();

                    JSONObject json = new JSONObject(cleanJson);
                    ReceiptData data = new ReceiptData();
                    long rawParsedAmount = json.optLong("amount", 0);
                    String parsedType = json.optString("type", "").toLowerCase(Locale.ROOT);
                    if ("income".equals(parsedType) || cleanJson.contains("\"type\": \"income\"") || cleanJson.contains("\"type\":\"income\"")) {
                        data.type = "income";
                    } else if ("expense".equals(parsedType)) {
                        data.type = "expense";
                    } else if (rawAnswer.matches("(?si).*(\\+\\s*[0-9]{1,3}[0-9.,]*|[Cc]ộng tiền|[Nn]hận tiền|[Tt]iền vào|Giao dịch Có|[Bb]ảng lương|[Pp]hiếu lương|[Tt]iền lương|[Tt]hưởng|[Hh]oa hồng|[Ss]alary|[Bb]onus).*")) {
                        data.type = "income";
                    } else {
                        data.type = "expense";
                    }
                    String mName = json.optString("merchantName", "").trim();
                    String addr = json.optString("address", "").trim();
                    data.description = json.optString("description", "").trim();
                    data.category = json.optString("category", "Sinh hoạt").trim();
                    data.date = json.optString("date", Dates.today());

                    // Làm sạch merchantName và address tránh đảo lộn hoặc nhầm với tiêu đề hóa đơn
                    String upperM = mName.toUpperCase(Locale.ROOT);
                    if (upperM.contains("HÓA ĐƠN") || upperM.contains("HOA DON")
                            || upperM.contains("PHIẾU THANH TOÁN") || upperM.contains("PHIEU THANH TOAN")
                            || upperM.contains("PHIẾU TÍNH TIỀN") || upperM.contains("PHIEU TINH TIEN")
                            || upperM.contains("HÓA ĐƠN BÁN LẺ") || upperM.contains("BIÊN LAI")
                            || upperM.contains("RECEIPT") || upperM.contains("INVOICE")) {
                        mName = "";
                    }

                    // Nếu merchantName bắt đầu bằng địa chỉ nhà/đường thì chuyển sang address
                    if (mName.matches("^(?i)(số\\s|đường\\s|ngõ\\s|ngách\\s|tầng\\s|tòa nhà\\s|khu\\s|p\\.|q\\.|phường\\s|quận\\s|ấp\\s|thôn\\s|xã\\s|huyện\\s).*")) {
                        if (addr.isEmpty()) {
                            addr = mName;
                        }
                        mName = "";
                    }

                    if (mName.isEmpty()) {
                        mName = "Hóa đơn mua sắm";
                    }
                    data.merchantName = mName;
                    data.address = addr;

                    JSONArray itemsArr = json.optJSONArray("items");
                    long computedSum = 0;
                    if (itemsArr != null) {
                        for (int i = 0; i < itemsArr.length(); i++) {
                            JSONObject it = itemsArr.optJSONObject(i);
                            if (it != null) {
                                String name = it.optString("name", "").trim();
                                if (name.isEmpty()) continue;
                                double qty = it.optDouble("quantity", 1.0);
                                if (qty <= 0) qty = 1.0;
                                long price = it.optLong("unitPrice", 0);
                                if (price <= 0 && it.has("total")) {
                                    price = Math.round(it.optDouble("total", 0) / qty);
                                }
                                data.items.add(new ReceiptItem(name, qty, price));
                                computedSum += Math.round(qty * price);
                            }
                        }
                    }

                    // Xử lý kiểm tra tổng tiền chống nhầm với "tiền khách đưa" hoặc "tiền thối"
                    if (computedSum > 0) {
                        if (rawParsedAmount <= 0) {
                            rawParsedAmount = computedSum;
                        } else if (rawParsedAmount >= computedSum * 2 && (rawParsedAmount % 10000 == 0 || rawParsedAmount >= 100000)) {
                            // Khách trả tờ tiền chẵn (ví dụ đơn 35k đưa 100k/500k) nhưng AI đọc nhầm ô Tiền khách đưa!
                            Log.w(TAG, "Amount (" + rawParsedAmount + ") much larger than items sum (" + computedSum + "). Correcting to items sum.");
                            rawParsedAmount = computedSum;
                        }
                    }
                    data.amount = rawParsedAmount;

                    // Đánh giá mức tin cậy:
                    if (data.amount > 0 && computedSum > 0) {
                        double diffRatio = Math.abs(data.amount - computedSum) / (double) data.amount;
                        if (diffRatio <= 0.05) {
                            data.confidencePercent = 99;
                        } else if (diffRatio <= 0.15) {
                            data.confidencePercent = 95;
                        } else {
                            data.confidencePercent = 89;
                        }
                    } else if (data.amount > 0) {
                        data.confidencePercent = 92;
                    }

                    // Nếu AI chưa sinh description nhưng có danh sách món, tự tạo mô tả chi tiết
                    if (data.description.isEmpty()) {
                        if (!data.items.isEmpty()) {
                            StringBuilder sbDesc = new StringBuilder("Mua sắm tại ").append(data.merchantName).append(" gồm: ");
                            for (int i = 0; i < Math.min(data.items.size(), 4); i++) {
                                if (i > 0) sbDesc.append(", ");
                                sbDesc.append(data.items.get(i).name);
                            }
                            if (data.items.size() > 4) sbDesc.append("...");
                            data.description = sbDesc.toString();
                        } else {
                            data.description = "Thanh toán tại " + data.merchantName;
                        }
                    }

                    callback.onSuccess(data);
                } catch (Exception e) {
                    Log.e(TAG, "Failed to parse receipt JSON: " + rawAnswer, e);
                    callback.onError("Không nhận diện được nội dung hóa đơn: " + e.getMessage());
                }
            }

            @Override
            public void onError(String errorMessage) {
                callback.onError(errorMessage);
            }
        });
    }

    public static void askGemini(String question, ResponseCallback callback) {
        askGeminiRaw(null, question, null, null, callback);
    }

    private static void askGeminiRaw(String systemInstruction, String question, String mimeType, String base64Data, ResponseCallback callback) {
        if (question == null || question.trim().isEmpty()) {
            callback.onError("Nội dung yêu cầu trống.");
            return;
        }

        try {
            JSONObject payload = new JSONObject();

            if (systemInstruction != null && !systemInstruction.trim().isEmpty()) {
                JSONObject sysPart = new JSONObject();
                sysPart.put("text", systemInstruction.trim());
                JSONArray sysParts = new JSONArray();
                sysParts.put(sysPart);
                JSONObject sysContent = new JSONObject();
                sysContent.put("parts", sysParts);
                payload.put("system_instruction", sysContent);
            }

            JSONArray parts = new JSONArray();

            JSONObject textPart = new JSONObject();
            textPart.put("text", question.trim());
            parts.put(textPart);

            if (mimeType != null && base64Data != null) {
                JSONObject inlineData = new JSONObject();
                inlineData.put("mime_type", mimeType);
                inlineData.put("data", base64Data);
                JSONObject imagePart = new JSONObject();
                imagePart.put("inline_data", inlineData);
                parts.put(imagePart);
            }

            JSONObject content = new JSONObject();
            content.put("parts", parts);

            JSONArray contents = new JSONArray();
            contents.put(content);
            payload.put("contents", contents);

            RequestBody body = RequestBody.create(
                    payload.toString(),
                    MediaType.parse("application/json; charset=utf-8")
            );

            Request request = new Request.Builder()
                    .url(GEMINI_URL + API_KEY)
                    .post(body)
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    Log.e(TAG, "Network error calling Gemini", e);
                    mainHandler.post(() -> callback.onError("Lỗi kết nối mạng: " + e.getMessage()));
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    String respBody = response.body() != null ? response.body().string() : "";
                    if (!response.isSuccessful()) {
                        Log.e(TAG, "Gemini API error code: " + response.code() + ", body: " + respBody);
                        String errMsg = parseErrorMessage(respBody, response.code());
                        mainHandler.post(() -> callback.onError(errMsg));
                        return;
                    }

                    try {
                        JSONObject json = new JSONObject(respBody);
                        JSONArray candidates = json.optJSONArray("candidates");
                        if (candidates != null && candidates.length() > 0) {
                            JSONObject candidate = candidates.getJSONObject(0);
                            JSONObject contentObj = candidate.optJSONObject("content");
                            if (contentObj != null) {
                                JSONArray partsArr = contentObj.optJSONArray("parts");
                                if (partsArr != null && partsArr.length() > 0) {
                                    StringBuilder sb = new StringBuilder();
                                    for (int i = 0; i < partsArr.length(); i++) {
                                        JSONObject p = partsArr.optJSONObject(i);
                                        if (p != null) {
                                            String t = p.optString("text", "");
                                            if (!t.isEmpty()) {
                                                sb.append(t);
                                            }
                                        }
                                    }
                                    String text = sb.toString().trim();
                                    if (!text.isEmpty()) {
                                        mainHandler.post(() -> callback.onSuccess(text));
                                        return;
                                    }
                                }
                            }
                        }
                        mainHandler.post(() -> callback.onError("AI không trả về nội dung text."));
                    } catch (Exception ex) {
                        Log.e(TAG, "Error parsing Gemini response", ex);
                        mainHandler.post(() -> callback.onError("Lỗi đọc dữ liệu phản hồi từ AI: " + ex.getMessage()));
                    }
                }
            });

        } catch (Exception e) {
            callback.onError("Lỗi tạo yêu cầu: " + e.getMessage());
        }
    }

    private static String parseErrorMessage(String respBody, int statusCode) {
        try {
            JSONObject errJson = new JSONObject(respBody);
            JSONObject error = errJson.optJSONObject("error");
            if (error != null) {
                String msg = error.optString("message", "");
                if (msg.contains("blocked") || msg.contains("API_KEY_SERVICE_BLOCKED")) {
                    return "API Key trong google-services.json đang bị khóa dịch vụ Generative Language (Gemini). Vui lòng vào Google Cloud Console dự án qlct-4d3f4 để mở 'Generative Language API'.";
                }
                return "Lỗi từ Google API (" + statusCode + "): " + msg;
            }
        } catch (Exception ignored) {}
        return "Lỗi từ máy chủ Google API (Mã " + statusCode + ").";
    }
}
