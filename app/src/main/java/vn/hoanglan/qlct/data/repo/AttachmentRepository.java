package vn.hoanglan.qlct.data.repo;

import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Attachment;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;

/** Ảnh hóa đơn / bill / sản phẩm trong bucket private "attachments" (F1.2 AC9, F1.3, NFR-6). */
@Singleton
public class AttachmentRepository {
    private static final int SIGNED_URL_SECONDS = 600;
    private final Supabase supabase;
    private final Map<String, CachedUrl> urls = new HashMap<>();

    private static final class CachedUrl {
        final String url;
        final long expiresAt;

        CachedUrl(String url, long expiresAt) {
            this.url = url;
            this.expiresAt = expiresAt;
        }
    }

    @Inject
    public AttachmentRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    /** Ghi bản ghi rồi upload ảnh. Đường dẫn cố định "&lt;ledger&gt;/&lt;id&gt;.jpg" (ràng buộc attachments_path_matches). */
    public Attachment upload(String ledgerId, String kind, byte[] jpeg) throws ApiException {
        String id = UUID.randomUUID().toString();
        String path = ledgerId + "/" + id + ".jpg";
        JsonObject row = new JsonObject();
        row.addProperty("id", id);
        row.addProperty("ledger_id", ledgerId);
        row.addProperty("kind", kind);
        row.addProperty("storage_path", path);
        Attachment attachment = supabase.insert("attachments", row, Attachment.class);
        supabase.upload(path, jpeg);
        return attachment;
    }

    public List<Attachment> forTransaction(String transactionId) throws ApiException {
        return supabase.select("attachments", Query.of().select("*").eq("transaction_id", transactionId).order("created_at.asc"), Attachment.class);
    }

    /** Signed URL có cache, tránh xin URL mới mỗi lần cuộn danh sách. */
    public synchronized String url(String storagePath) throws ApiException {
        CachedUrl cached = urls.get(storagePath);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAt > now + 60_000) return cached.url;
        String url = supabase.signedUrl(storagePath, SIGNED_URL_SECONDS);
        urls.put(storagePath, new CachedUrl(url, now + SIGNED_URL_SECONDS * 1000L));
        return url;
    }
}
