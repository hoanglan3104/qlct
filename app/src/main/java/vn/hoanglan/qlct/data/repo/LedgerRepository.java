package vn.hoanglan.qlct.data.repo;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Balance;
import vn.hoanglan.qlct.data.model.Invite;
import vn.hoanglan.qlct.data.model.Ledger;
import vn.hoanglan.qlct.data.model.MemberSummary;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;
import vn.hoanglan.qlct.data.remote.TokenStore;

/**
 * Sổ cá nhân và quỹ chung (DESIGN D4), cùng sổ đang được chọn để xem. Mọi màn hình quan sát
 * {@link #current()} để biết đang hiển thị dữ liệu của sổ nào.
 */
@Singleton
public class LedgerRepository {
    private static final String KEY_CURRENT = "current_ledger_id";

    private final Supabase supabase;
    private final TokenStore tokens;
    private final SharedPreferences prefs;
    private final MutableLiveData<List<Ledger>> ledgers = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Ledger> current = new MutableLiveData<>();

    /** Dòng ledger_members của chính người dùng. */
    static class MemberRow {
        String ledgerId;
        String role;
    }

    @Inject
    public LedgerRepository(Supabase supabase, TokenStore tokens, @ApplicationContext Context context) {
        this.supabase = supabase;
        this.tokens = tokens;
        this.prefs = context.getSharedPreferences("app_state", Context.MODE_PRIVATE);
    }

    public LiveData<List<Ledger>> ledgers() {
        return ledgers;
    }

    public LiveData<Ledger> current() {
        return current;
    }

    public Ledger currentValue() {
        return current.getValue();
    }

    /** Tải danh sách sổ người dùng là thành viên và khôi phục sổ đang chọn. */
    public List<Ledger> refresh() throws ApiException {
        List<Ledger> list = supabase.select("ledgers", Query.of().select("*").order("kind.asc,created_at.asc"), Ledger.class);
        List<MemberRow> mine = supabase.select("ledger_members",
                Query.of().select("ledger_id,role").eq("user_id", tokens.userId()).is("left_at", "null"), MemberRow.class);
        Map<String, String> roles = new HashMap<>();
        for (MemberRow m : mine) roles.put(m.ledgerId, m.role);

        List<Ledger> visible = new ArrayList<>();
        for (Ledger l : list) {
            l.name = vn.hoanglan.qlct.nep.util.TextFixer.fixText(l.name);
            l.myRole = roles.get(l.id);
            if (l.myRole != null) visible.add(l);
        }
        ledgers.postValue(visible);

        String savedId = prefs.getString(KEY_CURRENT, null);
        Ledger selected = null;
        for (Ledger l : visible) {
            if (l.id.equals(savedId)) selected = l;
        }
        if (selected == null) {
            for (Ledger l : visible) {
                if (!l.isShared()) selected = l;
            }
        }
        if (selected == null && !visible.isEmpty()) selected = visible.get(0);
        current.postValue(selected);
        return visible;
    }

    public void select(Ledger ledger) {
        prefs.edit().putString(KEY_CURRENT, ledger.id).apply();
        current.postValue(ledger);
    }

    public void clearSelection() {
        prefs.edit().remove(KEY_CURRENT).apply();
        current.postValue(null);
        ledgers.postValue(new ArrayList<>());
    }

    // --- Quỹ chung (F3.1, F3.4) ---

    public Ledger createShared(String name, String description) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_name", name);
        args.addProperty("p_description", description);
        Ledger created = supabase.rpcObject("create_shared_ledger", args, Ledger.class);
        created.myRole = "owner";
        refresh();
        select(created);
        return created;
    }

    public void rename(String ledgerId, String name, String description) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("name", name);
        changes.addProperty("description", description);
        supabase.update("ledgers", Query.of().eq("id", ledgerId), changes, Ledger.class);
        refresh();
    }

    /** Chủ quỹ đặt / bỏ mục tiêu tháng (null = bỏ); RLS chặn thành viên khác. */
    public void setMonthlyGoal(String ledgerId, Long goal) throws ApiException {
        JsonObject changes = new JsonObject();
        if (goal == null) changes.add("monthly_goal", com.google.gson.JsonNull.INSTANCE);
        else changes.addProperty("monthly_goal", goal);
        if (supabase.update("ledgers", Query.of().eq("id", ledgerId), changes, Ledger.class).isEmpty()) {
            throw new ApiException(403, "42501", "Chỉ chủ quỹ đặt được mục tiêu.");
        }
        refresh();
    }

    /** Chủ quỹ bật / tắt duyệt chi: khoản chi của thành viên từ {@code threshold} trở lên cần duyệt; null = tắt. */
    public void setApprovalThreshold(String ledgerId, Long threshold) throws ApiException {
        JsonObject changes = new JsonObject();
        if (threshold == null) changes.add("approval_threshold", com.google.gson.JsonNull.INSTANCE);
        else changes.addProperty("approval_threshold", threshold);
        ownerUpdate(ledgerId, changes);
    }

    /** Chủ quỹ cho / không cho thành viên tạo mã mời. */
    public void setMembersCanInvite(String ledgerId, boolean allowed) throws ApiException {
        JsonObject changes = new JsonObject();
        changes.addProperty("members_can_invite", allowed);
        ownerUpdate(ledgerId, changes);
    }

    private void ownerUpdate(String ledgerId, JsonObject changes) throws ApiException {
        if (supabase.update("ledgers", Query.of().eq("id", ledgerId), changes, Ledger.class).isEmpty()) {
            throw new ApiException(403, "42501", "Chỉ chủ quỹ đổi được cài đặt này.");
        }
        refresh();
    }

    public void deleteShared(String ledgerId) throws ApiException {
        supabase.delete("ledgers", Query.of().eq("id", ledgerId).eq("kind", "shared"));
        prefs.edit().remove(KEY_CURRENT).apply();
        refresh();
    }

    public Invite createInvite(String ledgerId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        return supabase.rpcObject("create_invite", args, Invite.class);
    }

    /** Mã mời còn hiệu lực của quỹ (chỉ chủ quỹ đọc được — RLS ledger_invites_select). */
    public List<Invite> activeInvites(String ledgerId) throws ApiException {
        return supabase.select("ledger_invites", Query.of().select("*").eq("ledger_id", ledgerId).is("revoked_at", "null")
                .gt("expires_at", java.time.Instant.now().toString()).order("created_at.desc"), Invite.class);
    }

    /** Huỷ mã mời trước hạn (F3.1 AC3). */
    public void revokeInvite(String code) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_code", code);
        supabase.rpc("revoke_invite", args);
    }

    /** @return id quỹ vừa tham gia */
    public String acceptInvite(String code) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_code", code.trim().toUpperCase());
        JsonElement id = supabase.rpc("accept_invite", args);
        String ledgerId = id.getAsString();
        for (Ledger l : refresh()) {
            if (l.id.equals(ledgerId)) select(l);
        }
        return ledgerId;
    }

    public void leave(String ledgerId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        supabase.rpc("leave_ledger", args);
        prefs.edit().remove(KEY_CURRENT).apply();
        refresh();
    }

    public void removeMember(String ledgerId, String userId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        args.addProperty("p_user", userId);
        supabase.rpc("remove_member", args);
    }

    public void setRole(String ledgerId, String userId, String role) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        args.addProperty("p_user", userId);
        args.addProperty("p_role", role);
        supabase.rpc("set_member_role", args);
    }

    public List<MemberSummary> memberSummary(String ledgerId, LocalDate from, LocalDate to) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        args.addProperty("p_from", from.toString());
        args.addProperty("p_to", to.toString());
        return supabase.rpcList("member_summary", args, MemberSummary.class);
    }

    public Balance balance(String ledgerId) throws ApiException {
        JsonObject args = new JsonObject();
        args.addProperty("p_ledger", ledgerId);
        Balance b = supabase.rpcObject("ledger_balance", args, Balance.class);
        return b != null ? b : new Balance();
    }
}
