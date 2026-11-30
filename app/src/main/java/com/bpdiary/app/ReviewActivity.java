package com.bpdiary.app;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ReviewActivity extends BaseActivity {

    public static final String EXTRA_IMAGE_PATH = "image_path";
    public static final String EXTRA_READING_ID = "reading_id";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private ReadingRepository repository;
    private OcrEngine ocrEngine;

    private long readingId;
    @Nullable
    private Reading existing;
    @Nullable
    private String originalImagePath;
    @Nullable
    private String currentImagePath;
    private boolean imageChanged;
    private boolean saved;
    private boolean saving;
    private boolean ocrRunning;
    private boolean timeTouched;
    private int ocrToken;
    private long measuredAt;
    @Nullable
    private Bitmap bitmap;
    private String pendingCapturePath;

    private EditText inputSys;
    private EditText inputDia;
    private EditText inputPulse;
    private EditText inputNote;
    private TextView inputError;
    private TextView timeValue;
    private TextView timeSource;
    private TextView reviewTitle;
    private TextView statusText;
    private TextView statusSub;
    private ProgressBar statusProgress;
    private ImageView statusIcon;
    private View statusBox;
    private View boxSys;
    private View boxDia;
    private View boxPulse;
    private View photoCard;
    private ImageView photo;
    private MaterialButton btnSave;
    private MaterialButton btnDelete;
    private MaterialButton btnRetryOcr;

    private ActivityResultLauncher<Uri> takePictureLauncher;
    private ActivityResultLauncher<String> pickImageLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_review);
        applyInsets(findViewById(R.id.root));
        repository = new ReadingRepository(this);
        SuccessSound.preload(this);
        ocrEngine = new OcrEngine();
        registerLaunchers();
        bindViews();
        setupActions();

        if (savedInstanceState != null) {
            pendingCapturePath = savedInstanceState.getString("pending_capture");
        }
        readingId = getIntent().getLongExtra(EXTRA_READING_ID, 0);
        measuredAt = System.currentTimeMillis();
        if (readingId > 0) {
            loadExisting();
        } else {
            setupNew();
        }
    }

    private void bindViews() {
        inputSys = findViewById(R.id.inputSys);
        inputDia = findViewById(R.id.inputDia);
        inputPulse = findViewById(R.id.inputPulse);
        inputNote = findViewById(R.id.inputNote);
        inputError = findViewById(R.id.inputError);
        timeValue = findViewById(R.id.timeValue);
        timeSource = findViewById(R.id.timeSource);
        reviewTitle = findViewById(R.id.reviewTitle);
        statusText = findViewById(R.id.statusText);
        statusSub = findViewById(R.id.statusSub);
        statusProgress = findViewById(R.id.statusProgress);
        statusIcon = findViewById(R.id.statusIcon);
        statusBox = findViewById(R.id.statusBox);
        boxSys = findViewById(R.id.boxSys);
        boxDia = findViewById(R.id.boxDia);
        boxPulse = findViewById(R.id.boxPulse);
        photoCard = findViewById(R.id.photoCard);
        photo = findViewById(R.id.photo);
        btnSave = findViewById(R.id.btnSave);
        btnDelete = findViewById(R.id.btnDelete);
        btnRetryOcr = findViewById(R.id.btnRetryOcr);

        addClearErrorWatcher(inputSys);
        addClearErrorWatcher(inputDia);
        addClearErrorWatcher(inputPulse);
    }

    private void setupActions() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.timeRow).setOnClickListener(v -> showDateTimePicker());
        findViewById(R.id.btnChangePhoto).setOnClickListener(v ->
                UiUtils.showPhotoSourceSheet(this, this::takeReplacementPhoto, this::pickReplacementPhoto));
        photo.setOnClickListener(v -> showFullPhoto());
        btnRetryOcr.setOnClickListener(v -> confirmRetryOcr());
        btnSave.setOnClickListener(v -> save());
        btnDelete.setOnClickListener(v -> confirmDelete());
    }

    private void showFullPhoto() {
        if (bitmap == null) return;
        android.app.Dialog dialog = new android.app.Dialog(this,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView full = new ImageView(this);
        full.setScaleType(ImageView.ScaleType.FIT_CENTER);
        full.setBackgroundColor(android.graphics.Color.BLACK);
        full.setImageBitmap(bitmap);
        full.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(full);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.black);
        }
        dialog.show();
    }

    private void registerLaunchers() {
        takePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(), success -> {
                    String path = pendingCapturePath;
                    pendingCapturePath = null;
                    if (success && path != null) {
                        loadReplacement(path);
                    } else if (path != null) {
                        ImageStore.deleteQuietly(path);
                    }
                });

        pickImageLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(), uri -> {
                    if (uri == null) return;
                    io.execute(() -> {
                        try {
                            String path = ImageStore.copyToCache(this, uri);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) {
                                    ImageStore.deleteQuietly(path);
                                } else {
                                    loadReplacement(path);
                                }
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> UiUtils.toast(this, R.string.image_unavailable));
                        }
                    });
                });
    }

    private void loadExisting() {
        existing = repository.getById(readingId);
        if (existing == null) {
            UiUtils.toast(this, R.string.save_failed);
            finish();
            return;
        }
        reviewTitle.setText(R.string.edit_title);
        btnSave.setText(R.string.update);
        btnDelete.setVisibility(View.VISIBLE);
        inputSys.setText(String.valueOf(existing.systolic));
        inputDia.setText(String.valueOf(existing.diastolic));
        inputPulse.setText(String.valueOf(existing.pulse));
        inputNote.setText(existing.note);
        measuredAt = existing.measuredAt;
        timeTouched = true;
        timeSource.setVisibility(View.GONE);
        updateTimeLabel();
        originalImagePath = existing.imagePath;
        currentImagePath = existing.imagePath;
        imageChanged = false;

        if (existing.hasImage()) {
            photoCard.setVisibility(View.VISIBLE);
            loadPhoto(existing.imagePath, false);
        } else {
            photoCard.setVisibility(View.GONE);
            statusBox.setVisibility(View.GONE);
            setInputsEnabled(true);
        }
    }

    private void setupNew() {
        reviewTitle.setText(R.string.review_title);
        btnSave.setText(R.string.save);
        btnDelete.setVisibility(View.GONE);
        updateTimeLabel();
        String path = getIntent().getStringExtra(EXTRA_IMAGE_PATH);
        if (path != null && !path.isEmpty()) {
            currentImagePath = path;
            imageChanged = true;
            photoCard.setVisibility(View.VISIBLE);
            loadPhoto(path, true);
        } else {
            photoCard.setVisibility(View.GONE);
            statusBox.setVisibility(View.GONE);
            setInputsEnabled(true);
        }
    }

    private void loadPhoto(String path, boolean runOcr) {
        setInputsEnabled(false);
        if (runOcr) {
            setStatus(true, R.string.ocr_processing, R.string.ocr_processing_hint,
                    0, 0, R.color.surface_soft);
        } else {
            statusBox.setVisibility(View.GONE);
        }
        io.execute(() -> {
            try {
                Bitmap loaded = ImageStore.decodeForOcr(path);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    bitmap = loaded;
                    photo.setImageBitmap(loaded);
                    photoCard.setVisibility(View.VISIBLE);
                    btnRetryOcr.setVisibility(View.VISIBLE);
                    if (runOcr) {
                        startOcr(loaded);
                    } else {
                        setInputsEnabled(true);
                        statusBox.setVisibility(View.GONE);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setInputsEnabled(true);
                    photoCard.setVisibility(View.GONE);
                    if (runOcr) {
                        showOcrFailed();
                    } else {
                        UiUtils.toast(ReviewActivity.this, R.string.image_load_failed);
                    }
                });
            }
        });
    }

    private void confirmRetryOcr() {
        if (bitmap == null || ocrRunning) return;
        if (isEmpty(inputSys) && isEmpty(inputDia) && isEmpty(inputPulse)) {
            retryOcr();
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.retry_ocr_title)
                .setMessage(R.string.retry_ocr_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.retry_ocr_action, (dialog, which) -> retryOcr())
                .show();
    }

    private void retryOcr() {
        if (bitmap == null) return;
        inputSys.setText("");
        inputDia.setText("");
        inputPulse.setText("");
        clearErrors();
        if (!timeTouched) {
            measuredAt = System.currentTimeMillis();
            updateTimeLabel();
        }
        timeSource.setVisibility(View.GONE);
        ocrToken++;
        ocrRunning = false;
        startOcr(bitmap);
    }

    private void startOcr(Bitmap target) {
        if (ocrRunning) return;
        ocrRunning = true;
        final int token = ++ocrToken;
        setInputsEnabled(false);
        btnRetryOcr.setEnabled(false);
        setStatus(true, R.string.ocr_processing, R.string.ocr_processing_hint,
                0, 0, R.color.surface_soft);
        io.execute(() -> {
            try {
                BpParser.Result result = ocrEngine.recognize(target);
                LocalDateTime parsedTime = BpParser.parseDateTime(result.recognizedText);
                runOnUiThread(() -> applyOcrResult(result, parsedTime, token));
            } catch (Exception e) {
                runOnUiThread(() -> showOcrFailed(token));
            }
        });
    }

    private void applyOcrResult(BpParser.Result result, @Nullable LocalDateTime parsedTime, int token) {
        if (isFinishing() || isDestroyed() || token != ocrToken || saving) return;
        ocrRunning = false;
        setInputsEnabled(true);
        btnRetryOcr.setEnabled(true);

        if (result.systolic != null && isEmpty(inputSys)) {
            inputSys.setText(String.valueOf(result.systolic));
        }
        if (result.diastolic != null && isEmpty(inputDia)) {
            inputDia.setText(String.valueOf(result.diastolic));
        }
        if (result.pulse != null && isEmpty(inputPulse)) {
            inputPulse.setText(String.valueOf(result.pulse));
        }

        if (parsedTime != null && !timeTouched) {
            long candidate = Formats.toMillis(parsedTime);
            long now = System.currentTimeMillis();
            if (candidate <= now + 24L * 60 * 60 * 1000 && candidate >= now - 10L * 365 * 24 * 60 * 60 * 1000) {
                measuredAt = candidate;
                updateTimeLabel();
                timeSource.setVisibility(View.VISIBLE);
            }
        }

        if (result.foundCount() == 0) {
            showOcrFailed();
            return;
        }
        boolean complete = result.isComplete();
        if (complete) SuccessSound.play(this);
        boolean high = result.confidence == BpParser.Confidence.HIGH;
        statusBox.setVisibility(View.VISIBLE);
        setStatus(false,
                getString(R.string.ocr_done, result.foundCount()),
                high ? R.string.ocr_high : R.string.ocr_low,
                complete ? R.drawable.ic_check : R.drawable.ic_info,
                complete ? R.color.success : R.color.warning,
                complete && high ? R.color.success_container : R.color.warning_container);
    }

    private void showOcrFailed() {
        showOcrFailed(ocrToken);
    }

    private void showOcrFailed(int token) {
        if (isFinishing() || isDestroyed() || token != ocrToken || saving) return;
        ocrRunning = false;
        setInputsEnabled(true);
        btnRetryOcr.setEnabled(true);
        setStatus(false, R.string.ocr_failed, R.string.ocr_failed_hint,
                R.drawable.ic_info, R.color.warning, R.color.warning_container);
    }

    private void loadReplacement(String path) {
        if (isFinishing() || isDestroyed()) {
            ImageStore.deleteQuietly(path);
            return;
        }
        final String previous = currentImagePath;
        final boolean previousChanged = imageChanged;
        ocrToken++;
        ocrRunning = false;
        setInputsEnabled(false);
        setStatus(true, R.string.ocr_processing, R.string.ocr_processing_hint,
                0, 0, R.color.surface_soft);
        io.execute(() -> {
            try {
                Bitmap loaded = ImageStore.decodeForOcr(path);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        ImageStore.deleteQuietly(path);
                        return;
                    }
                    if (previous != null && !previous.equals(originalImagePath) && isTemporary(previous)) {
                        ImageStore.deleteQuietly(previous);
                    }
                    currentImagePath = path;
                    imageChanged = true;
                    bitmap = loaded;
                    photo.setImageBitmap(loaded);
                    photoCard.setVisibility(View.VISIBLE);
                    btnRetryOcr.setVisibility(View.VISIBLE);
                    btnRetryOcr.setEnabled(true);
                    if (existing == null && !timeTouched) {
                        measuredAt = System.currentTimeMillis();
                        updateTimeLabel();
                    }
                    timeSource.setVisibility(View.GONE);
                    if (existing == null) {
                        startOcr(loaded);
                    } else {
                        setInputsEnabled(true);
                        setStatus(false, R.string.photo_updated, 0,
                                R.drawable.ic_check, R.color.success, R.color.success_container);
                    }
                });
            } catch (Exception e) {
                ImageStore.deleteQuietly(path);
                currentImagePath = previous;
                imageChanged = previousChanged;
                runOnUiThread(() -> {
                    setInputsEnabled(true);
                    setStatus(false, R.string.image_load_failed, 0,
                            R.drawable.ic_info, R.color.warning, R.color.warning_container);
                });
            }
        });
    }

    private void showDateTimePicker() {
        LocalDateTime current = Formats.toLocal(measuredAt);
        DatePickerDialog dateDialog = new DatePickerDialog(this,
                (view, year, month, day) -> {
                    TimePickerDialog timeDialog = new TimePickerDialog(this,
                            (timeView, hour, minute) -> {
                                measuredAt = Formats.toMillis(LocalDateTime.of(
                                        year, month + 1, day, hour, minute));
                                timeTouched = true;
                                timeSource.setVisibility(View.GONE);
                                updateTimeLabel();
                            }, current.getHour(), current.getMinute(), true);
                    timeDialog.setTitle(R.string.reading_time);
                    timeDialog.show();
                }, current.getYear(), current.getMonthValue() - 1, current.getDayOfMonth());
        dateDialog.setTitle(R.string.reading_time);
        dateDialog.show();
    }

    private void updateTimeLabel() {
        timeValue.setText(Formats.fullDateTime(measuredAt));
    }

    private void addClearErrorWatcher(EditText editText) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                clearErrors();
            }
        });
    }

    private void clearErrors() {
        inputError.setVisibility(View.GONE);
        boxSys.setBackgroundResource(R.drawable.bg_metric_box);
        boxDia.setBackgroundResource(R.drawable.bg_metric_box);
        boxPulse.setBackgroundResource(R.drawable.bg_metric_box);
    }

    private void showError(@StringRes int message, View focus, View box) {
        inputError.setText(message);
        inputError.setVisibility(View.VISIBLE);
        boxSys.setBackgroundResource(R.drawable.bg_metric_box);
        boxDia.setBackgroundResource(R.drawable.bg_metric_box);
        boxPulse.setBackgroundResource(R.drawable.bg_metric_box);
        box.setBackgroundResource(R.drawable.bg_metric_box_error);
        focus.requestFocus();
    }

    private void save() {
        if (saving) return;
        clearErrors();
        Integer sys = parse(inputSys);
        Integer dia = parse(inputDia);
        Integer pulse = parse(inputPulse);
        if (sys == null || sys < 60 || sys > 260) {
            showError(R.string.error_sys, inputSys, boxSys);
            return;
        }
        if (dia == null || dia < 30 || dia > 180) {
            showError(R.string.error_dia, inputDia, boxDia);
            return;
        }
        if (pulse == null || pulse < 30 || pulse > 220) {
            showError(R.string.error_pulse, inputPulse, boxPulse);
            return;
        }
        if (sys <= dia) {
            showError(R.string.error_order, inputSys, boxSys);
            return;
        }

        saving = true;
        btnSave.setEnabled(false);
        btnSave.setText(R.string.saving);
        hideKeyboard();
        String note = inputNote.getText() == null ? "" : inputNote.getText().toString().trim();
        final int finalSys = sys;
        final int finalDia = dia;
        final int finalPulse = pulse;
        final long finalMeasuredAt = measuredAt;

        io.execute(() -> {
            String newImagePath = null;
            try {
                String finalImagePath = originalImagePath;
                if (imageChanged) {
                    if (bitmap != null) {
                        newImagePath = ImageStore.saveReadingImage(this, bitmap);
                        finalImagePath = newImagePath;
                    } else {
                        finalImagePath = originalImagePath;
                    }
                }

                Reading reading = new Reading(
                        existing == null ? 0 : existing.id,
                        finalSys, finalDia, finalPulse, finalMeasuredAt,
                        note, finalImagePath,
                        existing == null ? System.currentTimeMillis() : existing.createdAt);

                if (existing == null) {
                    long id = repository.insert(reading);
                    if (id <= 0) throw new IllegalStateException("Insert failed");
                } else {
                    int rows = repository.update(reading);
                    if (rows <= 0) throw new IllegalStateException("Update failed");
                }

                if (imageChanged && originalImagePath != null
                        && !originalImagePath.equals(finalImagePath)) {
                    ImageStore.deleteQuietly(originalImagePath);
                }
                if (currentImagePath != null && !currentImagePath.equals(finalImagePath)
                        && isTemporary(currentImagePath)) {
                    ImageStore.deleteQuietly(currentImagePath);
                }
                if (newImagePath != null && !newImagePath.equals(finalImagePath)) {
                    ImageStore.deleteQuietly(newImagePath);
                }

                saved = true;
                boolean inserted = existing == null;
                runOnUiThread(() -> finishSaved(inserted));
            } catch (Exception e) {
                if (newImagePath != null) ImageStore.deleteQuietly(newImagePath);
                runOnUiThread(() -> {
                    saving = false;
                    btnSave.setEnabled(true);
                    btnSave.setText(existing == null ? R.string.save : R.string.update);
                    UiUtils.toast(this, R.string.save_failed);
                });
            }
        });
    }

    private void finishSaved(boolean inserted) {
        setResult(RESULT_OK);
        UiUtils.toast(this, inserted ? R.string.saved : R.string.updated);
        finish();
    }

    private void confirmDelete() {
        if (existing == null) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_title)
                .setMessage(R.string.delete_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    repository.delete(existing.id);
                    ImageStore.deleteQuietly(originalImagePath);
                    if (currentImagePath != null && !currentImagePath.equals(originalImagePath)
                            && isTemporary(currentImagePath)) {
                        ImageStore.deleteQuietly(currentImagePath);
                    }
                    saved = true;
                    setResult(RESULT_OK);
                    UiUtils.toast(this, R.string.deleted);
                    finish();
                })
                .show();
    }

    private void takeReplacementPhoto() {
        try {
            File file = ImageStore.createCaptureFile(this);
            pendingCapturePath = file.getAbsolutePath();
            Uri uri = FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", file);
            takePictureLauncher.launch(uri);
        } catch (Exception e) {
            pendingCapturePath = null;
            UiUtils.toast(this, R.string.camera_unavailable);
            pickReplacementPhoto();
        }
    }

    private void pickReplacementPhoto() {
        pickImageLauncher.launch("image/*");
    }

    private void setInputsEnabled(boolean enabled) {
        inputSys.setEnabled(enabled);
        inputDia.setEnabled(enabled);
        inputPulse.setEnabled(enabled);
        btnSave.setEnabled(enabled);
    }

    private void setStatus(boolean loading, @StringRes int title, @StringRes int subtitle,
                            int iconRes, int tintRes, int containerRes) {
        statusBox.setVisibility(View.VISIBLE);
        statusProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        statusIcon.setVisibility(loading ? View.GONE : View.VISIBLE);
        statusText.setText(title);
        if (subtitle == 0) {
            statusSub.setVisibility(View.GONE);
        } else {
            statusSub.setText(subtitle);
            statusSub.setVisibility(View.VISIBLE);
        }
        if (!loading && iconRes != 0) {
            statusIcon.setImageResource(iconRes);
            ImageViewCompat.setImageTintList(statusIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(this, tintRes)));
        }
        ViewCompat.setBackgroundTintList(statusBox,
                ColorStateList.valueOf(ContextCompat.getColor(this, containerRes)));
    }

    private void setStatus(boolean loading, String title, @StringRes int subtitle,
                           int iconRes, int tintRes, int containerRes) {
        statusBox.setVisibility(View.VISIBLE);
        statusProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        statusIcon.setVisibility(loading ? View.GONE : View.VISIBLE);
        statusText.setText(title);
        if (subtitle == 0) {
            statusSub.setVisibility(View.GONE);
        } else {
            statusSub.setText(subtitle);
            statusSub.setVisibility(View.VISIBLE);
        }
        if (!loading && iconRes != 0) {
            statusIcon.setImageResource(iconRes);
            ImageViewCompat.setImageTintList(statusIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(this, tintRes)));
        }
        ViewCompat.setBackgroundTintList(statusBox,
                ColorStateList.valueOf(ContextCompat.getColor(this, containerRes)));
    }

    private static boolean isEmpty(EditText editText) {
        return editText.getText() == null || editText.getText().toString().trim().isEmpty();
    }

    @Nullable
    private static Integer parse(EditText editText) {
        try {
            String value = editText.getText() == null ? "" : editText.getText().toString().trim();
            if (value.isEmpty()) return null;
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean isTemporary(String path) {
        return path.startsWith(getCacheDir().getAbsolutePath());
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    @Override
    protected void onSaveInstanceState(@androidx.annotation.NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("pending_capture", pendingCapturePath);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (!saved && currentImagePath != null && !currentImagePath.equals(originalImagePath)
                && isTemporary(currentImagePath)) {
            ImageStore.deleteQuietly(currentImagePath);
        }
        io.shutdownNow();
    }
}
