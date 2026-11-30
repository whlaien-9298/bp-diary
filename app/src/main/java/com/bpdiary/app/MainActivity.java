/*
 * 血压日记 · 血压记录与趋势管理
 * Author: laien
 */
package com.bpdiary.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.splashscreen.SplashScreen;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.io.OutputStream;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends BaseActivity {

    private static final String KEY_PENDING_CAPTURE = "pending_capture";

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private ReadingRepository repository;
    private ReadingAdapter adapter;
    private List<Reading> allReadings = new ArrayList<>();
    private List<Reading> pendingExport = new ArrayList<>();
    private int trendDays = 7;
    private String pendingCapturePath;

    private TextView headerDate;
    private TextView heroWhen;
    private TextView heroValue;
    private TextView heroPulse;
    private TextView heroCategory;
    private TextView heroHint;
    private TextView heroAverage;
    private TextView heroWeekCount;
    private TextView chartSummary;
    private RecyclerView recentList;
    private View emptyRecent;
    private TrendChartView trendChart;
    private MaterialButtonToggleGroup trendToggle;

    private ActivityResultLauncher<Uri> takePictureLauncher;
    private ActivityResultLauncher<String> pickImageLauncher;
    private ActivityResultLauncher<Intent> reviewLauncher;
    private ActivityResultLauncher<String> createCsvLauncher;
    private ActivityResultLauncher<String> createBackupLauncher;
    private ActivityResultLauncher<String[]> openBackupLauncher;
    private ActivityResultLauncher<String> createPdfLauncher;
    private List<Reading> pendingPdfReadings = new ArrayList<>();
    private String pendingPdfPeriod = "";
    private AlertDialog progressDialog;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        if (!AppPreferences.hasAcceptedDisclaimer(this)) {
            startActivity(new Intent(this, DisclaimerActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        applyInsets(findViewById(R.id.root));
        repository = new ReadingRepository(this);
        SuccessSound.preload(this);

        if (savedInstanceState != null) {
            pendingCapturePath = savedInstanceState.getString(KEY_PENDING_CAPTURE);
        }
        registerLaunchers();
        bindViews();
        setupList();
        setupActions();
        headerDate.setText(Formats.mainDate());
        trendToggle.check(R.id.btnTrend7);
        trendToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            trendDays = checkedId == R.id.btnTrend30 ? 30 : 7;
            renderTrend();
        });
    }

    private void registerLaunchers() {
        takePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(), success -> {
                    String path = pendingCapturePath;
                    pendingCapturePath = null;
                    if (success && path != null) {
                        openReview(path, 0);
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
                                    openReview(path, 0);
                                }
                            });
                        } catch (Exception e) {
                            runOnUiThread(() -> UiUtils.toast(this, R.string.image_unavailable));
                        }
                    });
                });

        reviewLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        loadData();
                    }
                });

        createCsvLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("text/csv"), uri -> {
                    if (uri == null) return;
                    List<Reading> toWrite = new ArrayList<>(pendingExport);
                    io.execute(() -> {
                        try {
                            CsvExporter.write(getContentResolver(), uri, toWrite);
                            runOnUiThread(() -> UiUtils.toast(this,
                                    getString(R.string.export_done, toWrite.size())));
                        } catch (Exception e) {
                            runOnUiThread(() -> UiUtils.toast(this, R.string.export_failed));
                        }
                    });
                });

        createBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/zip"), uri -> {
                    if (uri != null) writeBackup(uri);
                });

        openBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.OpenDocument(), uri -> {
                    if (uri != null) readBackup(uri);
                });

        createPdfLauncher = registerForActivityResult(
                new ActivityResultContracts.CreateDocument("application/pdf"), uri -> {
                    if (uri != null) writePdf(uri);
                });
    }

    private void bindViews() {
        headerDate = findViewById(R.id.headerDate);
        heroWhen = findViewById(R.id.heroWhen);
        heroValue = findViewById(R.id.heroValue);
        heroPulse = findViewById(R.id.heroPulse);
        heroCategory = findViewById(R.id.heroCategory);
        heroHint = findViewById(R.id.heroHint);
        heroAverage = findViewById(R.id.heroAverage);
        heroWeekCount = findViewById(R.id.heroWeekCount);
        chartSummary = findViewById(R.id.chartSummary);
        recentList = findViewById(R.id.recentList);
        emptyRecent = findViewById(R.id.emptyRecent);
        trendChart = findViewById(R.id.trendChart);
        trendToggle = findViewById(R.id.trendToggle);
    }

    private void setupList() {
        adapter = new ReadingAdapter(false, this::showReading);
        recentList.setLayoutManager(new LinearLayoutManager(this));
        recentList.setAdapter(adapter);
        recentList.setItemAnimator(null);
    }

    private void setupActions() {
        MaterialButton camera = findViewById(R.id.btnCamera);
        MaterialButton manual = findViewById(R.id.btnManual);
        ImageButton history = findViewById(R.id.btnHistory);
        ImageButton more = findViewById(R.id.btnMore);
        MaterialButton viewAll = findViewById(R.id.btnViewAll);

        camera.setOnClickListener(v -> UiUtils.showPhotoSourceSheet(this, this::takePhoto, this::pickPhoto));
        manual.setOnClickListener(v -> openReview(null, 0));
        View.OnClickListener openHistory = v -> startActivity(new Intent(this, HistoryActivity.class));
        history.setOnClickListener(openHistory);
        viewAll.setOnClickListener(openHistory);
        more.setOnClickListener(this::showMoreMenu);
    }

    private void showMoreMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenu().add(0, 1, 0, getString(R.string.standard_menu,
                getString(AppPreferences.labelRes(AppPreferences.getStandard(this)))));
        popup.getMenu().add(0, 2, 1, getString(R.string.weekly_menu));
        popup.getMenu().add(0, 3, 2, getString(R.string.reminder_menu));
        popup.getMenu().add(0, 4, 3, getString(R.string.guide_menu));
        popup.getMenu().add(0, 5, 4, getString(R.string.pdf_menu));
        popup.getMenu().add(0, 6, 5, getString(R.string.backup));
        popup.getMenu().add(0, 7, 6, getString(R.string.restore));
        popup.getMenu().add(0, 8, 7, getString(R.string.export_csv));
        popup.getMenu().add(0, 9, 8, getString(R.string.about));
        popup.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    UiUtils.showStandardDialog(this, () -> {
                        UiUtils.toast(this, getString(R.string.standard_changed,
                                getString(AppPreferences.labelRes(AppPreferences.getStandard(this)))));
                        loadData();
                    });
                    return true;
                case 2:
                    startActivity(new Intent(this, WeeklyReportActivity.class));
                    return true;
                case 3:
                    startActivity(new Intent(this, ReminderActivity.class));
                    return true;
                case 4:
                    UiUtils.showMeasurementGuide(this);
                    return true;
                case 5:
                    confirmPdfReport();
                    return true;
                case 6:
                    confirmBackup();
                    return true;
                case 7:
                    confirmRestore();
                    return true;
                case 8:
                    exportAll();
                    return true;
                case 9:
                    UiUtils.showAbout(this);
                    return true;
                default:
                    return false;
            }
        });
        popup.show();
    }

    private void confirmBackup() {
        if (allReadings.isEmpty()) {
            UiUtils.toast(this, R.string.no_records);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.backup_title)
                .setMessage(R.string.backup_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.backup_start, (dialog, which) ->
                        createBackupLauncher.launch(getString(R.string.backup_file_name,
                                Formats.fileDate())))
                .show();
    }

    private void confirmRestore() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.restore_title)
                .setMessage(R.string.restore_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.restore_choose, (dialog, which) ->
                        openBackupLauncher.launch(new String[]{
                                "application/zip", "application/x-zip-compressed",
                                "application/octet-stream"}))
                .show();
    }

    private void writeBackup(Uri uri) {
        List<Reading> snapshot = new ArrayList<>(allReadings);
        showProgress(R.string.backup_running);
        io.execute(() -> {
            try {
                BackupManager.Result result = BackupManager.backup(
                        this, getContentResolver(), uri, snapshot);
                runOnUiThread(() -> {
                    hideProgress();
                    UiUtils.toast(this, getString(R.string.backup_done, result.records));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    UiUtils.toast(this, R.string.backup_failed);
                });
            }
        });
    }

    private void readBackup(Uri uri) {
        showProgress(R.string.restore_running);
        io.execute(() -> {
            try {
                BackupManager.Result result = BackupManager.restore(
                        this, getContentResolver(), uri);
                runOnUiThread(() -> {
                    hideProgress();
                    UiUtils.toast(this, getString(R.string.restore_done,
                            result.records, result.skipped));
                    loadData();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    UiUtils.toast(this, R.string.restore_failed);
                });
            }
        });
    }

    private void showProgress(int messageRes) {
        hideProgress();
        progressDialog = new MaterialAlertDialogBuilder(this)
                .setMessage(messageRes)
                .setCancelable(false)
                .show();
    }

    private void hideProgress() {
        if (progressDialog != null && progressDialog.isShowing()) {
            progressDialog.dismiss();
        }
        progressDialog = null;
    }

    private void takePhoto() {
        try {
            File file = ImageStore.createCaptureFile(this);
            pendingCapturePath = file.getAbsolutePath();
            Uri uri = FileProvider.getUriForFile(this,
                    getPackageName() + ".fileprovider", file);
            takePictureLauncher.launch(uri);
        } catch (Exception e) {
            pendingCapturePath = null;
            UiUtils.toast(this, R.string.camera_unavailable);
            pickPhoto();
        }
    }

    private void pickPhoto() {
        pickImageLauncher.launch("image/*");
    }

    private void openReview(@Nullable String imagePath, long readingId) {
        Intent intent = new Intent(this, ReviewActivity.class);
        if (imagePath != null) intent.putExtra(ReviewActivity.EXTRA_IMAGE_PATH, imagePath);
        if (readingId > 0) intent.putExtra(ReviewActivity.EXTRA_READING_ID, readingId);
        reviewLauncher.launch(intent);
    }

    private void exportAll() {
        if (allReadings.isEmpty()) {
            UiUtils.toast(this, R.string.export_empty);
            return;
        }
        pendingExport = new ArrayList<>(allReadings);
        createCsvLauncher.launch("血压日记_" + Formats.fileDate() + ".csv");
    }

    private void confirmPdfReport() {
        if (allReadings.isEmpty()) {
            UiUtils.toast(this, R.string.report_empty);
            return;
        }
        String[] choices = {
                getString(R.string.report_period_30),
                getString(R.string.report_period_90),
                getString(R.string.report_period_all)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.pdf_menu)
                .setItems(choices, (dialog, which) -> {
                    long since = which == 0 ? Formats.daysAgoStart(29)
                            : which == 1 ? Formats.daysAgoStart(89) : 0;
                    List<Reading> selected = new ArrayList<>();
                    for (Reading reading : allReadings) {
                        if (reading.measuredAt >= since) selected.add(reading);
                    }
                    if (selected.isEmpty()) {
                        UiUtils.toast(this, R.string.report_empty);
                        return;
                    }
                    pendingPdfReadings = selected;
                    pendingPdfPeriod = choices[which];
                    createPdfLauncher.launch(getString(R.string.report_file_name,
                            Formats.fileDate()));
                })
                .show();
    }

    private void writePdf(Uri uri) {
        List<Reading> snapshot = new ArrayList<>(pendingPdfReadings);
        String period = pendingPdfPeriod;
        showProgress(R.string.report_generating);
        io.execute(() -> {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new java.io.IOException("Cannot open PDF destination");
                ReportGenerator.write(this, out, snapshot, AppPreferences.getStandard(this), period);
                runOnUiThread(() -> {
                    hideProgress();
                    UiUtils.toast(this, R.string.report_done);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    UiUtils.toast(this, R.string.report_failed);
                });
            }
        });
    }

    private void showReading(Reading reading) {
        UiUtils.showReadingSheet(this, reading, new UiUtils.ReadingActions() {
            @Override
            public void onEdit(Reading r) {
                openReview(null, r.id);
            }

            @Override
            public void onDelete(Reading r) {
                confirmDelete(r);
            }
        });
    }

    private void confirmDelete(Reading reading) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_title)
                .setMessage(R.string.delete_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        DeleteUndo.show(this, findViewById(R.id.root), repository, reading, this::loadData))
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) loadData();
    }

    private void loadData() {
        allReadings = repository.getAll();
        renderHero();
        renderTrend();
        int recentCount = Math.min(5, allReadings.size());
        adapter.submit(new ArrayList<>(allReadings.subList(0, recentCount)));
        boolean empty = allReadings.isEmpty();
        emptyRecent.setVisibility(empty ? View.VISIBLE : View.GONE);
        recentList.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void renderHero() {
        Reading latest = allReadings.isEmpty() ? null : allReadings.get(0);
        List<Reading> sevenDays = since(Formats.daysAgoStart(6));
        ReadingRepository.Summary summary = ReadingRepository.Summary.from(sevenDays);
        if (summary.hasData()) {
            heroAverage.setText(UiUtils.bp(summary.avgSystolic, summary.avgDiastolic));
        } else {
            heroAverage.setText("—/—");
        }

        long weekStart = Formats.startOfDay(LocalDate.now().with(DayOfWeek.MONDAY));
        int weekCount = 0;
        for (Reading reading : allReadings) {
            if (reading.measuredAt >= weekStart) weekCount++;
        }
        heroWeekCount.setText(weekCount + " " + getString(R.string.times_unit));

        if (latest == null) {
            heroWhen.setText(R.string.no_reading);
            heroValue.setText("—/—");
            heroPulse.setText("心率 — " + getString(R.string.unit_bpm));
            heroCategory.setVisibility(View.GONE);
            heroHint.setVisibility(View.VISIBLE);
            return;
        }

        heroWhen.setText(Formats.relativeDateTime(this, latest.measuredAt));
        heroValue.setText(UiUtils.bp(latest.systolic, latest.diastolic));
        heroPulse.setText(getString(R.string.pulse_short) + " " + latest.pulse + " "
                + getString(R.string.unit_bpm));
        heroHint.setVisibility(View.GONE);
        heroCategory.setVisibility(View.VISIBLE);
        UiUtils.styleCategoryChip(heroCategory,
                latest.category(AppPreferences.getStandard(this)), true);
    }

    private void renderTrend() {
        List<Reading> data = since(Formats.daysAgoStart(trendDays - 1));
        trendChart.setData(data, trendDays);
        android.view.ViewGroup.LayoutParams params = trendChart.getLayoutParams();
        int targetHeight = UiUtils.dp(this, data.isEmpty() ? 105 : 196);
        if (params.height != targetHeight) {
            params.height = targetHeight;
            trendChart.setLayoutParams(params);
        }
        ReadingRepository.Summary summary = ReadingRepository.Summary.from(data);
        if (summary.hasData()) {
            chartSummary.setText(getString(R.string.chart_avg,
                    summary.avgSystolic, summary.avgDiastolic)
                    + " · " + getString(R.string.pulse_short) + " " + summary.avgPulse);
            chartSummary.setVisibility(View.VISIBLE);
        } else {
            chartSummary.setVisibility(View.GONE);
        }
    }

    private List<Reading> since(long millis) {
        List<Reading> out = new ArrayList<>();
        for (Reading reading : allReadings) {
            if (reading.measuredAt >= millis) out.add(reading);
        }
        return out;
    }

    @Override
    protected void onSaveInstanceState(@androidx.annotation.NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_PENDING_CAPTURE, pendingCapturePath);
    }

    @Override
    protected void onDestroy() {
        hideProgress();
        io.shutdownNow();
        super.onDestroy();
    }
}
