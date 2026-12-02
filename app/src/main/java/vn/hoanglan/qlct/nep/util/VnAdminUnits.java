package vn.hoanglan.qlct.nep.util;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import com.google.gson.annotations.SerializedName;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Đơn vị hành chính của Việt Nam: Hỗ trợ linh hoạt cả mô hình truyền thống lẫn
 * mô hình chính quyền 3 cấp mới (Trung ương - Tỉnh - Xã, trực tiếp Tỉnh -> Xã/Phường).
 * Nạp từ asset vn_units.json.
 */
public class VnAdminUnits {

    public static class Ward {
        @SerializedName(value = "Id", alternate = {"ward_code", "id", "Code"})
        public String Id;

        @SerializedName(value = "Name", alternate = {"name"})
        public String Name;

        @SerializedName(value = "Level", alternate = {"level", "place_type"})
        public String Level;

        @SerializedName(value = "province_code", alternate = {"ProvinceCode"})
        public String province_code;

        @Override
        public String toString() {
            return Name;
        }
    }

    public static class District {
        @SerializedName(value = "Id", alternate = {"district_code", "id", "Code"})
        public String Id;

        @SerializedName(value = "Name", alternate = {"name"})
        public String Name;

        @SerializedName(value = "Wards", alternate = {"wards"})
        public List<Ward> Wards;

        @Override
        public String toString() {
            return Name;
        }
    }

    public static class Province {
        @SerializedName(value = "Id", alternate = {"province_code", "id"})
        public String Id;

        @SerializedName(value = "code", alternate = {"Code"})
        public String Code;

        @SerializedName(value = "place_type", alternate = {"placeType", "PlaceType"})
        public String placeType;

        @SerializedName(value = "Name", alternate = {"name", "short_name"})
        public String Name;

        @SerializedName(value = "Districts", alternate = {"districts"})
        public List<District> Districts;

        @SerializedName(value = "wards", alternate = {"Wards", "directWards"})
        public List<Ward> wards;

        private transient List<Ward> allWards;

        public List<Ward> getAllWards() {
            if (allWards != null) return allWards;
            List<Ward> list = new ArrayList<>();
            if (wards != null && !wards.isEmpty()) {
                list.addAll(wards);
            } else if (Districts != null) {
                for (District d : Districts) {
                    if (d.Wards != null) {
                        list.addAll(d.Wards);
                    }
                }
            }
            allWards = Collections.unmodifiableList(list);
            return allWards;
        }

        @Override
        public String toString() {
            return Name;
        }
    }

    private static volatile List<Province> cachedProvinces = null;

    public static List<Province> getProvinces(Context context) {
        if (cachedProvinces != null) {
            return cachedProvinces;
        }
        synchronized (VnAdminUnits.class) {
            if (cachedProvinces != null) {
                return cachedProvinces;
            }
            try (InputStream is = context.getAssets().open("vn_units.json");
                 InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                Type listType = new TypeToken<List<Province>>() {}.getType();
                List<Province> list = new Gson().fromJson(reader, listType);
                if (list != null) {
                    cachedProvinces = Collections.unmodifiableList(list);
                    return cachedProvinces;
                }
            } catch (Exception ignored) {
            }
            cachedProvinces = Collections.emptyList();
            return cachedProvinces;
        }
    }

    public static Province findProvince(List<Province> list, String query) {
        if (query == null || query.trim().isEmpty() || list == null) return null;
        String clean = normalize(query);
        for (Province p : list) {
            String pClean = normalize(p.Name);
            if (pClean.equals(clean) || pClean.contains(clean) || clean.contains(pClean)) {
                return p;
            }
        }
        return null;
    }

    public static District findDistrict(Province province, String query) {
        if (province == null || province.Districts == null || query == null || query.trim().isEmpty()) return null;
        String clean = normalize(query);
        for (District d : province.Districts) {
            String dClean = normalize(d.Name);
            if (dClean.equals(clean) || dClean.contains(clean) || clean.contains(dClean)) {
                return d;
            }
        }
        return null;
    }

    public static Ward findWard(District district, String query) {
        if (district == null || district.Wards == null || query == null || query.trim().isEmpty()) return null;
        String clean = normalize(query);
        for (Ward w : district.Wards) {
            String wClean = normalize(w.Name);
            if (wClean.equals(clean) || wClean.contains(clean) || clean.contains(wClean)) {
                return w;
            }
        }
        return null;
    }

    public static Ward findWardInProvince(Province province, String query) {
        if (province == null || query == null || query.trim().isEmpty()) return null;
        String clean = normalize(query);
        for (Ward w : province.getAllWards()) {
            String wClean = normalize(w.Name);
            if (wClean.equals(clean) || wClean.contains(clean) || clean.contains(wClean)) {
                return w;
            }
        }
        return null;
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replace("thành phố", "")
                .replace("tỉnh", "")
                .replace("quận", "")
                .replace("huyện", "")
                .replace("thị xã", "")
                .replace("phường", "")
                .replace("xã", "")
                .replace("thị trấn", "")
                .trim();
    }
}
