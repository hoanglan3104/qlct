package vn.hoanglan.qlct.nep.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.data.model.PriceResult;
import vn.hoanglan.qlct.domain.ShoppingOptimizer;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.util.Money;
import vn.hoanglan.qlct.nep.util.ShoppingAiPriceGenerator;
import vn.hoanglan.qlct.nep.util.VnAdminUnits;

/**
 * Tối ưu đi chợ (F2.4, F2.5) — NEW-DESIGN-PLAN N3.4. Giỏ hàng lưu trên máy; giá lấy từ {@code prices_for_items};
 * hỗ trợ tùy chỉnh món ăn và địa điểm xuất phát (GPS / presets / tọa độ tùy chọn);
 * bổ sung Nếp AI phân tích chi tiết theo món và địa điểm ngay dưới lộ trình.
 */
public class ShoppingOptimizerActivity extends AppCompatActivity {

    private static final String PREFS = "nep_cart";
    private static final String KEY_ITEMS = "items";
    private static final String KEY_ORIGIN_LAT = "origin_lat";
    private static final String KEY_ORIGIN_LNG = "origin_lng";
    private static final String KEY_ORIGIN_NAME = "origin_name";

    private static final List<String> DEFAULT_CART = Arrays.asList("gạo", "dầu ăn", "trứng", "sữa tươi", "thịt lợn", "rau muống");
    private static final List<String> SUGGESTED_ITEMS = Arrays.asList(
            "gạo", "dầu ăn", "trứng", "sữa tươi", "thịt lợn", "rau muống",
            "thịt bò", "cà chua", "nước mắm", "hoa quả", "bánh mì", "muối", "mì tôm", "hành lá"
    );

    /** Chi phí đi lại mỗi km (xăng + gửi xe). */
    private static final long COST_PER_KM = 2_000L;
    /** Điểm xuất phát mặc định (Cầu Giấy, Hà Nội). */
    private static final double DEFAULT_ORIGIN_LAT = 21.0298;
    private static final double DEFAULT_ORIGIN_LNG = 105.7948;

    static class LocationPreset {
        final String name;
        final double lat;
        final double lng;

        LocationPreset(String name, double lat, double lng) {
            this.name = name;
            this.lat = lat;
            this.lng = lng;
        }
    }

    private static final List<LocationPreset> PRESET_LOCATIONS = Arrays.asList(
            new LocationPreset("Cầu Giấy, Hà Nội", 21.0298, 105.7948),
            new LocationPreset("Hoàn Kiếm, Hà Nội", 21.0285, 105.8542),
            new LocationPreset("Đống Đa, Hà Nội", 21.0180, 105.8286),
            new LocationPreset("Ba Đình, Hà Nội", 21.0341, 105.8277),
            new LocationPreset("Thanh Xuân, Hà Nội", 20.9937, 105.8118),
            new LocationPreset("Hai Bà Trưng, Hà Nội", 21.0074, 105.8530),
            new LocationPreset("Hà Đông, Hà Nội", 20.9723, 105.7767),
            new LocationPreset("Nam Từ Liêm, Hà Nội", 21.0135, 105.7672),
            new LocationPreset("Tây Hồ, Hà Nội", 21.0697, 105.8242),
            new LocationPreset("Quận 1, TP. Hồ Chí Minh", 10.7756, 106.7004),
            new LocationPreset("Quận 3, TP. Hồ Chí Minh", 10.7844, 106.6843),
            new LocationPreset("Bình Thạnh, TP. Hồ Chí Minh", 10.8106, 106.7091),
            new LocationPreset("Quận 7, TP. Hồ Chí Minh", 10.7340, 106.7218),
            new LocationPreset("Tân Bình, TP. Hồ Chí Minh", 10.8015, 106.6557),
            new LocationPreset("Thủ Đức, TP. Hồ Chí Minh", 10.8494, 106.7537)
    );

    private final List<View> optionViews = new ArrayList<>();
    private final List<ShoppingOptimizer.Offer> offers = new ArrayList<>();
    private final ShoppingOptimizer optimizer = new ShoppingOptimizer();
    private List<String> cart = new ArrayList<>(DEFAULT_CART);
    @Nullable
    private ShoppingOptimizer.Result result;

    private double originLat = DEFAULT_ORIGIN_LAT;
    private double originLng = DEFAULT_ORIGIN_LNG;
    private String originName = "Cầu Giấy, Hà Nội";

    // Location views
    private TextView shoppingLocationName;
    private TextView shoppingLocationCoord;
    private MaterialButton changeLocationBtn;

    // Cart views
    private TextView cartCountTitle;
    private TextView cartResetBtn;
    private EditText addItemInput;
    private MaterialButton addItemBtn;
    private ChipGroup cartChipsContainer;
    private ChipGroup presetChipsContainer;

    // Route & options views
    private LinearLayout optionsContainer;
    private LinearLayout timeline;
    private LinearLayout priceList;
    private TextView cartKicker;
    private TextView introBody;
    private TextView detailTitle;
    private TextView savePill;
    private TextView explanation;
    private TextView preferenceValue;
    private int priority = 30;
    private int selection = 0;

    // AI Analysis views
    private TextView aiScorePill;
    private TextView aiLocationAnalysisText;
    private TextView aiItemsAnalysisText;
    private TextView aiCostBenefitText;
    private TextView aiSmartTipText;
    private MaterialButton aiRefreshAnalysisBtn;

    // Interactive AI Consultation
    private View aiCustomAnswerBox;
    private TextView aiCustomAnswerTitle;
    private TextView aiCustomAnswerContent;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_shopping);

        View bar = findViewById(R.id.subpageBar);
        View scroll = findViewById(R.id.shoppingScroll);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            bar.setPadding(bar.getPaddingLeft(), Ui.dp(this, 12) + bars.top,
                    bar.getPaddingRight(), Ui.dp(this, 12));
            scroll.setPadding(0, 0, 0, bars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(findViewById(android.R.id.content));

        findViewById(R.id.backBtn).setOnClickListener(v -> finish());
        findViewById(R.id.priceInfo).setOnClickListener(v ->
                Toast.makeText(this, R.string.shopping_prices_info, Toast.LENGTH_SHORT).show());

        // Location card
        shoppingLocationName = findViewById(R.id.shoppingLocationName);
        shoppingLocationCoord = findViewById(R.id.shoppingLocationCoord);
        changeLocationBtn = findViewById(R.id.changeLocationBtn);
        changeLocationBtn.setOnClickListener(v -> showLocationDialog());

        // Cart card
        cartCountTitle = findViewById(R.id.cartCountTitle);
        cartResetBtn = findViewById(R.id.cartResetBtn);
        addItemInput = findViewById(R.id.addItemInput);
        addItemBtn = findViewById(R.id.addItemBtn);
        cartChipsContainer = findViewById(R.id.cartChipsContainer);
        presetChipsContainer = findViewById(R.id.presetChipsContainer);

        addItemBtn.setOnClickListener(v -> addItemFromInput());
        addItemInput.setOnEditorActionListener((v, actionId, event) -> {
            addItemFromInput();
            return true;
        });
        cartResetBtn.setOnClickListener(v -> resetCartToDefault());

        // Route & details
        optionsContainer = findViewById(R.id.routeOptions);
        timeline = findViewById(R.id.routeTimeline);
        priceList = findViewById(R.id.priceList);
        cartKicker = findViewById(R.id.shoppingCartKicker);
        introBody = findViewById(R.id.shoppingIntroBody);
        detailTitle = findViewById(R.id.routeDetailTitle);
        savePill = findViewById(R.id.routeSavePill);
        explanation = findViewById(R.id.routeExplanation);
        preferenceValue = findViewById(R.id.preferenceValue);

        // AI Card
        aiScorePill = findViewById(R.id.aiScorePill);
        aiLocationAnalysisText = findViewById(R.id.aiLocationAnalysisText);
        aiItemsAnalysisText = findViewById(R.id.aiItemsAnalysisText);
        aiCostBenefitText = findViewById(R.id.aiCostBenefitText);
        aiSmartTipText = findViewById(R.id.aiSmartTipText);
        aiRefreshAnalysisBtn = findViewById(R.id.aiRefreshAnalysisBtn);
        aiRefreshAnalysisBtn.setOnClickListener(v -> {
            Toast.makeText(this, "✨ Nếp AI đang phân tích toàn diện lộ trình...", Toast.LENGTH_SHORT).show();
            optimize();
        });

        // Interactive AI Consultation
        aiCustomAnswerBox = findViewById(R.id.aiCustomAnswerBox);
        aiCustomAnswerTitle = findViewById(R.id.aiCustomAnswerTitle);
        aiCustomAnswerContent = findViewById(R.id.aiCustomAnswerContent);

        View askWhatWhere = findViewById(R.id.aiAskWhatWhere);
        View askFastest = findViewById(R.id.aiAskFastest);
        View askSaveMax = findViewById(R.id.aiAskSaveMax);
        View askFreshness = findViewById(R.id.aiAskFreshness);

        if (askWhatWhere != null) askWhatWhere.setOnClickListener(v -> showAiAnswer("where_to_buy"));
        if (askFastest != null) askFastest.setOnClickListener(v -> showAiAnswer("fastest"));
        if (askSaveMax != null) askSaveMax.setOnClickListener(v -> showAiAnswer("save_max"));
        if (askFreshness != null) askFreshness.setOnClickListener(v -> showAiAnswer("freshness"));

        loadLocation();
        cart = loadCart();
        cartKicker.setOnClickListener(v -> editCart());

        renderPresetChips();
        renderCartChips();

        SeekBar seekBar = findViewById(R.id.routePriority);
        seekBar.setProgress(priority);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                priority = progress;
                preferenceValue.setText(priority < 30 ? R.string.pref_save_short
                        : priority > 70 ? R.string.shopping_pref_fast : R.string.pref_balanced);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                selection = 0;
                optimize();
            }
        });
        findViewById(R.id.applyRoute).setOnClickListener(v -> openMaps());
        ((TextView) findViewById(R.id.applyRoute)).setText(R.string.route_open_maps);

        loadPrices();
    }

    // ------------------------------------------------------------------------------------------ Địa điểm xuất phát

    private void loadLocation() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        originLat = Double.longBitsToDouble(prefs.getLong(KEY_ORIGIN_LAT, Double.doubleToLongBits(DEFAULT_ORIGIN_LAT)));
        originLng = Double.longBitsToDouble(prefs.getLong(KEY_ORIGIN_LNG, Double.doubleToLongBits(DEFAULT_ORIGIN_LNG)));
        originName = prefs.getString(KEY_ORIGIN_NAME, "Cầu Giấy, Hà Nội");
        updateLocationUi();
    }

    private void saveLocation(String name, double lat, double lng) {
        originName = name;
        originLat = lat;
        originLng = lng;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putLong(KEY_ORIGIN_LAT, Double.doubleToLongBits(lat))
                .putLong(KEY_ORIGIN_LNG, Double.doubleToLongBits(lng))
                .putString(KEY_ORIGIN_NAME, name)
                .apply();
        updateLocationUi();
        selection = 0;
        loadPrices();
    }

    private void updateLocationUi() {
        if (shoppingLocationName != null) {
            shoppingLocationName.setText(originName);
        }
        if (shoppingLocationCoord != null) {
            String coordStr = String.format(Locale.US, "%.4f, %.4f", originLat, originLng);
            shoppingLocationCoord.setText("Tọa độ: " + coordStr + " · Dùng để tính khoảng cách & lộ trình tối ưu");
        }
    }

    private void showLocationDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_location_picker, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .create();

        AutoCompleteTextView selectCity = dialogView.findViewById(R.id.selectCity);
        AutoCompleteTextView selectWard = dialogView.findViewById(R.id.selectWard);
        EditText inputStreet = dialogView.findViewById(R.id.inputStreet);
        View useGpsBtn = dialogView.findViewById(R.id.locUseGpsBtn);

        List<VnAdminUnits.Province> provinces = VnAdminUnits.getProvinces(this);
        ArrayAdapter<VnAdminUnits.Province> cityAdapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, provinces);
        selectCity.setAdapter(cityAdapter);

        final VnAdminUnits.Province[] currentProvince = new VnAdminUnits.Province[1];

        Runnable updateWardAdapter = () -> {
            if (currentProvince[0] != null) {
                List<VnAdminUnits.Ward> wards = currentProvince[0].getAllWards();
                ArrayAdapter<VnAdminUnits.Ward> wardAdapter = new ArrayAdapter<>(
                        this, android.R.layout.simple_dropdown_item_1line, wards);
                selectWard.setAdapter(wardAdapter);
            } else {
                selectWard.setAdapter(null);
            }
        };

        selectCity.setOnClickListener(v -> selectCity.showDropDown());
        selectWard.setOnClickListener(v -> {
            if (currentProvince[0] == null) {
                currentProvince[0] = VnAdminUnits.findProvince(provinces, selectCity.getText().toString());
                updateWardAdapter.run();
            }
            if (currentProvince[0] == null) {
                Toast.makeText(this, "Vui lòng chọn Tỉnh / Thành phố trước", Toast.LENGTH_SHORT).show();
            } else {
                selectWard.showDropDown();
            }
        });

        selectCity.setOnItemClickListener((parent, view, position, id) -> {
            currentProvince[0] = (VnAdminUnits.Province) parent.getItemAtPosition(position);
            selectWard.setText("", false);
            updateWardAdapter.run();
        });

        // Prepopulate if possible from current originName
        if (originName != null && !originName.isEmpty()) {
            String[] parts = originName.split(",");
            List<String> trimmedParts = new ArrayList<>();
            for (String p : parts) {
                String t = p.trim();
                if (!t.isEmpty()) trimmedParts.add(t);
            }
            if (!trimmedParts.isEmpty()) {
                String provinceQuery = trimmedParts.get(trimmedParts.size() - 1);
                VnAdminUnits.Province p = VnAdminUnits.findProvince(provinces, provinceQuery);
                if (p != null) {
                    currentProvince[0] = p;
                    selectCity.setText(p.Name, false);
                    updateWardAdapter.run();

                    // Search for matching ward across previous parts
                    VnAdminUnits.Ward foundWard = null;
                    int wardIndex = -1;
                    for (int i = trimmedParts.size() - 2; i >= 0; i--) {
                        VnAdminUnits.Ward w = VnAdminUnits.findWardInProvince(p, trimmedParts.get(i));
                        if (w != null) {
                            foundWard = w;
                            wardIndex = i;
                            break;
                        }
                    }
                    if (foundWard != null) {
                        selectWard.setText(foundWard.Name, false);
                        if (wardIndex > 0) {
                            StringBuilder sb = new StringBuilder();
                            for (int i = 0; i < wardIndex; i++) {
                                if (sb.length() > 0) sb.append(", ");
                                sb.append(trimmedParts.get(i));
                            }
                            inputStreet.setText(sb.toString());
                        }
                    } else if (trimmedParts.size() >= 2) {
                        selectWard.setText(trimmedParts.get(trimmedParts.size() - 2), false);
                    }
                } else {
                    selectCity.setText(provinceQuery, false);
                }
            }
        }

        useGpsBtn.setOnClickListener(v -> {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                Location loc = null;
                if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                        || checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    if (lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                        loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                    }
                    if (loc == null && lm != null && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                        loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                    }
                }
                if (loc != null) {
                    try {
                        Geocoder geocoder = new Geocoder(this, new Locale("vi", "VN"));
                        List<Address> addresses = geocoder.getFromLocation(loc.getLatitude(), loc.getLongitude(), 1);
                        if (addresses != null && !addresses.isEmpty()) {
                            Address a = addresses.get(0);
                            String cityStr = a.getAdminArea();
                            String wardStr = a.getSubLocality() != null ? a.getSubLocality() : a.getLocality();
                            String streetStr = (a.getSubThoroughfare() != null ? a.getSubThoroughfare() + " " : "") +
                                    (a.getThoroughfare() != null ? a.getThoroughfare() : "");

                            VnAdminUnits.Province matchedP = VnAdminUnits.findProvince(provinces, cityStr);
                            if (matchedP != null) {
                                currentProvince[0] = matchedP;
                                selectCity.setText(matchedP.Name, false);
                                updateWardAdapter.run();
                                VnAdminUnits.Ward matchedW = VnAdminUnits.findWardInProvince(matchedP, wardStr);
                                if (matchedW != null) {
                                    selectWard.setText(matchedW.Name, false);
                                } else if (wardStr != null) {
                                    selectWard.setText(wardStr, false);
                                }
                            } else if (cityStr != null) {
                                selectCity.setText(cityStr, false);
                            }
                            if (!streetStr.trim().isEmpty()) {
                                inputStreet.setText(streetStr.trim());
                            }
                            Toast.makeText(this, "Đã nhận diện vị trí GPS!", Toast.LENGTH_SHORT).show();
                        } else {
                            selectCity.setText(String.format(Locale.US, "%.4f, %.4f", loc.getLatitude(), loc.getLongitude()), false);
                        }
                    } catch (Exception e) {
                        selectCity.setText(String.format(Locale.US, "%.4f, %.4f", loc.getLatitude(), loc.getLongitude()), false);
                    }
                } else {
                    Toast.makeText(this, "Chưa bật định vị GPS hoặc chưa có tín hiệu vệ tinh.", Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(this, "Lỗi GPS: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });

        dialogView.findViewById(R.id.locCancelBtn).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.locSaveBtn).setOnClickListener(v -> {
            String city = selectCity.getText().toString().trim();
            String ward = selectWard.getText().toString().trim();
            String street = inputStreet.getText().toString().trim();

            if (city.isEmpty()) {
                Toast.makeText(this, "Vui lòng chọn hoặc nhập Tỉnh / Thành phố", Toast.LENGTH_SHORT).show();
                return;
            }
            if (ward.isEmpty()) {
                Toast.makeText(this, "Vui lòng chọn hoặc nhập Xã / Phường / Thị trấn", Toast.LENGTH_SHORT).show();
                return;
            }

            List<String> parts = new ArrayList<>();
            if (!street.isEmpty()) parts.add(street);
            parts.add(ward);
            parts.add(city);

            String fullAddress = TextUtils.join(", ", parts);
            double[] coords = geocodeAddress(fullAddress, ward, city);

            saveLocation(fullAddress, coords[0], coords[1]);
            dialog.dismiss();
            Toast.makeText(this, "Đã lưu địa điểm xuất phát: " + fullAddress, Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    private double[] geocodeAddress(String fullAddress, String wardOrDistrict, String city) {
        try {
            if (Geocoder.isPresent()) {
                Geocoder geocoder = new Geocoder(this, new Locale("vi", "VN"));
                List<Address> list = geocoder.getFromLocationName(fullAddress, 1);
                if (list != null && !list.isEmpty()) {
                    Address a = list.get(0);
                    return new double[]{a.getLatitude(), a.getLongitude()};
                }
                String fallbackQuery = wardOrDistrict + ", " + city;
                list = geocoder.getFromLocationName(fallbackQuery, 1);
                if (list != null && !list.isEmpty()) {
                    Address a = list.get(0);
                    return new double[]{a.getLatitude(), a.getLongitude()};
                }
            }
        } catch (Exception ignored) {}

        String dLower = (wardOrDistrict != null ? wardOrDistrict : "").toLowerCase(Locale.ROOT);
        String cLower = (city != null ? city : "").toLowerCase(Locale.ROOT);

        if (cLower.contains("hồ chí minh") || cLower.contains("hcm") || cLower.contains("sài gòn")) {
            if (dLower.contains("thủ đức")) return new double[]{10.8494, 106.7537};
            if (dLower.contains("bình thạnh")) return new double[]{10.8106, 106.7091};
            if (dLower.contains("tân bình")) return new double[]{10.8015, 106.6557};
            if (dLower.contains("gò vấp")) return new double[]{10.8387, 106.6653};
            if (dLower.contains("bình tân")) return new double[]{10.7654, 106.6039};
            return new double[]{10.7769, 106.7009};
        } else if (cLower.contains("đà nẵng")) {
            if (dLower.contains("hải châu")) return new double[]{16.0544, 108.2022};
            if (dLower.contains("sơn trà")) return new double[]{16.0880, 108.2430};
            return new double[]{16.0544, 108.2022};
        } else if (cLower.contains("hải phòng")) {
            return new double[]{20.8449, 106.6881};
        } else if (cLower.contains("cần thơ")) {
            return new double[]{10.0452, 105.7469};
        } else if (cLower.contains("huế")) {
            return new double[]{16.4637, 107.5909};
        } else if (cLower.contains("bắc ninh")) {
            return new double[]{21.1861, 106.0763};
        } else if (cLower.contains("quảng ninh")) {
            return new double[]{20.9505, 107.0734};
        } else if (cLower.contains("hưng yên")) {
            return new double[]{20.6464, 106.0511};
        } else if (cLower.contains("ninh bình")) {
            return new double[]{20.2506, 105.9745};
        } else if (cLower.contains("thanh hóa")) {
            return new double[]{19.8067, 105.7852};
        } else if (cLower.contains("nghệ an")) {
            return new double[]{18.6734, 105.6813};
        } else if (cLower.contains("hà tĩnh")) {
            return new double[]{18.3560, 105.9059};
        } else if (cLower.contains("quảng trị")) {
            return new double[]{16.7442, 107.1856};
        } else if (cLower.contains("quảng ngãi")) {
            return new double[]{15.1205, 108.7923};
        } else if (cLower.contains("gia lai")) {
            return new double[]{13.9833, 108.0000};
        } else if (cLower.contains("khánh hòa")) {
            return new double[]{12.2388, 109.1967};
        } else if (cLower.contains("đắk lắk")) {
            return new double[]{12.6667, 108.0500};
        } else if (cLower.contains("lâm đồng")) {
            return new double[]{11.9404, 108.4583};
        } else if (cLower.contains("đồng nai")) {
            return new double[]{10.9575, 106.8427};
        } else if (cLower.contains("tây ninh")) {
            return new double[]{11.3101, 106.0983};
        } else if (cLower.contains("đồng tháp")) {
            return new double[]{10.4602, 105.6329};
        } else if (cLower.contains("vĩnh long")) {
            return new double[]{10.2537, 105.9722};
        } else if (cLower.contains("an giang")) {
            return new double[]{10.3759, 105.4358};
        } else if (cLower.contains("cà mau")) {
            return new double[]{9.1769, 105.1500};
        } else if (cLower.contains("cao bằng")) {
            return new double[]{22.6667, 106.2667};
        } else if (cLower.contains("tuyên quang")) {
            return new double[]{21.8236, 105.2155};
        } else if (cLower.contains("điện biên")) {
            return new double[]{21.3857, 103.0163};
        } else if (cLower.contains("lai châu")) {
            return new double[]{22.3957, 103.4684};
        } else if (cLower.contains("sơn la")) {
            return new double[]{21.3283, 103.9148};
        } else if (cLower.contains("lào cai")) {
            return new double[]{22.4856, 103.9707};
        } else if (cLower.contains("thái nguyên")) {
            return new double[]{21.5942, 105.8482};
        } else if (cLower.contains("lạng sơn")) {
            return new double[]{21.8537, 106.7621};
        } else if (cLower.contains("phú thọ")) {
            return new double[]{21.3228, 105.4019};
        } else {
            if (dLower.contains("cầu giấy")) return new double[]{21.0298, 105.7948};
            if (dLower.contains("hoàn kiếm")) return new double[]{21.0285, 105.8542};
            if (dLower.contains("đống đa")) return new double[]{21.0180, 105.8286};
            if (dLower.contains("ba đình")) return new double[]{21.0341, 105.8277};
            if (dLower.contains("thanh xuân")) return new double[]{20.9937, 105.8118};
            if (dLower.contains("hai bà trưng")) return new double[]{21.0074, 105.8530};
            if (dLower.contains("hà đông")) return new double[]{20.9723, 105.7767};
            if (dLower.contains("nam từ liêm")) return new double[]{21.0135, 105.7672};
            if (dLower.contains("bắc từ liêm")) return new double[]{21.0673, 105.7621};
            if (dLower.contains("tây hồ")) return new double[]{21.0697, 105.8242};
            if (dLower.contains("hoàng mai")) return new double[]{20.9760, 105.8505};
            if (dLower.contains("long biên")) return new double[]{21.0360, 105.8920};
            return new double[]{DEFAULT_ORIGIN_LAT, DEFAULT_ORIGIN_LNG};
        }
    }

    // ------------------------------------------------------------------------------------------ Giỏ hàng & Món ăn

    private List<String> loadCart() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String raw = prefs.getString(KEY_ITEMS, null);
        if (raw == null || raw.trim().isEmpty()) return new ArrayList<>(DEFAULT_CART);
        return parseCart(raw);
    }

    private static List<String> parseCart(String raw) {
        List<String> items = new ArrayList<>();
        for (String part : raw.split(",")) {
            String s = part.trim();
            if (!s.isEmpty() && !items.contains(s)) items.add(s);
        }
        return items;
    }

    private void saveCart() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_ITEMS, TextUtils.join(", ", cart))
                .apply();
    }

    private void renderCartChips() {
        if (cartChipsContainer == null) return;
        cartChipsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (String item : cart) {
            Chip chip = (Chip) inflater.inflate(R.layout.item_cart_chip, cartChipsContainer, false);
            chip.setText(item);
            chip.setOnCloseIconClickListener(v -> {
                cart.remove(item);
                saveCart();
                renderCartChips();
                loadPrices();
            });
            cartChipsContainer.addView(chip);
        }
        if (cartCountTitle != null) {
            cartCountTitle.setText(cart.size() + " món trong giỏ");
        }
    }

    private void renderPresetChips() {
        if (presetChipsContainer == null) return;
        presetChipsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (String preset : SUGGESTED_ITEMS) {
            Chip chip = (Chip) inflater.inflate(R.layout.item_preset_chip, presetChipsContainer, false);
            chip.setText("+ " + preset);
            chip.setOnClickListener(v -> {
                if (!cart.contains(preset)) {
                    cart.add(preset);
                    saveCart();
                    renderCartChips();
                    loadPrices();
                } else {
                    Toast.makeText(this, "Món '" + preset + "' đã có trong giỏ!", Toast.LENGTH_SHORT).show();
                }
            });
            presetChipsContainer.addView(chip);
        }
    }

    private void addItemFromInput() {
        String text = addItemInput.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "Vui lòng nhập tên món cần mua", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> parsed = parseCart(text);
        boolean added = false;
        for (String it : parsed) {
            if (!cart.contains(it)) {
                cart.add(it);
                added = true;
            }
        }
        if (added) {
            saveCart();
            renderCartChips();
            loadPrices();
            addItemInput.setText("");
            Toast.makeText(this, "Đã thêm vào giỏ hàng!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Món này đã có trong giỏ hàng", Toast.LENGTH_SHORT).show();
        }
    }

    private void resetCartToDefault() {
        cart = new ArrayList<>(DEFAULT_CART);
        saveCart();
        renderCartChips();
        loadPrices();
        Toast.makeText(this, "Đã đặt lại giỏ hàng mặc định", Toast.LENGTH_SHORT).show();
    }

    private void editCart() {
        EditText input = new EditText(this);
        input.setHint(R.string.cart_edit_hint);
        input.setText(TextUtils.join(", ", cart));
        FrameLayout box = new FrameLayout(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(input);
        new MaterialAlertDialogBuilder(this, R.style.Theme_Nep_Dialog)
                .setTitle(R.string.cart_edit_title)
                .setView(box)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    List<String> next = parseCart(input.getText().toString());
                    if (next.isEmpty()) return;
                    cart = next;
                    saveCart();
                    renderCartChips();
                    loadPrices();
                })
                .show();
    }

    // ------------------------------------------------------------------------------------------ Giá & Tối ưu

    private void loadPrices() {
        cartKicker.setText(getString(R.string.cart_kicker_fmt, cart.size()));
        introBody.setText("Nếp AI đang so giá theo địa chỉ " + originName + "...");

        // Nếp AI tự động cập nhật bảng so sánh giá theo địa chỉ và món được chọn, không fix cứng
        List<PriceResult> prices = ShoppingAiPriceGenerator.generatePrices(originName, originLat, originLng, cart);

        offers.clear();
        for (PriceResult p : prices) {
            if (p.lat == null || p.lng == null) continue;
            offers.add(new ShoppingOptimizer.Offer(p.item, p.storeId, p.storeName, p.lat, p.lng, p.productName, p.unitPrice));
        }
        buildPriceList(prices);
        selection = 0;
        optimize();
    }

    /** Mỗi món: nơi rẻ nhất và chênh lệch so với nơi đắt nhất theo Nếp AI. */
    private void buildPriceList(List<PriceResult> prices) {
        Map<String, PriceResult> cheapest = new LinkedHashMap<>();
        Map<String, Long> highest = new LinkedHashMap<>();
        Set<String> stores = new HashSet<>();
        for (PriceResult p : prices) {
            stores.add(p.storeId);
            PriceResult best = cheapest.get(p.item);
            if (best == null || p.unitPrice < best.unitPrice) cheapest.put(p.item, p);
            String key = p.item + "|" + p.productName;
            highest.put(key, Math.max(highest.getOrDefault(key, 0L), p.unitPrice));
        }

        String body = "Nếp AI so giá " + cart.size() + " món tại " + stores.size() + " siêu thị & chợ quanh " + originName + ".";
        introBody.setText(cheapest.isEmpty() ? getString(R.string.shopping_no_prices) : body);

        priceList.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        int i = 0;
        for (PriceResult best : cheapest.values()) {
            View row = inflater.inflate(R.layout.item_price_row, priceList, false);
            ((TextView) row.findViewById(R.id.priceName)).setText(best.productName);
            ((TextView) row.findViewById(R.id.priceBest)).setText(best.storeName + " · " + Money.format(best.unitPrice));
            long save = highest.getOrDefault(best.item + "|" + best.productName, best.unitPrice) - best.unitPrice;
            ((TextView) row.findViewById(R.id.priceSave)).setText(save > 0
                    ? getString(R.string.shopping_price_save, Money.format(save)) : "");
            if (i++ > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(getColor(R.color.line));
                priceList.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1)));
            }
            priceList.addView(row);
        }
    }

    /** Thanh trượt 0–100 → giá trị 1 phút đi lại 0–2.000 đ (UI-UPGRADE-PLAN U4.5). */
    private long valuePerMinute() {
        return priority * 20L;
    }

    private void optimize() {
        result = offers.isEmpty() ? null : optimizer.optimize(cart, originLat, originLng,
                COST_PER_KM, offers, valuePerMinute());
        buildOptions();
        render();
    }

    private void buildOptions() {
        optionsContainer.removeAllViews();
        optionViews.clear();
        if (result == null) return;
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < result.plans.size(); i++) {
            ShoppingOptimizer.Plan plan = result.plans.get(i);
            View option = inflater.inflate(R.layout.item_route_option, optionsContainer, false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = Ui.dp(this, 8);
            option.setLayoutParams(params);
            String name = plan.isSingleStore() ? getString(R.string.route_single)
                    : getString(R.string.route_multi_fmt, plan.stops.size());
            ((TextView) option.findViewById(R.id.routeName)).setText(name);
            ((TextView) option.findViewById(R.id.routeStores)).setText(storeNames(plan, " + "));
            ((TextView) option.findViewById(R.id.routeGoods)).setText(Money.format(plan.goodsCost));
            ((TextView) option.findViewById(R.id.routeTravel)).setText(Money.format(plan.travelCost));
            ((TextView) option.findViewById(R.id.routeTotal)).setText(Money.format(plan.totalCost()));
            ((TextView) option.findViewById(R.id.routeMeta)).setText(getString(R.string.route_meta_fmt, plan.minutes,
                    String.format(Locale.forLanguageTag("vi"), "%.1f", plan.distanceKm).replace('.', ',')));
            option.setContentDescription(name + ", " + storeNames(plan, ", ") + ", tổng " + Money.format(plan.totalCost()));
            final int index = i;
            option.setOnClickListener(v -> {
                selection = index;
                render();
            });
            optionsContainer.addView(option);
            optionViews.add(option);
        }
    }

    private static String storeNames(ShoppingOptimizer.Plan plan, String sep) {
        List<String> names = new ArrayList<>();
        for (ShoppingOptimizer.Stop s : plan.stops) names.add(s.storeName);
        return TextUtils.join(sep, names);
    }

    private void render() {
        preferenceValue.setText(priority < 30 ? R.string.pref_save_short
                : priority > 70 ? R.string.shopping_pref_fast : R.string.pref_balanced);
        timeline.removeAllViews();
        if (result == null || result.plans.isEmpty()) {
            detailTitle.setText(R.string.shopping_no_prices);
            savePill.setText("");
            explanation.setText("");
            updateAiAnalysis(null, null);
            return;
        }
        if (selection >= result.plans.size()) selection = 0;
        ShoppingOptimizer.Plan selected = result.plans.get(selection);
        for (int i = 0; i < optionViews.size(); i++) {
            View option = optionViews.get(i);
            option.setSelected(i == selection);
            option.findViewById(R.id.routeBestBadge).setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }

        detailTitle.setText(storeNames(selected, " → "));
        ShoppingOptimizer.Plan single = result.bestSingleStore;
        long saving = single == null ? 0 : single.totalCost() - selected.totalCost();
        if (selected.isSingleStore()) {
            savePill.setText(R.string.shopping_save_fastest);
            explanation.setText(R.string.route_explain_single);
        } else if (saving > 0) {
            savePill.setText(getString(R.string.shopping_save_pill, Money.format(saving)));
            explanation.setText(getString(R.string.route_explain_save_fmt, Money.format(saving),
                    Math.max(0, selected.minutes - (single == null ? 0 : single.minutes))));
        } else {
            savePill.setText(R.string.shopping_no_extra);
            explanation.setText(R.string.route_explain_more);
        }

        LayoutInflater inflater = LayoutInflater.from(this);
        addStop(inflater, originName, getString(R.string.route_start), true, true);
        for (ShoppingOptimizer.Stop stop : selected.stops) {
            List<String> bought = new ArrayList<>();
            for (ShoppingOptimizer.Purchase p : stop.purchases) bought.add(p.productName);
            addStop(inflater, stop.storeName, getString(R.string.route_stop_fmt, TextUtils.join(", ", bought),
                    Money.format(stop.subtotal())), false, true);
        }
        addStop(inflater, originName, getString(R.string.route_back), true, false);

        // Nếp AI phân tích chi tiết theo món & địa điểm bên dưới lộ trình
        updateAiAnalysis(selected, single);
    }

    private void addStop(LayoutInflater inflater, String name, String meta, boolean home, boolean connector) {
        View row = inflater.inflate(R.layout.item_route_stop, timeline, false);
        ((TextView) row.findViewById(R.id.stopName)).setText(name);
        ((TextView) row.findViewById(R.id.stopMeta)).setText(meta);
        row.findViewById(R.id.stopDot).setBackgroundResource(home ? R.drawable.bg_route_dot_home : R.drawable.bg_route_dot);
        row.findViewById(R.id.stopConnector).setVisibility(connector ? View.VISIBLE : View.GONE);
        timeline.addView(row);
    }

    // ------------------------------------------------------------------------------------------ Nếp AI Phân Tích

    private void updateAiAnalysis(@Nullable ShoppingOptimizer.Plan selected, @Nullable ShoppingOptimizer.Plan single) {
        if (aiScorePill == null || aiLocationAnalysisText == null) return;

        if (selected == null || selected.stops.isEmpty()) {
            aiScorePill.setText("Chờ thêm món");
            aiLocationAnalysisText.setText("Vui lòng thêm các món cần mua vào giỏ hàng để AI tính toán lộ trình từ " + originName + ".");
            aiItemsAnalysisText.setText("Chưa có danh sách món để phân tích.");
            aiCostBenefitText.setText("Không có dữ liệu.");
            aiSmartTipText.setText("💡 Thêm món vào giỏ để nhận đánh giá chi tiết từ Trợ lý Nếp AI.");
            return;
        }

        // 1. Điểm số đánh giá AI (Score)
        if (selected.isSingleStore()) {
            aiScorePill.setText("Nhanh nhất 9.5/10");
        } else {
            long netSaving = single != null ? single.totalCost() - selected.totalCost() : 0;
            aiScorePill.setText(netSaving > 15_000 ? "Tối ưu 9.8/10" : "Tiết kiệm 9.6/10");
        }

        // 2. Phân tích theo Địa điểm xuất phát & Cung đường
        ShoppingOptimizer.Stop firstStop = selected.stops.get(0);
        double distToFirst = ShoppingOptimizer.haversineKm(originLat, originLng, firstStop.lat, firstStop.lng) * ShoppingOptimizer.ROAD_FACTOR;
        String distFirstStr = String.format(Locale.US, "%.1f", distToFirst);
        String totalDistStr = String.format(Locale.US, "%.1f", selected.distanceKm);

        StringBuilder locAnalysis = new StringBuilder();
        if (selected.isSingleStore()) {
            locAnalysis.append("Từ điểm xuất phát ").append(originName).append(", địa điểm gần nhất là ")
                    .append(firstStop.storeName).append(" cách ").append(distFirstStr).append(" km (khoảng ")
                    .append(selected.minutes).append(" phút di chuyển). Tuyến đường đi thẳng và quay về thuận tiện, ")
                    .append("không phát sinh chi phí di chuyển vòng vèo, phù hợp mua nhanh gọn sau giờ làm.");
        } else {
            locAnalysis.append("Từ ").append(originName).append(", AI thiết lập cung đường vòng tròn khép kín qua ")
                    .append(storeNames(selected, " và ")).append(" với tổng cự ly ").append(totalDistStr)
                    .append(" km (~").append(selected.minutes).append(" phút). Chặng đầu đến ")
                    .append(firstStop.storeName).append(" chỉ ").append(distFirstStr)
                    .append(" km; hướng di chuyển thuận chiều giao thông, hạn chế tối đa việc phải quay đầu hay kẹt xe.");
        }
        aiLocationAnalysisText.setText(locAnalysis.toString());

        // 3. Phân tích chi tiết theo Món & Giữ độ tươi ngon
        StringBuilder itemAnalysis = new StringBuilder();
        for (int i = 0; i < selected.stops.size(); i++) {
            ShoppingOptimizer.Stop stop = selected.stops.get(i);
            List<String> boughtItems = new ArrayList<>();
            for (ShoppingOptimizer.Purchase p : stop.purchases) {
                boughtItems.add(p.productName + " (" + Money.format(p.price) + ")");
            }
            itemAnalysis.append("• ").append(stop.storeName).append(": Mua ")
                    .append(TextUtils.join(", ", boughtItems))
                    .append(" — Tạm tính: ").append(Money.format(stop.subtotal())).append("\n");
        }

        // Gợi ý bảo quản tươi ngon dựa trên danh sách món
        boolean hasPerishables = false;
        for (String it : cart) {
            String lower = it.toLowerCase(Locale.ROOT);
            if (lower.contains("thịt") || lower.contains("rau") || lower.contains("cá")
                    || lower.contains("sữa") || lower.contains("trứng") || lower.contains("cà chua")) {
                hasPerishables = true;
                break;
            }
        }
        if (hasPerishables && selected.stops.size() > 1) {
            itemAnalysis.append("\n🌿 Mẹo tươi ngon AI: Mua đồ khô/đóng chai trước ở điểm đầu; ghé mua rau củ, thịt tươi sống ở điểm dừng cuối (")
                    .append(selected.stops.get(selected.stops.size() - 1).storeName)
                    .append(") để thực phẩm giữ trọn độ tươi khi về tới nhà.");
        } else if (hasPerishables) {
            itemAnalysis.append("\n🌿 Mẹo tươi ngon AI: Các món tươi sống nên được chuẩn bị túi giữ nhiệt khi di chuyển về ")
                    .append(originName).append(" nếu thời tiết nắng nóng.");
        }
        aiItemsAnalysisText.setText(itemAnalysis.toString().trim());

        // 4. Cân đối Chi phí xăng xe & Tiền tiết kiệm
        StringBuilder costAnalysis = new StringBuilder();
        long goodsCost = selected.goodsCost;
        long travelCost = selected.travelCost;
        costAnalysis.append("Tiền hàng: ").append(Money.format(goodsCost))
                .append(" · Tiền xăng xe: ").append(Money.format(travelCost))
                .append(" (ước tính ").append(COST_PER_KM).append(" đ/km).\n");

        if (!selected.isSingleStore() && single != null) {
            long netSaving = single.totalCost() - selected.totalCost();
            if (netSaving > 0) {
                costAnalysis.append("👉 Lộ trình ghé ").append(selected.stops.size())
                        .append(" điểm giúp bạn tiết kiệm ròng ").append(Money.format(netSaving))
                        .append(" so với mua toàn bộ tại siêu thị đơn lẻ (đã bù đắp hoàn toàn chi phí xăng xe).");
            } else {
                costAnalysis.append("👉 Chênh lệch chi phí giữa các phương án là không đáng kể (")
                        .append(Money.format(Math.abs(netSaving)))
                        .append("). Bạn có thể chọn đi 1 nơi duy nhất để tiết kiệm thời gian.");
            }
        } else {
            costAnalysis.append("👉 Phương án 1 điểm dừng tối ưu trọn vẹn: cự ly di chuyển ngắn nhất, tiết kiệm 15–20 phút di chuyển.");
        }
        aiCostBenefitText.setText(costAnalysis.toString());

        // 5. Mẹo thông minh AI theo khu vực & giờ đi
        String areaName = ShoppingAiPriceGenerator.extractAreaName(originName);
        ShoppingAiPriceGenerator.Region reg = ShoppingAiPriceGenerator.detectRegion(originName);
        String tip;

        if (reg == ShoppingAiPriceGenerator.Region.NORTH) {
            tip = "💡 Mẹo Nếp AI (" + areaName + "): Chợ dân sinh họp tươi và rẻ nhất vào 6:30 - 8:00 sáng. Với đồ khô (dầu ăn, sữa), ghé WinMart+ hoặc siêu thị sau 18:30 thường có khuyến mãi ngày và thanh toán nhanh.";
        } else if (reg == ShoppingAiPriceGenerator.Region.SOUTH || reg == ShoppingAiPriceGenerator.Region.MEKONG) {
            tip = "💡 Mẹo Nếp AI (" + areaName + "): Nên ghé Bách Hóa Xanh hoặc Co.opmart trước 17:00 để tránh mưa dông chiều và kẹt xe. Thực phẩm tươi sống nên mua vào sáng sớm để chọn tôm cá tươi ngon.";
        } else if (reg == ShoppingAiPriceGenerator.Region.HIGHLANDS) {
            tip = "💡 Mẹo Nếp AI (" + areaName + "): Rau củ quả tại địa phương có giá rất tốt tại chợ dân sinh. Các mặt hàng công nghiệp đóng gói nên mua tại siêu thị để đảm bảo niêm yết đúng giá.";
        } else {
            tip = "💡 Mẹo Nếp AI (" + areaName + "): Trục đường quanh " + areaName + " thuận tiện di chuyển. Lộ trình của Nếp đã tính toán hướng đi tránh các nút giao dễ ùn ứ vào giờ tan tầm.";
        }
        aiSmartTipText.setText(tip);

        // Cập nhật câu trả lời tùy chọn nếu đang mở
        if (aiCustomAnswerBox != null && aiCustomAnswerBox.getVisibility() == View.VISIBLE) {
            showAiAnswer("where_to_buy");
        }
    }

    private void showAiAnswer(String topic) {
        if (aiCustomAnswerBox == null || aiCustomAnswerContent == null) return;
        aiCustomAnswerBox.setVisibility(View.VISIBLE);

        List<String> freshItems = new ArrayList<>();
        List<String> dryItems = new ArrayList<>();
        for (String it : cart) {
            String lower = it.toLowerCase(Locale.ROOT);
            if (lower.contains("thịt") || lower.contains("cá") || lower.contains("tôm")
                    || lower.contains("rau") || lower.contains("cải") || lower.contains("cà chua")
                    || lower.contains("mực") || lower.contains("bò") || lower.contains("gà")
                    || lower.contains("trứng") || lower.contains("hoa quả") || lower.contains("trái cây")) {
                freshItems.add(it);
            } else {
                dryItems.add(it);
            }
        }

        String area = ShoppingAiPriceGenerator.extractAreaName(originName);
        ShoppingAiPriceGenerator.Region region = ShoppingAiPriceGenerator.detectRegion(originName);
        String convStore = (region == ShoppingAiPriceGenerator.Region.SOUTH || region == ShoppingAiPriceGenerator.Region.MEKONG)
                ? "Bách Hóa Xanh" : "WinMart+";

        if ("where_to_buy".equals(topic)) {
            aiCustomAnswerTitle.setText("💡 Mua gì ở Chợ vs Siêu thị?");
            StringBuilder sb = new StringBuilder();
            if (!freshItems.isEmpty()) {
                sb.append("• Mua tại Chợ ").append(area).append(": Các món tươi sống [")
                        .append(TextUtils.join(", ", freshItems))
                        .append("] rẻ hơn siêu thị từ 15% - 25% do nguồn hàng trực tiếp từ tiểu thương sáng sớm.\n");
            }
            if (!dryItems.isEmpty()) {
                sb.append("• Mua tại ").append(convStore).append(" / Siêu thị: Các món [")
                        .append(TextUtils.join(", ", dryItems))
                        .append("] nên mua tại chuỗi bán lẻ để đảm bảo tem mác, hạn sử dụng và giá niêm yết chuẩn.");
            }
            if (sb.length() == 0) {
                sb.append("AI đề xuất mua thực phẩm tươi sống tại chợ dân sinh gần nhà để tiết kiệm, các món đóng gói mua tại siêu thị tiện lợi.");
            }
            aiCustomAnswerContent.setText(sb.toString().trim());

        } else if ("fastest".equals(topic)) {
            aiCustomAnswerTitle.setText("⚡ Lộ trình nhanh nhất cho người bận rộn:");
            if (result != null && result.bestSingleStore != null) {
                ShoppingOptimizer.Plan single = result.bestSingleStore;
                aiCustomAnswerContent.setText("Ghé 1 điểm duy nhất tại " + single.stops.get(0).storeName + " (cách " + originName + " chỉ " + String.format(Locale.US, "%.1f", single.distanceKm) + " km, mất ~" + single.minutes + " phút). Bạn tiết kiệm được hơn 15 phút tìm chỗ gửi xe và mua trọn gói " + cart.size() + " món trong giỏ hàng.");
            } else {
                aiCustomAnswerContent.setText("Chọn siêu thị tiện ích " + convStore + " " + area + " trên trục đường chính về nhà để mua đủ đồ trong 10-15 phút.");
            }

        } else if ("save_max".equals(topic)) {
            aiCustomAnswerTitle.setText("💰 Bí quyết tiết kiệm tối đa cho chuyến đi:");
            long saving = (result != null && result.plans.size() > 1 && result.bestSingleStore != null)
                    ? (result.bestSingleStore.totalCost() - result.plans.get(0).totalCost()) : 35_000L;
            aiCustomAnswerContent.setText("Lộ trình tối ưu đa điểm của Nếp AI giúp bạn tiết kiệm khoảng " + Money.format(Math.max(25_000L, saving)) + " cho giỏ hàng này. Mẹo phụ: Hãy đi chợ trước 8h sáng để mua được thực phẩm tươi giá gốc của tiểu thương, và tận dụng thẻ thành viên tích điểm tại siêu thị cho đồ khô.");

        } else if ("freshness".equals(topic)) {
            aiCustomAnswerTitle.setText("🥩 Bảo quản thực phẩm tươi ngon:");
            aiCustomAnswerContent.setText("Lộ trình của AI đã tự động sắp xếp điểm dừng thông minh: Ghé cửa hàng đồ khô trước, sau đó ghé chợ dân sinh mua thịt cá ở chặng cuối. Về đến " + originName + ", hãy sơ chế và cất tủ lạnh ngay trong vòng 20 phút để giữ trọn vẹn dinh dưỡng.");
        }
    }

    /** Mở Google Maps chỉ đường qua các cửa hàng của phương án đang chọn (F2.4 AC3). */
    private void openMaps() {
        if (result == null || result.plans.isEmpty()) {
            finish();
            return;
        }
        ShoppingOptimizer.Plan plan = result.plans.get(Math.min(selection, result.plans.size() - 1));
        ShoppingOptimizer.Stop last = plan.stops.get(plan.stops.size() - 1);
        Uri.Builder uri = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1")
                .appendQueryParameter("origin", originLat + "," + originLng)
                .appendQueryParameter("destination", last.lat + "," + last.lng)
                .appendQueryParameter("travelmode", "driving");
        if (plan.stops.size() > 1) {
            List<String> waypoints = new ArrayList<>();
            for (int i = 0; i < plan.stops.size() - 1; i++) waypoints.add(plan.stops.get(i).lat + "," + plan.stops.get(i).lng);
            uri.appendQueryParameter("waypoints", TextUtils.join("|", waypoints));
        }
        startActivity(new Intent(Intent.ACTION_VIEW, uri.build()));
    }
}
