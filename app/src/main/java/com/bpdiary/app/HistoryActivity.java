package com.bpdiary.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class HistoryActivity extends BaseActivity {

    private static final int FILTER_ALL = 0;
    private static final int FILTER_7 = 1;
    private static final int FILTER_30 = 2;
    private static final int FILTER_HIGH = 3;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private ReadingRepository repository;
    private ReadingAdapter adapter;
    private List<Reading> allReadings = new ArrayList<>();
    private List<Reading> visibleReadings = new ArrayList<>();
    private List<Reading> pendingExport = new ArrayList<>();
    private int activeFilter = FILTER_ALL;

    private TextView summaryAverage;
    private TextView summaryPulse;
    private TextView summaryCount;
    private TextView historySubtitle;
    private RecyclerView historyList;
    private View emptyHistory;

    private ActivityResultLauncher<Intent> reviewLauncher;
    private ActivityResultLauncher<String> createCsvLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);
        applyInsets(findViewById(R.id.root));
        repository = new ReadingRepository(this);

        summaryAverage = findViewById(R.id.summaryAverage);
        summaryPulse = findViewById(R.id.summaryPulse);
        summaryCount = findViewById(R.id.summaryCount);
        historySubtitle = findViewById(R.id.historySubtitle);
        historyList = findViewById(R.id.historyList);
        emptyHistory = findViewById(R.id.emptyHistory);

        ImageButton back = findViewById(R.id.btnBack);
        ImageButton export = findViewById(R.id.btnExport);
        back.setOnClickListener(v -> finish());
        export.setOnClickListener(v -> exportVisible());

        adapter = new ReadingAdapter(true, this::showReading);
        historyList.setLayoutManager(new LinearLayoutManager(this));
        historyList.setAdapter(adapter);
        historyList.setItemAnimator(null);

        ChipGroup filterGroup = findViewById(R.id.filterGroup);
        filterGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chip7) {
                activeFilter = FILTER_7;
            } else if (checkedId == R.id.chip30) {
                activeFilter = FILTER_30;
            } else if (checkedId == R.id.chipHigh) {
                activeFilter = FILTER_HIGH;
            } else {
                activeFilter = FILTER_ALL;
            }
            applyFilter();
        });

        registerLaunchers();
    }

    private void registerLaunchers() {
        reviewLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == RESULT_OK) loadData();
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
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (repository != null) {
            historySubtitle.setText(getString(AppPreferences.labelRes(
                    AppPreferences.getStandard(this))) + " · " + getString(R.string.privacy_badge));
            loadData();
        }
    }

    private void loadData() {
        allReadings = repository.getAll();
        applyFilter();
    }

    private void applyFilter() {
        visibleReadings = filter(allReadings, activeFilter);
        adapter.submit(visibleReadings);
        boolean empty = visibleReadings.isEmpty();
        historyList.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyHistory.setVisibility(empty ? View.VISIBLE : View.GONE);

        ReadingRepository.Summary summary = ReadingRepository.Summary.from(visibleReadings);
        if (summary.hasData()) {
            summaryAverage.setText(UiUtils.bp(summary.avgSystolic, summary.avgDiastolic));
            summaryPulse.setText("平均心率 " + summary.avgPulse + " " + getString(R.string.unit_bpm));
        } else {
            summaryAverage.setText("—/—");
            summaryPulse.setText("平均心率 — " + getString(R.string.unit_bpm));
        }
        summaryCount.setText(getString(R.string.summary_count, summary.count));
    }

    private List<Reading> filter(List<Reading> source, int filter) {
        List<Reading> out = new ArrayList<>();
        long since = 0;
        if (filter == FILTER_7) since = Formats.daysAgoStart(6);
        if (filter == FILTER_30) since = Formats.daysAgoStart(29);
        for (Reading reading : source) {
            if (filter == FILTER_7 || filter == FILTER_30) {
                if (reading.measuredAt >= since) out.add(reading);
            } else if (filter == FILTER_HIGH) {
                BpCategory category = reading.category(AppPreferences.getStandard(this));
                if (category.isAboveNormal()) out.add(reading);
            } else {
                out.add(reading);
            }
        }
        return out;
    }

    private void showReading(Reading reading) {
        UiUtils.showReadingSheet(this, reading, new UiUtils.ReadingActions() {
            @Override
            public void onEdit(Reading r) {
                Intent intent = new Intent(HistoryActivity.this, ReviewActivity.class);
                intent.putExtra(ReviewActivity.EXTRA_READING_ID, r.id);
                reviewLauncher.launch(intent);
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

    private void exportVisible() {
        if (visibleReadings.isEmpty()) {
            UiUtils.toast(this, R.string.export_empty);
            return;
        }
        pendingExport = new ArrayList<>(visibleReadings);
        createCsvLauncher.launch("血压日记_" + Formats.fileDate() + ".csv");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
