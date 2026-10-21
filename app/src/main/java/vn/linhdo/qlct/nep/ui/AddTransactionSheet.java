package vn.linhdo.qlct.nep.ui;

import android.animation.ObjectAnimator;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import vn.linhdo.qlct.R;
import vn.linhdo.qlct.nep.data.CategoryInfo;
import vn.linhdo.qlct.nep.data.Repo;
import vn.linhdo.qlct.nep.data.Transaction;
import vn.linhdo.qlct.nep.util.Dates;
import vn.linhdo.qlct.nep.util.Money;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class AddTransactionSheet extends BottomSheetDialogFragment {

    private static final String ARG_TAB = "tab";

    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView tabManual;
    private TextView tabReceipt;
    private TextView tabProduct;
    private View panelManual;
    private View panelReceipt;
    private View panelProduct;

    private TextView typeExpense;
    private TextView typeIncome;
    private EditText amount;
    private View amountShell;
    private TextView amountError;
    private EditText name;
    private View nameShell;
    private TextView nameError;
    private Spinner category;
    private TextView date;
    private EditText note;

    private View receiptUploadZone;
    private View receiptPreviewWrap;
    private ImageView receiptPreview;
    private View receiptDemo;
    private MaterialButton startOcr;
    private View ocrStatus;
    private ProgressBar ocrProgress;
    private View ocrForm;
    private TextView ocrConfidence;
    private String ocrTime;
    private EditText ocrAmount;
    private View ocrAmountShell;
    private TextView ocrAmountError;
    private EditText ocrName;
    private View ocrNameShell;
    private TextView ocrNameError;
    private Spinner ocrCategory;
    private TextView ocrDate;

    private View productUploadZone;
    private View productPreviewWrap;
    private ImageView productPreview;
    private EditText productName;
    private View productNameShell;
    private TextView productNameError;
    private EditText productPrice;
    private View productPriceShell;
    private TextView productPriceError;
    private Spinner productCategory;
    private TextView productDate;

    private Uri pendingReceiptCameraUri;
    private Uri pendingProductCameraUri;
    private final ActivityResultLauncher<String> receiptPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::showPickedReceipt);
    private final ActivityResultLauncher<String> productPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::showPickedProduct);
    private final ActivityResultLauncher<Uri> receiptCameraLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (Boolean.TRUE.equals(success) && pendingReceiptCameraUri != null) {
                    showPickedReceipt(pendingReceiptCameraUri);
                }
            });
    private final ActivityResultLauncher<Uri> productCameraLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (Boolean.TRUE.equals(success) && pendingProductCameraUri != null) {
                    showPickedProduct(pendingProductCameraUri);
                }
            });

    private String activeTab = "manual";
    private String manualType = "expense";
    private String manualDateIso = Dates.today();
    private String ocrDateIso = Dates.today();
    private String productDateIso = Dates.today();
    private boolean receiptReady;
    private boolean productHasPhoto;
    private android.net.Uri receiptUri;
    private android.net.Uri productUri;
    /** Kết quả AI đọc gần nhất: ảnh đã tải lên + món hàng, gắn vào giao dịch khi lưu. */
    private String scannedAttachmentId;
    private final java.util.List<vn.linhdo.qlct.data.model.TransactionItem> scannedItems = new java.util.ArrayList<>();

    private vn.linhdo.qlct.data.model.Ledger targetLedger;
    private View destinationWrap;
    private TextView destinationName;
    private ImageView destinationIcon;

    public AddTransactionSheet() {
        super(R.layout.sheet_add_transaction);
    }

    public static AddTransactionSheet newInstance(String tab) {
        AddTransactionSheet sheet = new AddTransactionSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TAB, tab);
        sheet.setArguments(args);
        return sheet;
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

        tabManual = view.findViewById(R.id.addTabManual);
        tabReceipt = view.findViewById(R.id.addTabReceipt);
        tabProduct = view.findViewById(R.id.addTabProduct);
        panelManual = view.findViewById(R.id.addPanelManual);
        panelReceipt = view.findViewById(R.id.addPanelReceipt);
        panelProduct = view.findViewById(R.id.addPanelProduct);

        typeExpense = view.findViewById(R.id.manualExpense);
        typeIncome = view.findViewById(R.id.manualIncome);
        amount = view.findViewById(R.id.manualAmount);
        amountShell = view.findViewById(R.id.manualAmountShell);
        amountError = view.findViewById(R.id.manualAmountError);
        name = view.findViewById(R.id.manualName);
        nameShell = view.findViewById(R.id.manualNameShell);
        nameError = view.findViewById(R.id.manualNameError);
        category = view.findViewById(R.id.manualCategory);
        date = view.findViewById(R.id.manualDate);
        note = view.findViewById(R.id.manualNote);

        receiptUploadZone = view.findViewById(R.id.receiptUploadZone);
        receiptPreviewWrap = view.findViewById(R.id.receiptPreviewWrap);
        receiptPreview = view.findViewById(R.id.receiptPreviewImg);
        receiptDemo = view.findViewById(R.id.receiptDemo);
        startOcr = view.findViewById(R.id.startOcr);
        ocrStatus = view.findViewById(R.id.ocrStatus);
        ocrProgress = view.findViewById(R.id.ocrProgress);
        ocrForm = view.findViewById(R.id.ocrForm);
        ocrAmount = view.findViewById(R.id.ocrAmount);
        ocrAmountShell = view.findViewById(R.id.ocrAmountShell);
        ocrAmountError = view.findViewById(R.id.ocrAmountError);
        ocrName = view.findViewById(R.id.ocrName);
        ocrNameShell = view.findViewById(R.id.ocrNameShell);
        ocrNameError = view.findViewById(R.id.ocrNameError);
        ocrCategory = view.findViewById(R.id.ocrCategory);
        ocrDate = view.findViewById(R.id.ocrDate);
        ocrConfidence = view.findViewById(R.id.ocrConfidence);

        productUploadZone = view.findViewById(R.id.productUploadZone);
        productPreviewWrap = view.findViewById(R.id.productPreviewWrap);
        productPreview = view.findViewById(R.id.productPreviewImg);
        productName = view.findViewById(R.id.productName);
        productNameShell = view.findViewById(R.id.productNameShell);
        productNameError = view.findViewById(R.id.productNameError);
        productPrice = view.findViewById(R.id.productPrice);
        productPriceShell = view.findViewById(R.id.productPriceShell);
        productPriceError = view.findViewById(R.id.productPriceError);
        productCategory = view.findViewById(R.id.productCategory);
        productDate = view.findViewById(R.id.productDate);



        view.findViewById(R.id.addClose).setOnClickListener(v -> dismiss());
        tabManual.setOnClickListener(v -> selectTab("manual"));
        tabReceipt.setOnClickListener(v -> selectTab("receipt"));
        tabProduct.setOnClickListener(v -> selectTab("product"));
        typeExpense.setOnClickListener(v -> setManualType("expense"));
        typeIncome.setOnClickListener(v -> setManualType("income"));

        fillCategories(category, false, "Sinh hoạt");
        fillCategories(ocrCategory, false, "Sinh hoạt");
        fillCategories(productCategory, false, "Mua sắm");

        setupDate(date, Dates.today(), iso -> manualDateIso = iso);
        setupDate(ocrDate, Dates.today(), iso -> ocrDateIso = iso);
        setupDate(productDate, Dates.today(), iso -> productDateIso = iso);

        view.findViewById(R.id.manualSave).setOnClickListener(v -> saveManual());
        view.findViewById(R.id.ocrSave).setOnClickListener(v -> saveOcr());
        view.findViewById(R.id.productSave).setOnClickListener(v -> saveProduct());

        View receiptCameraBtn = view.findViewById(R.id.receiptCameraBtn);
        if (receiptCameraBtn != null) {
            receiptCameraBtn.setOnClickListener(v -> takeReceiptPhoto());
        }
        View productCameraBtn = view.findViewById(R.id.productCameraBtn);
        if (productCameraBtn != null) {
            productCameraBtn.setOnClickListener(v -> takeProductPhoto());
        }

        view.findViewById(R.id.receiptPick).setOnClickListener(v -> receiptPicker.launch("image/*"));
        view.findViewById(R.id.replaceReceipt).setOnClickListener(v -> showImageSourceDialog(true));
        receiptUploadZone.setOnClickListener(v -> showImageSourceDialog(true));

        view.findViewById(R.id.productPick).setOnClickListener(v -> productPicker.launch("image/*"));
        view.findViewById(R.id.replaceProduct).setOnClickListener(v -> showImageSourceDialog(false));
        productUploadZone.setOnClickListener(v -> showImageSourceDialog(false));

        // Bản thật không có hoá đơn mẫu: chỉ đọc ảnh người dùng chọn.
        view.findViewById(R.id.useSampleReceipt).setVisibility(View.GONE);

        startOcr.setOnClickListener(v -> runOcr());

        setManualType("expense");
        destinationWrap = view.findViewById(R.id.addDestinationWrap);
        destinationName = view.findViewById(R.id.addDestinationName);
        destinationIcon = view.findViewById(R.id.addDestinationIcon);
        targetLedger = repo().personalLedger();
        updateDestinationUi();
        if (destinationWrap != null) {
            destinationWrap.setOnClickListener(v -> showDestinationPicker());
        }

        String requested = getArguments() == null ? "manual" : getArguments().getString(ARG_TAB, "manual");
        selectTab(requested);
    }

    private void showDestinationPicker() {
        List<vn.linhdo.qlct.data.model.Ledger> options = new ArrayList<>();
        vn.linhdo.qlct.data.model.Ledger personal = repo().personalLedger();
        if (personal != null) options.add(personal);
        options.addAll(repo().sharedFunds());
        if (options.isEmpty() || getContext() == null) return;

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_list, null);
        TextView titleView = dialogView.findViewById(R.id.dialogTitle);
        TextView subtitleView = dialogView.findViewById(R.id.dialogSubtitle);
        LinearLayout itemsContainer = dialogView.findViewById(R.id.dialogItems);

        titleView.setText("Nguồn tiền chi trả");
        subtitleView.setText("Chọn ví cá nhân hoặc quỹ để thanh toán khoản này");

        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (vn.linhdo.qlct.data.model.Ledger l : options) {
            View row = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ImageView icon = row.findViewById(R.id.optionIcon);
            TextView title = row.findViewById(R.id.optionTitle);
            TextView subtitle = row.findViewById(R.id.optionSubtitle);
            ImageView check = row.findViewById(R.id.optionCheck);

            boolean isPersonal = !l.isShared();
            boolean isCurrent = targetLedger != null && targetLedger.id.equals(l.id);

            icon.setImageResource(isPersonal ? R.drawable.ic_wallet : R.drawable.ic_users);
            title.setText(isPersonal ? "Ví cá nhân" : ("Quỹ " + l.name));
            subtitle.setText(isPersonal ? "Trừ vào số dư cá nhân của bạn" : ("Trừ vào số dư quỹ · " + (l.isOwner() ? "Chủ quỹ" : "Thành viên")));
            check.setVisibility(isCurrent ? View.VISIBLE : View.GONE);
            row.setBackgroundResource(isCurrent ? R.drawable.bg_card_selected : R.drawable.bg_card);

            row.setOnClickListener(v -> {
                targetLedger = l;
                updateDestinationUi();
                dialog.dismiss();
            });
            itemsContainer.addView(row);
        }

        dialog.show();
    }

    private void updateDestinationUi() {
        if (destinationName == null) return;
        if (targetLedger == null || !targetLedger.isShared()) {
            destinationName.setText("Ví cá nhân");
            if (destinationIcon != null) {
                destinationIcon.setImageResource(R.drawable.ic_wallet);
            }
        } else {
            destinationName.setText("Quỹ: " + targetLedger.name);
            if (destinationIcon != null) {
                destinationIcon.setImageResource(R.drawable.ic_users);
            }
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        SheetUtil.expand(this);
    }

    @Override
    public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroyView();
    }

    private void selectTab(String tab) {
        activeTab = "receipt".equals(tab) || "product".equals(tab) ? tab : "manual";
        panelManual.setVisibility("manual".equals(activeTab) ? View.VISIBLE : View.GONE);
        panelReceipt.setVisibility("receipt".equals(activeTab) ? View.VISIBLE : View.GONE);
        panelProduct.setVisibility("product".equals(activeTab) ? View.VISIBLE : View.GONE);
        styleTab(tabManual, "manual".equals(activeTab));
        styleTab(tabReceipt, "receipt".equals(activeTab));
        styleTab(tabProduct, "product".equals(activeTab));
    }

    private void styleTab(TextView tab, boolean selected) {
        tab.setBackgroundResource(selected ? R.drawable.bg_tab_switch_selected : android.R.color.transparent);
        tab.setTextColor(ContextCompat.getColor(requireContext(), selected ? R.color.ink : R.color.muted));
    }

    private void setManualType(String type) {
        manualType = "income".equals(type) ? "income" : "expense";
        boolean income = "income".equals(manualType);
        typeExpense.setBackgroundResource(income ? android.R.color.transparent : R.drawable.bg_type_selected);
        typeIncome.setBackgroundResource(income ? R.drawable.bg_type_selected : android.R.color.transparent);
        typeExpense.setTextColor(ContextCompat.getColor(requireContext(), income ? R.color.muted : R.color.jade_dark));
        typeIncome.setTextColor(ContextCompat.getColor(requireContext(), income ? R.color.jade_dark : R.color.muted));
        name.setHint(income ? R.string.hint_name_income : R.string.hint_name_expense);
        fillCategories(category, income, income ? "Thu nhập" : "Sinh hoạt");
    }

    private interface DateSink {
        void accept(String iso);
    }

    private void setupDate(TextView field, String initialIso, DateSink sink) {
        field.setTag(initialIso);
        field.setText(Dates.full(initialIso));
        field.setOnClickListener(v -> {
            String iso = String.valueOf(field.getTag());
            LocalDate current = LocalDate.parse(iso);
            new android.app.DatePickerDialog(requireContext(), (picker, year, month, day) -> {
                String next = Dates.toIso(day, month + 1, year);
                field.setTag(next);
                field.setText(Dates.full(next));
                sink.accept(next);
            }, current.getYear(), current.getMonthValue() - 1, current.getDayOfMonth()).show();
        });
    }

    private void fillCategories(Spinner spinner, boolean income, String selected) {
        List<String> items = income
                ? new ArrayList<>(repo().incomeCategories())
                : new ArrayList<>(repo().expenseCategories());
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        int index = items.indexOf(selected);
        if (index >= 0) {
            spinner.setSelection(index);
        }
    }

    private void showPickedReceipt(Uri uri) {
        if (uri == null) {
            return;
        }
        receiptUri = uri;
        scannedAttachmentId = null;
        scannedItems.clear();
        receiptPreview.setImageURI(uri);
        receiptPreview.setVisibility(View.VISIBLE);
        receiptDemo.setVisibility(View.GONE);
        receiptPreviewWrap.setVisibility(View.VISIBLE);
        receiptReady = true;
        startOcr.setEnabled(true);
    }

    private void showPickedProduct(Uri uri) {
        if (uri == null) {
            return;
        }
        productUri = uri;
        productPreview.setImageURI(uri);
        productPreviewWrap.setVisibility(View.VISIBLE);
        productHasPhoto = true;
    }

    private Uri createTempImageUri() {
        try {
            File capturesDir = new File(requireContext().getCacheDir(), "captures");
            if (!capturesDir.exists()) {
                capturesDir.mkdirs();
            }
            File tempFile = File.createTempFile("capture_" + System.currentTimeMillis() + "_", ".jpg", capturesDir);
            return androidx.core.content.FileProvider.getUriForFile(
                    requireContext(),
                    requireContext().getPackageName() + ".files",
                    tempFile
            );
        } catch (Exception e) {
            android.util.Log.e("AddTransactionSheet", "Cannot create temp image uri", e);
            SheetUtil.toast(this, "Không thể khởi tạo camera");
            return null;
        }
    }

    private void takeReceiptPhoto() {
        Uri uri = createTempImageUri();
        if (uri != null) {
            pendingReceiptCameraUri = uri;
            receiptCameraLauncher.launch(uri);
        }
    }

    private void takeProductPhoto() {
        Uri uri = createTempImageUri();
        if (uri != null) {
            pendingProductCameraUri = uri;
            productCameraLauncher.launch(uri);
        }
    }

    private void showImageSourceDialog(boolean isReceipt) {
        String[] options = {"Chụp ảnh bằng Camera", "Chọn ảnh từ thư viện"};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle(isReceipt ? "Chọn nguồn ảnh hóa đơn" : "Chọn nguồn ảnh sản phẩm")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        if (isReceipt) {
                            takeReceiptPhoto();
                        } else {
                            takeProductPhoto();
                        }
                    } else {
                        if (isReceipt) {
                            receiptPicker.launch("image/*");
                        } else {
                            productPicker.launch("image/*");
                        }
                    }
                })
                .show();
    }

    private boolean validateAmount(EditText input, TextView error, View shell) {
        long value = Money.parseAmount(input.getText().toString());
        if (value <= 0) {
            Ui.setFieldError(requireContext(), error, shell, input, getString(R.string.error_amount_zero));
            return false;
        }
        if (value > 5_000_000_000L) {
            Ui.setFieldError(requireContext(), error, shell, input, getString(R.string.error_amount_large));
            return false;
        }
        Ui.setFieldError(requireContext(), error, shell, input, "");
        return true;
    }

    private boolean validateName(EditText input, TextView error, View shell) {
        if (input.getText().toString().trim().isEmpty()) {
            Ui.setFieldError(requireContext(), error, shell, input, getString(R.string.error_name_empty));
            return false;
        }
        Ui.setFieldError(requireContext(), error, shell, input, "");
        return true;
    }

    private void saveManual() {
        boolean valid = validateAmount(amount, amountError, amountShell);
        valid &= validateName(name, nameError, nameShell);
        if (!valid) {
            return;
        }
        long value = Money.parseAmount(amount.getText().toString());
        String merchant = name.getText().toString().trim();
        Object selected = category.getSelectedItem();
        String categoryName = selected != null ? selected.toString()
                : ("income".equals(manualType) ? repo().incomeCategories().get(0) : "Sinh hoạt");
        repo().addTransaction(targetLedger, new Transaction(
                "tx-" + System.currentTimeMillis(),
                manualType,
                value,
                merchant,
                categoryName,
                manualDateIso,
                Dates.nowTime(),
                note.getText().toString().trim(),
                "Thủ công"
        ), null, null);
        dismiss();
        SheetUtil.toast(this, getString("income".equals(manualType)
                ? R.string.toast_added_income : R.string.toast_added_expense));
    }

    private void runOcr() {
        if (!receiptReady || receiptUri == null) {
            return;
        }
        startOcr.setEnabled(false);
        ocrForm.setVisibility(View.GONE);
        ocrStatus.setVisibility(View.VISIBLE);
        ocrProgress.setProgress(0);
        // Thanh tiến độ chạy tới 90% trong lúc chờ AI (thường 3–10 giây), xong thì đầy.
        ObjectAnimator animator = ObjectAnimator.ofInt(ocrProgress, "progress", 0, 90);
        animator.setDuration(8000);
        animator.start();
        repo().scanReceipt(requireContext().getContentResolver(), receiptUri, result -> {
            animator.cancel();
            if (!isAdded()) {
                return;
            }
            startOcr.setEnabled(true);
            ocrStatus.setVisibility(View.GONE);
            if (result.needsConsent) {
                askConsent();
                return;
            }
            if (result.extraction == null || result.extraction.draft == null) {
                SheetUtil.toast(this, result.error != null ? result.error : getString(R.string.ocr_failed));
                return;
            }
            fillFromExtraction(result);
        });
    }

    /** F1.2 AC2: lần đầu phải đồng ý gửi ảnh cho AI. */
    private void askConsent() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setTitle(R.string.consent_title)
                .setMessage(R.string.consent_body)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.consent_accept, (d, w) -> repo().grantAiConsent(this::runOcr))
                .show();
    }

    private void fillFromExtraction(Repo.ScanResult result) {
        vn.linhdo.qlct.data.model.Extraction e = result.extraction;
        vn.linhdo.qlct.data.model.Extraction.Draft draft = e.draft;
        scannedAttachmentId = result.attachmentId;
        scannedItems.clear();
        if (draft.items != null) {
            for (vn.linhdo.qlct.data.model.Extraction.Item it : draft.items) {
                scannedItems.add(new vn.linhdo.qlct.data.model.TransactionItem(it.name, it.quantity <= 0 ? 1 : it.quantity, it.unitPrice));
            }
        }
        ocrForm.setVisibility(View.VISIBLE);
        ocrAmount.setText(draft.amount == null ? "" : String.valueOf(draft.amount));
        String name = draft.merchantName != null && !draft.merchantName.trim().isEmpty() ? draft.merchantName
                : draft.counterparty != null ? draft.counterparty : draft.note;
        ocrName.setText(name == null ? "" : name);
        String category = repo().categoryName(draft.suggestedCategoryId);
        if (category != null) {
            selectSpinnerItem(ocrCategory, category);
        }
        if (draft.occurredOn != null) {
            ocrDateIso = draft.occurredOn;
            ocrDate.setText(Dates.full(draft.occurredOn));
        }
        ocrTime = draft.occurredAt == null ? null : vn.linhdo.qlct.core.DateUtils.time(draft.occurredAt);
        ocrConfidence.setText(scannedItems.isEmpty()
                ? getString(R.string.ocr_confidence_fmt, e.confidencePercent())
                : getString(R.string.ocr_confidence_items_fmt, e.confidencePercent(), scannedItems.size()));
        // Ô AI chưa chắc: hiện nhắc kiểm tra (F1.2 AC5) bằng kiểu báo lỗi của ô nhập.
        Ui.setFieldError(requireContext(), ocrAmountError, ocrAmountShell, ocrAmount,
                e.isLowConfidence("amount") ? getString(R.string.ocr_low_confidence) : "");
        Ui.setFieldError(requireContext(), ocrNameError, ocrNameShell, ocrName,
                e.isLowConfidence("merchantName") ? getString(R.string.ocr_low_confidence) : "");
    }

    private void selectSpinnerItem(Spinner spinner, String value) {
        for (int i = 0; i < spinner.getCount(); i++) {
            if (value.equals(String.valueOf(spinner.getItemAtPosition(i)))) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private void saveOcr() {
        boolean valid = validateAmount(ocrAmount, ocrAmountError, ocrAmountShell);
        valid &= validateName(ocrName, ocrNameError, ocrNameShell);
        if (!valid) {
            return;
        }
        Object selected = ocrCategory.getSelectedItem();
        repo().addTransaction(targetLedger, new Transaction(
                "tx-" + System.currentTimeMillis(),
                "expense",
                Money.parseAmount(ocrAmount.getText().toString()),
                ocrName.getText().toString().trim(),
                selected == null ? "Sinh hoạt" : selected.toString(),
                ocrDateIso,
                ocrTime != null ? ocrTime : Dates.nowTime(),
                "",
                "OCR"
        ), new java.util.ArrayList<>(scannedItems), scannedAttachmentId);
        dismiss();
        SheetUtil.toast(this, getString(R.string.toast_saved_receipt));
    }

    private void saveProduct() {
        boolean valid = validateAmount(productPrice, productPriceError, productPriceShell);
        valid &= validateName(productName, productNameError, productNameShell);
        if (!valid) {
            return;
        }
        Object selected = productCategory.getSelectedItem();
        repo().addTransactionWithPhoto(targetLedger, new Transaction(
                "tx-" + System.currentTimeMillis(),
                "expense",
                Money.parseAmount(productPrice.getText().toString()),
                productName.getText().toString().trim(),
                selected == null ? "Mua sắm" : selected.toString(),
                productDateIso,
                Dates.nowTime(),
                "",
                "Thủ công"
        ), requireContext().getContentResolver(), productHasPhoto ? productUri : null);
        dismiss();
        SheetUtil.toast(this, getString(R.string.toast_saved_product));
    }

    private Repo repo() {
        return Repo.get(requireContext());
    }
}
