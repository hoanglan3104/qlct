package vn.linhdo.qlct.ui.fund;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.core.Money;
import vn.linhdo.qlct.data.model.Balance;
import vn.linhdo.qlct.data.model.Invite;
import vn.linhdo.qlct.data.model.Ledger;
import vn.linhdo.qlct.data.model.MemberSummary;
import vn.linhdo.qlct.databinding.FragmentFundBinding;
import vn.linhdo.qlct.databinding.ItemActionTileBinding;
import vn.linhdo.qlct.databinding.ItemMemberBinding;
import vn.linhdo.qlct.ui.transaction.TransactionAdapter;
import vn.linhdo.qlct.ui.common.Ui;
import vn.linhdo.qlct.ui.main.MainActivity;

/** Tab Quỹ chung (F3.1–F3.4). Nút chỉ ẩn cho dễ nhìn — quyền thật do RLS kiểm ở server. */
@AndroidEntryPoint
public class FundFragment extends Fragment {
    private FragmentFundBinding b;
    private FundViewModel vm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentFundBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        vm = new ViewModelProvider(this).get(FundViewModel.class);
        b.refresh.setOnRefreshListener(vm::load);
        b.createFund.setOnClickListener(v -> ((MainActivity) requireActivity()).showCreateFund());
        b.joinFund.setOnClickListener(v -> ((MainActivity) requireActivity()).showJoin());
        // Ba ô hành động chính; đóng góp dùng màu xanh dương để khác khoản thu cá nhân.
        tile(b.contribute, R.drawable.ic_add_circle, R.color.info, "Đóng góp", v -> openForm("contribution", "Đóng góp vào quỹ"));
        tile(b.spend, R.drawable.ic_remove_circle, R.color.brand, "Chi từ quỹ", v -> openForm("expense", "Chi từ quỹ"));
        tile(b.invite, R.drawable.ic_person_add, R.color.brand, "Mời", v -> vm.createInvite());
        b.seeAll.setOnClickListener(v -> NavHostFragment.findNavController(this).navigate(R.id.transactionsFragment));
        recentAdapter = new TransactionAdapter(t -> {
            Bundle args = new Bundle();
            args.putString("transactionId", t.id);
            NavHostFragment.findNavController(this).navigate(R.id.transactionDetailFragment, args);
        });
        recentAdapter.setShowCreator(true);
        b.recent.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(requireContext()));
        b.recent.setAdapter(recentAdapter);
        requireActivity().addMenuProvider(adminMenu, getViewLifecycleOwner());

        vm.ledger().observe(getViewLifecycleOwner(), this::showLedger);
        vm.allLedgers().observe(getViewLifecycleOwner(), this::showFundList);
        vm.loading().observe(getViewLifecycleOwner(), l -> b.refresh.setRefreshing(l));
        vm.balance().observe(getViewLifecycleOwner(), this::showBalance);
        vm.members().observe(getViewLifecycleOwner(), this::showMembers);
        vm.syncedAt().observe(getViewLifecycleOwner(), b.syncStatus::setText);
        vm.fundTxPref().observe(getViewLifecycleOwner(), on -> {
            if (on == null || b.prefFundTx.isChecked() == on) return;
            b.prefFundTx.setChecked(on);
        });
        b.prefFundTx.setOnCheckedChangeListener((v, on) -> {
            Boolean cur = vm.fundTxPref().getValue();
            if (cur == null || cur != on) vm.setFundTxPref(on);
        });
        b.goalRow.setOnClickListener(v -> {
            Ledger l = vm.ledger().getValue();
            if (l != null && l.isOwner()) editGoal(l);
        });
        vm.recent().observe(getViewLifecycleOwner(), list -> {
            recentAdapter.submitList(TransactionAdapter.group(list));
            Ui.visible(b.recentEmpty, list.isEmpty());
        });
        vm.invite().observe(getViewLifecycleOwner(), e -> {
            Invite inv = e.take();
            if (inv != null) shareInvite(inv);
        });
        vm.activeInvites().observe(getViewLifecycleOwner(), e -> {
            List<Invite> list = e.take();
            if (list != null) showActiveInvites(list);
        });
        b.membersTitle.setOnClickListener(v -> pickPeriod());
        vm.message().observe(getViewLifecycleOwner(), e -> {
            String m = e.take();
            if (m != null) Ui.snack(b.getRoot(), m);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        vm.load();
        vm.startPolling();
    }

    @Override
    public void onPause() {
        super.onPause();
        vm.stopPolling();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void showLedger(Ledger l) {
        boolean shared = l != null && l.isShared();
        Ui.visible(b.personalSection, !shared);
        Ui.visible(b.sharedSection, shared);
        if (!shared) return;
        boolean owner = l.isOwner();
        b.fundDesc.setText((l.description == null || l.description.isEmpty() ? "" : l.description + "\n") + (owner ? "Bạn là chủ quỹ" : "Bạn là thành viên"));
        Ui.visible(b.invite.getRoot(), owner);
        b.roleRule.setText(owner
                ? "Bạn là chủ quỹ: chỉ chủ quỹ mời người mới, đổi tên, xoá quỹ và quản lý thành viên."
                : "Chỉ chủ quỹ được mời người mới và quản lý thành viên. Bạn sửa / xoá được khoản mình ghi.");
        showGoal(l, vm.balance().getValue());
        requireActivity().invalidateMenu();
        vm.load();
    }

    private TransactionAdapter recentAdapter;

    private void tile(ItemActionTileBinding t, int icon, int color, String label, View.OnClickListener onClick) {
        int c = androidx.core.content.ContextCompat.getColor(requireContext(), color);
        t.actionIcon.setImageResource(icon);
        t.actionIcon.setImageTintList(android.content.res.ColorStateList.valueOf(c));
        t.actionIcon.setBackgroundTintList(android.content.res.ColorStateList.valueOf((c & 0x00FFFFFF) | 0x26000000));
        t.actionLabel.setText(label);
        t.action.setOnClickListener(onClick);
    }

    private void openForm(String type, String title) {
        Bundle args = new Bundle();
        args.putString("type", type);
        args.putString("title", title);
        NavHostFragment.findNavController(this).navigate(R.id.transactionFormFragment, args);
    }

    /**
     * Menu ⋮ của quỹ: thao tác thường ở nhóm trên; "Rời quỹ" và "Xoá quỹ" tách nhóm dưới đường kẻ,
     * Xoá quỹ chữ đỏ + hộp thoại xác nhận (docs/ui-redesign "Quỹ chung").
     */
    private final androidx.core.view.MenuProvider adminMenu = new androidx.core.view.MenuProvider() {
        @Override
        public void onCreateMenu(@NonNull android.view.Menu menu, @NonNull android.view.MenuInflater inflater) {
            Ledger l = vm == null ? null : vm.ledger().getValue();
            if (l == null || !l.isShared()) return;
            boolean owner = l.isOwner();
            menu.add(1, 10, 10, "Giao dịch đã xoá");
            if (owner) {
                menu.add(1, 13, 9, "Đặt mục tiêu tháng");
                menu.add(1, 11, 11, "Đổi tên quỹ");
                menu.add(1, 12, 12, "Quản lý mã mời");
            }
            menu.add(2, 20, 20, "Rời quỹ");
            if (owner) {
                android.text.SpannableString red = new android.text.SpannableString("Xoá quỹ");
                red.setSpan(new android.text.style.ForegroundColorSpan(
                        androidx.core.content.ContextCompat.getColor(requireContext(), R.color.danger)), 0, red.length(), 0);
                menu.add(2, 21, 21, red);
            }
            androidx.core.view.MenuCompat.setGroupDividerEnabled(menu, true);
        }

        @Override
        public boolean onMenuItemSelected(@NonNull android.view.MenuItem item) {
            switch (item.getItemId()) {
                case 10: {
                    Bundle args = new Bundle();
                    args.putString("title", "Giao dịch đã xoá");
                    args.putBoolean("deletedOnly", true);
                    NavHostFragment.findNavController(FundFragment.this).navigate(R.id.filteredTransactionsFragment, args);
                    return true;
                }
                case 11:
                    rename();
                    return true;
                case 13:
                    editGoal(vm.ledger().getValue());
                    return true;
                case 12:
                    vm.loadInvites();
                    return true;
                case 20:
                    Ui.confirm(requireContext(), "Rời quỹ?",
                            "Giao dịch bạn đã ghi vẫn ở lại trong quỹ và vẫn ghi tên bạn.", "Rời quỹ", vm::leave);
                    return true;
                case 21:
                    Ui.confirm(requireContext(), "Xoá quỹ?",
                            "Toàn bộ giao dịch của quỹ sẽ bị xoá vĩnh viễn với mọi thành viên. Không hoàn tác được.", "Xoá quỹ", vm::deleteFund);
                    return true;
                default:
                    return false;
            }
        }
    };

    /** Mục tiêu tháng: số dư so với mục tiêu; chủ quỹ chưa đặt thì mời đặt, thành viên thì ẩn (U5.1). */
    private void showGoal(Ledger l, Balance bal) {
        if (b == null || l == null || !l.isShared()) return;
        boolean has = l.monthlyGoal != null && l.monthlyGoal > 0;
        Ui.visible(b.goalRow, has || l.isOwner());
        Ui.visible(b.goalBar, has);
        Ui.visible(b.goalPercent, has);
        String month = "tháng " + vn.linhdo.qlct.core.DateUtils.today().getMonthValue();
        if (!has) {
            b.goalLabel.setText("＋ Đặt mục tiêu " + month + " cho quỹ");
            return;
        }
        b.goalLabel.setText("Mục tiêu " + month + " · " + Money.format(l.monthlyGoal));
        long balance = bal == null ? 0 : bal.balance;
        int pct = (int) Math.max(0, Math.round(balance * 100.0 / l.monthlyGoal));
        b.goalPercent.setText(pct + "% mục tiêu");
        b.goalBar.setProgressCompat(Math.min(100, pct), true);
    }

    private void editGoal(Ledger l) {
        if (l == null) return;
        EditText input = new EditText(requireContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Ví dụ: 30.000.000");
        vn.linhdo.qlct.ui.common.MoneyInputWatcher.attach(input);
        if (l.monthlyGoal != null) input.setText(Money.group(l.monthlyGoal));
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(requireContext());
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        MaterialAlertDialogBuilder d = new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Mục tiêu số dư quỹ mỗi tháng")
                .setView(box)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Lưu", (x, w) -> {
                    Long v = vn.linhdo.qlct.ui.common.MoneyInputWatcher.value(input);
                    if (v != null && v > 0) vm.setGoal(v);
                });
        if (l.monthlyGoal != null) d.setNeutralButton("Bỏ mục tiêu", (x, w) -> vm.setGoal(null));
        d.show();
    }

    private void showFundList(List<Ledger> ledgers) {
        b.fundList.removeAllViews();
        int count = 0;
        for (Ledger l : ledgers) {
            if (!l.isShared()) continue;
            count++;
            MaterialButton btn = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(l.name + (l.isOwner() ? " · chủ quỹ" : ""));
            btn.setOnClickListener(v -> vm.select(l));
            b.fundList.addView(btn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        if (count == 0) {
            android.widget.TextView none = new android.widget.TextView(requireContext());
            none.setText("Bạn chưa tham gia quỹ chung nào.");
            b.fundList.addView(none);
        }
    }

    private void showBalance(Balance bal) {
        if (bal == null) return;
        b.fundBalance.setText(Money.format(bal.balance));
        showGoal(vm.ledger().getValue(), bal);
        b.fundTotals.setText("Đóng góp " + Money.format(bal.contribution) + " · đã chi " + Money.format(bal.expense)
                + (bal.income > 0 ? " · thu khác " + Money.format(bal.income) : ""));
    }

    private void showMembers(List<MemberSummary> list) {
        b.members.removeAllViews();
        Ledger l = vm.ledger().getValue();
        boolean owner = l != null && l.isOwner();
        b.membersTitle.setText("Thành viên · " + vm.periodLabel() + " ▾");
        long totalContribution = 0;
        for (MemberSummary x : list) totalContribution += x.contribution;
        for (MemberSummary m : list) {
            ItemMemberBinding row = ItemMemberBinding.inflate(getLayoutInflater(), b.members, false);
            row.avatar.setText(m.displayName.isEmpty() ? "?" : m.displayName.substring(0, 1).toUpperCase());
            boolean me = m.userId.equals(vm.myId());
            row.name.setText(m.displayName + (me ? " (bạn)" : "") + (m.isOwner() ? " · chủ quỹ" : "") + (m.hasLeft() ? " · đã rời" : ""));
            row.detail.setText("Góp " + Money.format(m.contribution)
                    + (totalContribution > 0 ? " (" + Math.round(m.contribution * 100.0 / totalContribution) + "% quỹ)" : "")
                    + " · đã chi " + Money.format(m.expense));
            row.getRoot().setAlpha(m.hasLeft() ? 0.6f : 1f);
            // Chạm → giao dịch của thành viên đó (F3.2 AC3).
            row.getRoot().setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putString("title", "Giao dịch của " + m.displayName);
                args.putString("createdBy", m.userId);
                NavHostFragment.findNavController(this).navigate(R.id.filteredTransactionsFragment, args);
            });
            boolean manageable = owner && !me && !m.hasLeft();
            Ui.visible(row.more, manageable);
            if (manageable) row.more.setOnClickListener(v -> memberMenu(v, m));
            b.members.addView(row.getRoot());
        }
    }

    private void memberMenu(View anchor, MemberSummary m) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, m.isOwner() ? "Chuyển thành thành viên" : "Đặt làm chủ quỹ");
        menu.getMenu().add(0, 2, 1, "Xoá khỏi quỹ");
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) vm.setRole(m, m.isOwner() ? "member" : "owner");
            else Ui.confirm(requireContext(), "Xoá " + m.displayName + "?",
                    "Giao dịch " + m.displayName + " đã ghi vẫn ở lại trong quỹ.", "Xoá", () -> vm.removeMember(m));
            return true;
        });
        menu.show();
    }

    /** Chia sẻ mã + link mời qua share sheet (F3.1 AC2). Mã hết hạn sau 7 ngày (AC3). */
    private void shareInvite(Invite inv) {
        Ledger l = vm.ledger().getValue();
        String text = "Mời bạn tham gia quỹ chung \"" + (l != null ? l.name : "") + "\" trên app Quản lý chi tiêu.\n"
                + "Mã mời: " + inv.code + "\n"
                + "Hoặc mở link: qlct://invite/" + inv.code + "\n"
                + "Mã hết hạn sau 7 ngày.";
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Mã mời: " + inv.code)
                .setMessage("Gửi mã này cho người bạn muốn mời. Họ mở app → Quỹ chung → Tham gia bằng mã mời.\nMã hết hạn sau 7 ngày.")
                .setNegativeButton("Đóng", null)
                .setNeutralButton("Quản lý mã mời", (d, w) -> vm.loadInvites())
                .setPositiveButton("Chia sẻ", (d, w) -> {
                    Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
                    startActivity(Intent.createChooser(send, "Gửi mã mời"));
                })
                .show();
    }

    /** Danh sách mã còn hiệu lực; chạm để huỷ trước hạn (F3.1 AC3). */
    private void showActiveInvites(List<Invite> list) {
        if (list.isEmpty()) {
            Ui.snack(b.getRoot(), "Không còn mã mời nào đang hiệu lực.");
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            Invite inv = list.get(i);
            labels[i] = inv.code + " — hết hạn " + DateUtils.displayDateTime(inv.expiresAt);
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Chạm vào mã để huỷ")
                .setItems(labels, (d, which) -> {
                    String code = list.get(which).code;
                    Ui.confirm(requireContext(), "Huỷ mã " + code + "?", "Người đã có mã này sẽ không tham gia quỹ được nữa. "
                            + "Thành viên đã vào quỹ không bị ảnh hưởng.", "Huỷ mã", () -> vm.revokeInvite(code));
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    private void pickPeriod() {
        String[] labels = {"Tháng này", "Tháng trước", "Từ trước tới nay"};
        FundViewModel.Period[] values = FundViewModel.Period.values();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Tổng theo thành viên trong")
                .setSingleChoiceItems(labels, vm.period().ordinal(), (d, which) -> {
                    vm.setPeriod(values[which]);
                    d.dismiss();
                })
                .show();
    }

    private void rename() {
        Ledger l = vm.ledger().getValue();
        if (l == null) return;
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        EditText name = new EditText(requireContext());
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setText(l.name);
        EditText desc = new EditText(requireContext());
        desc.setHint("Mô tả");
        desc.setText(l.description);
        box.addView(name);
        box.addView(desc);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Đổi tên quỹ")
                .setView(box)
                .setNegativeButton("Huỷ", null)
                .setPositiveButton("Lưu", (d, w) -> {
                    String n = name.getText().toString().trim();
                    if (!n.isEmpty()) vm.rename(n, desc.getText().toString().trim());
                })
                .show();
    }
}
