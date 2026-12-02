package vn.hoanglan.qlct.nep.ui;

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

import com.google.android.material.bottomsheet.BottomSheetDialog;

import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.domain.BudgetMath;
import vn.hoanglan.qlct.nep.data.CategoryInfo;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.ui.charts.DonutChartView;
import vn.hoanglan.qlct.nep.util.Money;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private Repo repo;
    private final Runnable refreshListener = this::refresh;

    private int selectedYear = vn.hoanglan.qlct.core.DateUtils.today().getYear();
    private int selectedMonth = vn.hoanglan.qlct.core.DateUtils.today().getMonthValue();
    private boolean showCumulative = false;

    private ImageView homePrevMonthBtn;
    private ImageView homeNextMonthBtn;
    private TextView homeSelectedMonthText;
    private View homeMonthSelectBtn;
    private View homeBalanceClickable;
    private TextView homeCumulativeLabel;
    private View homeCumulativeWrap;
    private View homePastMonthBanner;
    private View homeLowBalanceBanner;
    private TextView homeLowBalanceText;
    private TextView homePastMonthText;
    private View homeReturnThisMonthBtn;
    private TextView heroIncomeLabel;
    private TextView heroExpenseLabel;
    private TextView homeRecentTitle;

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

        homePrevMonthBtn = view.findViewById(R.id.homePrevMonthBtn);
        homeNextMonthBtn = view.findViewById(R.id.homeNextMonthBtn);
        homeSelectedMonthText = view.findViewById(R.id.homeSelectedMonthText);
        homeMonthSelectBtn = view.findViewById(R.id.homeMonthSelectBtn);
        homeBalanceClickable = view.findViewById(R.id.homeBalanceClickable);
        homeCumulativeLabel = view.findViewById(R.id.homeCumulativeLabel);
        homeCumulativeWrap = view.findViewById(R.id.homeCumulativeWrap);
        homePastMonthBanner = view.findViewById(R.id.homePastMonthBanner);
        homeLowBalanceBanner = view.findViewById(R.id.homeLowBalanceBanner);
        homeLowBalanceText = view.findViewById(R.id.homeLowBalanceText);
        homePastMonthText = view.findViewById(R.id.homePastMonthText);
        homeReturnThisMonthBtn = view.findViewById(R.id.homeReturnThisMonthBtn);
        heroIncomeLabel = view.findViewById(R.id.heroIncomeLabel);
        heroExpenseLabel = view.findViewById(R.id.heroExpenseLabel);
        homeRecentTitle = view.findViewById(R.id.homeRecentTitle);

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

        if (homePrevMonthBtn != null) {
            homePrevMonthBtn.setOnClickListener(v -> {
                YearMonth ym = YearMonth.of(repo.selectedYear, repo.selectedMonth).minusMonths(1);
                repo.setSelectedMonth(ym.getYear(), ym.getMonthValue());
            });
        }

        if (homeNextMonthBtn != null) {
            homeNextMonthBtn.setOnClickListener(v -> {
                LocalDate now = vn.hoanglan.qlct.core.DateUtils.today();
                if (repo.selectedYear == now.getYear() && repo.selectedMonth >= now.getMonthValue()) {
                    return;
                }
                YearMonth ym = YearMonth.of(repo.selectedYear, repo.selectedMonth).plusMonths(1);
                repo.setSelectedMonth(ym.getYear(), ym.getMonthValue());
            });
        }

        View.OnClickListener openPicker = v -> showMonthPickerDialog();
        if (homeMonthSelectBtn != null) homeMonthSelectBtn.setOnClickListener(openPicker);
        if (homeSelectedMonthText != null) homeSelectedMonthText.setOnClickListener(openPicker);

        if (homeReturnThisMonthBtn != null) {
            homeReturnThisMonthBtn.setOnClickListener(v -> {
                LocalDate now = vn.hoanglan.qlct.core.DateUtils.today();
                repo.setSelectedMonth(now.getYear(), now.getMonthValue());
            });
        }

        View.OnClickListener toggleCumulative = v -> {
            showCumulative = !showCumulative;
            refresh();
        };
        if (homeBalanceClickable != null) homeBalanceClickable.setOnClickListener(toggleCumulative);
        if (homeCumulativeWrap != null) homeCumulativeWrap.setOnClickListener(toggleCumulative);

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

    private void showMonthPickerDialog() {
        if (getContext() == null) return;
        List<Repo.MonthlyCalendarItem> calItems = repo.monthlyCalendarHistory(12);
        if (calItems.isEmpty()) return;

        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View sheet = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_month_picker_sheet, null);
        dialog.setContentView(sheet);

        LinearLayout list = sheet.findViewById(R.id.monthPickerList);
        View closeBtn = sheet.findViewById(R.id.monthPickerClose);
        TextView titleView = sheet.findViewById(R.id.monthPickerTitle);
        if (titleView != null) {
            titleView.setText(repo.isViewingSharedFund() ? "Lịch sử số dư Quỹ chung" : "Lịch sử số dư Sổ cá nhân");
        }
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
            calBalance.setText(Money.format(item.balance));
            calBalance.setTextColor(ContextCompat.getColor(requireContext(),
                    item.balance >= 0 ? R.color.jade : R.color.chart_expense));
            String changeStr = (item.net >= 0 ? "+" : "") + Money.compact(item.net);
            calDetail.setText("Thay đổi: " + changeStr + " (Thu " + Money.compact(item.income) + " · Chi " + Money.compact(item.expense) + ")");

            if (selectedYear == item.year && selectedMonth == item.month) {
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

    private void refresh() {
        if (getView() == null) {
            return;
        }
        selectedYear = repo.selectedYear;
        selectedMonth = repo.selectedMonth;
        LocalDate today = vn.hoanglan.qlct.core.DateUtils.today();
        boolean isCurrentMonth = (selectedYear == today.getYear() && selectedMonth == today.getMonthValue());

        long spent = repo.monthSpent(selectedYear, selectedMonth);
        long income = repo.monthIncome(selectedYear, selectedMonth);
        long netBalance = repo.monthBalance(selectedYear, selectedMonth);
        long cumulative = repo.cumulativeBalance(selectedYear, selectedMonth);

        long budget = repo.getBudgetForMonth(selectedYear, selectedMonth);
        long remaining = budget - spent;
        int percent = budget > 0 ? (int) Math.round(spent * 100d / budget) : 0;

        // Month Navigator
        if (homeSelectedMonthText != null) {
            homeSelectedMonthText.setText("Tháng " + selectedMonth + "/" + selectedYear + (isCurrentMonth ? " (Hiện tại)" : ""));
        }
        if (homeNextMonthBtn != null) {
            homeNextMonthBtn.setEnabled(!isCurrentMonth);
            homeNextMonthBtn.setAlpha(isCurrentMonth ? 0.35f : 1.0f);
        }

        // Banner cảnh báo số dư thấp / số dư âm
        if (homeLowBalanceBanner != null) {
            boolean isAlert = repo.lowBalanceAlertEnabled && (repo.lowBalanceThreshold > 0
                    ? cumulative <= repo.lowBalanceThreshold
                    : cumulative < 0);
            homeLowBalanceBanner.setVisibility(isAlert ? View.VISIBLE : View.GONE);
            if (isAlert && homeLowBalanceText != null) {
                if (cumulative < 0) {
                    homeLowBalanceText.setText("⚠️ CẢNH BÁO SỐ DƯ: Số dư ví đang bị âm (" + Money.format(cumulative) + ")! Hãy cân nhắc bổ sung nguồn tiền.");
                } else {
                    homeLowBalanceText.setText("⚠️ CẢNH BÁO SỐ DƯ: Số dư ví xuống thấp (" + Money.format(cumulative) + "), đã chạm ngưỡng an toàn (" + Money.format(repo.lowBalanceThreshold) + ")!");
                }
            }
        }

        // Banner khi đang xem tháng trước
        if (homePastMonthBanner != null) {
            homePastMonthBanner.setVisibility(isCurrentMonth ? View.GONE : View.VISIBLE);
            if (!isCurrentMonth && homePastMonthText != null) {
                homePastMonthText.setText("⏳ Bạn đang xem dữ liệu Tháng " + selectedMonth + "/" + selectedYear);
            }
        }

        // Cập nhật Tiêu đề & Giá trị Số dư phân biệt Quỹ chung và Sổ cá nhân
        boolean isFund = repo.isViewingSharedFund();
        String ledgerName = isFund
                ? ("Quỹ " + (repo.ledger == null ? "chung" : repo.ledger.name))
                : (repo.ledger == null ? "Ví cá nhân" : repo.ledger.name);
        long opening = repo.openingBalance(selectedYear, selectedMonth);
        String changeStr = (netBalance >= 0 ? "+" : "") + Money.compact(netBalance);

        balanceLabel.setText("Số dư tháng " + selectedMonth + " · " + ledgerName);
        if (homeRecentTitle != null) {
            homeRecentTitle.setText(isFund ? "Giao dịch quỹ gần đây" : "Giao dịch gần đây");
        }
        if (repo.loading) {
            balanceValue.setText("—");
            balanceValue.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
        } else {
            balanceValue.setText(Money.format(cumulative));
            balanceValue.setTextColor(cumulative >= 0 ? ContextCompat.getColor(requireContext(), R.color.white) : 0xFFF87171);
        }
        if (homeCumulativeLabel != null) {
            homeCumulativeLabel.setText("💼 Tháng trước: " + Money.compact(opening) + " · Biến động: " + changeStr);
        }

        if (heroIncomeLabel != null) heroIncomeLabel.setText("Thu nhập tháng " + selectedMonth);
        if (heroExpenseLabel != null) heroExpenseLabel.setText("Chi tiêu tháng " + selectedMonth);
        incomeValue.setText(repo.loading ? "—" : Money.format(income));
        expenseValue.setText(repo.loading ? "—" : Money.format(spent));

        // Ngân sách của tháng đã chọn
        budgetKicker.setText(getString(R.string.budget_month_fmt, selectedMonth));
        if (budget <= 0) {
            budgetRemaining.setText("Chưa đặt ngân sách");
            budgetSpent.setText(getString(R.string.budget_spent, Money.format(spent)));
            budgetPercent.setText("0%");
            budgetProgress.setProgress(0);
            safeToday.setText("0 ₫");
        } else {
            budgetRemaining.setText(getString(R.string.budget_remaining, Money.format(Math.max(0, remaining))));
            budgetSpent.setText(getString(R.string.budget_spent, Money.format(spent)));
            budgetPercent.setText(percent + "%");
            budgetProgress.setProgress(Math.max(0, Math.min(100, percent)));
            safeToday.setText(Money.format(BudgetMath.safeToday(budget, spent, isCurrentMonth ? today : LocalDate.of(selectedYear, selectedMonth, 1))));
        }

        // Cơ cấu chi tiêu của tháng đã chọn
        monthKicker.setText(getString(R.string.month_fmt, selectedMonth));
        List<Repo.Slice> slices = repo.breakdownForMonth(selectedYear, selectedMonth);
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

        // Insight chi tiêu
        Repo.Slice top = slices.isEmpty() ? null : slices.get(0);
        if (top != null && spent > 0) {
            int share = (int) Math.round(top.value * 100d / spent);
            insightTitle.setText(getString(R.string.home_insight_title, top.name, share));
        } else {
            insightTitle.setText(R.string.home_insight_empty);
        }

        if (budget <= 0) {
            if (spent == 0) {
                insightTitle.setText("Chưa có giao dịch");
                insightBody.setText("Tháng " + selectedMonth + " chưa ghi nhận giao dịch chi tiêu nào.");
            } else {
                insightTitle.setText("Chưa thiết lập ngân sách");
                insightBody.setText("Bạn đã chi " + Money.format(spent) + " trong tháng " + selectedMonth + ".");
            }
        } else {
            long gap = budget - spent;
            String gapText = gap >= 0
                    ? getString(R.string.forecast_under, Money.format(gap))
                    : getString(R.string.forecast_over, Money.format(-gap));
            insightBody.setText("Hạn mức " + Money.format(budget) + " · " + gapText);
        }

        // Danh sách giao dịch của tháng đã chọn
        if (homeRecentTitle != null) {
            homeRecentTitle.setText(isCurrentMonth ? "Giao dịch gần đây" : "Giao dịch Tháng " + selectedMonth);
        }
        recentList.removeAllViews();
        List<Transaction> txList = repo.monthTransactions(selectedYear, selectedMonth, true);
        if (txList.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(isCurrentMonth
                    ? "Chưa có giao dịch nào trong tháng này.\nChạm vào nút '+' bên trên để ghi chép khoản chi đầu tiên!"
                    : "Không có giao dịch nào được ghi nhận trong Tháng " + selectedMonth + "/" + selectedYear + ".");
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.muted));
            empty.setTextSize(13f);
            empty.setLineSpacing(0, 1.3f);
            empty.setPadding(Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 18),
                    Ui.dp(requireContext(), 16), Ui.dp(requireContext(), 18));
            recentList.addView(empty);
        } else {
            int displayCount = Math.min(5, txList.size());
            for (int i = 0; i < displayCount; i++) {
                Transaction transaction = txList.get(i);
                View row = inflater.inflate(R.layout.item_transaction, recentList, false);
                Ui.bindTransactionRow(row, transaction);
                row.findViewById(R.id.txDivider).setVisibility(i == displayCount - 1 ? View.GONE : View.VISIBLE);
                row.findViewById(R.id.txRow).setOnClickListener(v -> TransactionDetailSheet
                        .newInstance(transaction.id)
                        .show(getParentFragmentManager(), "transaction-detail"));
                row.findViewById(R.id.txRow).setOnLongClickListener(v -> {
                    showTransactionOptions(transaction);
                    return true;
                });
                recentList.addView(row);
            }
        }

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
        List<vn.hoanglan.qlct.data.model.ExpenseRequest> pending = repo.pendingRequests();
        if (!pending.isEmpty()) {
            boolean isOwner = repo.isFundOwner();
            sharedCaption.setText(isOwner
                    ? ("⚠️ Có " + pending.size() + " yêu cầu chi chờ bạn duyệt")
                    : ("⏳ Có " + pending.size() + " yêu cầu chi đang chờ chủ quỹ duyệt"));
            sharedCaption.setTextColor(ContextCompat.getColor(requireContext(), R.color.amber));
        } else {
            sharedCaption.setText(repo.sharedTarget > 0
                    ? getString(R.string.shared_caption_fmt, names, Money.format(repo.sharedTarget))
                    : getString(R.string.shared_caption_no_goal, names));
            sharedCaption.setTextColor(ContextCompat.getColor(requireContext(), R.color.muted));
        }
        sharedPct.setText(repo.sharedTarget > 0 ? getString(R.string.shared_goal_pct, sharedPercent) : "");
        sharedProgress.setProgress(Math.max(0, Math.min(100, sharedPercent)));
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
