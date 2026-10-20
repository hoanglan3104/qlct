package vn.linhdo.qlct.ui.notification;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.MutableLiveData;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.core.ApiException;
import vn.linhdo.qlct.core.AppExecutors;
import vn.linhdo.qlct.core.DateUtils;
import vn.linhdo.qlct.data.model.NotificationItem;
import vn.linhdo.qlct.data.repo.NotificationRepository;
import vn.linhdo.qlct.databinding.FragmentListBinding;
import vn.linhdo.qlct.databinding.ItemNotificationBinding;
import vn.linhdo.qlct.ui.common.Ui;

/** Danh sách thông báo trong app (DESIGN D9) — xem được kể cả khi tắt push. */
@AndroidEntryPoint
public class NotificationsFragment extends Fragment {
    @Inject
    NotificationRepository notifications;
    @Inject
    AppExecutors executors;

    private FragmentListBinding b;
    private final MutableLiveData<List<NotificationItem>> items = new MutableLiveData<>(new ArrayList<>());
    private Adapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        b = FragmentListBinding.inflate(inflater, container, false);
        return b.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        adapter = new Adapter(this::open);
        b.list.setLayoutManager(new LinearLayoutManager(requireContext()));
        b.list.setAdapter(adapter);
        b.action.setText("Đánh dấu đã đọc tất cả");
        b.action.setOnClickListener(v -> run(() -> {
            notifications.markAllRead();
            load();
        }));
        b.refresh.setOnRefreshListener(this::load);
        b.empty.setText("Chưa có thông báo nào.");
        items.observe(getViewLifecycleOwner(), list -> {
            adapter.submitList(list);
            Ui.visible(b.empty, list.isEmpty());
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        load();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        b = null;
    }

    private void load() {
        if (b != null) b.refresh.setRefreshing(true);
        run(() -> items.postValue(notifications.list()));
    }

    private void open(NotificationItem n) {
        if (!n.isRead()) run(() -> {
            notifications.markRead(n.id);
            items.postValue(notifications.list());
        });
        if (n.payload != null && n.payload.has("transaction_id")) {
            Bundle args = new Bundle();
            args.putString("transactionId", n.payload.get("transaction_id").getAsString());
            NavHostFragment.findNavController(this).navigate(R.id.transactionDetailFragment, args);
        } else if (n.kind.startsWith("budget")) {
            NavHostFragment.findNavController(this).navigate(R.id.budgetFragment);
        }
    }

    private interface Task {
        void run() throws ApiException;
    }

    private void run(Task task) {
        executors.io(() -> {
            try {
                task.run();
            } catch (ApiException e) {
                executors.main(() -> {
                    if (b != null) Ui.snack(b.getRoot(), e.getMessage());
                });
            } finally {
                executors.main(() -> {
                    if (b != null) b.refresh.setRefreshing(false);
                });
            }
        });
    }

    static final class Adapter extends ListAdapter<NotificationItem, Adapter.Holder> {
        interface OnClick {
            void open(NotificationItem n);
        }

        private final OnClick onClick;

        Adapter(OnClick onClick) {
            super(new DiffUtil.ItemCallback<NotificationItem>() {
                @Override
                public boolean areItemsTheSame(@NonNull NotificationItem a, @NonNull NotificationItem b) {
                    return a.id.equals(b.id);
                }

                @Override
                public boolean areContentsTheSame(@NonNull NotificationItem a, @NonNull NotificationItem b) {
                    return a.isRead() == b.isRead();
                }
            });
            this.onClick = onClick;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(ItemNotificationBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            NotificationItem n = getItem(position);
            h.b.title.setText(n.title);
            h.b.body.setText(n.body);
            h.b.time.setText(DateUtils.displayDateTime(n.createdAt));
            h.b.unread.setVisibility(n.isRead() ? View.INVISIBLE : View.VISIBLE);
            h.b.getRoot().setOnClickListener(v -> onClick.open(n));
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final ItemNotificationBinding b;

            Holder(ItemNotificationBinding b) {
                super(b.getRoot());
                this.b = b;
            }
        }
    }
}
