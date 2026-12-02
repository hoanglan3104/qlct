package vn.hoanglan.qlct.domain;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class GeoParserTest {
    private static final double EPS = 1e-9;

    @Test
    public void plainPair() {
        assertArrayEquals(new double[]{21.0368, 105.7826}, GeoParser.parse("21.0368, 105.7826"), EPS);
        assertArrayEquals(new double[]{21.0368, 105.7826}, GeoParser.parse(" 21.0368,105.7826 "), EPS);
    }

    @Test
    public void googleMapsLinks() {
        assertArrayEquals(new double[]{21.0368, 105.7826},
                GeoParser.parse("https://www.google.com/maps/place/X/@21.0368,105.7826,17z/data=abc"), EPS);
        assertArrayEquals(new double[]{21.03, 105.8},
                GeoParser.parse("https://maps.google.com/?q=21.03,105.8"), EPS);
        // Toạ độ trong phần data (!3d…!4d…) chính xác hơn tâm bản đồ (@…) nên được ưu tiên.
        assertArrayEquals(new double[]{21.04, 105.79},
                GeoParser.parse("https://www.google.com/maps/place/X/@21.0,105.0,15z/data=!3m1!4b1!4m6!3m5!3d21.04!4d105.79"), EPS);
    }

    @Test
    public void rejectsInvalid() {
        assertNull(GeoParser.parse("Cầu Giấy"));
        assertNull(GeoParser.parse("95.0, 105.0"));
        assertNull(GeoParser.parse("0, 0"));
        assertNull(GeoParser.parse(null));
    }
}
