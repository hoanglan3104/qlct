package vn.hoanglan.qlct.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.LocalDate;

/** Hạn mức an toàn hôm nay (UI-UPGRADE-PLAN U2.2). */
public class BudgetMathTest {
    @Test
    public void chiaDeuPhanConLaiChoCacNgayConLaiKeCaHomNay() {
        // 20/10: còn 12 ngày (20 → 31).
        assertEquals(8_139_000 / 12, BudgetMath.safeToday(21_000_000, 12_861_000, LocalDate.of(2026, 10, 20)));
    }

    @Test
    public void ngayCuoiThangDungHetPhanConLai() {
        assertEquals(500_000, BudgetMath.safeToday(1_000_000, 500_000, LocalDate.of(2026, 10, 31)));
    }

    @Test
    public void chuaDatHoacDaVuotNganSachThiBangKhong() {
        assertEquals(0, BudgetMath.safeToday(0, 100, LocalDate.of(2026, 10, 1)));
        assertEquals(0, BudgetMath.safeToday(1_000_000, 1_200_000, LocalDate.of(2026, 10, 1)));
    }

    @Test
    public void uocTinhChiCaThangTheoNhipHienTai() {
        // 20/10 đã chi 12.861.000 → 31 ngày: 12.861.000 × 31 / 20.
        assertEquals(Math.round(12_861_000 * 31 / 20.0), BudgetMath.projectMonth(12_861_000, LocalDate.of(2026, 10, 20)));
        assertEquals(0, BudgetMath.projectMonth(0, LocalDate.of(2026, 10, 5)));
    }
}
