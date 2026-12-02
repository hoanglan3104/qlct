package vn.hoanglan.qlct.nep.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.List;

import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.data.model.ExpenseRequest;
import vn.hoanglan.qlct.data.model.MemberSummary;
import vn.hoanglan.qlct.nep.MainActivity;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.SharedActivity;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

/** Tab Quỹ chung (F3) với dữ liệu thật: thành viên, đóng góp, duyệt chi, quyền, hoạt động — NEW-DESIGN-PLAN N3.5, N4.1. */
public class SharedFragment extends Fragment {

    private Repo repo;
    private final Runnable refreshListener = this::refresh;

    private ViewGroup content;
    private View btnSwitchFund;
    private TextView fundName;
    private TextView fundCountHint;
    private TextView myRoleBadge;
    private View btnFundSettings;
    private TextView totalFundsCount;
    private LinearLayout fundsCarousel;
    private TextView balance;
    private TextView goal;
    private ProgressBar progress;
    private TextView percent;
    private TextView membersCount;
    private LinearLayout membersList;
    private View pendingSection;
    private TextView pendingTitle;
    private LinearLayout pendingList;
    private LinearLayout activityList;
    private SwitchMaterial switchAdmin;
    private SwitchMaterial switchNotifyAll;
    private SwitchMaterial switchInvite;
    private TextView approvalSub;
    private TextView notifySub;
    private TextView inviteSub;
    private View emptyCard;
    private boolean binding;

    public SharedFragment() {
        super(R.layout.fragment_shared);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        repo = Repo.get(requireContext());
        content = (ViewGroup) ((ViewGroup) view).getChildAt(0);
        totalFundsCount = view.findViewById(R.id.sharedTotalFundsCount);
        fundsCarousel = view.findViewById(R.id.sharedFundsCarousel);
        myRoleBadge = view.findViewById(R.id.sharedMyRoleBadge);
        btnFundSettings = view.findViewById(R.id.btnFundSettings);
        fundName = view.findViewById(R.id.sharedFundName);
        balance = view.findViewById(R.id.sharedBalance);
        goal = view.findViewById(R.id.sharedGoal);
        progress = view.findViewById(R.id.sharedProgress);
        percent = view.findViewById(R.id.sharedPct);
        membersCount = view.findViewById(R.id.sharedMembersCount);
        membersList = view.findViewById(R.id.sharedMembersList);
        pendingSection = view.findViewById(R.id.sharedPendingSection);
        pendingTitle = view.findViewById(R.id.sharedPendingTitle);
        pendingList = view.findViewById(R.id.sharedPendingList);
        activityList = view.findViewById(R.id.sharedActivityList);
        switchAdmin = view.findViewById(R.id.switchAdmin);
        switchNotifyAll = view.findViewById(R.id.switchNotifyAll);
        switchInvite = view.findViewById(R.id.switchInvite);
        approvalSub = view.findViewById(R.id.sharedApprovalSub);
        notifySub = view.findViewById(R.id.sharedNotifySub);
        inviteSub = view.findViewById(R.id.sharedInviteSub);

        btnSwitchFund = view.findViewById(R.id.btnSwitchFund);
        fundCountHint = view.findViewById(R.id.sharedFundCountHint);
        if (btnSwitchFund != null) {
            btnSwitchFund.setOnClickListener(v -> showFundPicker());
        }

        View btnCreate = view.findViewById(R.id.btnQuickCreateFund);
        if (btnCreate != null) {
            btnCreate.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).showCreateFund();
                }
            });
        }
        View btnJoin = view.findViewById(R.id.btnQuickJoinFund);
        if (btnJoin != null) {
            btnJoin.setOnClickListener(v -> {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).showJoinFund();
                }
            });
        }
        if (btnFundSettings != null) {
            btnFundSettings.setOnClickListener(v -> showFundSettings());
        }

        view.findViewById(R.id.openContribution).setOnClickListener(v ->
                new ContributionSheet().show(getParentFragmentManager(), "contribution"));
        view.findViewById(R.id.sharedInvite).setOnClickListener(v -> invite());
        approvalSub.setOnClickListener(v -> {
            if (repo.isFundOwner() && repo.fund != null && repo.fund.approvalThreshold != null) editThreshold();
        });

        switchAdmin.setOnCheckedChangeListener((button, checked) -> ownerSetting(button, "adminApproval", checked));
        switchNotifyAll.setOnCheckedChangeListener((button, checked) -> {
            if (!binding) repo.setSharedSetting("notifyAll", checked);
        });
        switchInvite.setOnCheckedChangeListener((button, checked) -> ownerSetting(button, "memberInvite", checked));

        emptyCard = buildEmptyCard();
        content.addView(emptyCard, 0);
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

    private void ownerSetting(android.widget.CompoundButton button, String key, boolean checked) {
        if (binding) return;
        if (!repo.isFundOwner()) {
            binding = true;
            button.setChecked(!checked);
            binding = false;
            toast(getString(R.string.owner_only_setting));
            return;
        }
        repo.setSharedSetting(key, checked);
    }

    private void refresh() {
        if (getView() == null) {
            return;
        }
        boolean hasFund = repo.fund != null;
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            child.setVisibility(child == emptyCard ? (hasFund ? View.GONE : View.VISIBLE) : (hasFund ? View.VISIBLE : View.GONE));
        }
        if (!hasFund) {
            return;
        }

        List<MemberSummary> members = repo.members();
        List<String> names = repo.memberNames();
        fundName.setText(repo.fund.name);
        List<vn.hoanglan.qlct.data.model.Ledger> allFunds = repo.sharedFunds();
        if (totalFundsCount != null) {
            totalFundsCount.setText(allFunds.size() + " quỹ đang hoạt động");
        }
        bindFundsCarousel(allFunds);

        if (myRoleBadge != null) {
            boolean isOwner = repo.isFundOwner();
            myRoleBadge.setText(isOwner ? "Chủ quỹ" : "Thành viên");
            myRoleBadge.setTextColor(ContextCompat.getColor(requireContext(), isOwner ? R.color.gold : R.color.muted));
            myRoleBadge.setBackgroundResource(isOwner ? R.drawable.bg_badge_gold_soft : R.drawable.bg_badge_personal_soft);
        }

        if (fundCountHint != null) {
            if (allFunds.size() > 1) {
                fundCountHint.setText("Chạm để đổi quỹ (" + allFunds.size() + " quỹ đã tham gia)");
            } else {
                fundCountHint.setText("Chạm để đổi hoặc tạo thêm quỹ");
            }
        }
        int sharedPercent = repo.sharedTarget > 0
                ? (int) Math.round(repo.sharedBalance * 100d / repo.sharedTarget)
                : 0;
        balance.setText(Money.format(repo.sharedBalance));
        int month = vn.hoanglan.qlct.core.DateUtils.today().getMonthValue();
        goal.setText(repo.sharedTarget > 0
                ? getString(R.string.goal_line_fmt, month, Money.format(repo.sharedTarget))
                : getString(R.string.shared_caption_no_goal, android.text.TextUtils.join(" & ", names)));
        progress.setProgress(Math.max(0, Math.min(100, sharedPercent)));
        percent.setText(repo.sharedTarget > 0 ? getString(R.string.shared_goal_pct, sharedPercent) : "");
        membersCount.setText(getString(R.string.members_count_fmt, members.size()));
        bindMembers(members);
        bindPending();

        binding = true;
        switchAdmin.setChecked(Boolean.TRUE.equals(repo.sharedSettings().get("adminApproval")));
        switchNotifyAll.setChecked(Boolean.TRUE.equals(repo.sharedSettings().get("notifyAll")));
        switchInvite.setChecked(Boolean.TRUE.equals(repo.sharedSettings().get("memberInvite")));
        binding = false;
        approvalSub.setText(repo.fund.approvalThreshold != null
                ? getString(R.string.approval_sub_on_fmt, Money.format(repo.fund.approvalThreshold))
                : getString(R.string.approval_sub_off));
        notifySub.setText(R.string.notify_all_sub);
        inviteSub.setText(repo.fund.membersCanInvite ? R.string.invite_sub_on : R.string.invite_sub_off);

        bindActivity();
    }

    private void bindMembers(List<MemberSummary> members) {
        long total = 0;
        for (MemberSummary m : members) total += m.contribution;
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        membersList.removeAllViews();
        for (int i = 0; i < members.size(); i++) {
            MemberSummary m = members.get(i);
            View row = inflater.inflate(R.layout.item_member, membersList, false);
            row.findViewById(R.id.memberDivider).setVisibility(i == 0 ? View.GONE : View.VISIBLE);
            String name = m.displayName == null || m.displayName.trim().isEmpty() ? "Thành viên" : m.displayName.trim();
            TextView avatar = row.findViewById(R.id.memberAvatar);
            Ui.bindInitial(avatar, name);
            boolean owner = "owner".equals(m.role);
            if (!owner) {
                avatar.setBackgroundResource(R.drawable.bg_avatar_alt);
                avatar.setTextColor(ContextCompat.getColor(requireContext(), R.color.jade_dark));
            }
            boolean mine = m.userId != null && m.userId.equals(repo.myId());
            ((TextView) row.findViewById(R.id.memberName)).setText(mine ? getString(R.string.member_you_fmt, name) : name);
            ((TextView) row.findViewById(R.id.memberRole)).setText(owner ? R.string.member_owner : R.string.member_member);
            ((TextView) row.findViewById(R.id.memberAmount)).setText(Money.format(m.contribution));
            ((TextView) row.findViewById(R.id.memberPct)).setText(getString(R.string.member_share,
                    total > 0 ? (int) Math.round(m.contribution * 100d / total) : 0));
            membersList.addView(row);
        }
    }

    /** Khoản chi chờ duyệt: chủ quỹ duyệt / từ chối, người gửi huỷ được yêu cầu của mình. */
    private void bindPending() {
        List<ExpenseRequest> pending = repo.pendingRequests();
        pendingSection.setVisibility(pending.isEmpty() ? View.GONE : View.VISIBLE);
        pendingTitle.setText(getString(R.string.pending_title_count_fmt, pending.size()));
        pendingList.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        boolean owner = repo.isFundOwner();
        for (int i = 0; i < pending.size(); i++) {
            ExpenseRequest r = pending.get(i);
            View row = inflater.inflate(R.layout.item_pending_request, pendingList, false);
            row.findViewById(R.id.pendingDivider).setVisibility(i == 0 ? View.GONE : View.VISIBLE);
            String title = firstNonEmpty(r.merchantName, r.note, r.category == null ? null : r.category.name);
            String who = r.requester != null && r.requester.displayName != null ? r.requester.displayName : "Thành viên";
            ((TextView) row.findViewById(R.id.pendingTitle)).setText(title);
            ((TextView) row.findViewById(R.id.pendingMeta)).setText(getString(R.string.pending_meta_fmt, who, Dates.full(r.occurredOn)));
            ((TextView) row.findViewById(R.id.pendingAmount)).setText(Money.formatSigned(-r.amount));
            TextView approve = row.findViewById(R.id.pendingApprove);
            TextView reject = row.findViewById(R.id.pendingReject);
            boolean mine = r.requestedBy != null && r.requestedBy.equals(repo.myId());
            if (owner) {
                approve.setOnClickListener(v -> repo.reviewRequest(r.id, true, null));
                reject.setOnClickListener(v -> confirmReject(r));
            } else if (mine) {
                approve.setVisibility(View.GONE);
                reject.setText(R.string.pending_cancel);
                reject.setOnClickListener(v -> repo.cancelRequest(r.id));
            } else {
                approve.setVisibility(View.GONE);
                reject.setVisibility(View.GONE);
                ((TextView) row.findViewById(R.id.pendingMeta)).append(" · " + getString(R.string.pending_waiting));
            }
            pendingList.addView(row);
        }
    }

    private void confirmReject(ExpenseRequest r) {
        EditText note = input(getString(R.string.pending_reject), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle(R.string.pending_reject)
                .setView(wrap(note))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.pending_reject, (d, w) -> repo.reviewRequest(r.id, false, note.getText().toString()))
                .show();
    }

    private void editThreshold() {
        EditText amount = input(getString(R.string.approval_threshold_hint), InputType.TYPE_CLASS_NUMBER);
        if (repo.fund != null && repo.fund.approvalThreshold != null) amount.setText(String.valueOf(repo.fund.approvalThreshold));
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle(R.string.approval_threshold_title)
                .setView(wrap(amount))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    long value = Money.parseAmount(amount.getText().toString());
                    if (value > 0) repo.setApprovalThreshold(value);
                })
                .show();
    }

    private void invite() {
        repo.createInvite(code -> {
            if (!isAdded() || repo.fund == null) return;
            String fund = repo.fund.name;
            new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                    .setTitle(R.string.invite_code_title)
                    .setMessage(getString(R.string.invite_code_body, code))
                    .setNegativeButton(R.string.action_close_simple, null)
                    .setPositiveButton(R.string.invite_share, (d, w) -> {
                        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_TEXT, getString(R.string.invite_share_text, fund, code));
                        startActivity(Intent.createChooser(send, getString(R.string.invite_share)));
                    })
                    .show();
        });
    }

    private void bindActivity() {
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        activityList.removeAllViews();
        List<SharedActivity> items = repo.sharedActivity();
        for (int i = 0; i < items.size(); i++) {
            SharedActivity activity = items.get(i);
            View row = inflater.inflate(R.layout.item_shared_activity, activityList, false);
            TextView title = row.findViewById(R.id.activityTitle);
            TextView meta = row.findViewById(R.id.activityMeta);
            TextView amount = row.findViewById(R.id.activityAmount);
            ImageView icon = row.findViewById(R.id.activityIcon);
            View iconTile = row.findViewById(R.id.activityIconTile);

            title.setText(activity.title);
            meta.setText(activity.meta);
            amount.setText(Money.formatSigned(activity.amount));
            amount.setTextColor(ContextCompat.getColor(requireContext(),
                    activity.isContribution() ? R.color.jade : R.color.ink));

            iconTile.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(),
                    activity.isContribution() ? R.color.cat_food_soft : R.color.cat_shop_soft)));
            icon.setImageResource(activity.isContribution() ? R.drawable.ic_income : R.drawable.ic_shop);
            icon.setColorFilter(ContextCompat.getColor(requireContext(),
                    activity.isContribution() ? R.color.jade : R.color.cat_shop));
            row.findViewById(R.id.activityDivider).setVisibility(
                    i == items.size() - 1 ? View.GONE : View.VISIBLE);
            row.setOnClickListener(v -> {
                if (activity.id != null && repo.find(activity.id) != null) {
                    TransactionDetailSheet.newInstance(activity.id)
                            .show(getParentFragmentManager(), "detail");
                }
            });
            activityList.addView(row);
        }
    }

    /** Thẻ "chưa có quỹ": tạo quỹ mới hoặc nhập mã mời (F3.1). */
    private View buildEmptyCard() {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        int pad = Ui.dp(requireContext(), 18);
        card.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(requireContext());
        title.setText(R.string.shared_none_title);
        title.setTextAppearance(R.style.TextAppearance_Nep_CardTitle);
        TextView body = new TextView(requireContext());
        body.setText(R.string.shared_none_caption);
        body.setTextAppearance(R.style.TextAppearance_Nep_Helper);
        body.setPadding(0, Ui.dp(requireContext(), 4), 0, Ui.dp(requireContext(), 14));
        com.google.android.material.button.MaterialButton create =
                new com.google.android.material.button.MaterialButton(requireContext());
        create.setText(R.string.fund_create);
        styleButton(create, true);
        com.google.android.material.button.MaterialButton join =
                new com.google.android.material.button.MaterialButton(requireContext());
        join.setText(R.string.fund_join);
        styleButton(join, false);
        create.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).showCreateFund();
        });
        join.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).showJoinFund();
        });
        card.addView(title);
        card.addView(body);
        card.addView(create, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 48)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(requireContext(), 48));
        lp.topMargin = Ui.dp(requireContext(), 8);
        card.addView(join, lp);
        return card;
    }

    private void styleButton(com.google.android.material.button.MaterialButton b, boolean primary) {
        b.setGravity(android.view.Gravity.CENTER);
        b.setAllCaps(false);
        b.setCornerRadius(Ui.dp(requireContext(), 14));
        b.setInsetTop(0);
        b.setInsetBottom(0);
        b.setPadding(0, 0, 0, 0);
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.ibm_plex_sans_semibold));
        b.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), primary ? R.color.jade_fill : R.color.surface)));
        b.setTextColor(ContextCompat.getColor(requireContext(), primary ? R.color.white : R.color.ink));
        if (!primary) {
            b.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.line_strong)));
            b.setStrokeWidth(Ui.dp(requireContext(), 1));
        }
    }

    private EditText input(String hint, int type) {
        EditText e = new EditText(requireContext());
        e.setHint(hint);
        e.setInputType(type);
        e.setSingleLine(true);
        return e;
    }

    private View wrap(EditText e) {
        FrameLayout box = new FrameLayout(requireContext());
        int pad = Ui.dp(requireContext(), 20);
        box.setPadding(pad, Ui.dp(requireContext(), 8), pad, 0);
        box.addView(e);
        return box;
    }

    private void toast(String message) {
        if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).showToast(message);
    }

    public void showFundPicker() {
        if (getContext() == null) return;
        List<vn.hoanglan.qlct.data.model.Ledger> funds = repo.sharedFunds();

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_list, null);
        TextView titleView = dialogView.findViewById(R.id.dialogTitle);
        TextView subtitleView = dialogView.findViewById(R.id.dialogSubtitle);
        LinearLayout itemsContainer = dialogView.findViewById(R.id.dialogItems);

        titleView.setText("Quỹ chung của bạn");
        subtitleView.setText("Chọn quỹ đang theo dõi hoặc tạo / tham gia quỹ mới");

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (vn.hoanglan.qlct.data.model.Ledger f : funds) {
            View row = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ImageView icon = row.findViewById(R.id.optionIcon);
            TextView title = row.findViewById(R.id.optionTitle);
            TextView subtitle = row.findViewById(R.id.optionSubtitle);
            ImageView check = row.findViewById(R.id.optionCheck);

            boolean isCurrent = repo.fund != null && repo.fund.id.equals(f.id);
            icon.setImageResource(R.drawable.ic_users);
            title.setText(f.name);
            subtitle.setText(f.isOwner() ? "Chủ quỹ · Có toàn quyền quản trị" : "Thành viên · Xem và đóng góp");
            check.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
            row.setBackgroundResource(isCurrent ? R.drawable.bg_card_selected : R.drawable.bg_card);

            row.setOnClickListener(v -> {
                repo.selectFund(f);
                dialog.dismiss();
            });
            itemsContainer.addView(row);
        }

        // Action: Tạo quỹ chung
        View createRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
        ((ImageView) createRow.findViewById(R.id.optionIcon)).setImageResource(R.drawable.ic_plus);
        ((TextView) createRow.findViewById(R.id.optionTitle)).setText(R.string.fund_create);
        ((TextView) createRow.findViewById(R.id.optionSubtitle)).setText("Khởi tạo quỹ mới và mời thành viên");
        createRow.setOnClickListener(v -> {
            dialog.dismiss();
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).showCreateFund();
        });
        itemsContainer.addView(createRow);

        // Action: Nhập mã mời
        View joinRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
        ((ImageView) joinRow.findViewById(R.id.optionIcon)).setImageResource(R.drawable.ic_key);
        ((TextView) joinRow.findViewById(R.id.optionTitle)).setText(R.string.fund_join);
        ((TextView) joinRow.findViewById(R.id.optionSubtitle)).setText("Tham gia quỹ bằng mã mời 8 ký tự");
        joinRow.setOnClickListener(v -> {
            dialog.dismiss();
            if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).showJoinFund();
        });
        itemsContainer.addView(joinRow);

        dialog.show();
    }

    private void bindFundsCarousel(List<vn.hoanglan.qlct.data.model.Ledger> funds) {
        if (fundsCarousel == null) return;
        fundsCarousel.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (vn.hoanglan.qlct.data.model.Ledger f : funds) {
            View card = inflater.inflate(R.layout.item_fund_card, fundsCarousel, false);
            TextView roleView = card.findViewById(R.id.fundCardRole);
            TextView activeBadge = card.findViewById(R.id.fundCardActiveBadge);
            TextView nameView = card.findViewById(R.id.fundCardName);
            TextView balanceView = card.findViewById(R.id.fundCardBalance);
            TextView membersView = card.findViewById(R.id.fundCardMembers);

            boolean isActive = repo.fund != null && repo.fund.id.equals(f.id);
            card.setBackgroundResource(isActive ? R.drawable.bg_card_selected : R.drawable.bg_card);
            activeBadge.setVisibility(isActive ? View.VISIBLE : View.GONE);

            boolean isOwner = f.isOwner();
            roleView.setText(isOwner ? "Chủ quỹ" : "Thành viên");
            roleView.setBackgroundResource(isOwner ? R.drawable.bg_badge_gold_soft : R.drawable.bg_badge_personal_soft);
            roleView.setTextColor(ContextCompat.getColor(requireContext(), isOwner ? R.color.gold : R.color.muted));

            nameView.setText(f.name);
            balanceView.setText(isActive ? Money.format(repo.sharedBalance) : "Chạm để xem");
            membersView.setText(isActive && repo.members().size() > 0 ? (repo.members().size() + " thành viên") : "Quỹ chung");

            card.setOnClickListener(v -> {
                if (!isActive) {
                    repo.selectFund(f);
                }
            });
            fundsCarousel.addView(card);
        }
    }

    private void showFundSettings() {
        if (repo.fund == null || getContext() == null) return;
        boolean isOwner = repo.isFundOwner();

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_list, null);
        TextView titleView = dialogView.findViewById(R.id.dialogTitle);
        TextView subtitleView = dialogView.findViewById(R.id.dialogSubtitle);
        LinearLayout itemsContainer = dialogView.findViewById(R.id.dialogItems);

        titleView.setText("Quản lý: " + repo.fund.name);
        subtitleView.setText(isOwner ? "Thiết lập mục tiêu và thông tin quỹ" : "Tùy chọn dành cho thành viên");

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());

        if (isOwner) {
            // Đặt / Đổi mục tiêu
            View goalRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ((ImageView) goalRow.findViewById(R.id.optionIcon)).setImageResource(R.drawable.ic_target);
            ((TextView) goalRow.findViewById(R.id.optionTitle)).setText("Mục tiêu tháng của quỹ");
            ((TextView) goalRow.findViewById(R.id.optionSubtitle)).setText("Đặt hoặc đổi ngân sách chi tiêu hàng tháng");
            goalRow.setOnClickListener(v -> {
                dialog.dismiss();
                editGoal();
            });
            itemsContainer.addView(goalRow);

            // Đổi tên quỹ
            View renameRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ((ImageView) renameRow.findViewById(R.id.optionIcon)).setImageResource(R.drawable.ic_edit);
            ((TextView) renameRow.findViewById(R.id.optionTitle)).setText("Đổi tên quỹ");
            ((TextView) renameRow.findViewById(R.id.optionSubtitle)).setText("Cập nhật tên gọi hiển thị của quỹ chung");
            renameRow.setOnClickListener(v -> {
                dialog.dismiss();
                renameFund();
            });
            itemsContainer.addView(renameRow);

            // Giải tán quỹ
            View deleteRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ImageView deleteIcon = deleteRow.findViewById(R.id.optionIcon);
            deleteIcon.setImageResource(R.drawable.ic_trash);
            deleteIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.red)));
            deleteRow.findViewById(R.id.optionIconTile).setBackgroundResource(R.drawable.bg_field_error);
            TextView deleteTitle = deleteRow.findViewById(R.id.optionTitle);
            deleteTitle.setText("Giải tán quỹ này");
            deleteTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.red));
            ((TextView) deleteRow.findViewById(R.id.optionSubtitle)).setText("Xoá toàn bộ dữ liệu quỹ khỏi hệ thống");
            deleteRow.setOnClickListener(v -> {
                dialog.dismiss();
                confirmDeleteFund();
            });
            itemsContainer.addView(deleteRow);
        } else {
            // Rời quỹ
            View leaveRow = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ImageView leaveIcon = leaveRow.findViewById(R.id.optionIcon);
            leaveIcon.setImageResource(R.drawable.ic_arrow_right);
            leaveIcon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.red)));
            leaveRow.findViewById(R.id.optionIconTile).setBackgroundResource(R.drawable.bg_field_error);
            TextView leaveTitle = leaveRow.findViewById(R.id.optionTitle);
            leaveTitle.setText("Rời khỏi quỹ này");
            leaveTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.red));
            ((TextView) leaveRow.findViewById(R.id.optionSubtitle)).setText("Ngừng tham gia và huỷ truy cập quỹ");
            leaveRow.setOnClickListener(v -> {
                dialog.dismiss();
                confirmLeaveFund();
            });
            itemsContainer.addView(leaveRow);
        }

        dialog.show();
    }

    private void editGoal() {
        if (repo.fund == null) return;
        EditText input = input("Ví dụ: 20000000", InputType.TYPE_CLASS_NUMBER);
        if (repo.sharedTarget > 0) input.setText(String.valueOf(repo.sharedTarget));
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle("Mục tiêu tháng của quỹ (₫)")
                .setView(wrap(input))
                .setNegativeButton(R.string.action_cancel, null)
                .setNeutralButton("Bỏ mục tiêu", (d, w) -> repo.setFundGoal(null))
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String s = input.getText().toString().trim();
                    if (!s.isEmpty()) {
                        repo.setFundGoal(Money.parseAmount(s));
                    }
                })
                .show();
    }

    private void renameFund() {
        if (repo.fund == null) return;
        EditText input = input("Tên quỹ mới", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setText(repo.fund.name);
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle("Đổi tên quỹ")
                .setView(wrap(input))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    String n = input.getText().toString().trim();
                    if (!n.isEmpty()) repo.renameFund(n);
                })
                .show();
    }

    private void confirmLeaveFund() {
        if (repo.fund == null) return;
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle("Rời quỹ")
                .setMessage("Bạn có chắc chắn muốn rời khỏi quỹ \"" + repo.fund.name + "\"?")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Rời quỹ", (d, w) -> repo.leaveFund(repo.fund.id))
                .show();
    }

    private void confirmDeleteFund() {
        if (repo.fund == null) return;
        new MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle("Giải tán quỹ")
                .setMessage("Bạn có chắc muốn xoá/giải tán quỹ \"" + repo.fund.name + "\"? Toàn bộ dữ liệu quỹ sẽ bị xoá.")
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton("Giải tán", (d, w) -> repo.deleteFund(repo.fund.id))
                .show();
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) if (v != null && !v.trim().isEmpty()) return v.trim();
        return "Khoản chi";
    }
}
