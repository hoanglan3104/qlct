package vn.hoanglan.qlct.data.repo;

import android.content.Context;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import vn.hoanglan.qlct.core.ApiException;
import vn.hoanglan.qlct.data.model.Category;
import vn.hoanglan.qlct.data.remote.Query;
import vn.hoanglan.qlct.data.remote.Supabase;
import vn.hoanglan.qlct.data.remote.TokenStore;
import vn.hoanglan.qlct.domain.CategoryClassifier;

/** Danh mục (BR-7), luật phân loại người dùng tự dạy và bộ phân loại (F1.4). */
@Singleton
public class CategoryRepository {
    private final Supabase supabase;
    private final TokenStore tokens;
    private final Context context;
    private final Map<String, List<Category>> cache = new HashMap<>();
    private List<CategoryClassifier.Rule> rules;
    private CategoryClassifier classifier;

    static class RuleRow {
        String matchType;
        String pattern;
        String categoryId;
    }

    @Inject
    public CategoryRepository(Supabase supabase, TokenStore tokens, @ApplicationContext Context context) {
        this.supabase = supabase;
        this.tokens = tokens;
        this.context = context;
    }

    /** Danh mục mặc định + danh mục riêng của sổ, đã sắp xếp. Có cache trong phiên. */
    public synchronized List<Category> categories(String ledgerId) throws ApiException {
        List<Category> cached = cache.get(ledgerId);
        if (cached != null) return cached;
        List<Category> list = supabase.select("categories",
                Query.of().select("*").or("(ledger_id.is.null,ledger_id.eq." + ledgerId + ")").order("sort_order.asc,name.asc"),
                Category.class);
        for (Category c : list) {
            c.name = vn.hoanglan.qlct.nep.util.TextFixer.fixCategory(c.name, c.icon);
        }
        cache.put(ledgerId, list);
        return list;
    }

    public List<Category> categories(String ledgerId, String type) throws ApiException {
        List<Category> out = new ArrayList<>();
        for (Category c : categories(ledgerId)) {
            if (c.type.equals(type)) out.add(c);
        }
        return out;
    }

    public Category byId(String ledgerId, String id) throws ApiException {
        for (Category c : categories(ledgerId)) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    public Category addCategory(String ledgerId, String type, String name) throws ApiException {
        JsonObject row = new JsonObject();
        row.addProperty("ledger_id", ledgerId);
        row.addProperty("type", type);
        row.addProperty("name", name.trim());
        Category created = supabase.insert("categories", row, Category.class);
        synchronized (this) {
            cache.remove(ledgerId);
        }
        return created;
    }

    public synchronized void invalidate() {
        cache.clear();
        rules = null;
    }

    // --- Phân loại (DESIGN 6.2) ---

    public synchronized CategoryClassifier classifier() {
        if (classifier == null) {
            try (InputStream in = context.getAssets().open("category_keywords.json")) {
                classifier = new CategoryClassifier(in);
            } catch (IOException e) {
                throw new IllegalStateException("Thiếu assets/category_keywords.json", e);
            }
        }
        return classifier;
    }

    public synchronized List<CategoryClassifier.Rule> rules() throws ApiException {
        if (rules == null) {
            List<RuleRow> rows = supabase.select("category_rules", Query.of().select("match_type,pattern,category_id"), RuleRow.class);
            rules = new ArrayList<>();
            for (RuleRow r : rows) rules.add(new CategoryClassifier.Rule(r.matchType, r.pattern, r.categoryId));
        }
        return rules;
    }

    /** Gợi ý danh mục — chạy cục bộ, đủ nhanh để gọi mỗi lần người dùng gõ ghi chú. */
    public CategoryClassifier.Result suggest(String ledgerId, String type, String merchant, String note,
                                             List<String> itemNames, String aiCategoryName) throws ApiException {
        List<CategoryClassifier.Cat> cats = new ArrayList<>();
        for (Category c : categories(ledgerId)) cats.add(new CategoryClassifier.Cat(c.id, c.name, c.type));
        return classifier().classify(type, merchant, note, itemNames, aiCategoryName, cats, rules());
    }

    /** Người dùng đổi danh mục khác gợi ý → ghi nhớ cho lần sau (F1.4 AC2). */
    public void learn(String merchant, String note, String categoryId) throws ApiException {
        CategoryClassifier.Rule rule = CategoryClassifier.ruleFromCorrection(merchant, note, categoryId);
        if (rule == null) return;
        JsonObject row = new JsonObject();
        row.addProperty("user_id", tokens.userId());
        row.addProperty("match_type", rule.matchType);
        row.addProperty("pattern", rule.pattern);
        row.addProperty("category_id", categoryId);
        supabase.upsert("category_rules", "user_id,match_type,pattern", row, JsonObject.class);
        synchronized (this) {
            rules = null;
        }
    }
}
