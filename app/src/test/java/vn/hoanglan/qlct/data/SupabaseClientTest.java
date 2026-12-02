package vn.hoanglan.qlct.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.List;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Extraction;
import vn.hoanglan.qlct.data.model.Transaction;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;
import vn.hoanglan.qlct.data.remote.SupabaseService;
import vn.hoanglan.qlct.data.repo.TransactionRepository;

/** Lớp REST tự viết (DESIGN D11) với server giả — PLAN P1.9. */
public class SupabaseClientTest {
    private MockWebServer server;
    private Supabase supabase;

    @Before
    public void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        SupabaseService service = new Retrofit.Builder().baseUrl(server.url("/")).build().create(SupabaseService.class);
        Gson rest = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).serializeNulls().create();
        supabase = new Supabase(service, rest, new Gson());
    }

    @After
    public void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    public void selectMapsSnakeCaseAndBuildsPostgrestQuery() throws Exception {
        server.enqueue(new MockResponse().setBody("[{\"id\":\"t1\",\"ledger_id\":\"l1\",\"type\":\"expense\",\"amount\":35000,"
                + "\"occurred_on\":\"2026-11-24\",\"account_last4\":\"9123\",\"category\":{\"name\":\"Ăn uống\"},\"version\":2}]"));
        List<Transaction> rows = supabase.select("transactions",
                Query.of().select("*").eq("ledger_id", "l1").and("(occurred_on.gte.2026-11-01,occurred_on.lte.2026-11-30)"), Transaction.class);

        assertEquals(1, rows.size());
        Transaction t = rows.get(0);
        assertEquals(35000, t.amount);
        assertEquals("9123", t.accountLast4);
        assertEquals("Ăn uống", t.categoryName());
        assertEquals(2, t.version);

        RecordedRequest req = server.takeRequest();
        assertEquals("GET", req.getMethod());
        assertEquals("eq.l1", req.getRequestUrl().queryParameter("ledger_id"));
        assertEquals("(occurred_on.gte.2026-11-01,occurred_on.lte.2026-11-30)", req.getRequestUrl().queryParameter("and"));
    }

    @Test
    public void updateWithStaleVersionThrowsConflict() throws Exception {
        // PostgREST trả [] khi điều kiện version không khớp (DESIGN D8).
        server.enqueue(new MockResponse().setBody("[]"));
        TransactionRepository repo = new TransactionRepository(supabase);
        Transaction t = new Transaction();
        t.id = "t1";
        t.version = 1;
        t.type = "expense";
        t.amount = 1000;
        t.categoryId = "c1";
        t.occurredOn = "2026-11-24";
        try {
            repo.update(t, null);
            fail("phải ném ConflictException");
        } catch (ApiException.ConflictException expected) {
            RecordedRequest req = server.takeRequest();
            assertEquals("PATCH", req.getMethod());
            assertEquals("eq.1", req.getRequestUrl().queryParameter("version"));
            String body = req.getBody().readUtf8();
            assertTrue("chỉ gửi cột ghi được", !body.contains("created_by") && !body.contains("version"));
            assertTrue("gửi null để xoá giá trị cũ", body.contains("\"note\":null"));
        }
    }

    @Test
    public void mapsPostgresErrorsToVietnamese() {
        server.enqueue(new MockResponse().setResponseCode(403)
                .setBody("{\"code\":\"42501\",\"message\":\"new row violates row-level security policy for table \\\"budgets\\\"\"}"));
        try {
            supabase.select("budgets", Query.of(), JsonObject.class);
            fail();
        } catch (ApiException e) {
            assertEquals("42501", e.code);
            assertEquals("Bạn không có quyền thực hiện thao tác này.", e.getMessage());
        }
    }

    @Test
    public void edgeFunctionUsesCamelCaseContract() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"extractionId\":\"e1\",\"kind\":\"receipt\",\"draft\":{\"amount\":152000,"
                + "\"occurredOn\":\"2026-11-24\",\"merchantName\":\"WinMart\",\"items\":[{\"name\":\"Sữa\",\"quantity\":2,\"unitPrice\":32000}]},"
                + "\"lowConfidence\":[\"occurredAt\"],\"categorySource\":\"dictionary\"}"));
        JsonObject body = new JsonObject();
        body.addProperty("attachmentId", "a1");
        Extraction e = supabase.function("extract-receipt", body, Extraction.class);
        assertEquals(Long.valueOf(152000), e.draft.amount);
        assertEquals(32000, e.draft.items.get(0).unitPrice);
        assertTrue(e.isLowConfidence("occurredAt"));
        assertEquals("/functions/v1/extract-receipt", server.takeRequest().getPath());
    }

    @Test
    public void networkFailureBecomesFriendlyError() throws IOException {
        server.shutdown();
        try {
            supabase.rpc("ledger_balance", new JsonObject());
            fail();
        } catch (ApiException e) {
            assertTrue(e.isNetwork());
            assertTrue(e.getMessage().contains("Không có kết nối mạng"));
        }
    }
}
