package vn.hoanglan.qlct.data.remote;

import java.util.Map;

import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.HTTP;
import retrofit2.http.Header;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;
import retrofit2.http.QueryMap;

/**
 * Các endpoint HTTP của Supabase mà app dùng (DESIGN D11). Trả ResponseBody thô để {@link Supabase}
 * tự đọc lỗi theo từng dịch vụ (PostgREST, Auth, Storage, Edge Functions trả lỗi mỗi nơi một dạng).
 */
public interface SupabaseService {
    // --- Auth ---
    @POST("auth/v1/signup")
    Call<ResponseBody> signUp(@Body RequestBody body);

    @POST("auth/v1/token")
    Call<ResponseBody> token(@Query("grant_type") String grantType, @Body RequestBody body);

    @POST("auth/v1/logout")
    Call<ResponseBody> logout();

    @POST("auth/v1/recover")
    Call<ResponseBody> recoverPassword(@Query("redirect_to") String redirectTo, @Body RequestBody body);

    @POST("auth/v1/verify")
    Call<ResponseBody> verifyOtp(@Body RequestBody body);

    @PUT("auth/v1/user")
    Call<ResponseBody> updateUser(@Body RequestBody body);

    // --- PostgREST ---
    @GET("rest/v1/{table}")
    Call<ResponseBody> select(@Path("table") String table, @QueryMap Map<String, String> query);

    @POST("rest/v1/{table}")
    Call<ResponseBody> insert(@Path("table") String table, @QueryMap Map<String, String> query,
                              @Header("Prefer") String prefer, @Body RequestBody body);

    @PATCH("rest/v1/{table}")
    Call<ResponseBody> update(@Path("table") String table, @QueryMap Map<String, String> filters,
                              @Header("Prefer") String prefer, @Body RequestBody body);

    @DELETE("rest/v1/{table}")
    Call<ResponseBody> delete(@Path("table") String table, @QueryMap Map<String, String> filters);

    @POST("rest/v1/rpc/{fn}")
    Call<ResponseBody> rpc(@Path("fn") String fn, @Body RequestBody args);

    // --- Edge Functions ---
    @POST("functions/v1/{fn}")
    Call<ResponseBody> function(@Path("fn") String fn, @Body RequestBody body);

    // --- Storage (bucket private "attachments") ---
    @POST("storage/v1/object/attachments/{path}")
    Call<ResponseBody> upload(@Path(value = "path", encoded = true) String path, @Header("x-upsert") String upsert,
                              @Body RequestBody body);

    @POST("storage/v1/object/sign/attachments/{path}")
    Call<ResponseBody> sign(@Path(value = "path", encoded = true) String path, @Body RequestBody body);

    @HTTP(method = "DELETE", path = "storage/v1/object/attachments/{path}")
    Call<ResponseBody> removeObject(@Path(value = "path", encoded = true) String path);
}
