package vn.hoanglan.qlct.data.remote;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Dựng tham số lọc kiểu PostgREST: {@code Query.of().eq("ledger_id", id).order("occurred_on.desc")}.
 * Hai điều kiện trên cùng một cột (khoảng ngày) phải gom vào {@link #and(String)} vì query map không lặp khoá.
 */
public final class Query {
    private final LinkedHashMap<String, String> params = new LinkedHashMap<>();

    public static Query of() {
        return new Query();
    }

    public Query select(String columns) {
        params.put("select", columns);
        return this;
    }

    public Query eq(String column, Object value) {
        params.put(column, "eq." + value);
        return this;
    }

    public Query neq(String column, Object value) {
        params.put(column, "neq." + value);
        return this;
    }

    public Query is(String column, String value) {
        params.put(column, "is." + value);
        return this;
    }

    /** {@code not.is.<value>} — ví dụ {@code isNot("deleted_at", "null")} = cột có giá trị. */
    public Query isNot(String column, String value) {
        params.put(column, "not.is." + value);
        return this;
    }

    public Query gt(String column, Object value) {
        params.put(column, "gt." + value);
        return this;
    }

    public Query gte(String column, Object value) {
        params.put(column, "gte." + value);
        return this;
    }

    public Query lte(String column, Object value) {
        params.put(column, "lte." + value);
        return this;
    }

    public Query ilike(String column, String pattern) {
        params.put(column, "ilike." + pattern);
        return this;
    }

    public Query in(String column, Collection<?> values) {
        StringBuilder sb = new StringBuilder("in.(");
        boolean first = true;
        for (Object v : values) {
            if (!first) sb.append(',');
            sb.append(v);
            first = false;
        }
        params.put(column, sb.append(')').toString());
        return this;
    }

    /** {@code and("(occurred_on.gte.2026-11-01,occurred_on.lte.2026-11-30)")} */
    public Query and(String expression) {
        params.put("and", expression);
        return this;
    }

    public Query or(String expression) {
        params.put("or", expression);
        return this;
    }

    public Query order(String order) {
        params.put("order", order);
        return this;
    }

    public Query limit(int limit) {
        params.put("limit", Integer.toString(limit));
        return this;
    }

    public Query offset(int offset) {
        params.put("offset", Integer.toString(offset));
        return this;
    }

    public Query onConflict(String columns) {
        params.put("on_conflict", columns);
        return this;
    }

    public Map<String, String> toMap() {
        return params;
    }
}
