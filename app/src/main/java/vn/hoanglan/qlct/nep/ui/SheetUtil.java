package vn.hoanglan.qlct.nep.ui;

import vn.hoanglan.qlct.R;
import android.graphics.Color;
import android.widget.FrameLayout;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

final class SheetUtil {
    private SheetUtil() {
    }

    static void expand(BottomSheetDialogFragment fragment) {
        if (!(fragment.getDialog() instanceof BottomSheetDialog)) {
            return;
        }
        BottomSheetDialog dialog = (BottomSheetDialog) fragment.getDialog();
        FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet == null) {
            return;
        }
        sheet.setBackgroundColor(Color.TRANSPARENT);
        BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
        behavior.setSkipCollapsed(true);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setDraggable(true);
    }

    static void toast(BottomSheetDialogFragment fragment, String message) {
        if (fragment.getActivity() instanceof vn.hoanglan.qlct.nep.MainActivity) {
            ((vn.hoanglan.qlct.nep.MainActivity) fragment.getActivity()).showToast(message);
        }
    }
}
