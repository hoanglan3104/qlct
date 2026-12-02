package vn.hoanglan.qlct.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import vn.hoanglan.qlct.domain.CategoryClassifier.Cat;
import vn.hoanglan.qlct.domain.CategoryClassifier.Result;
import vn.hoanglan.qlct.domain.CategoryClassifier.Rule;

/** Cùng các trường hợp với supabase/functions/_shared/categorize_test.ts — hai bản phải cho cùng kết quả. */
public class CategoryClassifierTest {
    private CategoryClassifier classifier;
    private final List<Cat> cats = Arrays.asList(
            new Cat("an", "Ăn uống", "expense"),
            new Cat("mua", "Mua sắm", "expense"),
            new Cat("di", "Đi lại", "expense"),
            new Cat("sinh", "Sinh hoạt", "expense"),
            new Cat("nha", "Nhà ở", "expense"),
            new Cat("khac", "Khác", "expense"),
            new Cat("luong", "Lương", "income"),
            new Cat("thukhac", "Thu khác", "income"));
    private final List<Rule> noRules = Collections.emptyList();

    @Before
    public void setUp() {
        InputStream json = getClass().getClassLoader().getResourceAsStream("category_keywords.json");
        classifier = new CategoryClassifier(json);
    }

    private Result expense(String note) {
        return classifier.classify("expense", null, note, null, null, cats, noRules);
    }

    @Test
    public void coffeeIsFoodAndDrink() {
        Result r = expense("Cà phê");
        assertEquals("an", r.categoryId);
        assertEquals("dictionary", r.source);
    }

    @Test
    public void longestPhraseWins() {
        assertEquals("an", expense("Nước mía").categoryId);
        assertEquals("sinh", expense("Tiền nước tháng 11").categoryId);
    }

    @Test
    public void matchesWholeWordsOnly() {
        assertEquals("di", expense("Đi Be về nhà").categoryId);
        assertEquals("khac", expense("Mua beo").categoryId);
    }

    @Test
    public void merchantRuleBeatsDictionary() {
        List<Rule> rules = Collections.singletonList(new Rule("merchant", "circle k", "an"));
        Result r = classifier.classify("expense", "Circle K", null, null, null, cats, rules);
        assertEquals("an", r.categoryId);
        assertEquals("merchant_rule", r.source);
    }

    @Test
    public void keywordRuleBeatsDictionary() {
        List<Rule> rules = Collections.singletonList(new Rule("keyword", "tra sua", "mua"));
        assertEquals("keyword_rule", classifier.classify("expense", null, "Trà sữa", null, null, cats, rules).source);
    }

    @Test
    public void usesItemNamesFromReceipt() {
        Result r = classifier.classify("expense", null, null, Arrays.asList("Bánh mì", "Sữa"), null, cats, noRules);
        assertEquals("an", r.categoryId);
    }

    @Test
    public void fallsBackToAiThenDefault() {
        assertEquals("ai", classifier.classify("expense", null, "xyz", null, "Mua sắm", cats, noRules).source);
        assertEquals("khac", expense("xyz").categoryId);
        assertEquals("thukhac", classifier.classify("income", null, "xyz", null, null, cats, noRules).categoryId);
        assertEquals("luong", classifier.classify("income", null, "Lương tháng 11", null, null, cats, noRules).categoryId);
    }

    @Test
    public void learnsFromCorrection() {
        Rule byMerchant = CategoryClassifier.ruleFromCorrection("Circle K Xuân Thủy", "Mì", "an");
        assertEquals("merchant", byMerchant.matchType);
        assertEquals("circle k xuan thuy", byMerchant.pattern);
        Rule byNote = CategoryClassifier.ruleFromCorrection(null, "Trà sữa trân châu", "mua");
        assertEquals("keyword", byNote.matchType);
        assertEquals("tra sua", byNote.pattern);
        assertNull(CategoryClassifier.ruleFromCorrection(null, "  ", "mua"));
    }
}
