package vn.hoanglan.qlct.nep.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.util.Money;

public class ContributionSheet extends BottomSheetDialogFragment {

    private EditText amount;
    private View shell;
    private TextView error;
    private TextView hint;
    private LinearLayout minhChoice;
    private LinearLayout lanChoice;
    private final String member = "";

    public ContributionSheet() {
        super(R.layout.sheet_contribution);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return super.onCreateView(inflater, container, savedInstanceState);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        amount = view.findViewById(R.id.contributionAmount);
        shell = view.findViewById(R.id.contributionAmountShell);
        error = view.findViewById(R.id.contributionAmountError);
        hint = view.findViewById(R.id.contributionHint);
        minhChoice = view.findViewById(R.id.memberMinhChoice);
        lanChoice = view.findViewById(R.id.memberLanChoice);

        view.findViewById(R.id.contributionClose).setOnClickListener(v -> dismiss());
        // Đóng góp luôn đứng tên người đang đăng nhập (server đặt created_by = auth.uid()): chỉ hiện chính mình.
        Repo repo = Repo.get(requireContext());
        String me = repo.displayName() == null ? getString(R.string.member_member) : repo.displayName();
        Ui.bindInitial(view.findViewById(R.id.contribAvatar), me);
        ((TextView) view.findViewById(R.id.contribName)).setText(me);
        minhChoice.setSelected(true);
        lanChoice.setVisibility(View.GONE);
        hint.setText(getString(R.string.contribution_hint_me_fmt, repo.fund == null ? "" : repo.fund.name));
        view.findViewById(R.id.contributionSave).setOnClickListener(v -> save());
    }

    @Override
    public void onStart() {
        super.onStart();
        SheetUtil.expand(this);
    }

    private void save() {
        long value = Money.parseAmount(amount.getText().toString());
        if (value <= 0) {
            Ui.setFieldError(requireContext(), error, shell, amount,
                    getString(R.string.contribution_positive));
            return;
        }
        Ui.setFieldError(requireContext(), error, shell, amount, "");
        Repo.get(requireContext()).contribute(member, value);
        dismiss();
        SheetUtil.toast(this, getString(R.string.toast_contributed_me_fmt, Money.format(value)));
    }
}
