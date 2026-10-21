package vn.linhdo.qlct.nep.ui;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import vn.linhdo.qlct.nep.MainActivity;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.nep.data.CategoryInfo;
import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.data.Transaction;
import vn.linhdo.qlct.nep.ui.charts.DonutChartView;
import vn.linhdo.qlct.nep.util.Money;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private Repo repo;
    private final Runnable refreshListener = this::refresh;

    private TextView balanceValue;
    private TextView incomeValue;
    private TextView expenseValue;
    private TextView budgetRemaining;
    private TextView budgetSpent;
    private TextView budgetPercent;
    private TextView safeToday;
    private ProgressBar budgetProgress;
    private DonutChartView donut;
    private TextView donutTotal;
    private LinearLayout legend;
    private TextView insightTitle;
    private TextView insightBody;
    private LinearLayout recentList;
    private TextView sharedBalance;
    private TextView sharedCaption;
    private TextView sharedPct;
    private ProgressBar sharedProgress;
    private TextView balanceLabel;
    private TextView budgetKicker;
    private TextView monthKicker;
    private TextView syncLabel;
    private TextView avatar1;
    private TextView avatar2;

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return super.onCreateView(inflater, container, savedInstanceState);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = Repo.get(requireContext());

        balanceValue = view.findViewById(R.id.balanceValue);
        incomeValue = view.findViewById(R.id.heroIncome);
        expenseValue = view.findViewById(R.id.heroExpense);
        budgetRemaining = view.findViewById(R.id.budgetRemaining);
        budgetSpent = view.findViewById(R.id.budgetSpent);
        budgetPercent = view.findViewById(R.id.budgetPercent);
        safeToday = view.findViewById(R.id.safeToday);
        budgetProgress = view.findViewById(R.id.budgetProgress);
        donut = view.findViewById(R.id.homeDonut);
        donutTotal = view.findViewById(R.id.homeDonutTotal);
        legend = view.findViewById(R.id.homeLegend);
        insightTitle = view.findViewById(R.id.homeInsightTitle);
        insightBody = view.findViewById(R.id.homeInsightBody);
        recentList = view.findViewById(R.id.homeRecentList);
        sharedBalance = view.findViewById(R.id.homeSharedBalance);
        sharedCaption = view.findViewById(R.id.homeSharedCaption);
        sharedPct = view.findViewById(R.id.homeSharedPct);
        sharedProgress = view.findViewById(R.id.homeSharedProgress);
        balanceLabel = view.findViewById(R.id.homeBalanceLabel);
        budgetKicker = view.findViewById(R.id.homeBudgetKicker);
        monthKicker = view.findViewById(R.id.homeMonthKicker);
        syncLabel = view.findViewById(R.id.homeSyncLabel);
        avatar1 = view.findViewById(R.id.homeAvatar1);
        avatar2 = view.findViewById(R.id.homeAvatar2);

        view.findViewById(R.id.heroAddButton).setOnClickListener(v -> addSheet("manual"));
        view.findViewById(R.id.quickManual).setOnClickListener(v -> addSheet("manual"));
        view.findViewById(R.id.quickReceipt).setOnClickListener(v -> addSheet("receipt"));
        view.findViewById(R.id.quickProduct).setOnClickListener(v -> addSheet("product"));
        view.findViewById(R.id.heroReportsButton).setOnClickListener(v -> openTab(MainActivity.TAB_REPORTS));
        view.findViewById(R.id.homeReportsLink).setOnClickListener(v -> openTab(MainActivity.TAB_REPORTS));
        view.findViewById(R.id.homeAllTransactions).setOnClickListener(v -> openTab(MainActivity.TAB_TRANSACTIONS));
        view.findViewById(R.id.homeInsightLink).setOnClickListener(v -> openTab(MainActivity.TAB_AI));
        view.findViewById(R.id.sharedTeaser).setOnClickListener(v -> openTab(MainActivity.TAB_SHARED));
        view.findViewById(R.id.editBudgetBtn).setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openBudgetSheet();
            }
        });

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

    private void addSheet(String tab) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).openAddSheet(tab);
        }
    }

    private void openTab(int tab) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).goToTab(tab);
        }
    }

    private void refresh() {
        if (getView() == null) {
            return;
        }
        long spent = repo.monthSpent();
        long income = repo.monthIncome();
        long remaining = repo.budgetRemaining();
        int percent = repo.budgetPercent();

        // Lần tải đầu chưa xong: hiện "—" thay vì 0 ₫ để không bị hiểu là số thật.
        balanceValue.setText(repo.loading ? "—" : Money.format(repo.balance));
        incomeValue.setText(repo.loading ? "—" : Money.format(income));
        expenseValue.setText(repo.loading ? "—" : Money.format(spent));
        budgetRemaining.setText(getString(R.string.budget_remaining, Money.format(Math.max(0, remaining))));
        budgetSpent.setText(getString(R.string.budget_spent, Money.format(spent)));
        budgetPercent.setText(percent + "%");
        budgetProgress.setProgress(Math.max(0, Math.min(100, percent)));
        safeToday.setText(Money.format(repo.safeToday()));

        List<Repo.Slice> slices = repo.breakdown();
        List<Repo.Slice> donutData = new ArrayList<>();
        if (slices.size() > 5) {
            donutData.addAll(slices.subList(0, 4));
            long rest = 0;
            for (Repo.Slice slice : slices.subList(4, slices.size())) {
                rest += slice.value;
            }
            donutData.add(new Repo.Slice(getString(R.string.category_other), rest, CategoryInfo.of("Khác")));
        } else {
            donutData.addAll(slices);
        }

        List<DonutChartView.Segment> segments = new ArrayList<>();
        for (Repo.Slice slice : donutData) {
            segments.add(new DonutChartView.Segment(
                    slice.value,
                    ContextCompat.getColor(requireContext(), slice.info.colorRes)));
        }
        donut.setSegments(segments, spent);
        donutTotal.setText(Money.compact(spent));

        legend.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        if (donutData.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText("Chưa có chi tiêu trong tháng.");
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.muted));
            empty.setTextSize(12.5f);
            legend.addView(empty);
        } else {
            for (Repo.Slice slice : donutData) {
                View row = inflater.inflate(R.layout.item_legend, legend, false);
                View swatch = row.findViewById(R.id.legendSwatch);
                swatch.setBackgroundTintList(ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), slice.info.colorRes)));
                ((TextView) row.findViewById(R.id.legendName)).setText(slice.name);
                ((TextView) row.findViewById(R.id.legendValue)).setText(Money.compact(slice.value));
                legend.addView(row);
            }
        }

        Repo.Slice top = repo.topCategory();
        if (top != null && spent > 0) {
            int share = (int) Math.round(top.value * 100d / spent);
            insightTitle.setText(getString(R.string.home_insight_title, top.name, share));
        } else {
            insightTitle.setText(R.string.home_insight_empty);
        }

        long forecast = repo.forecast();
        long gap = repo.budget - forecast;
        String gapText = gap >= 0
                ? getString(R.string.forecast_under, Money.format(gap))
                : getString(R.string.forecast_over, Money.format(-gap));
        insightBody.setText(getString(R.string.home_insight_body, Money.format(forecast), gapText));

        recentList.removeAllViews();
        List<Transaction> recent = repo.recent(4);
        if (recent.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.empty_transactions);
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.muted));
            empty.setTextSize(12.5f);
            empty.setPadding(Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 16),
                    Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 16));
            recentList.addView(empty);
        } else {
            for (int i = 0; i < recent.size(); i++) {
                Transaction transaction = recent.get(i);
                View row = inflater.inflate(R.layout.item_transaction, recentList, false);
                Ui.bindTransactionRow(row, transaction);
                row.findViewById(R.id.txDivider).setVisibility(i == recent.size() - 1 ? View.GONE : View.VISIBLE);
                row.findViewById(R.id.txRow).setOnClickListener(v -> TransactionDetailSheet
                        .newInstance(transaction.id)
                        .show(getParentFragmentManager(), "transaction-detail"));
                recentList.addView(row);
            }
        }

        int month = vn.linhdo.qlct.core.DateUtils.today().getMonthValue();
        balanceLabel.setText(repo.ledger == null ? getString(R.string.balance_total)
                : getString(R.string.balance_of_fmt, repo.ledger.name));
        budgetKicker.setText(getString(R.string.budget_month_fmt, month));
        monthKicker.setText(getString(R.string.month_fmt, month));
        syncLabel.setText(repo.loading ? R.string.sync_loading : repo.offline ? R.string.sync_offline : R.string.sync_done);

        if (repo.fund == null) {
            sharedBalance.setText(R.string.shared_none_title);
            sharedCaption.setText(R.string.shared_none_caption);
            sharedPct.setText("");
            sharedProgress.setProgress(0);
            avatar1.setVisibility(View.GONE);
            avatar2.setVisibility(View.GONE);
            return;
        }
        List<String> members = repo.memberNames();
        String names = members.isEmpty() ? repo.fund.name : android.text.TextUtils.join(" & ", members.subList(0, Math.min(3, members.size())));
        Ui.bindInitial(avatar1, members.size() > 0 ? members.get(0) : null);
        Ui.bindInitial(avatar2, members.size() > 1 ? members.get(1) : null);
        int sharedPercent = repo.sharedTarget > 0
                ? (int) Math.round(repo.sharedBalance * 100d / repo.sharedTarget)
                : 0;
        sharedBalance.setText(Money.format(repo.sharedBalance));
        sharedCaption.setText(repo.sharedTarget > 0
                ? getString(R.string.shared_caption_fmt, names, Money.format(repo.sharedTarget))
                : getString(R.string.shared_caption_no_goal, names));
        sharedPct.setText(repo.sharedTarget > 0 ? getString(R.string.shared_goal_pct, sharedPercent) : "");
        sharedProgress.setProgress(Math.max(0, Math.min(100, sharedPercent)));
    }
}
