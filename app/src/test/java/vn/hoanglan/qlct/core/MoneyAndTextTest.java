package vn.hoanglan.qlct.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class MoneyAndTextTest {

    @Test
    public void formatsVnd() {
        assertEquals("0 đ", Money.format(0));
        assertEquals("35.000 đ", Money.format(35000));
        assertEquals("1.500.000 đ", Money.format(1500000));
        assertEquals("-2.000 đ", Money.format(-2000));
        assertEquals("100", Money.group(100));
        assertEquals("1.000", Money.group(1000));
    }

    @Test
    public void compactForChartAxis() {
        assertEquals("1,5tr", Money.compact(1500000));
        assertEquals("2tr", Money.compact(2000000));
        assertEquals("35k", Money.compact(35000));
        assertEquals("900", Money.compact(900));
    }

    @Test
    public void parsesUserInput() {
        assertEquals(Long.valueOf(1500000), Money.parse("1.500.000 đ"));
        assertEquals(Long.valueOf(35000), Money.parse("35000"));
        assertNull(Money.parse(""));
        assertNull(Money.parse("abc"));
        assertNull(Money.parse("9999999999999999"));
    }

    /** Phải khớp normalizeText() trong supabase/functions/_shared/text.ts. */
    @Test
    public void normalizesVietnamese() {
        assertEquals("duong trang 1kg", TextNormalizer.normalize("  Đường   Trắng, 1KG! "));
        assertEquals("ca phe sua da", TextNormalizer.normalize("Cà phê sữa đá"));
        assertEquals("", TextNormalizer.normalize(null));
        assertTrue(TextNormalizer.containsPhrase("di be ve nha", "be"));
        assertFalse(TextNormalizer.containsPhrase("mua beo", "be"));
    }

    @Test
    public void monthAndWeekBoundaries() {
        LocalDate d = LocalDate.of(2026, 11, 19); // thứ 5
        assertEquals(LocalDate.of(2026, 11, 1), DateUtils.startOfMonth(d));
        assertEquals(LocalDate.of(2026, 11, 30), DateUtils.endOfMonth(d));
        assertEquals(LocalDate.of(2026, 11, 16), DateUtils.startOfWeek(d));
        assertEquals("Thứ 5", DateUtils.weekday(d.getDayOfWeek()));
        assertEquals("2026-11-19T08:05:00+07:00", DateUtils.timestamp(d, 8, 5));
        assertEquals("08:05", DateUtils.time("2026-11-19T01:05:00+00:00"));
    }
}
