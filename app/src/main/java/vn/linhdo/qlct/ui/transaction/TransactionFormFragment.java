package vn.linhdo.qlct.ui.transaction;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.bumptech.glide.Glide;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.ui.common.Palette;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.data.model.Extraction;
import vn.linhdo.qlct.data.model.Store;
import vn.linhdo.qlct.data.model.Transaction;
import vn.linhdo.qlct.data.model.TransactionItem;
import vn.linhdo.qlct.databinding.FragmentTransactionFormBinding;
import vn.linhdo.qlct.databinding.ItemLineItemBinding;
import vn.linhdo.qlct.domain.CategoryClassifier;
import vn.linhdo.qlct.ui.common.MoneyInputWatcher;
import vn.linhdo.qlct.ui.common.Ui;

@AndroidEntryPoint
public class TransactionFormFragment extends Fragment {
    private static final String NEW_CATEGORY = "＋ Thêm danh mục mới";

    private FragmentTransactionFormBinding b;
    private final ActivityResultLauncher<String[]> askLocation = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), granted -> {
                if (b != null && !hasLocationPermission()) {
                    b.storeLocation.setChecked(false);
                    Ui.snack(b.getRoot(), "Cần quyền vị trí để ghi vị trí cửa hàng.");
                }
            });
    private TransactionFormViewModel vm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable suggestTask = this::requestSuggestion;

    private String type = Transaction.EXPENSE;
    private LocalDate date = DateUtils.today();
    private Integer hour;
    private Integer minute;
    private String accountLast4;
    private List<Category> categories = new ArrayList<>();
    private String categoryId;
    private boolean categoryPickedByUser;
    private String suggestedCategoryId;
    private boolean amountTypedByUser;
    private boolean filling;
    private CategoryGridAdapter grid;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentTransactionFormBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(TransactionFormViewModel.class);
        Bundle args = requireArguments();
        type = args.getString("type", Transaction.EXPENSE);
        String source = args.getString("source", "manual");
        vm.init(args.getString("transactionId"), args.getString("extractionJson"), args.getString("attachmentId"),
                args.getString("attachmentPath"), source, type);

        MoneyInputWatcher.attach(b.amount);
        setupAmountChips();
        b.amount.addTextChangedListener(new SimpleWatcher(() -> {
            if (!filling) amountTypedByUser = true;
        }));
        setupType();
        setupDateTime();
        setupCategory();
        setupSuggestionTriggers();
        b.addItem.setOnClickListener(v -> addItemRow(null));
        b.save.setOnClickListener(v -> save());

        if ("product_photo".equals(source)) {
            Ui.visible(b.itemsSection, true);
            b.itemsTitle.setText("Sản phẩm (tên và giá — dùng để so sánh giá)");
            b.merchantLayout.setHint("Cửa hàng (để so sánh giá)");
            if (b.itemsContainer.getChildCount() == 0) addItemRow(null);
        }
        if ("receipt".equals(source) || "transfer_slip".equals(source)) Ui.visible(b.aiBanner, true);
        if (args.getString("transactionId") == null && args.getString("extractionJson") == null && state == null) {
            // Giao dịch nhập tay mặc định là "bây giờ" để nằm đầu danh sách trong ngày; xoá được nếu không cần giờ.
            java.time.LocalTime now = java.time.LocalTime.now(DateUtils.VN);
            hour = now.getHour();
            minute = now.getMinute();
            showTime();
        }

        vm.busy().observe(getViewLifecycleOwner(), busy -> {
            Ui.visible(b.progress, busy);
            b.save.setEnabled(!busy);
        });
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
        vm.categoryList().observe(getViewLifecycleOwner(), this::showCategories);
        vm.stores().observe(getViewLifecycleOwner(), stores -> {
            List<String> names = new ArrayList<>();
            for (Store s : stores) names.add(s.name);
            b.merchant.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
        });
        vm.suggestion().observe(getViewLifecycleOwner(), this::applySuggestion);
        vm.photoUrl().observe(getViewLifecycleOwner(), url -> {
            Ui.visible(b.photo, url != null);
            if (url != null) Glide.with(this).load(url).into(b.photo);
        });
        vm.loaded().observe(getViewLifecycleOwner(), this::fillFromTransaction);
        vm.extraction().observe(getViewLifecycleOwner(), this::fillFromExtraction);
        vm.saved().observe(getViewLifecycleOwner(), e -> {
            if (e.take() == null) return;
            if (!vm.isEdit() && !"manual".equals(vm.source())) {
                // Về màn chính đã mở luồng quét (Tổng quan hoặc Giao dịch).
                androidx.navigation.NavController nc = NavHostFragment.findNavController(this);
                if (!nc.popBackStack(R.id.transactionsFragment, false)) nc.popBackStack(R.id.homeFragment, false);
            } else {
                NavHostFragment.findNavController(this).navigateUp();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacks(suggestTask);
        b = null;
    }

    // --- Loại giao dịch ---

    private void setupType() {
        Ui.visible(b.typeContribution, vm.isShared() || Transaction.CONTRIBUTION.equals(type));
        b.typeGroup.check(idForType(type));
        b.typeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            String newType = checkedId == R.id.type_income ? Transaction.INCOME
                    : checkedId == R.id.type_contribution ? Transaction.CONTRIBUTION : Transaction.EXPENSE;
            if (!newType.equals(type)) {
                type = newType;
                categoryId = null;
                categoryPickedByUser = false;
                b.category.setText("", false);
                vm.onTypeChanged(type);
                scheduleSuggestion();
            }
        });
    }

    private static int idForType(String type) {
        if (Transaction.INCOME.equals(type)) return R.id.type_income;
        if (Transaction.CONTRIBUTION.equals(type)) return R.id.type_contribution;
        return R.id.type_expense;
    }

    // --- Ngày giờ ---

    private void setupDateTime() {
        showDate();
        b.date.setOnClickListener(v -> {
            MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                    .setTitleText("Ngày giao dịch")
                    .setSelection(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                    .build();
            picker.addOnPositiveButtonClickListener(ms -> {
                date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate();
                showDate();
            });
            picker.show(getChildFragmentManager(), "date");
        });
        b.time.setOnClickListener(v -> {
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_24H)
                    .setHour(hour != null ? hour : 12)
                    .setMinute(minute != null ? minute : 0)
                    .setTitleText("Giờ giao dịch")
                    .build();
            picker.addOnPositiveButtonClickListener(x -> {
                hour = picker.getHour();
                minute = picker.getMinute();
                showTime();
            });
            picker.show(getChildFragmentManager(), "time");
        });
        b.timeLayout.setEndIconOnClickListener(v -> {
            hour = null;
            minute = null;
            showTime();
        });
    }

    private void showDate() {
        b.date.setText(DateUtils.display(date));
    }

    private void showTime() {
        b.time.setText(hour == null ? "" : String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minute));
    }

    // --- Danh mục + gợi ý (F1.4) ---

    /** "+000" nhân 1000; các chip mức tiền đặt thẳng số tiền. */
    private void setupAmountChips() {
        b.chip000.setOnClickListener(v -> {
            Long cur = MoneyInputWatcher.value(b.amount);
            if (cur == null || cur <= 0) return;
            setAmount(cur * 1000);
        });
        b.chip50k.setOnClickListener(v -> setAmount(50_000));
        b.chip100k.setOnClickListener(v -> setAmount(100_000));
        b.chip200k.setOnClickListener(v -> setAmount(200_000));
    }

    private void setAmount(long amount) {
        amountTypedByUser = true;
        b.amount.setText(Money.group(amount));
        if (b.amount.getText() != null) b.amount.setSelection(b.amount.getText().length());
    }

    private void setupCategory() {
        grid = new CategoryGridAdapter(new CategoryGridAdapter.Listener() {
            @Override
            public void pick(Category c) {
                categoryId = c.id;
                categoryPickedByUser = true;
                b.categoryHint.setText("");
                b.category.setText(c.name, false);
            }

            @Override
            public void more() {
                showAllCategories();
            }
        });
        b.categoryGrid.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(requireContext(), 4));
        b.categoryGrid.setAdapter(grid);
        // Mọi chỗ đổi danh mục đều đặt chữ vào ô dropdown (ẩn) → vẽ lại lưới theo categoryId.
        b.category.addTextChangedListener(new SimpleWatcher(this::renderGrid));
        b.category.setOnItemClickListener((parent, v, position, id) -> {
            if (position == categories.size()) {
                b.category.setText(categoryName(categoryId), false);
                askNewCategory();
                return;
            }
            categoryId = categories.get(position).id;
            categoryPickedByUser = true;
            b.categoryHint.setText("");
        });
    }

    private void renderGrid() {
        if (grid != null) grid.submit(categories, categoryId);
    }

    /** "Khác…": toàn bộ danh mục + thêm danh mục mới. */
    private void showAllCategories() {
        String[] names = new String[categories.size() + 1];
        for (int i = 0; i < categories.size(); i++) names[i] = categories.get(i).name;
        names[categories.size()] = NEW_CATEGORY;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Chọn danh mục")
                .setItems(names, (d, which) -> {
                    if (which == categories.size()) {
                        askNewCategory();
                        return;
                    }
                    categoryId = categories.get(which).id;
                    categoryPickedByUser = true;
                    b.categoryHint.setText("");
                    b.category.setText(categories.get(which).name, false);
                })
                .show();
    }

    private void showCategories(List<Category> list) {
        categories = list;
        renderGrid();
        List<String> names = new ArrayList<>();
        for (Category c : list) names.add(c.name);
        names.add(NEW_CATEGORY);
        b.category.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
        if (categoryId != null) b.category.setText(categoryName(categoryId), false);
        scheduleSuggestion();
    }

    private String categoryName(String id) {
        for (Category c : categories) if (c.id.equals(id)) return c.name;
        return "";
    }

    private void askNewCategory() {
        EditText input = new EditText(requireContext());
        input.setHint("Tên danh mục");
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad / 2, pad, pad / 2);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Danh mục mới")
                .setView(input)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Thêm", (d, w) -> {
                    categoryPickedByUser = true;
                    vm.addCategory(type, input.getText().toString());
                })
                .show();
    }

    private void setupSuggestionTriggers() {
        SimpleWatcher trigger = new SimpleWatcher(this::scheduleSuggestion);
        b.note.addTextChangedListener(trigger);
        b.merchant.addTextChangedListener(trigger);
        b.merchant.addTextChangedListener(new SimpleWatcher(this::updateStoreLocationOption));
        b.storeLocation.setOnCheckedChangeListener((v, checked) -> {
            if (checked && !hasLocationPermission()) {
                askLocation.launch(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION});
            }
        });
    }

    /** Chỉ hỏi ghi vị trí khi là khoản chi ở một cửa hàng chưa có trong danh sách. */
    private void updateStoreLocationOption() {
        if (b == null) return;
        String name = text(b.merchant);
        boolean show = Transaction.EXPENSE.equals(type) && name != null && !vm.isKnownStore(name);
        Ui.visible(b.storeLocation, show);
        if (!show) b.storeLocation.setChecked(false);
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void scheduleSuggestion() {
        handler.removeCallbacks(suggestTask);
        handler.postDelayed(suggestTask, 300);
    }

    private void requestSuggestion() {
        if (b == null || categoryPickedByUser) return;
        List<String> itemNames = new ArrayList<>();
        for (TransactionItem it : readItems()) itemNames.add(it.name);
        vm.suggest(type, text(b.merchant), text(b.note), itemNames, null);
    }

    private void applySuggestion(CategoryClassifier.Result r) {
        if (r == null || r.categoryId == null || b == null) return;
        boolean nothingTyped = text(b.note) == null && text(b.merchant) == null && readItems().isEmpty();
        boolean manual = "manual".equals(r.source);
        if (categoryPickedByUser && !manual) return;
        if (categoryName(r.categoryId).isEmpty() && !manual) return;
        categoryId = r.categoryId;
        if (!manual) suggestedCategoryId = r.categoryId;
        b.category.setText(categoryName(r.categoryId), false);
        b.categoryHint.setText(manual || nothingTyped ? "" : "✦ " + hintFor(r.source));
    }

    private static String hintFor(String source) {
        switch (source) {
            case "merchant_rule":
            case "keyword_rule":
                return "Tự chọn theo lần bạn đã sửa trước đây";
            case "dictionary":
                return "Tự chọn theo ghi chú";
            case "ai":
                return "AI gợi ý từ ảnh";
            default:
                return "Chưa nhận ra — hãy chọn danh mục phù hợp";
        }
    }

    // --- Dòng hàng ---

    private void addItemRow(@Nullable TransactionItem item) {
        Ui.visible(b.itemsSection, true);
        ItemLineItemBinding row = ItemLineItemBinding.inflate(getLayoutInflater(), b.itemsContainer, false);
        MoneyInputWatcher.attach(row.price);
        if (item != null) {
            row.name.setText(item.name);
            row.quantity.setText(item.quantity == Math.floor(item.quantity) ? Long.toString((long) item.quantity) : Double.toString(item.quantity));
            row.price.setText(Money.group(item.unitPrice));
        } else {
            row.quantity.setText("1");
        }
        SimpleWatcher onChange = new SimpleWatcher(this::onItemsChanged);
        row.name.addTextChangedListener(onChange);
        row.quantity.addTextChangedListener(onChange);
        row.price.addTextChangedListener(onChange);
        row.remove.setOnClickListener(v -> {
            b.itemsContainer.removeView(row.getRoot());
            onItemsChanged();
        });
        row.getRoot().setTag(row);
        b.itemsContainer.addView(row.getRoot());
    }

    private void onItemsChanged() {
        if (filling || b == null) return;
        List<TransactionItem> items = readItems();
        long sum = 0;
        for (TransactionItem it : items) sum += it.total();
        // Tổng tiền tự theo danh sách món cho tới khi người dùng tự gõ số tiền.
        if (!amountTypedByUser && sum > 0) {
            filling = true;
            b.amount.setText(Money.group(sum));
            filling = false;
        }
        scheduleSuggestion();
    }

    private List<TransactionItem> readItems() {
        List<TransactionItem> items = new ArrayList<>();
        if (b == null) return items;
        for (int i = 0; i < b.itemsContainer.getChildCount(); i++) {
            ItemLineItemBinding row = (ItemLineItemBinding) b.itemsContainer.getChildAt(i).getTag();
            String name = text(row.name);
            if (name == null) continue;
            double qty;
            try {
                qty = Double.parseDouble(row.quantity.getText().toString().replace(',', '.'));
            } catch (NumberFormatException e) {
                qty = 1;
            }
            Long price = Money.parse(row.price.getText().toString());
            items.add(new TransactionItem(name, qty > 0 ? qty : 1, price == null ? 0 : price));
        }
        return items;
    }

    // --- Đổ dữ liệu vào form ---

    private void fillFromTransaction(Transaction t) {
        if (t == null) return;
        filling = true;
        type = t.type;
        b.typeGroup.check(idForType(t.type));
        Ui.visible(b.typeContribution, vm.isShared() || Transaction.CONTRIBUTION.equals(t.type));
        b.amount.setText(Money.group(t.amount));
        categoryId = t.categoryId;
        categoryPickedByUser = true;
        b.category.setText(t.categoryName(), false);
        date = LocalDate.parse(t.occurredOn);
        showDate();
        if (t.occurredAt != null) {
            String hm = DateUtils.time(t.occurredAt);
            hour = Integer.parseInt(hm.substring(0, 2));
            minute = Integer.parseInt(hm.substring(3, 5));
            showTime();
        }
        b.note.setText(t.note);
        b.merchant.setText(t.merchantName, false);
        setCounterparty(t.counterparty, t.accountLast4);
        b.itemsContainer.removeAllViews();
        if (t.items != null && !t.items.isEmpty()) {
            for (TransactionItem it : t.items) addItemRow(it);
        }
        amountTypedByUser = true;
        filling = false;
    }

    private void fillFromExtraction(Extraction e) {
        if (e == null || e.draft == null) return;
        Extraction.Draft d = e.draft;
        filling = true;
        if (d.amount != null) b.amount.setText(Money.group(d.amount));
        if (d.occurredOn != null) {
            date = LocalDate.parse(d.occurredOn);
            showDate();
        }
        if (d.occurredAt != null) {
            String hm = d.occurredAt.substring(11, 16);
            hour = Integer.parseInt(hm.substring(0, 2));
            minute = Integer.parseInt(hm.substring(3, 5));
            showTime();
        }
        b.note.setText(d.note);
        b.merchant.setText(d.merchantName, false);
        setCounterparty(d.counterparty, d.accountLast4);
        b.itemsContainer.removeAllViews();
        if (d.items != null && !d.items.isEmpty()) {
            for (Extraction.Item it : d.items) addItemRow(new TransactionItem(it.name, it.quantity, it.unitPrice));
        }
        amountTypedByUser = d.amount != null;
        filling = false;

        if (d.suggestedCategoryId != null) {
            categoryId = d.suggestedCategoryId;
            suggestedCategoryId = d.suggestedCategoryId;
            // Server đã chạy đủ chuỗi phân loại (kể cả gợi ý AI) — không để gợi ý cục bộ ghi đè.
            categoryPickedByUser = true;
            b.category.setText(categoryName(categoryId), false);
            b.categoryHint.setText("✦ " + hintFor(e.categorySource == null ? "ai" : e.categorySource));
        }

        // Mức tin cậy (docs/ui-upgrade "Đã trích xuất · Mức tin cậy %"): tỉ lệ trường AI chắc chắn trên các trường đã đọc.
        int pct = confidence(e);
        b.aiBanner.setText("AI đã điền sẵn từ ảnh · mức tin cậy " + pct + "%. "
                + (e.lowConfidence == null || e.lowConfidence.isEmpty()
                ? "Kiểm tra lại rồi bấm Lưu — giao dịch chỉ được lưu khi bạn xác nhận."
                : "Kiểm tra các ô tô vàng rồi bấm Lưu — giao dịch chỉ được lưu khi bạn xác nhận."));

        // Tô vàng trường AI không chắc chắn (F1.2 AC5).
        mark(e, "amount", b.amountLayout);
        mark(e, "occurredOn", b.dateLayout);
        mark(e, "occurredAt", b.timeLayout);
        mark(e, "merchantName", b.merchantLayout);
        mark(e, "counterparty", b.counterpartyLayout);
        mark(e, "note", b.noteLayout);
        if (e.isLowConfidence("items")) b.itemsTitle.setBackgroundResource(R.drawable.bg_warning_field);
        if (e.isLowConfidence("suggestedCategoryId")) {
            b.categoryGrid.setBackgroundResource(R.drawable.bg_warning_field);
            b.categoryHint.setText("AI chưa chắc chắn — hãy kiểm tra lại");
        }
    }

    /** Các trường AI đọc ra; trường nào nằm trong lowConfidence thì trừ điểm. */
    static final String[] READ_FIELDS = {"amount", "occurredOn", "occurredAt", "merchantName", "counterparty", "note", "items", "suggestedCategoryId"};

    static int confidence(Extraction e) {
        int low = 0;
        for (String f : READ_FIELDS) if (e.isLowConfidence(f)) low++;
        return Math.round(100f * (READ_FIELDS.length - low) / READ_FIELDS.length);
    }

    private void mark(Extraction e, String field, TextInputLayout layout) {
        if (!e.isLowConfidence(field)) return;
        layout.setBackgroundResource(R.drawable.bg_warning_field);
        layout.setHelperText("AI chưa chắc chắn — hãy kiểm tra lại");
    }

    private void setCounterparty(String counterparty, String last4) {
        accountLast4 = last4;
        boolean show = counterparty != null || last4 != null;
        Ui.visible(b.counterpartyLayout, show);
        b.counterparty.setText(counterparty);
        Ui.visible(b.account, last4 != null);
        if (last4 != null) b.account.setText("Tài khoản nhận: ••••" + last4 + " (app chỉ lưu 4 số cuối)");
    }

    // --- Lưu ---

    private void save() {
        TransactionFormViewModel.Form f = new TransactionFormViewModel.Form();
        f.type = type;
        f.amount = MoneyInputWatcher.value(b.amount);
        f.categoryId = categoryId;
        f.date = date.toString();
        f.hour = hour;
        f.minute = minute;
        f.note = text(b.note);
        f.merchant = text(b.merchant);
        f.counterparty = b.counterpartyLayout.getVisibility() == View.VISIBLE ? text(b.counterparty) : null;
        f.accountLast4 = accountLast4;
        f.itemsVisible = b.itemsSection.getVisibility() == View.VISIBLE;
        f.items = readItems();
        b.amountLayout.setError(f.amount == null || f.amount <= 0 ? "Nhập số tiền" : null);
        if (f.categoryId == null) {
            b.categoryHint.setText("Chọn danh mục");
            b.categoryHint.setTextColor(Palette.color(requireContext(), R.color.danger));
        } else {
            b.categoryHint.setTextColor(Palette.color(requireContext(), R.color.brand));
        }
        if (b.storeLocation.getVisibility() == View.VISIBLE && b.storeLocation.isChecked() && hasLocationPermission()) {
            saveWithLocation(f);
        } else {
            vm.save(f, suggestedCategoryId);
        }
    }

    @SuppressLint("MissingPermission")
    private void saveWithLocation(TransactionFormViewModel.Form f) {
        b.save.setEnabled(false);
        LocationServices.getFusedLocationProviderClient(requireContext())
                .getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnCompleteListener(task -> {
                    if (b == null) return;
                    b.save.setEnabled(true);
                    if (task.isSuccessful() && task.getResult() != null) {
                        f.storeLat = task.getResult().getLatitude();
                        f.storeLng = task.getResult().getLongitude();
                    } else {
                        Ui.snack(b.getRoot(), "Không lấy được vị trí — cửa hàng được lưu không kèm vị trí.");
                    }
                    vm.save(f, suggestedCategoryId);
                });
    }

    private static String text(android.widget.TextView v) {
        if (v.getText() == null) return null;
        String s = v.getText().toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** TextWatcher chỉ cần afterTextChanged. */
    static final class SimpleWatcher implements TextWatcher {
        private final Runnable onChange;

        SimpleWatcher(Runnable onChange) {
            this.onChange = onChange;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {}

        @Override
        public void afterTextChanged(Editable s) {
            onChange.run();
        }
    }
}
