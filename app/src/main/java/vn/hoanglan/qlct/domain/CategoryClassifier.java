package vn.hoanglan.qlct.domain;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import vn.hoanglan.qlct.core.TextNormalizer;

/**
 * Gợi ý danh mục cho giao dịch — DESIGN 6.2, REQUIREMENTS F1.4. Bản TypeScript tương ứng:
 * supabase/functions/_shared/categorize.ts (cùng thuật toán, cùng file từ điển category_keywords.json).
 *
 * <p>Thứ tự: luật cửa hàng người dùng tự dạy → luật từ khoá người dùng → từ điển mặc định (cụm dài nhất
 * thắng) → gợi ý AI → danh mục dự phòng. Class Java thuần, không phụ thuộc Android để unit test được.
 */
public class CategoryClassifier {

    /** Danh mục rút gọn mà bộ phân loại cần. */
    public static final class Cat {
        public final String id;
        public final String name;
        public final String type;

        public Cat(String id, String name, String type) {
            this.id = id;
            this.name = name;
            this.type = type;
        }
    }

    /** Luật học từ người dùng — bảng category_rules. pattern đã chuẩn hoá. */
    public static final class Rule {
        public final String matchType;
        public final String pattern;
        public final String categoryId;

        public Rule(String matchType, String pattern, String categoryId) {
            this.matchType = matchType;
            this.pattern = pattern;
            this.categoryId = categoryId;
        }
    }

    public static final class Result {
        public final String categoryId;
        public final String source;

        Result(String categoryId, String source) {
            this.categoryId = categoryId;
            this.source = source;
        }
    }

    /** Danh mục người dùng tự chọn / vừa tạo — không phải gợi ý, nên không sinh luật học. */
    public static Result manual(String categoryId) {
        return new Result(categoryId, "manual");
    }

    /** type → (tên danh mục → từ khoá) */
    private final Map<String, Map<String, List<String>>> dictionary = new LinkedHashMap<>();
    private final Map<String, String> fallback = new LinkedHashMap<>();

    public CategoryClassifier(InputStream keywordsJson) {
        JsonObject root = JsonParser.parseReader(new InputStreamReader(keywordsJson, StandardCharsets.UTF_8)).getAsJsonObject();
        for (String type : new String[]{"expense", "income"}) {
            Map<String, List<String>> byName = new LinkedHashMap<>();
            if (root.has(type)) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject(type).entrySet()) {
                    List<String> words = new ArrayList<>();
                    JsonArray arr = e.getValue().getAsJsonArray();
                    for (JsonElement w : arr) words.add(w.getAsString());
                    byName.put(e.getKey(), words);
                }
            }
            dictionary.put(type, byName);
        }
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("fallback").entrySet()) {
            fallback.put(e.getKey(), e.getValue().getAsString());
        }
    }

    public Result classify(String type, String merchantName, String note, List<String> itemNames, String aiCategoryName,
                           List<Cat> categories, List<Rule> rules) {
        Map<String, Cat> byId = new LinkedHashMap<>();
        Map<String, Cat> byName = new LinkedHashMap<>();
        for (Cat c : categories) {
            if (c.type.equals(type)) {
                byId.put(c.id, c);
                byName.put(c.name, c);
            }
        }

        String merchant = TextNormalizer.normalize(merchantName);
        StringBuilder all = new StringBuilder();
        if (merchantName != null) all.append(merchantName).append(' ');
        if (note != null) all.append(note).append(' ');
        if (itemNames != null) for (String n : itemNames) all.append(n).append(' ');
        String text = TextNormalizer.normalize(all.toString());

        if (!merchant.isEmpty()) {
            for (Rule r : rules) {
                if ("merchant".equals(r.matchType) && r.pattern.equals(merchant) && byId.containsKey(r.categoryId)) {
                    return new Result(r.categoryId, "merchant_rule");
                }
            }
        }

        Rule bestRule = null;
        for (Rule r : rules) {
            if ("keyword".equals(r.matchType) && byId.containsKey(r.categoryId) && TextNormalizer.containsPhrase(text, r.pattern)
                    && (bestRule == null || r.pattern.length() > bestRule.pattern.length())) {
                bestRule = r;
            }
        }
        if (bestRule != null) return new Result(bestRule.categoryId, "keyword_rule");

        Map<String, List<String>> dict = dictionary.get(type);
        if (dict != null && !text.isEmpty()) {
            String bestName = null;
            int bestLength = 0;
            for (Map.Entry<String, List<String>> e : dict.entrySet()) {
                if (!byName.containsKey(e.getKey())) continue;
                for (String word : e.getValue()) {
                    if (word.length() > bestLength && TextNormalizer.containsPhrase(text, word)) {
                        bestName = e.getKey();
                        bestLength = word.length();
                    }
                }
            }
            if (bestName != null) return new Result(byName.get(bestName).id, "dictionary");
        }

        if (aiCategoryName != null && byName.containsKey(aiCategoryName)) {
            return new Result(byName.get(aiCategoryName).id, "ai");
        }

        Cat fb = byName.get(fallback.get(type));
        if (fb == null && !byId.isEmpty()) fb = byId.values().iterator().next();
        return new Result(fb == null ? null : fb.id, "fallback");
    }

    /**
     * Luật cần lưu khi người dùng đổi danh mục so với gợi ý (F1.4 AC2): theo cửa hàng nếu có tên cửa hàng,
     * không thì theo từ có nghĩa đầu tiên của ghi chú.
     *
     * @return null nếu không có gì để học
     */
    public static Rule ruleFromCorrection(String merchantName, String note, String categoryId) {
        String merchant = TextNormalizer.normalize(merchantName);
        if (!merchant.isEmpty()) return new Rule("merchant", merchant, categoryId);
        String text = TextNormalizer.normalize(note);
        if (text.isEmpty()) return null;
        String[] words = text.split(" ");
        // Hai từ đầu ("tra sua", "ca phe") đủ đặc trưng hơn một từ đơn lẻ.
        String pattern = words.length >= 2 ? words[0] + " " + words[1] : words[0];
        return pattern.length() >= 2 ? new Rule("keyword", pattern, categoryId) : null;
    }
}
