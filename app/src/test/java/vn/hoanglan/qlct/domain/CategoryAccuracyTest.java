package vn.hoanglan.qlct.domain;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import vn.hoanglan.qlct.domain.CategoryClassifier.Cat;

/**
 * REQUIREMENTS F1.4 AC3: trên bộ 50 giao dịch mẫu có nhãn, gợi ý đúng ≥ 80% (PLAN P2.10).
 * Ghi chú viết theo kiểu người dùng hay gõ (có / không dấu, viết tắt), có cả ca khó cố ý không có trong từ điển.
 * Chỉ dùng từ điển mặc định — chưa có luật người dùng dạy và chưa có gợi ý AI.
 */
public class CategoryAccuracyTest {
    private static final List<Cat> CATS = Arrays.asList(
            new Cat("an", "Ăn uống", "expense"), new Cat("mua", "Mua sắm", "expense"),
            new Cat("di", "Đi lại", "expense"), new Cat("sinh", "Sinh hoạt", "expense"),
            new Cat("nha", "Nhà ở", "expense"), new Cat("suc", "Sức khỏe", "expense"),
            new Cat("hoc", "Học tập", "expense"), new Cat("giai", "Giải trí", "expense"),
            new Cat("hieu", "Hiếu hỉ", "expense"), new Cat("khac", "Khác", "expense"));

    /** {ghi chú hoặc tên cửa hàng, danh mục đúng} */
    private static final String[][] LABELED = {
            {"Cà phê sáng", "an"}, {"Phở bò", "an"}, {"Bánh mì pate", "an"}, {"Cơm trưa văn phòng", "an"},
            {"tra sua ding tea", "an"}, {"Bún chả Hương Liên", "an"}, {"Highlands Coffee", "an"}, {"Ăn tối với bạn", "an"},
            {"Lẩu nướng cuối tuần", "an"}, {"xoi xeo", "an"}, {"Đặt GrabFood", "an"}, {"Nước mía", "an"},
            {"Mua áo phông", "mua"}, {"Đơn Shopee", "mua"}, {"Siêu thị WinMart", "mua"}, {"Giày chạy bộ", "mua"},
            {"Circle K", "mua"}, {"Mỹ phẩm", "mua"}, {"Tạp hóa đầu ngõ", "mua"},
            {"Grab đi làm", "di"}, {"Đổ xăng", "di"}, {"Gửi xe tháng", "di"}, {"Vé xe buýt", "di"},
            {"Taxi ra sân bay", "di"}, {"Be về quê", "di"}, {"Sửa xe máy", "di"},
            {"Tiền điện tháng 10", "sinh"}, {"Tiền nước", "sinh"}, {"Internet FPT", "sinh"}, {"Nạp tiền điện thoại", "sinh"},
            {"Đổi bình gas", "sinh"},
            {"Tiền phòng trọ", "nha"}, {"Thuê nhà tháng 11", "nha"},
            {"Nhà thuốc Long Châu", "suc"}, {"Khám răng", "suc"}, {"Tập gym", "suc"},
            {"Học phí kỳ 1", "hoc"}, {"Photo tài liệu", "hoc"}, {"Mua sách giáo trình", "hoc"}, {"Khoá học IELTS", "hoc"},
            {"Xem phim CGV", "giai"}, {"Netflix", "giai"}, {"Karaoke", "giai"}, {"Du lịch Sa Pa", "giai"},
            {"Đám cưới bạn Lan", "hieu"}, {"Mừng sinh nhật mẹ", "hieu"}, {"Phong bì đám hiếu", "hieu"},
            // Ca khó: không có từ khoá rõ ràng — kỳ vọng rơi vào "Khác" hoặc sai.
            {"Chuyển khoản cho Minh", "khac"}, {"Linh tinh", "khac"}, {"Trả nợ bạn", "khac"},
    };

    @Test
    public void suggestsCorrectCategoryForAtLeast80Percent() {
        InputStream json = getClass().getClassLoader().getResourceAsStream("category_keywords.json");
        CategoryClassifier classifier = new CategoryClassifier(json);
        int correct = 0;
        List<String> misses = new ArrayList<>();
        for (String[] row : LABELED) {
            String got = classifier.classify("expense", null, row[0], null, null, CATS, Collections.emptyList()).categoryId;
            if (row[1].equals(got)) correct++;
            else misses.add(row[0] + " → " + got + " (đúng: " + row[1] + ")");
        }
        double accuracy = correct * 100.0 / LABELED.length;
        System.out.printf("Độ chính xác phân loại: %d/%d = %.0f%%%nSai: %s%n", correct, LABELED.length, accuracy, misses);
        assertTrue("Cần ≥ 80%, đạt " + accuracy + "%. Sai: " + misses, LABELED.length == 50 && accuracy >= 80);
    }
}
