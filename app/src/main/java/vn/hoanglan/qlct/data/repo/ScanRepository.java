package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonObject;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Extraction;
import vn.hoanglan.qlct.data.remote.Supabase;

/** Gọi Edge Function extract-receipt (DESIGN 5.3, 6.1). Không lưu giao dịch — chỉ trả bản nháp (BR-3). */
@Singleton
public class ScanRepository {
    private final Supabase supabase;

    @Inject
    public ScanRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    /**
     * @param kindHint "receipt" | "transfer_slip" | null (để AI tự nhận)
     * @throws ApiException code "consent_required" (403), "unreadable" (422), "ai_quota" (429)…
     */
    public Extraction extract(String attachmentId, String kindHint) throws ApiException {
        JsonObject body = new JsonObject();
        body.addProperty("attachmentId", attachmentId);
        if (kindHint != null) body.addProperty("kindHint", kindHint);
        return supabase.function("extract-receipt", body, Extraction.class);
    }
}
