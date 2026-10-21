package vn.linhdo.qlct.nep.ui;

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

import com.google.android.material.button.MaterialButton;
import vn.linhdo.qlct.nep.MainActivity;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.nep.data.CategoryInfo;
import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.data.Transaction;
import vn.linhdo.qlct.nep.util.Dates;
import vn.linhdo.qlct.nep.util.Money;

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
    private EditText searchView;
    private LinearLayout filterRail;
    private LinearLayout listView;
    private View emptyView;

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
        searchView = view.findViewById(R.id.txSearch);
        filterRail = view.findViewById(R.id.filterRail);
        listView = view.findViewById(R.id.txList);
        emptyView = view.findViewById(R.id.txEmpty);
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
        List<Transaction> filtered = new ArrayList<>();
        long currentFilterSpent = 0;
        long currentFilterIncome = 0;
        String curMonth = Dates.currentMonth();

        for (Transaction transaction : repo.sorted()) {
            if (FILTER_PERSONAL.equals(activeFilter)) {
                if (transaction.isShared) {
                    continue;
                }
            } else if (FILTER_SHARED.equals(activeFilter)) {
                if (!transaction.isShared) {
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
            if (transaction.date != null && transaction.date.startsWith(curMonth)) {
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

        // Hiển thị theo đợt (NFR-3): dựng tối đa `shownLimit` dòng, cuối danh sách có "Xem thêm".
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
                card.addView(row);
            }
            listView.addView(card);
            index++;
        }
        if (moreLocal || repo.hasMoreTransactions()) {
            com.google.android.material.button.MaterialButton more = new com.google.android.material.button.MaterialButton(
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
}
