package vn.hoanglan.qlct.nep.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class TransactionsFragment extends Fragment {

    private Repo repo;
    private static final int PAGE = 60;
    private int shownLimit = PAGE;
    private final Runnable refreshListener = this::refresh;

    private TextView spentView;
    private TextView incomeView;
    private TextView countView;
    private TextView txSpentLabel;
    private TextView txIncomeLabel;
    private TextView txCountLabel;
    private EditText searchView;
    private LinearLayout filterRail;
    private LinearLayout listView;
    private View emptyView;

    private View txMonthNav;
    private View txPrevMonthBtn;
    private View txNextMonthBtn;
    private View txMonthSelectBtn;
    private TextView txSelectedMonthText;
    private View txPastMonthBanner;
    private TextView txPastMonthText;
    private View txReturnThisMonthBtn;

    private String activeFilter = "all";
    private String searchTerm = "";

    public TransactionsFragment() {
        super(R.layout.fragment_transactions);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = Repo.get(requireContext());
        spentView = view.findViewById(R.id.txSpent);
        incomeView = view.findViewById(R.id.txIncome);
        countView = view.findViewById(R.id.txCount);
        txSpentLabel = view.findViewById(R.id.txSpentLabel);
        txIncomeLabel = view.findViewById(R.id.txIncomeLabel);
        txCountLabel = view.findViewById(R.id.txCountLabel);
        searchView = view.findViewById(R.id.txSearch);
        filterRail = view.findViewById(R.id.filterRail);
        listView = view.findViewById(R.id.txList);
        emptyView = view.findViewById(R.id.txEmpty);

        txMonthNav = view.findViewById(R.id.txMonthNav);
        txPrevMonthBtn = view.findViewById(R.id.txPrevMonthBtn);
        txNextMonthBtn = view.findViewById(R.id.txNextMonthBtn);
        txMonthSelectBtn = view.findViewById(R.id.txMonthSelectBtn);
        txSelectedMonthText = view.findViewById(R.id.txSelectedMonthText);
        txPastMonthBanner = view.findViewById(R.id.txPastMonthBanner);
        txPastMonthText = view.findViewById(R.id.txPastMonthText);
        txReturnThisMonthBtn = view.findViewById(R.id.txReturnThisMonthBtn);

        if (txPrevMonthBtn != null) {
            txPrevMonthBtn.setOnClickListener(v -> {
                YearMonth ym = YearMonth.of(repo.selectedYear, repo.selectedMonth).minusMonths(1);
                repo.setSelectedMonth(ym.getYear(), ym.getMonthValue());
            });
        }

        if (txNextMonthBtn != null) {
            txNextMonthBtn.setOnClickListener(v -> {
                LocalDate now = vn.hoanglan.qlct.core.DateUtils.today();
                if (repo.selectedYear == now.getYear() && repo.selectedMonth >= now.getMonthValue()) {
                    return;
                }
                YearMonth ym = YearMonth.of(repo.selectedYear, repo.selectedMonth).plusMonths(1);
                repo.setSelectedMonth(ym.getYear(), ym.getMonthValue());
            });
        }

        View.OnClickListener openPicker = v -> showMonthPickerDialog();
        if (txMonthSelectBtn != null) txMonthSelectBtn.setOnClickListener(openPicker);
        if (txSelectedMonthText != null) txSelectedMonthText.setOnClickListener(openPicker);

        if (txReturnThisMonthBtn != null) {
            txReturnThisMonthBtn.setOnClickListener(v -> {
                LocalDate now = vn.hoanglan.qlct.core.DateUtils.today();
                repo.setSelectedMonth(now.getYear(), now.getMonthValue());
            });
        }

        addDeletedLink();

        view.findViewById(R.id.openAddFromTx).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openAddSheet("manual");
            }
        });
        view.findViewById(R.id.clearTxFilter).setOnClickListener(v -> {
            activeFilter = "all";
            searchTerm = "";
            searchView.setText("");
            LocalDate now = vn.hoanglan.qlct.core.DateUtils.today();
            repo.setSelectedMonth(now.getYear(), now.getMonthValue());
            buildFilterRail();
            refresh();
        });

        searchView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchTerm = s.toString().trim().toLowerCase(new Locale("vi", "VN"));
                renderList();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        buildFilterRail();
        refresh();
    }

    @Override
    public void onStart() {
        super.onStart();
        repo.addListener(refreshListener);
    }

    @Override
    public void onStop() {
        super.onStop();
        repo.removeListener(refreshListener);
    }

    public static final String FILTER_ALL = "all";
    public static final String FILTER_PERSONAL = "ledger:personal";
    public static final String FILTER_SHARED = "ledger:shared";

    private void refresh() {
        if (getView() == null) {
            return;
        }
        renderList();
    }

    private void showMonthPickerDialog() {
        if (getContext() == null) return;
        List<Repo.MonthlyCalendarItem> calItems = repo.monthlyCalendarHistory(12);
        if (calItems.isEmpty()) return;

        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View sheet = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_month_picker_sheet, null);
        dialog.setContentView(sheet);

        LinearLayout list = sheet.findViewById(R.id.monthPickerList);
        View closeBtn = sheet.findViewById(R.id.monthPickerClose);
        if (closeBtn != null) {
            closeBtn.setOnClickListener(v -> dialog.dismiss());
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (Repo.MonthlyCalendarItem item : calItems) {
            View calRow = inflater.inflate(R.layout.item_monthly_calendar, list, false);
            TextView calLabel = calRow.findViewById(R.id.monthCalLabel);
            TextView calTxCount = calRow.findViewById(R.id.monthCalTxCount);
            TextView calBalance = calRow.findViewById(R.id.monthCalBalance);
            TextView calDetail = calRow.findViewById(R.id.monthCalDetail);

            boolean isCurrent = (item.year == vn.hoanglan.qlct.core.DateUtils.today().getYear()
                    && item.month == vn.hoanglan.qlct.core.DateUtils.today().getMonthValue());
            calLabel.setText("Tháng " + item.month + "/" + item.year + (isCurrent ? " (Hiện tại)" : ""));
            calTxCount.setText(item.txCount + " giao dịch");
            calBalance.setText((item.balance >= 0 ? "+" : "") + Money.format(item.balance));
            calBalance.setTextColor(ContextCompat.getColor(requireContext(),
                    item.balance >= 0 ? R.color.jade : R.color.chart_expense));
            String changeStr = (item.net >= 0 ? "+" : "") + Money.compact(item.net);
            calDetail.setText("Thay đổi: " + changeStr + " (Thu " + Money.compact(item.income) + " · Chi " + Money.compact(item.expense) + ")");

            if (repo.selectedYear == item.year && repo.selectedMonth == item.month) {
                calRow.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_2));
            }

            calRow.setOnClickListener(v -> {
                repo.setSelectedMonth(item.year, item.month);
                dialog.dismiss();
            });

            list.addView(calRow);
        }

        dialog.show();
    }

    private void buildFilterRail() {
        filterRail.removeAllViews();
        List<String> options = new ArrayList<>();
        options.add(FILTER_ALL);
        options.add(FILTER_PERSONAL);
        options.add(FILTER_SHARED);
        options.addAll(repo.expenseCategories());
        options.add("Thu nhập");

        for (String option : options) {
            MaterialButton chip = new MaterialButton(requireContext(), null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(requireContext(), 40));
            params.setMarginEnd(Ui.dp(requireContext(), 8));
            chip.setLayoutParams(params);

            String label;
            if (FILTER_ALL.equals(option)) {
                label = getString(R.string.filter_all);
            } else if (FILTER_PERSONAL.equals(option)) {
                label = "Sổ cá nhân";
                chip.setIconResource(R.drawable.ic_wallet);
                chip.setIconSize(Ui.dp(requireContext(), 14));
                chip.setIconPadding(Ui.dp(requireContext(), 6));
            } else if (FILTER_SHARED.equals(option)) {
                label = "Quỹ chung";
                chip.setIconResource(R.drawable.ic_users);
                chip.setIconSize(Ui.dp(requireContext(), 14));
                chip.setIconPadding(Ui.dp(requireContext(), 6));
            } else {
                label = option;
            }

            chip.setText(label);
            chip.setTextSize(12.5f);
            chip.setAllCaps(false);
            chip.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.ibm_plex_sans_semibold));
            chip.setInsetTop(0);
            chip.setInsetBottom(0);
            chip.setMinHeight(0);
            chip.setMinimumHeight(0);
            chip.setMinWidth(0);
            chip.setMinimumWidth(0);
            chip.setPadding(Ui.dp(requireContext(), 14), 0, Ui.dp(requireContext(), 14), 0);
            chip.setCornerRadius(Ui.dp(requireContext(), 20));
            chip.setStrokeWidth(Ui.dp(requireContext(), 1));
            chip.setRippleColor(ColorStateList.valueOf(0x1413211D));
            chip.setOnClickListener(v -> {
                activeFilter = option;
                buildFilterRail();
                renderList();
            });
            applyChipState(chip, option.equals(activeFilter));
            filterRail.addView(chip);
        }

        if (FILTER_ALL.equals(activeFilter) && filterRail.getParent() instanceof HorizontalScrollView) {
            HorizontalScrollView scroll = (HorizontalScrollView) filterRail.getParent();
            scroll.post(() -> scroll.fullScroll(View.FOCUS_LEFT));
        }
    }

    private void applyChipState(MaterialButton chip, boolean selected) {
        int jadeInk = ContextCompat.getColor(requireContext(), R.color.ink);
        int lineStrong = ContextCompat.getColor(requireContext(), R.color.line_strong);
        int surface = ContextCompat.getColor(requireContext(), R.color.surface);
        int ink2 = ContextCompat.getColor(requireContext(), R.color.ink_2);
        chip.setBackgroundTintList(ColorStateList.valueOf(selected ? jadeInk : surface));
        chip.setTextColor(selected ? ContextCompat.getColor(requireContext(), R.color.white) : ink2);
        chip.setIconTint(ColorStateList.valueOf(selected ? ContextCompat.getColor(requireContext(), R.color.white) : ink2));
        chip.setStrokeColor(ColorStateList.valueOf(selected ? jadeInk : lineStrong));
    }

    private void renderList() {
        if (getView() == null) {
            return;
        }

        LocalDate today = vn.hoanglan.qlct.core.DateUtils.today();
        boolean isCurrentMonth = (repo.selectedYear == today.getYear() && repo.selectedMonth == today.getMonthValue());

        if (txSelectedMonthText != null) {
            txSelectedMonthText.setText("Tháng " + repo.selectedMonth + "/" + repo.selectedYear + (isCurrentMonth ? " (Hiện tại)" : ""));
        }
        if (txNextMonthBtn != null) {
            txNextMonthBtn.setAlpha(isCurrentMonth ? 0.35f : 1.0f);
        }
        if (txPastMonthBanner != null) {
            txPastMonthBanner.setVisibility(isCurrentMonth ? View.GONE : View.VISIBLE);
        }
        if (txPastMonthText != null) {
            txPastMonthText.setText("⏳ Bạn đang xem giao dịch Tháng " + repo.selectedMonth + "/" + repo.selectedYear);
        }
        if (txSpentLabel != null) txSpentLabel.setText("Chi tiêu T" + repo.selectedMonth);
        if (txIncomeLabel != null) txIncomeLabel.setText("Thu nhập T" + repo.selectedMonth);
        if (txCountLabel != null) txCountLabel.setText("Giao dịch T" + repo.selectedMonth);

        List<Transaction> filtered = new ArrayList<>();
        long currentFilterSpent = 0;
        long currentFilterIncome = 0;
        String monthPrefix = String.format(Locale.US, "%04d-%02d", repo.selectedYear, repo.selectedMonth);

        for (Transaction transaction : repo.sorted()) {
            if (transaction.isContribution() && !repo.isMyPersonalOrContribution(transaction)) {
                continue;
            }
            // Lọc đúng theo tháng được chọn
            if (transaction.date == null || !transaction.date.startsWith(monthPrefix)) {
                continue;
            }

            if (FILTER_PERSONAL.equals(activeFilter)) {
                if (transaction.isShared) {
                    continue;
                }
            } else if (FILTER_SHARED.equals(activeFilter)) {
                if (!transaction.isShared) {
                    continue;
                }
            } else if ("Thu nhập".equals(activeFilter)) {
                if (!transaction.isIncome()) {
                    continue;
                }
            } else if (!FILTER_ALL.equals(activeFilter) && !transaction.category.equals(activeFilter)) {
                continue;
            }
            if (!searchTerm.isEmpty()) {
                String haystack = (transaction.merchant + " " + transaction.category + " " + transaction.note)
                        .toLowerCase(new Locale("vi", "VN"));
                if (!haystack.contains(searchTerm)) {
                    continue;
                }
            }
            filtered.add(transaction);
            if (repo.isMyPersonalOrContribution(transaction)) {
                if (transaction.isExpense()) {
                    currentFilterSpent += transaction.amount;
                } else if (transaction.isIncome()) {
                    currentFilterIncome += transaction.amount;
                }
            }
        }

        spentView.setText(Money.format(currentFilterSpent));
        incomeView.setText(Money.format(currentFilterIncome));
        countView.setText(String.valueOf(filtered.size()));

        listView.removeAllViews();
        emptyView.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        listView.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
        if (filtered.isEmpty()) {
            return;
        }

        // Hiển thị theo đợt (NFR-3): dựng tối đa shownLimit dòng, cuối danh sách có "Xem thêm".
        boolean moreLocal = filtered.size() > shownLimit;
        List<Transaction> visible = moreLocal ? filtered.subList(0, shownLimit) : filtered;
        Map<String, List<Transaction>> groups = new LinkedHashMap<>();
        for (Transaction transaction : visible) {
            groups.computeIfAbsent(transaction.date, key -> new ArrayList<>()).add(transaction);
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        int index = 0;
        for (Map.Entry<String, List<Transaction>> entry : groups.entrySet()) {
            View header = inflater.inflate(R.layout.item_tx_group_header, listView, false);
            LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            headerParams.topMargin = Ui.dp(requireContext(), index == 0 ? 0 : 12);
            header.setLayoutParams(headerParams);
            ((TextView) header.findViewById(R.id.groupTitle)).setText(Dates.groupLabel(entry.getKey()));
            ((TextView) header.findViewById(R.id.groupTotal)).setText(
                    getString(R.string.transaction_count, entry.getValue().size()));
            listView.addView(header);

            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setPadding(0, Ui.dp(requireContext(), 2), 0, Ui.dp(requireContext(), 2));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardParams.topMargin = Ui.dp(requireContext(), 4);
            card.setLayoutParams(cardParams);

            List<Transaction> transactions = entry.getValue();
            for (int i = 0; i < transactions.size(); i++) {
                Transaction transaction = transactions.get(i);
                View row = inflater.inflate(R.layout.item_transaction, card, false);
                Ui.bindTransactionRow(row, transaction);
                row.findViewById(R.id.txDivider).setVisibility(i == transactions.size() - 1 ? View.GONE : View.VISIBLE);
                row.findViewById(R.id.txRow).setOnClickListener(v -> TransactionDetailSheet
                        .newInstance(transaction.id)
                        .show(getParentFragmentManager(), "transaction-detail"));
                row.findViewById(R.id.txRow).setOnLongClickListener(v -> {
                    showTransactionOptions(transaction);
                    return true;
                });
                card.addView(row);
            }
            listView.addView(card);
            index++;
        }
        if (moreLocal || repo.hasMoreTransactions()) {
            MaterialButton more = new MaterialButton(
                    requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            more.setText(R.string.load_more);
            more.setAllCaps(false);
            more.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink));
            more.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.line_strong)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 48));
            lp.topMargin = Ui.dp(requireContext(), 12);
            more.setOnClickListener(v -> {
                if (moreLocal) {
                    shownLimit += PAGE;
                    renderList();
                } else {
                    shownLimit += PAGE;
                    repo.loadMoreTransactions();
                }
            });
            listView.addView(more, lp);
        }
    }

    /** Lối vào "Giao dịch đã xoá" dưới danh sách (cả khi danh sách rỗng). */
    private void addDeletedLink() {
        if (!(listView.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) listView.getParent();
        TextView link = new TextView(requireContext());
        link.setText(R.string.deleted_open);
        link.setGravity(android.view.Gravity.CENTER);
        link.setMinHeight(Ui.dp(requireContext(), 48));
        link.setTextColor(ContextCompat.getColor(requireContext(), R.color.muted));
        link.setTextSize(12.5f);
        android.util.TypedValue ripple = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        link.setBackgroundResource(ripple.resourceId);
        link.setOnClickListener(v -> new DeletedSheet().show(getParentFragmentManager(), "deleted"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(requireContext(), 8);
        parent.addView(link, parent.indexOfChild(listView) + 1, lp);
    }
    private void showTransactionOptions(Transaction transaction) {
        if (getContext() == null || transaction == null) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle(transaction.merchant)
                .setItems(new CharSequence[]{"✏️ Sửa giao dịch", "🗑️ Xóa giao dịch"}, (dialog, which) -> {
                    if (which == 0) {
                        EditTransactionSheet.newInstance(transaction.id).show(getParentFragmentManager(), "edit-transaction");
                    } else if (which == 1) {
                        confirmDeleteTransaction(transaction);
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void confirmDeleteTransaction(Transaction transaction) {
        if (getContext() == null || transaction == null) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle("Xóa giao dịch")
                .setMessage("Bạn có chắc chắn muốn xóa giao dịch \"" + transaction.merchant + "\" (" + Money.format(transaction.amount) + ")?")
                .setPositiveButton("Xóa", (dialog, which) -> {
                    repo.deleteTransaction(transaction.id);
                    if (getActivity() instanceof MainActivity) {
                        MainActivity main = (MainActivity) getActivity();
                        main.showToast(getString(R.string.toast_deleted), getString(R.string.action_undo), () -> {
                            repo.restoreTransaction(transaction.id);
                            main.showToast(getString(R.string.toast_restored));
                        });
                    }
                })
                .setNegativeButton("Hủy", null)
                .show();
    }
}
