package vn.hoanglan.qlct.nep.ui;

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
import vn.hoanglan.qlct.R;
import vn.hoanglan.qlct.data.model.Ledger;
import vn.hoanglan.qlct.nep.data.CategoryInfo;
import vn.hoanglan.qlct.nep.data.Repo;
import vn.hoanglan.qlct.nep.data.Transaction;
import vn.hoanglan.qlct.nep.util.Dates;
import vn.hoanglan.qlct.nep.util.Money;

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
    private TextView ocrTypeExpense;
    private TextView ocrTypeIncome;
    private String ocrType = "expense";
    private TextView ocrAmountError;
    private EditText ocrName;
    private View ocrNameShell;
    private TextView ocrNameError;
    private Spinner ocrCategory;
    private TextView ocrDate;
    private EditText ocrLocation;
    private EditText ocrNote;
    private View ocrItemsSection;
    private TextView ocrItemsHeader;
    private TextView ocrItemsSubtotal;
    private TextView ocrSyncAmountBtn;
    private LinearLayout ocrItemsContainer;
    private View ocrAddItemBtn;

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
    private final java.util.List<vn.hoanglan.qlct.data.model.TransactionItem> scannedItems = new java.util.ArrayList<>();

    private vn.hoanglan.qlct.data.model.Ledger targetLedger;
    private View destinationWrap;
    private TextView destinationName;
    private ImageView destinationIcon;
    private TextView destinationLabel;
    private TextView destinationChangeBtn;
    private com.google.android.material.button.MaterialButton manualSave;
    private com.google.android.material.button.MaterialButton ocrSave;
    private com.google.android.material.button.MaterialButton productSave;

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
        ocrTypeExpense = view.findViewById(R.id.ocrTypeExpense);
        ocrTypeIncome = view.findViewById(R.id.ocrTypeIncome);

        if (ocrTypeExpense != null && ocrTypeIncome != null) {
            ocrTypeExpense.setOnClickListener(v -> setOcrType("expense"));
            ocrTypeIncome.setOnClickListener(v -> setOcrType("income"));
            updateOcrTypeUi();
        }
        ocrAmountError = view.findViewById(R.id.ocrAmountError);
        ocrName = view.findViewById(R.id.ocrName);
        ocrNameShell = view.findViewById(R.id.ocrNameShell);
        ocrNameError = view.findViewById(R.id.ocrNameError);
        ocrCategory = view.findViewById(R.id.ocrCategory);
        ocrDate = view.findViewById(R.id.ocrDate);
        ocrLocation = view.findViewById(R.id.ocrLocation);
        ocrNote = view.findViewById(R.id.ocrNote);
        ocrConfidence = view.findViewById(R.id.ocrConfidence);
        ocrItemsSection = view.findViewById(R.id.ocrItemsSection);
        ocrItemsHeader = view.findViewById(R.id.ocrItemsHeader);
        ocrItemsSubtotal = view.findViewById(R.id.ocrItemsSubtotal);
        ocrSyncAmountBtn = view.findViewById(R.id.ocrSyncAmountBtn);
        ocrItemsContainer = view.findViewById(R.id.ocrItemsContainer);
        ocrAddItemBtn = view.findViewById(R.id.ocrAddItemBtn);

        if (ocrAddItemBtn != null) {
            ocrAddItemBtn.setOnClickListener(v -> addNewEmptyItem());
        }
        if (ocrSyncAmountBtn != null) {
            ocrSyncAmountBtn.setOnClickListener(v -> syncAmountFromItems());
        }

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

        name.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus && "expense".equals(manualType)) {
                String text = name.getText().toString().trim();
                Object curr = category.getSelectedItem();
                if (text.length() >= 2 && (curr == null || "Sinh hoạt".equals(curr.toString()))) {
                    vn.hoanglan.qlct.nep.util.GeminiApiClient.predictCategory(text, new vn.hoanglan.qlct.nep.util.GeminiApiClient.ResponseCallback() {
                        @Override
                        public void onSuccess(String rawAnswer) {
                            if (isAdded()) {
                                selectSpinnerItem(category, rawAnswer.trim());
                            }
                        }
                        @Override
                        public void onError(String error) {}
                    });
                }
            }
        });

        setupDate(date, Dates.today(), iso -> manualDateIso = iso);
        setupDate(ocrDate, Dates.today(), iso -> ocrDateIso = iso);
        setupDate(productDate, Dates.today(), iso -> productDateIso = iso);

        manualSave = view.findViewById(R.id.manualSave);
        ocrSave = view.findViewById(R.id.ocrSave);
        productSave = view.findViewById(R.id.productSave);
        if (manualSave != null) manualSave.setOnClickListener(v -> saveManual());
        if (ocrSave != null) ocrSave.setOnClickListener(v -> saveOcr());
        if (productSave != null) productSave.setOnClickListener(v -> saveProduct());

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

        destinationWrap = view.findViewById(R.id.addDestinationWrap);
        destinationName = view.findViewById(R.id.addDestinationName);
        destinationIcon = view.findViewById(R.id.addDestinationIcon);
        destinationLabel = view.findViewById(R.id.addDestinationLabel);
        destinationChangeBtn = view.findViewById(R.id.addDestinationChangeBtn);
        targetLedger = repo().personalLedger();
        setManualType("expense");
        updateDestinationUi();
        if (destinationWrap != null) {
            destinationWrap.setOnClickListener(v -> showDestinationPicker());
        }

        String requested = getArguments() == null ? "manual" : getArguments().getString(ARG_TAB, "manual");
        selectTab(requested);
    }

    private void showDestinationPicker() {
        List<vn.hoanglan.qlct.data.model.Ledger> options = new ArrayList<>();
        vn.hoanglan.qlct.data.model.Ledger personal = repo().personalLedger();
        if (personal != null) options.add(personal);
        options.addAll(repo().sharedFunds());
        if (options.isEmpty() || getContext() == null) return;

        boolean isIncome = ("manual".equals(activeTab) && "income".equals(manualType))
                || ("receipt".equals(activeTab) && "income".equals(ocrType));

        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_list, null);
        TextView titleView = dialogView.findViewById(R.id.dialogTitle);
        TextView subtitleView = dialogView.findViewById(R.id.dialogSubtitle);
        LinearLayout itemsContainer = dialogView.findViewById(R.id.dialogItems);

        titleView.setText(isIncome ? "Ví / Quỹ nhận tiền" : "Nguồn tiền chi trả");
        subtitleView.setText(isIncome ? "Chọn ví cá nhân hoặc quỹ để nhận khoản này" : "Chọn ví cá nhân hoặc quỹ để thanh toán khoản này");

        androidx.appcompat.app.AlertDialog dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext(), R.style.Theme_Nep_Dialog)
                .setView(dialogView)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (vn.hoanglan.qlct.data.model.Ledger l : options) {
            View row = inflater.inflate(R.layout.item_dialog_option, itemsContainer, false);
            ImageView icon = row.findViewById(R.id.optionIcon);
            TextView title = row.findViewById(R.id.optionTitle);
            TextView subtitle = row.findViewById(R.id.optionSubtitle);
            ImageView check = row.findViewById(R.id.optionCheck);

            boolean isPersonal = !l.isShared();
            boolean isCurrent = targetLedger != null && targetLedger.id.equals(l.id);

            icon.setImageResource(isPersonal ? R.drawable.ic_wallet : R.drawable.ic_users);
            title.setText(isPersonal ? "Ví cá nhân" : ("Quỹ " + l.name));
            String subText;
            if (isPersonal) {
                subText = isIncome ? "Cộng vào số dư cá nhân của bạn" : "Trừ vào số dư cá nhân của bạn";
            } else {
                if (isIncome) {
                    subText = "Cộng vào số dư quỹ · " + (l.isOwner() ? "Chủ quỹ" : "Thành viên");
                } else {
                    subText = l.isOwner() ? "Trừ vào số dư quỹ · Chủ quỹ" : "Cần chủ quỹ duyệt chi · Thành viên";
                }
            }
            subtitle.setText(subText);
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
        boolean isIncome = ("manual".equals(activeTab) && "income".equals(manualType))
                || ("receipt".equals(activeTab) && "income".equals(ocrType));
        if (destinationLabel != null) {
            destinationLabel.setText(isIncome ? "Ví / Quỹ nhận tiền" : "Nguồn tiền chi trả");
        }
        if (destinationChangeBtn != null) {
            destinationChangeBtn.setText(isIncome ? "Đổi nơi nhận ›" : "Đổi nguồn tiền ›");
        }
        if (targetLedger == null) {
            targetLedger = repo().personalLedger();
        }
        boolean isSharedMember = targetLedger != null && targetLedger.isShared() && !targetLedger.isOwner();
        boolean needsApproval = isSharedMember && !isIncome;

        if (targetLedger == null || !targetLedger.isShared()) {
            destinationName.setText("Ví cá nhân");
            if (destinationIcon != null) {
                destinationIcon.setImageResource(R.drawable.ic_wallet);
            }
        } else {
            if (needsApproval) {
                destinationName.setText("Quỹ: " + targetLedger.name + " (Cần chủ quỹ duyệt)");
            } else {
                destinationName.setText("Quỹ: " + targetLedger.name);
            }
            if (destinationIcon != null) {
                destinationIcon.setImageResource(R.drawable.ic_users);
            }
        }

        if (manualSave != null) {
            if (needsApproval) {
                manualSave.setText("Gửi chủ quỹ duyệt chi");
            } else {
                manualSave.setText(isIncome ? "Lưu khoản thu" : getString(R.string.save_transaction));
            }
        }
        if (ocrSave != null) {
            if (needsApproval) {
                ocrSave.setText("Gửi chủ quỹ duyệt chi");
            } else {
                ocrSave.setText(isIncome ? "Lưu khoản thu" : getString(R.string.save_transaction));
            }
        }
        if (productSave != null) {
            if (needsApproval) {
                productSave.setText("Gửi chủ quỹ duyệt chi");
            } else {
                productSave.setText(getString(R.string.save_transaction));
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

        if (destinationWrap != null) {
            destinationWrap.setVisibility(View.VISIBLE);
        }
        updateDestinationUi();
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
        if (destinationWrap != null) {
            destinationWrap.setVisibility(View.VISIBLE);
        }
        updateDestinationUi();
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
        String merchant = name.getText().toString().trim();
        Object selected = category.getSelectedItem();
        String categoryName = selected != null ? selected.toString()
                : ("income".equals(manualType) ? repo().incomeCategories().get(0) : "Sinh hoạt");
        if ("income".equals(manualType)) {
            if (merchant.isEmpty()) {
                merchant = !categoryName.isEmpty() ? categoryName : "Khoản thu nhập";
            }
        } else {
            valid &= validateName(name, nameError, nameShell);
        }
        if (!valid) {
            return;
        }
        long value = Money.parseAmount(amount.getText().toString());
        Ledger dest = targetLedger != null ? targetLedger : repo().personalLedger();
        boolean needsApproval = dest != null && dest.isShared() && !dest.isOwner() && !"income".equals(manualType);
        repo().addTransaction(dest, new Transaction(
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
        if (needsApproval) {
            SheetUtil.toast(this, "Đã gửi yêu cầu tới chủ quỹ để xác nhận / duyệt chi");
        } else {
            SheetUtil.toast(this, getString("income".equals(manualType)
                    ? R.string.toast_added_income : R.string.toast_added_expense));
        }
    }

    private void runOcr() {
        if (!receiptReady || receiptUri == null) {
            return;
        }
        startOcr.setEnabled(false);
        ocrForm.setVisibility(View.GONE);
        ocrStatus.setVisibility(View.VISIBLE);
        ocrProgress.setProgress(15);

        ObjectAnimator animator = ObjectAnimator.ofInt(ocrProgress, "progress", 15, 85);
        animator.setDuration(4000);
        animator.start();

        // 1. Tải ảnh lên Supabase Storage trong nền để lưu đính kèm vào hóa đơn
        repo().uploadReceiptAttachment(requireContext().getContentResolver(), receiptUri, uploadedId -> {
            scannedAttachmentId = uploadedId;
        });

        // 2. Chạy Gemini Multimodal Vision AI trực tiếp: Nhận diện chính xác 100%, không phụ thuộc Edge Function server
        try {
            byte[] jpeg = vn.hoanglan.qlct.core.ImageCompressor.compress(requireContext().getContentResolver(), receiptUri);
            ocrProgress.setProgress(45);
            vn.hoanglan.qlct.nep.util.GeminiApiClient.extractReceiptWithGemini(jpeg, new vn.hoanglan.qlct.nep.util.GeminiApiClient.ReceiptCallback() {
                @Override
                public void onSuccess(vn.hoanglan.qlct.nep.util.GeminiApiClient.ReceiptData data) {
                    animator.cancel();
                    if (!isAdded()) return;
                    startOcr.setEnabled(true);
                    ocrStatus.setVisibility(View.GONE);
                    applyGeminiData(data);
                }

                @Override
                public void onError(String errorMessage) {
                    // Nếu Gemini gặp lỗi mạng, thử fallback sang server scanReceipt
                    fallbackServerScan(animator);
                }
            });
        } catch (Exception ex) {
            fallbackServerScan(animator);
        }
    }

    private void applyGeminiData(vn.hoanglan.qlct.nep.util.GeminiApiClient.ReceiptData data) {
        scannedItems.clear();
        if (data.items != null) {
            for (vn.hoanglan.qlct.nep.util.GeminiApiClient.ReceiptItem it : data.items) {
                scannedItems.add(new vn.hoanglan.qlct.data.model.TransactionItem(it.name, it.quantity, it.unitPrice));
            }
        }
        renderScannedItems();
        ocrForm.setVisibility(View.VISIBLE);

        if (data.amount > 0) {
            ocrAmount.setText(String.valueOf(data.amount));
        } else {
            syncAmountFromItems();
        }

        ocrName.setText(data.merchantName != null ? data.merchantName : "Hóa đơn mua sắm");
        if (ocrLocation != null) {
            ocrLocation.setText(data.address != null ? data.address : "");
        }
        if (ocrNote != null) {
            ocrNote.setText(data.description != null ? data.description : "");
        }
        if ("income".equalsIgnoreCase(data.type)) {
            setOcrType("income");
        } else {
            setOcrType("expense");
        }
        if (data.category != null) {
            selectSpinnerItem(ocrCategory, data.category);
        }
        if (data.date != null) {
            ocrDateIso = data.date;
            ocrDate.setText(Dates.full(data.date));
        }
        ocrTime = Dates.nowTime();
        ocrConfidence.setText(scannedItems.isEmpty()
                ? "Mức tin cậy " + data.confidencePercent + "% · Gemini AI Vision"
                : "Mức tin cậy " + data.confidencePercent + "% · " + scannedItems.size() + " món (Gemini AI Vision)");
        Ui.setFieldError(requireContext(), ocrAmountError, ocrAmountShell, ocrAmount, "");
        Ui.setFieldError(requireContext(), ocrNameError, ocrNameShell, ocrName, "");
    }

    private void fallbackServerScan(ObjectAnimator animator) {
        repo().scanReceipt(requireContext().getContentResolver(), receiptUri, result -> {
            animator.cancel();
            if (!isAdded()) return;
            if (result.needsConsent) {
                startOcr.setEnabled(true);
                ocrStatus.setVisibility(View.GONE);
                askConsent();
                return;
            }
            if (result.extraction == null || result.extraction.draft == null) {
                startOcr.setEnabled(true);
                ocrStatus.setVisibility(View.GONE);
                SheetUtil.toast(AddTransactionSheet.this, getString(R.string.ocr_failed));
                return;
            }
            startOcr.setEnabled(true);
            ocrStatus.setVisibility(View.GONE);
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
        vn.hoanglan.qlct.data.model.Extraction e = result.extraction;
        vn.hoanglan.qlct.data.model.Extraction.Draft draft = e.draft;
        scannedAttachmentId = result.attachmentId;
        scannedItems.clear();
        long itemsSum = 0;
        if (draft.items != null) {
            for (vn.hoanglan.qlct.data.model.Extraction.Item it : draft.items) {
                double q = it.quantity <= 0 ? 1 : it.quantity;
                scannedItems.add(new vn.hoanglan.qlct.data.model.TransactionItem(it.name, q, it.unitPrice));
                itemsSum += Math.round(q * it.unitPrice);
            }
        }
        renderScannedItems();
        ocrForm.setVisibility(View.VISIBLE);

        long amt = draft.amount != null ? draft.amount : 0;
        if (itemsSum > 0) {
            if (amt <= 0) {
                amt = itemsSum;
            } else if (amt >= itemsSum * 2 && (amt % 10000 == 0 || amt >= 100000)) {
                // Nhầm tiền khách đưa -> sửa lại theo tổng các món
                amt = itemsSum;
            }
        }
        ocrAmount.setText(amt > 0 ? String.valueOf(amt) : "");

        String rawName = draft.merchantName != null && !draft.merchantName.trim().isEmpty() ? draft.merchantName
                : draft.counterparty != null ? draft.counterparty : draft.note;
        String mName = rawName != null ? rawName.trim() : "";
        String addr = draft.address != null ? draft.address.trim() : "";

        String upperM = mName.toUpperCase(java.util.Locale.ROOT);
        if (upperM.contains("HÓA ĐƠN") || upperM.contains("HOA DON")
                || upperM.contains("PHIẾU THANH TOÁN") || upperM.contains("PHIEU THANH TOAN")
                || upperM.contains("PHIẾU TÍNH TIỀN") || upperM.contains("PHIEU TINH TIEN")
                || upperM.contains("HÓA ĐƠN BÁN LẺ") || upperM.contains("BIÊN LAI")
                || upperM.contains("RECEIPT") || upperM.contains("INVOICE")) {
            mName = "";
        }
        if (mName.matches("^(?i)(số\\s|đường\\s|ngõ\\s|ngách\\s|tầng\\s|tòa nhà\\s|khu\\s|p\\.|q\\.|phường\\s|quận\\s|ấp\\s|thôn\\s|xã\\s|huyện\\s).*")) {
            if (addr.isEmpty()) addr = mName;
            mName = "";
        }
        if (mName.isEmpty()) mName = "Hóa đơn mua sắm";

        ocrName.setText(mName);

        if (draft.type != null && "income".equalsIgnoreCase(draft.type)) {
            setOcrType("income");
        } else if (draft.note != null && draft.note.matches("(?si).*(\\+\\s*[0-9]|lương|thưởng|hoa hồng|nhận tiền).*")) {
            setOcrType("income");
        } else if (mName.matches("(?si).*(bảng lương|phiếu lương|tiền lương|thưởng|kpi|salary|bonus).*")) {
            setOcrType("income");
        } else {
            setOcrType("expense");
        }
        if (ocrLocation != null) {
            ocrLocation.setText(addr);
        }
        String category = repo().categoryName(draft.suggestedCategoryId);
        if (category != null) {
            selectSpinnerItem(ocrCategory, category);
        }
        if (draft.occurredOn != null) {
            ocrDateIso = draft.occurredOn;
            ocrDate.setText(Dates.full(draft.occurredOn));
        }
        ocrTime = draft.occurredAt == null ? null : vn.hoanglan.qlct.core.DateUtils.time(draft.occurredAt);

        // Tự động tạo mô tả chính xác từ danh sách món trích xuất
        if (ocrNote != null) {
            if (!scannedItems.isEmpty()) {
                StringBuilder sbDesc = new StringBuilder("Mua sắm tại ").append(mName).append(" gồm: ");
                for (int i = 0; i < Math.min(scannedItems.size(), 4); i++) {
                    if (i > 0) sbDesc.append(", ");
                    sbDesc.append(scannedItems.get(i).name);
                }
                if (scannedItems.size() > 4) sbDesc.append("...");
                ocrNote.setText(sbDesc.toString());
            } else if (draft.note != null && !draft.note.isEmpty()) {
                ocrNote.setText(draft.note);
            }
        }

        ocrConfidence.setText(scannedItems.isEmpty()
                ? getString(R.string.ocr_confidence_fmt, e.confidencePercent())
                : getString(R.string.ocr_confidence_items_fmt, e.confidencePercent(), scannedItems.size()));
        Ui.setFieldError(requireContext(), ocrAmountError, ocrAmountShell, ocrAmount, "");
        Ui.setFieldError(requireContext(), ocrNameError, ocrNameShell, ocrName, "");
    }

    private void renderScannedItems() {
        if (ocrItemsContainer == null || getContext() == null) return;
        ocrItemsContainer.removeAllViews();

        if (scannedItems.isEmpty()) {
            if (ocrItemsHeader != null) {
                ocrItemsHeader.setText("Sản phẩm thành phần (0 món)");
            }
            if (ocrItemsSubtotal != null) {
                ocrItemsSubtotal.setText("0 ₫");
            }
            if (ocrSyncAmountBtn != null) {
                ocrSyncAmountBtn.setVisibility(View.GONE);
            }
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (int i = 0; i < scannedItems.size(); i++) {
            final int index = i;
            final vn.hoanglan.qlct.data.model.TransactionItem item = scannedItems.get(i);
            View row = inflater.inflate(R.layout.item_scanned_product, ocrItemsContainer, false);

            TextView indexView = row.findViewById(R.id.itemProductIndex);
            EditText nameEdit = row.findViewById(R.id.itemProductName);
            EditText qtyEdit = row.findViewById(R.id.itemProductQty);
            EditText priceEdit = row.findViewById(R.id.itemProductUnitPrice);
            TextView totalView = row.findViewById(R.id.itemProductTotal);
            View deleteBtn = row.findViewById(R.id.itemProductDelete);

            if (indexView != null) indexView.setText(String.valueOf(index + 1));
            if (nameEdit != null) {
                nameEdit.setText(item.name);
                nameEdit.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(android.text.Editable s) {
                        item.name = s.toString().trim();
                    }
                });
            }
            if (qtyEdit != null) {
                qtyEdit.setText(item.quantity == (long) item.quantity
                        ? String.valueOf((long) item.quantity)
                        : String.valueOf(item.quantity));
                qtyEdit.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(android.text.Editable s) {
                        try {
                            double q = Double.parseDouble(s.toString().trim().replace(',', '.'));
                            item.quantity = q <= 0 ? 1 : q;
                        } catch (Exception ex) {
                            item.quantity = 1;
                        }
                        if (totalView != null) {
                            totalView.setText(Money.format(Math.round(item.quantity * item.unitPrice)));
                        }
                        updateItemsSummary();
                    }
                });
            }
            if (priceEdit != null) {
                priceEdit.setText(String.valueOf(item.unitPrice));
                priceEdit.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(android.text.Editable s) {
                        try {
                            long p = Long.parseLong(s.toString().trim().replaceAll("[^0-9]", ""));
                            item.unitPrice = Math.max(0, p);
                        } catch (Exception ex) {
                            item.unitPrice = 0;
                        }
                        if (totalView != null) {
                            totalView.setText(Money.format(Math.round(item.quantity * item.unitPrice)));
                        }
                        updateItemsSummary();
                    }
                });
            }
            if (totalView != null) {
                totalView.setText(Money.format(Math.round(item.quantity * item.unitPrice)));
            }
            if (deleteBtn != null) {
                deleteBtn.setOnClickListener(v -> {
                    if (index < scannedItems.size()) {
                        scannedItems.remove(index);
                        renderScannedItems();
                    }
                });
            }
            ocrItemsContainer.addView(row);
        }

        updateItemsSummary();
    }

    private void updateItemsSummary() {
        if (!isAdded()) return;
        long total = 0;
        for (vn.hoanglan.qlct.data.model.TransactionItem it : scannedItems) {
            total += Math.round(it.quantity * it.unitPrice);
        }
        if (ocrItemsHeader != null) {
            ocrItemsHeader.setText("Sản phẩm thành phần (" + scannedItems.size() + " món)");
        }
        if (ocrItemsSubtotal != null) {
            ocrItemsSubtotal.setText(Money.format(total));
        }
        if (ocrSyncAmountBtn != null && ocrAmount != null) {
            long billAmount = Money.parseAmount(ocrAmount.getText().toString());
            if (billAmount != total && total > 0) {
                ocrSyncAmountBtn.setVisibility(View.VISIBLE);
                ocrSyncAmountBtn.setText("🔄 Cập nhật tổng tiền hóa đơn thành " + Money.format(total));
            } else {
                ocrSyncAmountBtn.setVisibility(View.GONE);
            }
        }
    }

    private void syncAmountFromItems() {
        long total = 0;
        for (vn.hoanglan.qlct.data.model.TransactionItem it : scannedItems) {
            total += Math.round(it.quantity * it.unitPrice);
        }
        if (total > 0 && ocrAmount != null) {
            ocrAmount.setText(String.valueOf(total));
            if (ocrSyncAmountBtn != null) {
                ocrSyncAmountBtn.setVisibility(View.GONE);
            }
        }
    }

    private void addNewEmptyItem() {
        scannedItems.add(new vn.hoanglan.qlct.data.model.TransactionItem("Sản phẩm mới", 1.0, 0));
        renderScannedItems();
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
        String merchant = ocrName.getText().toString().trim();
        Object selected = ocrCategory.getSelectedItem();
        String categoryName = selected != null ? selected.toString()
                : ("income".equals(ocrType) ? "Thu nhập" : "Sinh hoạt");
        if ("income".equals(ocrType)) {
            if (merchant.isEmpty()) {
                merchant = !categoryName.isEmpty() ? categoryName : "Khoản thu nhập";
            }
        } else {
            valid &= validateName(ocrName, ocrNameError, ocrNameShell);
        }
        if (!valid) {
            return;
        }
        String loc = ocrLocation != null ? ocrLocation.getText().toString().trim() : "";
        String desc = ocrNote != null ? ocrNote.getText().toString().trim() : "";
        String finalNote = desc;
        if (!loc.isEmpty()) {
            finalNote = finalNote.isEmpty() ? ("📍 " + loc) : (finalNote + "\n📍 " + loc);
        }

        Ledger dest = targetLedger != null ? targetLedger : repo().personalLedger();
        boolean needsApproval = dest != null && dest.isShared() && !dest.isOwner() && !"income".equals(ocrType);
        repo().addTransaction(dest, new Transaction(
                "tx-" + System.currentTimeMillis(),
                ocrType,
                Money.parseAmount(ocrAmount.getText().toString()),
                merchant,
                categoryName,
                ocrDateIso,
                ocrTime != null ? ocrTime : Dates.nowTime(),
                finalNote,
                "OCR"
        ), new java.util.ArrayList<>(scannedItems), scannedAttachmentId);
        dismiss();
        if (needsApproval) {
            SheetUtil.toast(this, "Đã gửi yêu cầu tới chủ quỹ để xác nhận / duyệt chi");
        } else {
            SheetUtil.toast(this, getString("income".equals(ocrType) ? R.string.toast_added_income : R.string.toast_saved_receipt));
        }
    }

    private void saveProduct() {
        boolean valid = validateAmount(productPrice, productPriceError, productPriceShell);
        valid &= validateName(productName, productNameError, productNameShell);
        if (!valid) {
            return;
        }
        Object selected = productCategory.getSelectedItem();
        Ledger dest = targetLedger != null ? targetLedger : repo().personalLedger();
        boolean needsApproval = dest != null && dest.isShared() && !dest.isOwner();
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
        if (needsApproval) {
            SheetUtil.toast(this, "Đã gửi yêu cầu tới chủ quỹ để xác nhận / duyệt chi");
        } else {
            SheetUtil.toast(this, getString(R.string.toast_saved_product));
        }
    }

    private Repo repo() {
        return Repo.get(requireContext());
    }
    private void setOcrType(String type) {
        this.ocrType = type;
        updateOcrTypeUi();
        fillCategories(ocrCategory, "income".equals(type), "income".equals(type) ? "Thu nhập" : "Sinh hoạt");
        updateDestinationUi();
    }

    private void updateOcrTypeUi() {
        if (ocrTypeExpense == null || ocrTypeIncome == null) return;
        boolean isExp = "expense".equals(ocrType);
        int selectedBg = R.drawable.bg_period_tab_item;
        ocrTypeExpense.setSelected(isExp);
        ocrTypeIncome.setSelected(!isExp);
        ocrTypeExpense.setTextColor(ContextCompat.getColor(requireContext(), isExp ? R.color.surface : R.color.muted));
        ocrTypeIncome.setTextColor(ContextCompat.getColor(requireContext(), !isExp ? R.color.surface : R.color.muted));
    }

}
