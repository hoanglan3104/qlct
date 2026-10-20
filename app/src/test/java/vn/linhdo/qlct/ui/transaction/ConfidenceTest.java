package vn.linhdo.qlct.ui.transaction;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;

import vn.linhdo.qlct.data.model.Extraction;

/** Mức tin cậy hiển thị sau khi AI đọc hóa đơn (UI-UPGRADE-PLAN U2.5). */
public class ConfidenceTest {
    @Test
    public void khongCoTruongNghiNgoThiTramPhanTram() {
        assertEquals(100, TransactionFormFragment.confidence(new Extraction()));
    }

    @Test
    public void moiTruongNghiNgoTruMotPhanTam() {
        Extraction e = new Extraction();
        e.lowConfidence = Arrays.asList("occurredAt", "items");
        assertEquals(75, TransactionFormFragment.confidence(e));
    }

    @Test
    public void truongLaKhongTinhDiem() {
        Extraction e = new Extraction();
        e.lowConfidence = Arrays.asList("unknownField");
        assertEquals(100, TransactionFormFragment.confidence(e));
    }
}
