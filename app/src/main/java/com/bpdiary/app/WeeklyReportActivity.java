package com.bpdiary.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WeeklyReportActivity extends BaseActivity {

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private ReadingRepository repository;
    private List<Reading> current = new ArrayList<>();
    private ReadingRepository.Summary summary =
            ReadingRepository.Summary.from(new ArrayList<>());
    private int aboveNormal;
    private String sourceUrl = "";

    private TextView weeklyPeriod;
    private TextView weeklyCount;
    private TextView weeklyAverage;
    private TextView weeklyRange;
    private TextView weeklyCompare;
    private TextView weeklyAbove;
    private TextView tipText;
    private TextView tipSource;
    private TrendChartView weeklyChart;
    private MaterialSwitch onlineSwitch;
    private MaterialButton btnTipSource;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_weekly_report);
        applyInsets(findViewById(R.id.root));
        repository = new ReadingRepository(this);

        weeklyPeriod = findViewById(R.id.weeklyPeriod);
        weeklyCount = findViewById(R.id.weeklyCount);
        weeklyAverage = findViewById(R.id.weeklyAverage);
        weeklyRange = findViewById(R.id.weeklyRange);
        weeklyCompare = findViewById(R.id.weeklyCompare);
        weeklyAbove = findViewById(R.id.weeklyAbove);
        weeklyChart = findViewById(R.id.weeklyChart);
        tipText = findViewById(R.id.tipText);
        tipSource = findViewById(R.id.tipSource);
        onlineSwitch = findViewById(R.id.switchOnlineTips);
        btnTipSource = findViewById(R.id.btnTipSource);

        ImageButton back = findViewById(R.id.btnBack);
        back.setOnClickListener(v -> finish());
        findViewById(R.id.btnRefreshTip).setOnClickListener(v -> {
            if (!onlineSwitch.isChecked()) onlineSwitch.setChecked(true);
            else fetchTip();
        });
        btnTipSource.setOnClickListener(v -> openSource());

        onlineSwitch.setChecked(AppPreferences.onlineTipsEnabled(this));
        onlineSwitch.setOnCheckedChangeListener((button, checked) -> {
            AppPreferences.setOnlineTipsEnabled(this, checked);
            if (checked) {
                fetchTip();
            } else {
                showTip(HealthTips.localTip(this, summary, aboveNormal, current.size()), 0);
            }
        });

        loadData();
        showCachedOrLocalTip();
        if (onlineSwitch.isChecked() && AppPreferences.cachedTipText(this).isEmpty()) {
            fetchTip();
        }
    }

    private void loadData() {
        long currentStart = Formats.daysAgoStart(6);
        long previousStart = Formats.daysAgoStart(13);
        List<Reading> all = repository.getAll();
        current = new ArrayList<>();
        List<Reading> previous = new ArrayList<>();
        for (Reading reading : all) {
            if (reading.measuredAt >= currentStart) current.add(reading);
            else if (reading.measuredAt >= previousStart) previous.add(reading);
        }
        summary = ReadingRepository.Summary.from(current);
        aboveNormal = 0;
        BpStandard standard = AppPreferences.getStandard(this);
        for (Reading reading : current) {
            if (reading.category(standard).isAboveNormal()) aboveNormal++;
        }

        weeklyPeriod.setText(Formats.dayLabelShort(Formats.toLocal(currentStart).toLocalDate())
                + " - " + Formats.dayLabelShort(java.time.LocalDate.now()));
        weeklyCount.setText(getString(R.string.weekly_count, current.size()));
        if (summary.hasData()) {
            weeklyAverage.setText(UiUtils.bp(summary.avgSystolic, summary.avgDiastolic));
            Reading highest = null;
            Reading lowest = null;
            for (Reading reading : current) {
                if (highest == null || reading.systolic > highest.systolic) highest = reading;
                if (lowest == null || reading.systolic < lowest.systolic) lowest = reading;
            }
            if (highest != null && lowest != null) {
                weeklyRange.setText(getString(R.string.weekly_range,
                        highest.systolic, highest.diastolic,
                        lowest.systolic, lowest.diastolic));
            }
            ReadingRepository.Summary prev = ReadingRepository.Summary.from(previous);
            if (prev.hasData()) {
                int delta = summary.avgSystolic - prev.avgSystolic;
                int diaDelta = summary.avgDiastolic - prev.avgDiastolic;
                weeklyCompare.setText(getString(R.string.weekly_compare,
                        signed(delta), signed(diaDelta)));
            } else {
                weeklyCompare.setText(R.string.weekly_no_previous);
            }
            weeklyAbove.setText(getString(R.string.weekly_above, aboveNormal, current.size()));
        } else {
            weeklyAverage.setText("—/—");
            weeklyRange.setText(R.string.weekly_no_data);
            weeklyCompare.setText("");
            weeklyAbove.setText("");
        }
        weeklyChart.setData(current, 7);
    }

    private static String signed(int value) {
        return (value >= 0 ? "+" : "") + value;
    }

    private void showCachedOrLocalTip() {
        String text = AppPreferences.cachedTipText(this);
        long at = AppPreferences.cachedTipAt(this);
        if (onlineSwitch.isChecked() && !text.isEmpty()) {
            sourceUrl = HealthTips.WHO_URL;
            showTip(new HealthTips.Tip(text, AppPreferences.cachedTipSource(this),
                    sourceUrl, true), at);
            return;
        }
        showTip(HealthTips.localTip(this, summary, aboveNormal, current.size()), 0);
    }

    private void fetchTip() {
        if (!onlineSwitch.isChecked()) return;
        tipText.setText(R.string.weekly_tip_loading);
        tipSource.setText("");
        btnTipSource.setVisibility(View.GONE);
        io.execute(() -> {
            try {
                HealthTips.Tip tip = HealthTips.fetchWhoTip();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    AppPreferences.setCachedTip(this, tip.text, tip.source,
                            System.currentTimeMillis());
                    sourceUrl = tip.url;
                    showTip(tip, System.currentTimeMillis());
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    showTip(HealthTips.localTip(this, summary, aboveNormal, current.size()), 0);
                    UiUtils.toast(this, R.string.weekly_tip_offline);
                });
            }
        });
    }

    private void showTip(HealthTips.Tip tip, long fetchedAt) {
        tipText.setText(tip.text);
        sourceUrl = tip.url == null ? "" : tip.url;
        if (tip.online) {
            String time = HealthTips.formatFetchedAt(fetchedAt);
            tipSource.setText(time.isEmpty()
                    ? getString(R.string.weekly_source, tip.source)
                    : getString(R.string.weekly_source_time, tip.source, time));
        } else {
            tipSource.setText(getString(R.string.weekly_source, tip.source));
        }
        btnTipSource.setVisibility(sourceUrl.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void openSource() {
        if (sourceUrl.isEmpty()) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)));
        } catch (Exception e) {
            UiUtils.toast(this, R.string.weekly_source_unavailable);
        }
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
