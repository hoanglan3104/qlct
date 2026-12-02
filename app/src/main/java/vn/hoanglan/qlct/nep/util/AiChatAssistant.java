package vn.hoanglan.qlct.nep.util;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import vn.hoanglan.qlct.core.DateUtils;
import vn.hoanglan.qlct.nep.data.Repo;

/**
 * Trợ lý trò chuyện thông minh Nếp AI:
 * Trả lời TRỰC DIỆN, THÔNG MINH, TỰ NHIÊN NHƯ NGƯỜI THẬT.
 * Tuyệt đối KHÔNG máy móc, KHÔNG đưa ra khuyến nghị sáo rỗng vòng vo.
 * Hỏi gì đáp nấy:
 * - Hỏi ăn gì theo tình trạng sức khỏe: dạ dày, giảm cân, giải rượu, cảm sốt, mát gan...
 * - Hỏi ăn gì theo bữa: sáng, trưa, tối, ăn vặt, lẩu, nướng...
 * - Hỏi ăn gì theo mức tiền: 50k, 120k, 200k... lên mâm cơm chi tiết từng món và giá sát thực tế.
 * - Hỏi công thức nấu ăn: hướng dẫn cách nấu ngon, mẹo nấu nhanh.
 * - Hỏi giá cả thị trường: báo giá chợ vs siêu thị.
 * - Hỏi tài chính cá nhân: số dư, đã chi, khoản lớn nhất, dự báo.
 * - Hỗ trợ đầy đủ tiếng Việt không dấu và lỗi gõ phím.
 */
public class AiChatAssistant {

    public static String answer(String rawQuery, Repo repo, Repo.AiData aiData) {
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return "Bạn cần hỏi gì cứ nhắn nhé, ví dụ: 'Ăn gì tốt cho dạ dày', 'Tối nay ăn gì dưới 120k', hay 'Hôm nay tôi đã tiêu bao nhiêu'!";
        }

        String raw = rawQuery.trim();
        String norm = normalize(raw);

        // 1. CÂU HỎI VỀ ĂN GÌ THEO SỨC KHỎE / MỤC ĐÍCH (DẠ DÀY, GIẢM CÂN, GIẢI RƯỢU, CẢM SỐT, MÁT GAN...)
        String healthAnswer = checkHealthFoodQuery(norm);
        if (healthAnswer != null) {
            return healthAnswer;
        }

        // 2. CÂU HỎI VỀ MÓN ĂN / BỮA CƠM / NGÂN SÁCH (ĂN GÌ, MÓN GÌ, TỐI NAY, TRƯA NAY, SÁNG NAY...)
        if (isFoodQuery(norm)) {
            return answerFoodQuestion(raw, norm);
        }

        // 3. CÂU HỎI VỀ CÔNG THỨC NẤU ĂN / CHẾ BIẾN NGUYÊN LIỆU (THỊT LỢN, BÒ, GÀ, CÁ, TÔM, TRỨNG...)
        if (isRecipeQuery(norm)) {
            return answerRecipeQuestion(norm);
        }

        // 4. CÂU HỎI VỀ GIÁ CẢ THỊ TRƯỜNG / NÔNG SẢN THỰC PHẨM
        if (isPriceQuery(norm)) {
            return answerPriceQuestion(norm);
        }

        // 5. CÂU HỎI VỀ ĐỒ UỐNG / GIẢI KHÁT
        if (norm.contains("uong gi") || norm.contains("nuoc gi") || norm.contains("do uong") || norm.contains("tra sua")) {
            return answerDrinkQuestion();
        }

        // 6. CÂU HỎI VỀ TÀI CHÍNH: CÒN BAO NHIÊU TIỀN / SỐ DƯ
        if (norm.contains("con bao nhieu") || norm.contains("con lai") || norm.contains("tien con")
                || norm.contains("so du") || norm.contains("vi con")) {
            return answerRemainingBudget(repo);
        }

        // 7. CÂU HỎI VỀ ĐÃ TIÊU / ĐÃ CHI BAO NHIÊU
        if (norm.contains("da tieu") || norm.contains("da chi") || norm.contains("chi bao nhieu")
                || norm.contains("tieu bao nhieu") || norm.contains("het bao nhieu")) {
            return answerSpent(norm, repo);
        }

        // 8. CÂU HỎI VỀ KHOẢN CHI LỚN NHẤT / KHOẢN BẤT THƯỜNG
        if (norm.contains("nhieu nhat") || norm.contains("khoan lon") || norm.contains("ton nhat")
                || norm.contains("ton tien") || norm.contains("bat thuong")) {
            return answerTopExpense(repo);
        }

        // 9. CÂU HỎI VỀ DỰ BÁO CHI TIÊU CUỐI THÁNG
        if (norm.contains("du bao") || norm.contains("cuoi thang") || norm.contains("het thang")) {
            return answerForecast(repo);
        }

        // 10. CÂU HỎI VỀ CÁCH TIẾT KIỆM TIỀN
        if (norm.contains("tiet kiem") || norm.contains("de danh") || norm.contains("cat giam")) {
            return answerSavingAdvice(repo);
        }

        // 11. CHÀO HỎI / GIỚI THIỆU
        if (norm.equals("chao") || norm.startsWith("chao ") || norm.contains("hello") || norm.contains("hi ai")
                || norm.contains("ban la ai") || norm.contains("la ai")) {
            return "Chào bạn! Mình là Nếp AI. Bạn có thể hỏi mình mọi thứ: thực đơn ăn gì (theo sức khỏe, theo túi tiền), cách nấu món, giá cả thị trường, hoặc kiểm tra số dư và chi tiêu trong sổ!";
        }

        // 12. CÂU TRẢ LỜI LINH HOẠT TỰ NHIÊN
        return "Với câu hỏi \"" + raw + "\", bạn có thể nói rõ hơn một chút được không? Ví dụ:\n"
                + "• Về ăn uống: 'Ăn gì tốt cho dạ dày', 'Tối nay ăn gì dưới 120k', 'Thịt lợn nấu món gì ngon'\n"
                + "• Về chi tiêu: 'Hôm nay tôi tiêu bao nhiêu', 'Tháng này còn bao nhiêu tiền'\n"
                + "Mình sẽ trả lời chi tiết và đúng ý bạn ngay!";
    }

    // ==========================================================================================
    // 1. CÂU HỎI ĂN GÌ THEO SỨC KHỎE / NHU CẦU ĐẶC BIỆT
    // ==========================================================================================

    private static String checkHealthFoodQuery(String n) {
        // Dạ dày / bao tử / tiêu hóa
        if (n.contains("da day") || n.contains("bao tu") || n.contains("tieu hoa") || n.contains("trao nguoc") || n.contains("viem loet")) {
            return "Người đau dạ dày hoặc trào ngược nên ăn các món mềm, ấm, dễ tiêu hóa để bảo vệ niêm mạc:\n\n"
                    + "✅ Món ăn rất tốt nên dùng:\n"
                    + "• Cháo hoa thịt băm / cháo hạt sen nấu nhừ (ấm bụng, giảm áp lực co bóp)\n"
                    + "• Súp gà bí đỏ hoặc súp ngô non sánh mịn\n"
                    + "• Trứng gà hấp cách thủy mềm mịn (dễ tiêu, không dầu mỡ)\n"
                    + "• Canh bí đao / canh đu đủ chín hầm sườn mềm ngọt\n"
                    + "• Chuối tiêu chín, táo ngọt, đu đủ chín và sữa chua men sống\n"
                    + "• Uống 1 ly tinh bột nghệ pha mật ong nước ấm vào buổi sáng.\n\n"
                    + "❌ Cần tránh: Đồ chua (cà muối, giấm, chanh), gia vị cay nóng (tiêu, ớt), đồ chiên rán nhiều dầu mỡ và đồ uống có ga.";
        }

        // Giảm cân / eat clean / giảm mỡ
        if (n.contains("giam can") || n.contains("giam mo") || n.contains("eat clean") || n.contains("an kieng") || n.contains("low carb")) {
            return "Thực đơn giảm cân lành mạnh, no lâu mà không bị mệt mỏi:\n"
                    + "• Tinh bột chậm: Khoai lang luộc, yến mạch, hoặc 1/2 bát cơm gạo lứt.\n"
                    + "• Đạm nạc: Ức gà áp chảo xé sợi, cá hấp thì là, trứng gà luộc, đậu hũ luộc.\n"
                    + "• Chất xơ & Vitamin: Bông cải xanh luộc, xà lách dưa leo trộn sốt mè rang, canh cải tôm khô.\n"
                    + "👉 Mẹo nhỏ: Ăn đĩa rau trước, sau đó đến thịt rồi mới ăn cơm; ăn tối trước 19h và uống đủ 2 lít nước mỗi ngày!";
        }

        // Giải rượu / say rượu
        if (n.contains("giai ruou") || n.contains("say ruou") || n.contains("uong ruou")) {
            return "Say rượu nên ăn uống những thứ này để nhanh tỉnh táo và bảo vệ gan:\n"
                    + "1. Bát cháo trắng rắc nhiều hành hoa, tía tô ăn nóng (toát mồ hôi, giải độc rượu cực nhanh)\n"
                    + "2. Canh trứng cà chua hoặc bát phở nhiều nước ấm giúp bù nước và điện giải\n"
                    + "3. Uống nước gừng tươi ấm pha mật ong, nước dừa tươi hoặc nước mía chanh.";
        }

        // Giải cảm / ốm sốt / mệt
        if (n.contains("giai cam") || n.contains("bi cam") || n.contains("bi om") || n.contains("sot") || n.contains("met moi")) {
            return "Khi bị cảm sốt, cơ thể mệt mỏi nên ăn món nóng, nhẹ bụng:\n"
                    + "1. Cháo hành tía tô thịt băm rắc nhiều hạt tiêu ấm (đặc trị giải cảm)\n"
                    + "2. Súp gà nấm ấm nóng bồi bổ sức lực\n"
                    + "3. Canh bí xanh nấu sườn ngọt nước thanh nhiệt\n"
                    + "4. Uống nước cam sành tươi hoặc nước chanh sả gừng ấm để tăng cường đề kháng.";
        }

        // Mát gan / giải nhiệt / nóng trong
        if (n.contains("mat gan") || n.contains("giai nhiet") || n.contains("nong trong") || n.contains("mun nhot") || n.contains("thanh nhiet")) {
            return "Thực phẩm thanh nhiệt, mát gan, giải độc cơ thể rất tốt:\n"
                    + "• Canh rau má nấu thịt nạc băm, canh cua rau đay mồng tơi\n"
                    + "• Canh rong biển đậu hũ non thịt bò\n"
                    + "• Nước đậu đen xanh lòng rang đun lấy nước uống hàng ngày\n"
                    + "• Trái cây giải nhiệt: Dưa hấu, bưởi, cam sành, thanh long ruột đỏ.";
        }

        // Tăng cơ / tập gym
        if (n.contains("tap gym") || n.contains("tang co") || n.contains("the hinh")) {
            return "Chế độ ăn tăng cơ tối ưu cho người tập gym:\n"
                    + "• Nguồn đạm chất lượng: Ức gà phi lê áp chảo, thịt thăn bò, cá ngừ/cá hồi, 3-4 quả trứng gà/ngày.\n"
                    + "• Năng lượng tập luyện: Chuối chín và khoai lang ăn trước buổi tập 45 phút.\n"
                    + "• Phục hồi sau tập: Sữa tươi, sữa chua Hy Lạp, bột whey protein kết hợp rau củ giàu vi khoáng.";
        }

        // Huyết áp / tim mạch / mỡ máu
        if (n.contains("huyet ap") || n.contains("tim mach") || n.contains("mo mau") || n.contains("cholesterol")) {
            return "Người huyết áp cao hoặc mỡ máu nên ưu tiên:\n"
                    + "• Các loại cá béo (cá hồi, cá thu, cá nục) giàu Omega-3 bảo vệ thành mạch.\n"
                    + "• Rau xanh đậm (cải bó xôi, súp lơ xanh), yến mạch nguyên cám.\n"
                    + "• Giảm ăn mặn (nêm nhạt hơn bình thường), hạn chế đồ xào chiên ngập dầu và nội tạng động vật.";
        }

        // Tiểu đường
        if (n.contains("tieu duong") || n.contains("duong huyet")) {
            return "Người tiểu đường nên ăn uống lành mạnh:\n"
                    + "• Ăn nhiều rau xanh ở đầu bữa để làm chậm quá trình hấp thu đường vào máu.\n"
                    + "• Thay cơm trắng bằng gạo lứt, yến mạch hoặc đậu hạt hỗn hợp.\n"
                    + "• Ăn đạm nạc (cá, thịt gà nạc bỏ da, đậu phụ) và tránh nước ép quả ngọt đóng chai.";
        }

        return null;
    }

    // ==========================================================================================
    // 2. CÂU HỎI ĂN GÌ THEO BỮA & NGÂN SÁCH
    // ==========================================================================================

    private static boolean isFoodQuery(String n) {
        return n.contains("an gi") || n.contains("mon gi") || n.contains("thuc don")
                || n.contains("bua toi") || n.contains("bua trua") || n.contains("bua sang")
                || n.contains("com gi") || n.contains("an toi") || n.contains("an trua") || n.contains("an sang")
                || n.contains("toi nay") || n.contains("trua nay") || n.contains("sang nay")
                || n.contains("an vat") || n.contains("nau gi") || n.contains("an lau") || n.contains("an nuong");
    }

    private static String answerFoodQuestion(String raw, String norm) {
        int budget = extractBudget(raw, norm);

        // Trường hợp 1: Có ngân sách cụ thể (vd: 120k, 50k, 70k, 100k, 150k, 200k...)
        if (budget > 0) {
            return generateBudgetMeal(budget, norm);
        }

        // Trường hợp 2: Lẩu / Nướng
        if (norm.contains("lau")) {
            return "Gợi ý mấy món lẩu ngon tuyệt hảo quây quần cả nhà:\n"
                    + "1. Lẩu riêu cua bắp bò sườn sụn: Nước dùng chua thanh vị giấm bỗng, riêu cua thơm lừng, nhúng rau muống chẻ hoa chuối.\n"
                    + "2. Lẩu gà lá é / lá giang: Đậm đà, the cay, thơm nồng mùi lá é.\n"
                    + "3. Lẩu Thái hải sản chua cay: Tôm, mực, nấm kim châm chua cay bùng vị!";
        }
        if (norm.contains("nuong")) {
            return "Gợi ý món nướng thơm lừng tại nhà hoặc quán:\n"
                    + "1. Thịt ba chỉ bò cuộn nấm kim châm sốt tiêu đen / sốt cay Hàn Quốc\n"
                    + "2. Nầm heo nướng sa tế giòn sần sật\n"
                    + "3. Sườn sụn nướng mật ong thơm phức\n"
                    + "4. Ăn kèm: Rau xà lách, kim chi cay giòn và bánh mì bơ nướng giòn rụm!";
        }

        // Trường hợp 3: Bữa sáng
        if (norm.contains("sang nay") || norm.contains("bua sang") || norm.contains("an sang")) {
            return "Bữa sáng nạp năng lượng nhanh gọn và ngon miệng:\n"
                    + "1. Tự làm tại nhà: Bánh mì ốp la xúc xích dưa leo (10 phút) hoặc bát mì tôm bò trứng ấm bụng.\n"
                    + "2. Ăn quán: Làm bát Phở bò tái lăn nóng hổi, Bún riêu cua giò, hoặc Bánh cuốn nóng (~30k - 40k).\n"
                    + "3. Tiện trên đường: Gói xôi xéo chả ruốc hay ổ bánh mì chả pate (15k - 20k) no đến trưa!";
        }

        // Trường hợp 4: Bữa trưa
        if (norm.contains("trua nay") || norm.contains("bua trua") || norm.contains("an trua")) {
            return "Bữa trưa nhanh gọn, đủ chất để nạp lại năng lượng cho buổi chiều:\n"
                    + "• Nấu nhanh ở nhà (15-20 phút): Cơm rang dưa bò giòn ngon, hoặc cơm thịt ba chỉ ram + canh cải tôm khô.\n"
                    + "• Ăn ngoài / Đặt món: Cơm tấm sườn bì chả nướng mỡ hành, Bún chả nướng than hoa, hoặc Bún đậu mắm tôm (~35k - 45k/suất).";
        }

        // Trường hợp 5: Ăn vặt
        if (norm.contains("an vat")) {
            return "Gợi ý mấy món ăn vặt ngon đỉnh chóp cho buổi chiều:\n"
                    + "• Nem chua rán / phô mai que giòn rụm chấm tương ớt\n"
                    + "• Bánh tráng nướng / bánh tráng trộn sa tế bò khô\n"
                    + "• Bát chè bưởi nước cốt dừa béo bùi thanh mát (~15k - 20k)\n"
                    + "• Bắp xào bơ tôm khô thơm lừng!";
        }

        // Trường hợp 6: Bữa tối / cơm gia đình không chỉ định ngân sách cụ thể
        return "Bữa cơm gia đình ngon, đậm đà và rất dễ nấu hôm nay:\n"
                + "1. Món mặn: Thịt ba chỉ rang cháy cạnh (hoặc Sườn xào chua ngọt đậm sốt)\n"
                + "2. Món canh: Canh cua mồng tơi rau đay + đĩa Cà pháo muối giòn tan\n"
                + "3. Món phụ: Đậu phụ rán lướt ván chấm nước mắm tỏi ớt (hoặc mắm tôm)\n"
                + "4. Tráng miệng: Đĩa dưa hấu mát lạnh\n"
                + "👉 Mâm này nấu chỉ mất tầm 25-30 phút, chi phí khoảng 80k - 100k cho 3-4 người ăn no nê!\n"
                + "(Nếu bạn muốn lên món đúng túi tiền như 'ăn gì dưới 50k' hay 'dưới 120k', cứ nhắn mức tiền nhé!)";
    }

    private static String generateBudgetMeal(int budget, String norm) {
        String mealTime = norm.contains("trua") ? "Trưa nay" : "Tối nay";

        if (budget <= 45) {
            return mealTime + " với ngân sách siêu tiết kiệm dưới " + budget + "k cho 1-2 người, bạn làm mâm này vừa no vừa đủ chất nhé:\n"
                    + "1. Đậu phụ sốt cà chua bùi béo: 3 bìa đậu (9k) + 2 quả cà chua (5k) = 14.000đ\n"
                    + "2. Trứng chiên hành thịt băm: 2 quả trứng (6k) + chút thịt băm (10k) = 16.000đ\n"
                    + "3. Canh rau muống luộc dầm sấu / vắt chanh: 1 mớ rau muống non = 8.000đ\n"
                    + "👉 Tổng chi phí: ~38.000đ. Nấu siêu nhanh 15 phút, thanh mát mà rất đưa cơm!";
        } else if (budget <= 80) {
            return mealTime + " với ngân sách dưới " + budget + "k cho 2-3 người, mâm cơm này chuẩn cơm mẹ nấu:\n"
                    + "1. Thịt nạc heo xào đỗ cove: 300g thịt nạc tươi (38k) + đỗ xào (10k) = 48.000đ\n"
                    + "2. Canh mồng tơi nấu nghêu / tép ngọt nước: nghêu tươi (15k) + rau (7k) = 22.000đ\n"
                    + "3. Cà pháo muối giòn ăn kèm: 5.000đ\n"
                    + "👉 Tổng chi phí: ~75.000đ. Đủ cả món xào, món canh ngọt mát và dưa cà truyền thống!";
        } else if (budget <= 135) {
            // Mức 100k - 120k phổ biến nhất (Trường hợp "Toi nhay an gi duoi 120k" của người dùng)
            return mealTime + " với ngân sách " + budget + "k, bạn làm mâm cơm gia đình 3-4 người này vừa ngon vừa thịnh soạn nhé:\n"
                    + "1. Thịt ba chỉ rang cháy cạnh hành hoa đậm đà: 350g ba chỉ tươi ngon ~ 48.000đ\n"
                    + "2. Canh cua đồng mồng tơi mướp hương: Cua đồng xay (25k) + mướp và rau đay (10k) = 35.000đ\n"
                    + "3. Đậu phụ rán vàng giòn chấm mắm tôm tỏi ớt: 2 bìa đậu ~ 10.000đ\n"
                    + "4. Cà pháo muối giòn + đĩa dưa hấu tráng miệng: 15.000đ\n"
                    + "👉 Tổng chi phí: khoảng 108.000đ (vẫn dư ngân sách!). Nấu trong 30 phút là có bữa cơm nóng hổi, ngon miệng cả nhà!";
        } else if (budget <= 190) {
            return mealTime + " với ngân sách tầm " + budget + "k, thực đơn đổi vị thơm ngon cho cả nhà:\n"
                    + "1. Sườn heo non xào chua ngọt đậm sốt: 400g sườn tươi ~ 65.000đ\n"
                    + "2. Canh chua cá lóc / cá diêu hồng nấu dọc mùng và dứa: khúc cá tươi + gia vị chua ~ 45.000đ\n"
                    + "3. Trứng đúc thịt nấm mèo chiên vàng thơm: 2 quả trứng + 100g thịt băm ~ 25.000đ\n"
                    + "4. Rau muống xào tỏi xanh giòn + hoa quả tráng miệng ~ 20.000đ\n"
                    + "👉 Tổng chi phí: ~155.000đ. Đậm đà, đẹp mắt và giàu dinh dưỡng!";
        } else {
            return mealTime + " với ngân sách " + budget + "k, bạn có thể làm mâm tiệc nhỏ thịnh soạn đãi cả gia đình:\n"
                    + "1. Thăn bò ta xào ớt chuông / cần tỏi tây: 350g bò mềm mọng (100k) + rau củ (15k) = 115.000đ\n"
                    + "2. Tôm sú hấp bia sả hoặc rang muối tiêu: 350g tôm tươi sống ~ 75.000đ\n"
                    + "3. Canh sườn non hầm bí đỏ ngọt lịm: 40.000đ\n"
                    + "4. Salad dưa chuột cà chua dầu giấm + đĩa hoa quả cao cấp ~ 35.000đ\n"
                    + "👉 Tổng chi phí: ~265.000đ. Cực kỳ ngon miệng, sang trọng và trọn vẹn dinh dưỡng!";
        }
    }

    // ==========================================================================================
    // 3. CÁC HÀM CÔNG THỨC NẤU ĂN
    // ==========================================================================================

    private static boolean isRecipeQuery(String n) {
        return n.contains("nau mon") || n.contains("lam mon") || n.contains("cach nau") || n.contains("che bien")
                || (n.contains("nau gi") && (n.contains("thit") || n.contains("ga") || n.contains("bo") || n.contains("ca") || n.contains("trung") || n.contains("tom") || n.contains("dau")));
    }

    private static String answerRecipeQuestion(String n) {
        if (n.contains("thit lon") || n.contains("thit heo") || n.contains("ba chi") || n.contains("thit nac")) {
            return "Thịt lợn bạn làm 4 món này là ngon và đưa cơm nhất:\n"
                    + "1. Ba chỉ rang cháy cạnh: Thái mỏng, thắng chút đường lấy màu cánh gián, rang xém cạnh rồi nêm nước mắm ngon, hạt tiêu và hành lá.\n"
                    + "2. Thịt kho tàu trứng cút / củ cải: Ướp hành tỏi, mắm, đường, kho liu riu cho mềm rục, chan cơm cực đỉnh.\n"
                    + "3. Thịt nạc vai xào đỗ cove / kim chi: Thịt mềm không ngấy, xào nhanh trong 7 phút.\n"
                    + "4. Thịt ba chỉ luộc cuộn bánh tráng: Chấm mắm tỏi ớt hoặc mắm nêm, ăn kèm rau thơm chống ngấy tuyệt vời.";
        } else if (n.contains("bo")) {
            return "Thịt bò chế biến nhanh gọn, thơm mềm ngọt thịt:\n"
                    + "1. Bò xào cần tỏi tây: Thái mỏng ngang thớ, ướp chút tỏi băm và dầu ăn. Bật lửa lớn xào thật nhanh trong 2-3 phút để thịt bò mềm mọng, không bị dai.\n"
                    + "2. Bò sốt vang: Ướp ngũ vị hương, rượu vang/rượu gừng, ninh nhừ với khoai tây cà rốt chấm bánh mì giòn.\n"
                    + "3. Bắp bò luộc gừng sả: Giòn ngọt sần sật, thái mỏng chấm mắm gừng ớt tỏi.\n"
                    + "4. Canh dưa chua nấu bò nạm: Vị chua thanh, nạm bò mềm ngậy giải nhiệt ngày nóng.";
        } else if (n.contains("ga")) {
            return "Thịt gà làm mấy món này thơm nức mũi:\n"
                    + "1. Gà rang sả ớt: Chặt miếng vừa ăn, đảo xém vàng rồi cho nhiều sả ớt băm vào rang săn, thơm cay đậm đà.\n"
                    + "2. Gà kho gừng: Gừng già thái sợi, kho đượm lửa, ăn với cơm nóng những ngày mưa gió rất ấm bụng.\n"
                    + "3. Gà nướng mật ong lá chanh: Dùng nồi chiên không dầu nướng 180 độ trong 20 phút, da giòn thơm phức.\n"
                    + "4. Canh gà nấu nấm hạt sen: Thanh mát, bồi bổ sức khỏe cho cả nhà.";
        } else if (n.contains("ca")) {
            return "Món cá ngon chuẩn vị, đảm bảo thơm lừng không tanh:\n"
                    + "1. Cá kho tiêu riềng tộ đất: Ướp riềng giã nhỏ, nước màu, ớt, kho 2 lửa cho thịt cá săn chắc đậm vị.\n"
                    + "2. Canh chua cá dọc mùng: Nấu cá lóc hoặc cá diêu hồng với cà chua, dứa, dọc mùng và me chua ngọt thanh mát.\n"
                    + "3. Cá rán giòn chấm mắm gừng: Rán lửa vừa cho vàng giòn 2 mặt, chấm nước mắm gừng tỏi ớt cay cay.\n"
                    + "4. Cá hấp bia xì dầu: Thì là, hành lá rải đều, hấp cá giữ trọn vị ngọt tự nhiên.";
        } else {
            return "Nguyên liệu này bạn có thể làm món xào tỏi lửa lớn, nấu canh rau củ ngọt mát hoặc rim mặn ngọt để ăn kèm cơm nóng nhé!";
        }
    }

    // ==========================================================================================
    // 4. CÁC HÀM TRA GIÁ THỊ TRƯỜNG
    // ==========================================================================================

    private static boolean isPriceQuery(String n) {
        return n.contains("gia ") || n.contains("bao nhieu 1kg") || n.contains("bao nhieu mot kg")
                || n.contains("dat khong") || n.contains("gia ca") || n.contains("gia thit") || n.contains("gia trung");
    }

    private static String answerPriceQuestion(String n) {
        if (n.contains("lon") || n.contains("heo") || n.contains("ba chi")) {
            return "Giá thịt lợn tươi hôm nay trên thị trường:\n"
                    + "• Thịt ba chỉ: 130.000đ - 145.000đ/kg (mua ở chợ) · 150.000đ - 165.000đ/kg (siêu thị)\n"
                    + "• Thịt nạc vai / nạc mông: 110.000đ - 125.000đ/kg\n"
                    + "• Sườn non ngon: 150.000đ - 170.000đ/kg.";
        } else if (n.contains("bo")) {
            return "Giá thịt bò hôm nay:\n"
                    + "• Thăn bò ta tươi mềm: 270.000đ - 300.000đ/kg (khoảng 80k-90k/300g)\n"
                    + "• Bắp bò hoa giòn ngon: 280.000đ - 320.000đ/kg\n"
                    + "• Gầu bò / nạm bò nấu canh: 220.000đ - 250.000đ/kg.";
        } else if (n.contains("ga")) {
            return "Giá thịt gà hôm nay:\n"
                    + "• Gà ta thả vườn nguyên con: 110.000đ - 130.000đ/kg (~130k-160k/con)\n"
                    + "• Gà công nghiệp làm sẵn: 65.000đ - 75.000đ/kg\n"
                    + "• Ức gà phi lê: 70.000đ - 85.000đ/kg.";
        } else if (n.contains("trung")) {
            return "Giá trứng gia cầm hôm nay:\n"
                    + "• Trứng gà công nghiệp (vỉ 10 quả): 26.000đ - 29.000đ\n"
                    + "• Trứng gà ta / thảo dược (10 quả): 33.000đ - 38.000đ\n"
                    + "• Trứng vịt tươi (10 quả): 34.000đ - 37.000đ.";
        } else if (n.contains("gao")) {
            return "Giá gạo hôm nay:\n"
                    + "• Gạo ST25 Ông Cua chuẩn: 34.000đ - 38.000đ/kg (túi 5kg ~180k)\n"
                    + "• Gạo Tám thơm Hải Hậu / Điện Biên: 22.000đ - 25.000đ/kg\n"
                    + "• Gạo lài sữa dẻo ngon: 18.000đ - 21.000đ/kg.";
        } else {
            return "Giá thực phẩm tươi sống hôm nay đang rất ổn định. Đi chợ dân sinh vào buổi sáng sớm sẽ có đồ tươi ngon nhất và giá mềm hơn siêu thị từ 10% - 20% nhé!";
        }
    }

    private static String answerDrinkQuestion() {
        return "Gợi ý mấy món nước giải nhiệt ngon, mát, tốt cho sức khỏe:\n"
                + "1. Nước ép cam sành mật ong: Bổ sung nhiều vitamin C tăng đề kháng, cam mua ở chợ chỉ 15k-20k/kg tự vắt vừa rẻ vừa sạch.\n"
                + "2. Nước dừa tươi nguyên quả: Bù khoáng thanh mát, giá tầm 12k - 15k/quả.\n"
                + "3. Trà chanh hoa cúc / trà đào tự ủ ở nhà: Vừa thơm vừa sảng khoái, chi phí chưa tới 5k/ly!\n"
                + "4. Sinh tố bơ chuối / sữa hạt dinh dưỡng bồi bổ cơ thể.";
    }

    // ==========================================================================================
    // 5. CÁC HÀM GIẢI ĐÁP TÀI CHÍNH TỪ DỮ LIỆU THỰC TẾ TRONG SỔ
    // ==========================================================================================

    private static String answerRemainingBudget(Repo repo) {
        if (repo.budget > 0) {
            long remaining = repo.budgetRemaining();
            int daysLeft = DateUtils.today().lengthOfMonth() - DateUtils.today().getDayOfMonth() + 1;
            long safeDaily = Math.max(0, remaining) / Math.max(1, daysLeft);
            if (remaining > 0) {
                return "Ngân sách tháng " + DateUtils.today().getMonthValue() + " của bạn hiện còn "
                        + Money.format(remaining) + ".\n"
                        + "👉 Để không bị hụt tiền, bạn có thể tiêu trung bình an toàn khoảng "
                        + Money.format(safeDaily) + "/ngày trong " + daysLeft + " ngày tới nhé!";
            } else {
                return "Tháng này bạn đã tiêu vượt ngân sách " + Money.format(-remaining) + " rồi! "
                        + "Từ giờ đến cuối tháng hãy ưu tiên các khoản thiết yếu để cân đối lại nhé.";
            }
        } else {
            return "Bạn chưa cài ngân sách tháng này. Tổng chi hiện tại là "
                    + Money.format(repo.monthSpent()) + ". Bạn có thể nhấn 'Xem và chỉnh ngân sách' để đặt hạn mức nhé!";
        }
    }

    private static String answerSpent(String norm, Repo repo) {
        if (norm.contains("hom nay") || norm.contains("ngay nay") || norm.contains("nay")) {
            Repo.WeekData w = repo.week();
            int dayOfWeek = DateUtils.today().getDayOfWeek().getValue(); // 1=Mon, 7=Sun
            int idx = dayOfWeek == 7 ? 6 : dayOfWeek - 1;
            long todaySpent = (idx >= 0 && idx < w.expenses.length) ? w.expenses[idx] : 0;
            return "Hôm nay bạn đã ghi chép chi tiêu hết: " + Money.format(todaySpent) + ".";
        }
        return "Tổng số tiền bạn đã chi tiêu trong tháng " + DateUtils.today().getMonthValue() + " đến lúc này là "
                + Money.format(repo.monthSpent()) + ".";
    }

    private static String answerTopExpense(Repo repo) {
        List<Repo.Slice> slices = repo.breakdown();
        if (!slices.isEmpty()) {
            Repo.Slice top = slices.get(0);
            long pct = repo.monthSpent() > 0 ? Math.round(top.value * 100d / repo.monthSpent()) : 0;
            return "Khoản chi lớn nhất của bạn tháng này là nhóm [" + top.name + "] với "
                    + Money.format(top.value) + " (chiếm khoảng " + pct + "% tổng số tiền bạn đã tiêu).";
        }
        return "Tháng này bạn chưa có khoản chi tiêu nào đáng kể.";
    }

    private static String answerForecast(Repo repo) {
        long fc = repo.forecast();
        if (repo.budget > 0) {
            long diff = fc - repo.budget;
            if (diff > 0) {
                return "Dự báo theo nhịp tiêu hiện tại, hết tháng này bạn sẽ chạm mốc khoảng "
                        + Money.format(fc) + " (có thể vượt ngân sách " + Money.format(diff) + ").";
            } else {
                return "Nhịp chi tiêu hiện tại rất tốt! Dự báo hết tháng bạn chỉ tiêu khoảng "
                        + Money.format(fc) + " (tiết kiệm được " + Money.format(-diff) + " so với ngân sách).";
            }
        }
        return "Dự báo tổng chi tháng này của bạn chạm mốc khoảng " + Money.format(fc) + ".";
    }

    private static String answerSavingAdvice(Repo repo) {
        List<Repo.Slice> slices = repo.breakdown();
        if (slices.isEmpty()) {
            return "Hãy ghi chép các khoản chi hằng ngày để mình phân tích và chỉ ra chỗ có thể cắt giảm cho bạn nhé!";
        }
        Repo.Slice top = slices.get(0);
        long cut10 = Math.round(top.value * 0.1);
        return "Để tiết kiệm nhanh nhất, hãy để ý nhóm chiếm nhiều tiền nhất tháng này: [" + top.name + "]. "
                + "Chỉ cần giảm bớt 10% nhóm này, bạn đã giữ lại được " + Money.format(cut10) + " trong túi rồi!";
    }

    // ==========================================================================================
    // TIỆN ÍCH CHUẨN HÓA TIẾNG VIỆT VÀ TRÍCH XUẤT NGÂN SÁCH (HỖ TRỢ CẢ GÕ KHÔNG DẤU VÀ TYPO)
    // ==========================================================================================

    /**
     * Chuẩn hóa chuỗi tiếng Việt: loại bỏ dấu, chuyển chữ thường, sửa các lỗi gõ phím thông dụng.
     */
    public static String normalize(String input) {
        if (input == null) return "";
        String s = input.trim().toLowerCase(Locale.ROOT);

        // Chuẩn hóa một số lỗi gõ phím / viết tắt thông dụng
        s = s.replace("nhay", "nay");       // "toi nhay" -> "toi nay"
        s = s.replace("dzoi", "duoi").replace("duowis", "duoi").replace("dưới", "duoi");
        s = s.replace("k ", "000 ").replace("k$", "000");

        // Loại bỏ dấu tiếng Việt (Normalizer NFD)
        String nfd = Normalizer.normalize(s, Normalizer.Form.NFD);
        String stripped = nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        stripped = stripped.replace('đ', 'd').replace('Đ', 'd');

        // Bỏ ký tự số vô tình gõ ở cuối (như "dạ dày9" -> "da day")
        stripped = stripped.replaceAll("\\b(\\w+)9\\b", "$1");

        return stripped;
    }

    /**
     * Trích xuất ngân sách (đơn vị nghìn đồng) từ chuỗi:
     * Hỗ trợ mọi định dạng: 120k, duoi 120k, 120 nghin, 120 ngan, 120.000, 120000, duoi 120...
     */
    private static int extractBudget(String raw, String norm) {
        String combined = (raw + " " + norm).toLowerCase(Locale.ROOT);

        // 1. Dạng 120k, 50k, 200k...
        Pattern pK = Pattern.compile("(\\d{1,4})\\s*k\\b");
        Matcher mK = pK.matcher(combined);
        if (mK.find()) {
            try { return Integer.parseInt(mK.group(1)); } catch (Exception ignored) {}
        }

        // 2. Dạng 120 nghin, 120 ngan
        Pattern pNghin = Pattern.compile("(\\d{1,4})\\s*(nghin|ngan|ng)");
        Matcher mNghin = pNghin.matcher(combined);
        if (mNghin.find()) {
            try { return Integer.parseInt(mNghin.group(1)); } catch (Exception ignored) {}
        }

        // 3. Dạng 120.000 hoặc 120000
        Pattern pFull = Pattern.compile("(\\d{2,4})[.,]?000\\b");
        Matcher mFull = pFull.matcher(combined);
        if (mFull.find()) {
            try { return Integer.parseInt(mFull.group(1)); } catch (Exception ignored) {}
        }

        // 4. Dạng "duoi 120", "tam 120", "khoang 120"
        Pattern pPrefix = Pattern.compile("(duoi|tam|khoang|co|muc)\\s*(\\d{2,4})\\b");
        Matcher mPrefix = pPrefix.matcher(combined);
        if (mPrefix.find()) {
            try { return Integer.parseInt(mPrefix.group(2)); } catch (Exception ignored) {}
        }

        return 0;
    }
}
