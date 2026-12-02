package vn.hoanglan.qlct.data.repo;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.JsonObject;

import java.time.Instant;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.NotificationItem;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;

/** Danh sách thông báo trong app và token push của thiết bị (F5.2, DESIGN D9). */
@Singleton
public class NotificationRepository {
    private final Supabase supabase;
    private final MutableLiveData<Integer> unread = new MutableLiveData<>(0);

    @Inject
    public NotificationRepository(Supabase supabase) {
        this.supabase = supabase;
    }

    public LiveData<Integer> unreadCount() {
        return unread;
    }

    public List<NotificationItem> list() throws ApiException {
        List<NotificationItem> items = supabase.select("notifications",
                Query.of().select("*").order("created_at.desc").limit(100), NotificationItem.class);
        int count = 0;
        for (NotificationItem n : items) if (!n.isRead()) count++;
        unread.postValue(count);
        return items;
    }

    /** Đếm thông báo chưa đọc; trả luôn số đếm vì LiveData cập nhật bất đồng bộ. */
    public int refreshUnread() throws ApiException {
        List<NotificationItem> items = supabase.select("notifications",
                Query.of().select("id").is("read_at", "null").limit(100), NotificationItem.class);
        unread.postValue(items.size());
        return items.size();
    }

    public void markRead(String id) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("read_at", Instant.now().toString());
        supabase.update("notifications", Query.of().eq("id", id).is("read_at", "null"), changes, NotificationItem.class);
    }

    public void markAllRead() throws ApiException {
        supabase.rpc("mark_all_notifications_read", new JsonObject());
        unread.postValue(0);
    }

    public void registerToken(String token) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_token", token);
        supabase.rpc("register_device_token", args);
    }

    public void unregisterToken(String token) {
        try {
            supabase.delete("device_tokens", Query.of().eq("token", token));
        } catch (ApiException ignored) {
            // đăng xuất vẫn tiếp tục
        }
    }
}
