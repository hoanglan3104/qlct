package vn.hoanglan.qlct.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Map;

import vn.hoanglan.qlct.data.remote.Query;

/** Cú pháp lọc PostgREST. "is.not.null" là sai cú pháp (PostgREST trả 400) — phải là "not.is.null". */
public class QueryTest {
    @Test
    public void buildsPostgrestOperators() {
        Map<String, String> q = Query.of().eq("ledger_id", "l1").is("deleted_at", "null").toMap();
        assertEquals("eq.l1", q.get("ledger_id"));
        assertEquals("is.null", q.get("deleted_at"));
        assertEquals("not.is.null", Query.of().isNot("deleted_at", "null").toMap().get("deleted_at"));
        assertEquals("in.(a,b)", Query.of().in("id", Arrays.asList("a", "b")).toMap().get("id"));
        assertEquals("gt.2026-10-20T00:00:00Z", Query.of().gt("expires_at", "2026-10-20T00:00:00Z").toMap().get("expires_at"));
    }
}
