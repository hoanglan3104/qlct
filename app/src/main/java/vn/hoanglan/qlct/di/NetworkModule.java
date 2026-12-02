package vn.hoanglan.qlct.di;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.concurrent.TimeUnit;

import javax.inject.Named;
import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;
import dagger.hilt.InstallIn;
import dagger.hilt.components.SingletonComponent;
import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import vn.hoanglan.qlct.BuildConfig;
import vn.hoanglan.qlct.data.remote.AuthInterceptor;
import vn.hoanglan.qlct.data.remote.SupabaseService;
import vn.hoanglan.qlct.data.remote.TokenAuthenticator;

@Module
@InstallIn(SingletonComponent.class)
public final class NetworkModule {
    private NetworkModule() {}

    /** Gson cho bảng / RPC: cột snake_case ↔ field camelCase. Giữ null để PATCH xoá được giá trị. */
    @Provides
    @Singleton
    @Named("rest")
    static Gson restGson() {
        return new GsonBuilder()
                .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
                .serializeNulls()
                .create();
    }

    /** Gson cho Edge Function: contract camelCase (DESIGN 5.3). */
    @Provides
    @Singleton
    @Named("plain")
    static Gson plainGson() {
        return new Gson();
    }

    @Provides
    @Singleton
    static OkHttpClient okHttp(AuthInterceptor auth, TokenAuthenticator authenticator) {
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(BuildConfig.DEBUG ? HttpLoggingInterceptor.Level.BASIC : HttpLoggingInterceptor.Level.NONE);
        return new OkHttpClient.Builder()
                .addInterceptor(auth)
                .authenticator(authenticator)
                .addInterceptor(logging)
                .connectTimeout(15, TimeUnit.SECONDS)
                // Đọc ảnh bằng AI có thể mất tới vài chục giây (REQUIREMENTS F1.2 AC7: mục tiêu ≤ 15 s).
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    @Provides
    @Singleton
    static SupabaseService supabaseService(OkHttpClient client) {
        return new Retrofit.Builder()
                .baseUrl(BuildConfig.SUPABASE_URL + "/")
                .client(client)
                .build()
                .create(SupabaseService.class);
    }
}
