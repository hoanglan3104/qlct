package vn.hoanglan.qlct.data.remote;

import android.content.Context;
import android.content.SharedPreferences;

import vn.hoanglan.qlct.BuildConfig;
import vn.hoanglan.qlct.nep.util.GeminiApiClient;

/**
 * Quản lý cấu hình động từ Cloud (Remote Config).
 * Cho phép cập nhật Supabase URL, Anon Key và Gemini API Key từ xa
 * mà không cần phải build lại ứng dụng.
 */
public class RemoteConfig {
    private static final String PREF_NAME = "nep_remote_config";
    private static final String KEY_SUPABASE_URL = "cfg_supabase_url";
    private static final String KEY_SUPABASE_ANON_KEY = "cfg_supabase_anon_key";
    private static final String KEY_GEMINI_API_KEY = "cfg_gemini_api_key";

    private static SharedPreferences prefs;
    private static volatile String dynamicUrl = null;
    private static volatile String dynamicAnonKey = null;

    public static synchronized void init(Context context) {
        if (prefs == null && context != null) {
            prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            dynamicUrl = prefs.getString(KEY_SUPABASE_URL, null);
            dynamicAnonKey = prefs.getString(KEY_SUPABASE_ANON_KEY, null);
            String geminiKey = prefs.getString(KEY_GEMINI_API_KEY, null);
            if (geminiKey != null && !geminiKey.trim().isEmpty()) {
                GeminiApiClient.API_KEY = geminiKey.trim();
            }
        }
    }

    public static String getSupabaseUrl() {
        if (dynamicUrl != null && !dynamicUrl.trim().isEmpty()) {
            return dynamicUrl.trim().replaceAll("/+$", "");
        }
        return BuildConfig.SUPABASE_URL.replaceAll("/+$", "");
    }

    public static String getSupabaseAnonKey() {
        if (dynamicAnonKey != null && !dynamicAnonKey.trim().isEmpty()) {
            return dynamicAnonKey.trim();
        }
        return BuildConfig.SUPABASE_ANON_KEY;
    }

    public static synchronized void saveConfig(Context context, String supabaseUrl, String supabaseAnonKey, String geminiKey) {
        if (context == null) return;
        init(context);
        if (prefs == null) return;

        SharedPreferences.Editor editor = prefs.edit();
        if (supabaseUrl != null && !supabaseUrl.trim().isEmpty()) {
            dynamicUrl = supabaseUrl.trim().replaceAll("/+$", "");
            editor.putString(KEY_SUPABASE_URL, dynamicUrl);
        }
        if (supabaseAnonKey != null && !supabaseAnonKey.trim().isEmpty()) {
            dynamicAnonKey = supabaseAnonKey.trim();
            editor.putString(KEY_SUPABASE_ANON_KEY, dynamicAnonKey);
        }
        if (geminiKey != null && !geminiKey.trim().isEmpty()) {
            editor.putString(KEY_GEMINI_API_KEY, geminiKey.trim());
            GeminiApiClient.API_KEY = geminiKey.trim();
        }
        editor.apply();
    }
}

