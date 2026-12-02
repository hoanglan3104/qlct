package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Anomaly;
import vn.hoanglan.qlct.data.model.Forecast;
import vn.hoanglan.qlct.data.model.Insight;
import vn.hoanglan.qlct.data.remote.Supabase;

/** AI phân tích: nhận xét tháng, dự báo, bất thường, thói quen (F2.1, F2.2, F4.4, F4.5, F5.1b). */
@Singleton
public class InsightRepository {
    private final Supabase supabase;

    /** Kết quả màn "Nhận xét tháng này". */
    public static class MonthlyInsight {
        /** "ok" | "insufficient_data" */
        public String status;
        public boolean cached;
        public Insight insight;
        public int minTransactions;
    }

    @Inject
    public InsightRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    public MonthlyInsight monthly(String ledgerId, LocalDate month) throws ApiException {
        JsonObject body = new JsonObject();
        body.addProperty("ledgerId", ledgerId);
        body.addProperty("month", month.withDayOfMonth(1).toString());
        JsonObject res = supabase.function("monthly-insight", body).getAsJsonObject();
        MonthlyInsight out = new MonthlyInsight();
        out.status = res.get("status").getAsString();
        out.cached = res.has("cached") && res.get("cached").getAsBoolean();
        out.minTransactions = res.has("minTransactions") ? res.get("minTransactions").getAsInt() : 10;
        if (res.has("insight")) out.insight = supabase.gson().fromJson(res.get("insight"), Insight.class);
        return out;
    }

    public List<Forecast> forecast(String ledgerId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        return supabase.rpcList("forecast_next_month", args, Forecast.class);
    }

    public List<vn.hoanglan.qlct.data.model.ForecastMonth> forecastMonths(String ledgerId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        return supabase.rpcList("forecast_months", args, vn.hoanglan.qlct.data.model.ForecastMonth.class);
    }

    public List<vn.hoanglan.qlct.data.model.RhythmRow> weeklyRhythm(String ledgerId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        return supabase.rpcList("weekly_rhythm", args, vn.hoanglan.qlct.data.model.RhythmRow.class);
    }

    public List<Anomaly> anomalies(String ledgerId, LocalDate from, LocalDate to) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        args.addProperty("p_from", from.toString());
        args.addProperty("p_to", to.toString());
        return supabase.rpcList("detect_anomalies", args, Anomaly.class);
    }

    /** JSON từ RPC spending_habits: by_weekday, by_hour, top_places, top_categories. */
    public JsonObject habits(String ledgerId, int months) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        args.addProperty("p_months", months);
        JsonElement el = supabase.rpc("spending_habits", args);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
    }
}
