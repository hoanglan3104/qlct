package vn.hoanglan.qlct.data.remote;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.lang.reflect.Type;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;
import vn.hoanglan.qlct.BuildConfig;
import vn.hoanglan.qlct.core.ApiException;

/**
 * Lớp duy nhất gọi Supabase (DESIGN D11). Mọi hàm chạy đồng bộ — gọi từ thread nền
 * ({@link vn.hoanglan.qlct.core.AppExecutors#io}) — và ném {@link ApiException} đã dịch sang tiếng Việt.
 */
@Singleton
public class Supabase {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final MediaType JPEG = MediaType.get("image/jpeg");

    private final SupabaseService service;
    /** snake_case ↔ camelCase cho bảng và RPC. */
    private final Gson rest;
    /** Giữ nguyên tên field — cho Edge Function (contract camelCase). */
    private final Gson plain;

    @Inject
    public Supabase(SupabaseService service, @Named("rest") Gson rest, @Named("plain") Gson plain) {
        this.service = service;
        this.rest = rest;
        this.plain = plain;
    }

    public Gson gson() {
        return rest;
    }

    // ---------------------------------------------------------------------------------------------
    // PostgREST
    // ---------------------------------------------------------------------------------------------

    public <T> List<T> select(String table, Query query, Class<T> type) throws ApiException {
        JsonElement body = execute(service.select(table, query.toMap()));
        return listOf(body, type);
    }

    public <T> T selectOne(String table, Query query, Class<T> type) throws ApiException {
        List<T> rows = select(table, query.limit(1), type);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public <T> T insert(String table, JsonElement row, Class<T> type) throws ApiException {
        List<T> rows = listOf(execute(service.insert(table, Collections.emptyMap(), "return=representation", json(row))), type);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public <T> List<T> insertMany(String table, JsonArray rows, Class<T> type) throws ApiException {
        return listOf(execute(service.insert(table, Collections.emptyMap(), "return=representation", json(rows))), type);
    }

    /** INSERT … ON CONFLICT (onConflict) DO UPDATE. */
    public <T> T upsert(String table, String onConflict, JsonElement row, Class<T> type) throws ApiException {
        Map<String, String> q = Query.of().onConflict(onConflict).toMap();
        List<T> rows = listOf(execute(service.insert(table, q, "resolution=merge-duplicates,return=representation", json(row))), type);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** @return các dòng đã sửa — rỗng nghĩa là không có dòng nào khớp điều kiện hoặc RLS chặn. */
    public <T> List<T> update(String table, Query filters, JsonObject changes, Class<T> type) throws ApiException {
        return listOf(execute(service.update(table, filters.toMap(), "return=representation", json(changes))), type);
    }

    public void delete(String table, Query filters) throws ApiException {
        execute(service.delete(table, filters.toMap()));
    }

    public JsonElement rpc(String fn, JsonObject args) throws ApiException {
        return execute(service.rpc(fn, json(args == null ? new JsonObject() : args)));
    }

    public <T> List<T> rpcList(String fn, JsonObject args, Class<T> type) throws ApiException {
        return listOf(rpc(fn, args), type);
    }

    public <T> T rpcObject(String fn, JsonObject args, Class<T> type) throws ApiException {
        JsonElement el = rpc(fn, args);
        if (el == null || el.isJsonNull()) return null;
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            return arr.size() == 0 ? null : rest.fromJson(arr.get(0), type);
        }
        return rest.fromJson(el, type);
    }

    // ---------------------------------------------------------------------------------------------
    // Edge Functions
    // ---------------------------------------------------------------------------------------------

    public <T> T function(String name, JsonObject body, Class<T> type) throws ApiException {
        JsonElement el = execute(service.function(name, json(body)));
        return el == null ? null : plain.fromJson(el, type);
    }

    public JsonElement function(String name, JsonObject body) throws ApiException {
        return execute(service.function(name, json(body)));
    }

    // ---------------------------------------------------------------------------------------------
    // Storage
    // ---------------------------------------------------------------------------------------------

    public void upload(String path, byte[] jpeg) throws ApiException {
        execute(service.upload(path, "false", RequestBody.create(jpeg, JPEG)));
    }

    public void removeObject(String path) throws ApiException {
        execute(service.removeObject(path));
    }

    /** URL tạm (mặc định 10 phút) để Glide tải ảnh trong bucket private (NFR-6). */
    public String signedUrl(String path, int expiresInSec) throws ApiException {
        JsonObject body = new JsonObject();
        body.addProperty("expiresIn", expiresInSec);
        JsonElement el = execute(service.sign(path, json(body)));
        String relative = el.getAsJsonObject().get("signedURL").getAsString();
        return RemoteConfig.getSupabaseUrl() + "/storage/v1" + (relative.startsWith("/") ? relative : "/" + relative);
    }

    // ---------------------------------------------------------------------------------------------
    // Auth (AuthRepository dùng)
    // ---------------------------------------------------------------------------------------------

    public JsonObject signUp(JsonObject body) throws ApiException {
        return execute(service.signUp(json(body))).getAsJsonObject();
    }

    public JsonObject token(String grantType, JsonObject body) throws ApiException {
        return execute(service.token(grantType, json(body))).getAsJsonObject();
    }

    public void recoverPassword(String email) throws ApiException {
        recoverPassword(email, "qlct://reset-password");
    }

    public void recoverPassword(String email, String redirectTo) throws ApiException {
        JsonObject body = new JsonObject();
        body.addProperty("email", email);
        execute(service.recoverPassword(redirectTo, json(body)));
    }

    public JsonObject verifyOtp(String email, String token, String type) throws ApiException {
        JsonObject body = new JsonObject();
        if (token != null && (token.length() > 20 || token.startsWith("pkce_"))) {
            body.addProperty("token_hash", token);
        } else {
            if (email != null && !email.isEmpty()) {
                body.addProperty("email", email);
            }
            body.addProperty("token", token);
        }
        body.addProperty("type", type != null ? type : "recovery");
        JsonElement el = execute(service.verifyOtp(json(body)));
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
    }

    public void updateUser(JsonObject body) throws ApiException {
        execute(service.updateUser(json(body)));
    }

    public void logout() {
        try {
            execute(service.logout());
        } catch (ApiException ignored) {
            // đăng xuất cục bộ vẫn tiếp tục dù server lỗi
        }
    }

    // ---------------------------------------------------------------------------------------------

    private RequestBody json(JsonElement element) {
        return RequestBody.create(rest.toJson(element), JSON);
    }

    private <T> List<T> listOf(JsonElement element, Class<T> type) {
        if (element == null || element.isJsonNull()) return Collections.emptyList();
        Type listType = TypeToken.getParameterized(List.class, type).getType();
        if (element.isJsonArray()) return rest.fromJson(element, listType);
        return Collections.singletonList(rest.fromJson(element, type));
    }

    private JsonElement execute(Call<ResponseBody> call) throws ApiException {
        Response<ResponseBody> response;
        try {
            response = call.execute();
        } catch (IOException e) {
            throw ApiException.network();
        }
        try {
            if (!response.isSuccessful()) {
                String error = response.errorBody() != null ? response.errorBody().string() : "";
                throw ErrorMapper.map(response.code(), error);
            }
            ResponseBody body = response.body();
            String text = body != null ? body.string() : "";
            return text.isEmpty() ? null : JsonParser.parseString(text);
        } catch (IOException e) {
            throw ApiException.network();
        }
    }
}
