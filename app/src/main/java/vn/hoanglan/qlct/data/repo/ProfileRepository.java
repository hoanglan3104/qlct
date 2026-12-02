package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.time.Instant;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Profile;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;
import vn.hoanglan.qlct.data.remote.TokenStore;

/** Hồ sơ: tên hiển thị, đồng ý gửi ảnh cho AI (F1.2 AC2), cài đặt thông báo (F5.2 AC3). */
@Singleton
public class ProfileRepository {
    private final Supabase supabase;
    private final TokenStore tokens;
    private volatile Profile cached;

    @Inject
    public ProfileRepository(Supabase supabase, TokenStore tokens) {
        this.supabase = supabase;
        this.tokens = tokens;
    }

    public Profile me(boolean forceRefresh) throws ApiException {
        Profile p = cached;
        if (p != null && !forceRefresh && tokens.userId() != null && tokens.userId().equals(p.id)) return p;
        p = supabase.selectOne("profiles", Query.of().select("*").eq("id", tokens.userId()), Profile.class);
        cached = p;
        return p;
    }

    public boolean hasAiConsent() throws ApiException {
        Profile p = me(false);
        return p != null && p.aiConsentAt != null;
    }

    public void setAiConsent(boolean consent) throws ApiException {
        JsonObject changes = new JsonObject();
        if (consent) changes.addProperty("ai_consent_at", Instant.now().toString());
        else changes.add("ai_consent_at", JsonNull.INSTANCE);
        update(changes);
    }

    public void updateName(String name) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("display_name", name.trim());
        update(changes);
    }

    public void setBudgetAlertPct(int pct) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("budget_alert_pct", pct);
        update(changes);
    }

    /** Email nhận thông báo; rỗng = dùng email đăng nhập. */
    public void setNotifyEmail(String email) throws ApiException {
        JsonObject changes = new JsonObject();
        String v = email == null ? "" : email.trim();
        if (v.isEmpty()) changes.add("notify_email", com.google.gson.JsonNull.INSTANCE);
        else changes.addProperty("notify_email", v);
        update(changes);
    }

    public void updatePrefLong(String key, long value) throws ApiException {
        Profile p = me(false);
        JsonObject prefs = p != null && p.notifyPrefs != null ? p.notifyPrefs.deepCopy() : new JsonObject();
        prefs.addProperty(key, value);
        JsonObject changes = new JsonObject();
        changes.add("notify_prefs", prefs);
        update(changes);
    }

    public void updatePref(String key, boolean enabled) throws ApiException {
        Profile p = me(false);
        JsonObject prefs = p != null && p.notifyPrefs != null ? p.notifyPrefs.deepCopy() : new JsonObject();
        prefs.addProperty(key, enabled);
        JsonObject changes = new JsonObject();
        changes.add("notify_prefs", prefs);
        update(changes);
    }

    private void update(JsonObject changes) throws ApiException {
        java.util.List<Profile> rows = supabase.update("profiles", Query.of().eq("id", tokens.userId()), changes, Profile.class);
        if (!rows.isEmpty()) cached = rows.get(0);
    }
}
