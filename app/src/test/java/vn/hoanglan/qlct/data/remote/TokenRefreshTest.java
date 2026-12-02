package vn.hoanglan.qlct.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/** Đường làm mới token khi gặp 401 (DESIGN D11, PLAN P1.9). TokenStore là mock vì cần Context Android. */
public class TokenRefreshTest {
    private MockWebServer server;
    private TokenStore store;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        store = mock(TokenStore.class);
        when(store.accessToken()).thenReturn("old-access");
        when(store.refreshToken()).thenReturn("refresh-1");
        when(store.email()).thenReturn("an@qlct.local");
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    private String base() {
        String url = server.url("/").toString();
        return url.substring(0, url.length() - 1);
    }

    @Test
    public void refreshSavesNewSession() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"access_token\":\"new-access\",\"refresh_token\":\"refresh-2\","
                + "\"expires_at\":1999999999,\"user\":{\"id\":\"u1\",\"email\":\"an@qlct.local\"}}"));
        TokenRefresher refresher = new TokenRefresher(store, base(), "anon");

        assertEquals("new-access", refresher.refresh("old-access"));
        verify(store).save("new-access", "refresh-2", 1999999999L, "u1", "an@qlct.local");

        RecordedRequest req = server.takeRequest();
        assertEquals("/auth/v1/token?grant_type=refresh_token", req.getPath());
        assertEquals("anon", req.getHeader("apikey"));
        assertEquals("{\"refresh_token\":\"refresh-1\"}", req.getBody().readUtf8());
    }

    @Test
    public void expiredRefreshTokenSignsOut() {
        server.enqueue(new MockResponse().setResponseCode(400).setBody("{\"error_code\":\"refresh_token_not_found\"}"));
        TokenRefresher refresher = new TokenRefresher(store, base(), "anon");

        assertNull(refresher.refresh("old-access"));
        verify(store).clear();
    }

    @Test
    public void serverErrorKeepsSession() {
        server.enqueue(new MockResponse().setResponseCode(503));
        TokenRefresher refresher = new TokenRefresher(store, base(), "anon");

        assertNull(refresher.refresh("old-access"));
        verify(store, never()).clear();
    }

    @Test
    public void anotherThreadAlreadyRefreshed() {
        when(store.accessToken()).thenReturn("fresh-from-other-thread");
        when(store.isFresh(anyLong())).thenReturn(true);
        TokenRefresher refresher = new TokenRefresher(store, base(), "anon");

        assertEquals("fresh-from-other-thread", refresher.refresh("old-access"));
        assertEquals(0, server.getRequestCount());
    }

    /** Authenticator: 401 → làm mới → gửi lại đúng một lần với token mới. */
    @Test
    public void authenticatorRetriesOnceWithNewToken() throws Exception {
        TokenRefresher refresher = mock(TokenRefresher.class);
        when(refresher.refresh("old-access")).thenReturn("new-access");
        OkHttpClient client = new OkHttpClient.Builder().authenticator(new TokenAuthenticator(store, refresher)).build();
        server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"code\":\"PGRST301\"}"));
        server.enqueue(new MockResponse().setBody("[]"));

        try (Response res = client.newCall(new Request.Builder().url(server.url("/rest/v1/transactions"))
                .header("Authorization", "Bearer old-access").build()).execute()) {
            assertEquals(200, res.code());
        }
        assertEquals("Bearer old-access", server.takeRequest().getHeader("Authorization"));
        assertEquals("Bearer new-access", server.takeRequest().getHeader("Authorization"));
    }

    @Test
    public void authenticatorGivesUpWhenRefreshFails() throws Exception {
        TokenRefresher refresher = mock(TokenRefresher.class);
        when(refresher.refresh(anyString())).thenReturn(null);
        OkHttpClient client = new OkHttpClient.Builder().authenticator(new TokenAuthenticator(store, refresher)).build();
        server.enqueue(new MockResponse().setResponseCode(401));

        try (Response res = client.newCall(new Request.Builder().url(server.url("/x"))
                .header("Authorization", "Bearer old-access").build()).execute()) {
            assertEquals(401, res.code());
        }
        assertEquals(1, server.getRequestCount());
        verify(refresher).refresh(eq("old-access"));
    }
}
