package vn.hoanglan.qlct.domain;

import java.time.LocalDate;

/** Hạn mức chi an toàn và ước tính chi cả tháng (UI-UPGRADE-PLAN U2.2). */
public final class BudgetMath {
    private BudgetMath() {
    }

    /** Chi cả tháng nếu giữ nhịp: đã chi / số ngày đã qua × số ngày của tháng. */
    public static long projectMonth(long spentSoFar, LocalDate today) {
        if (spentSoFar <= 0) return 0;
        return Math.round(spentSoFar * (double) today.lengthOfMonth() / today.getDayOfMonth());
    }

    /** (ngân sách − đã chi) / số ngày còn lại của tháng, tính cả hôm nay; hết ngân sách → 0. */
    public static long safeToday(long budget, long spent, LocalDate today) {
        if (budget <= 0) return 0;
        long left = budget - spent;
        if (left <= 0) return 0;
        int daysLeft = today.lengthOfMonth() - today.getDayOfMonth() + 1;
        return left / daysLeft;
    }
}
