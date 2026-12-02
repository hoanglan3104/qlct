package vn.hoanglan.qlct.nep.data;

import org.json.JSONException;
import org.json.JSONObject;

public final class SharedActivity {
    public final String id;
    public final String title;
    public final String meta;
    public final long amount;

    public SharedActivity(String id, String title, String meta, long amount) {
        this.id = id;
        this.title = title;
        this.meta = meta;
        this.amount = amount;
    }

    public boolean isContribution() {
        return amount > 0;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("id", id);
        json.put("title", title);
        json.put("meta", meta);
        json.put("amount", amount);
        return json;
    }

    public static SharedActivity fromJson(JSONObject json) {
        return new SharedActivity(
                json.optString("id"),
                json.optString("title"),
                json.optString("meta"),
                json.optLong("amount")
        );
    }
}
