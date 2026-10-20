package vn.linhdo.qlct.ui.transaction;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import vn.linhdo.qlct.R;
import vn.linhdo.qlct.data.model.Category;
import vn.linhdo.qlct.databinding.ItemCategoryTileBinding;
import vn.linhdo.qlct.ui.common.Ui;

/**
 * Lưới danh mục của form (docs/ui-redesign "Thêm / sửa giao dịch"): 7 danh mục đầu theo thứ tự sẵn có, ô thứ 8
 * là "Tất cả…" mở danh sách đầy đủ. Danh mục đang chọn mà nằm ngoài 7 ô đầu thì thế vào ô thứ 7 để luôn thấy.
 */
public class CategoryGridAdapter extends RecyclerView.Adapter<CategoryGridAdapter.Holder> {
    static final int VISIBLE = 7;

    public interface Listener {
        void pick(Category c);

        void more();
    }

    private final Listener listener;
    private final List<Category> shown = new ArrayList<>();
    private String selectedId;

    public CategoryGridAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<Category> all, String selectedId) {
        this.selectedId = selectedId;
        shown.clear();
        for (int i = 0; i < all.size() && shown.size() < VISIBLE; i++) shown.add(all.get(i));
        if (selectedId != null && !contains(shown, selectedId)) {
            for (Category c : all) {
                if (c.id.equals(selectedId)) {
                    if (shown.size() == VISIBLE) shown.set(VISIBLE - 1, c);
                    else shown.add(c);
                    break;
                }
            }
        }
        notifyDataSetChanged();
    }

    private static boolean contains(List<Category> list, String id) {
        for (Category c : list) if (c.id.equals(id)) return true;
        return false;
    }

    @Override
    public int getItemCount() {
        return shown.size() + 1;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemCategoryTileBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Context ctx = h.b.getRoot().getContext();
        GradientDrawable bg = (GradientDrawable) h.b.tile.getBackground().mutate();
        float density = ctx.getResources().getDisplayMetrics().density;
        if (position == shown.size()) {
            h.b.name.setText("Tất cả…");
            h.b.name.setTextColor(ContextCompat.getColor(ctx, R.color.text_2));
            int grey = ContextCompat.getColor(ctx, R.color.text_2);
            h.b.icon.setImageResource(R.drawable.ic_cat_more_horiz);
            h.b.icon.setImageTintList(android.content.res.ColorStateList.valueOf(grey));
            h.b.icon.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.surface_2)));
            Ui.visible(h.b.icon, true);
            Ui.visible(h.b.avatar, false);
            bg.setColor(0);
            bg.setStroke((int) (1.5f * density), 0);
            h.b.tile.setContentDescription("Xem tất cả danh mục");
            h.b.tile.setOnClickListener(v -> listener.more());
            return;
        }
        Category c = shown.get(position);
        boolean on = c.id.equals(selectedId);
        int color = ContextCompat.getColor(ctx, Ui.categoryColor(c));
        Ui.categoryTile(h.b.icon, h.b.avatar, c);
        h.b.name.setText(c.name);
        h.b.name.setTextColor(ContextCompat.getColor(ctx, on ? R.color.text : R.color.text_2));
        bg.setColor(on ? (color & 0x00FFFFFF) | 0x1A000000 : 0);
        bg.setStroke((int) (1.5f * density), on ? color : 0);
        h.b.tile.setSelected(on);
        h.b.tile.setContentDescription(c.name + (on ? ", đang chọn" : ""));
        h.b.tile.setOnClickListener(v -> listener.pick(c));
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemCategoryTileBinding b;

        Holder(ItemCategoryTileBinding b) {
            super(b.getRoot());
            this.b = b;
        }
    }
}
