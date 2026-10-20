package vn.linhdo.qlct.data.model;

/** Hồ sơ người dùng — bảng profiles. */
public class Profile {
    public String id;
    public String displayName;
    public String email;
    public String aiConsentAt;
    public com.google.gson.JsonObject notifyPrefs;
    /** Ngưỡng "sắp chạm ngân sách" của riêng người dùng, 50–95% (UI-UPGRADE-PLAN U5.5). */
    public Integer budgetAlertPct;

    public boolean pref(String key) {
        return notifyPrefs == null || !notifyPrefs.has(key) || notifyPrefs.get(key).getAsBoolean();
    }
}
