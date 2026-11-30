package com.bpdiary.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.Locale;

public final class ReminderActivity extends BaseActivity {

    private MaterialSwitch reminderSwitch;
    private TextView morningTime;
    private TextView eveningTime;
    private int morningHour;
    private int morningMinute;
    private int eveningHour;
    private int eveningMinute;
    private ActivityResultLauncher<String> notificationPermissionLauncher;
    private ActivityResultLauncher<Intent> exactAlarmLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reminder);
        applyInsets(findViewById(R.id.root));

        reminderSwitch = findViewById(R.id.reminderSwitch);
        morningTime = findViewById(R.id.morningTime);
        eveningTime = findViewById(R.id.eveningTime);
        ImageButton back = findViewById(R.id.btnBack);
        MaterialButton save = findViewById(R.id.btnSaveReminder);

        morningHour = AppPreferences.reminderHour(this, true);
        morningMinute = AppPreferences.reminderMinute(this, true);
        eveningHour = AppPreferences.reminderHour(this, false);
        eveningMinute = AppPreferences.reminderMinute(this, false);
        reminderSwitch.setChecked(AppPreferences.remindersEnabled(this));
        updateTimeLabels();

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (granted) {
                        save();
                    } else {
                        reminderSwitch.setChecked(false);
                        UiUtils.toast(this, R.string.reminder_permission_denied);
                    }
                });

        exactAlarmLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> saveSettings());

        back.setOnClickListener(v -> finish());
        morningTime.setOnClickListener(v -> pickTime(true));
        eveningTime.setOnClickListener(v -> pickTime(false));
        findViewById(R.id.morningRow).setOnClickListener(v -> pickTime(true));
        findViewById(R.id.eveningRow).setOnClickListener(v -> pickTime(false));
        save.setOnClickListener(v -> save());
    }

    private void pickTime(boolean morning) {
        int hour = morning ? morningHour : eveningHour;
        int minute = morning ? morningMinute : eveningMinute;
        new TimePickerDialog(this, (view, h, m) -> {
            if (morning) {
                morningHour = h;
                morningMinute = m;
            } else {
                eveningHour = h;
                eveningMinute = m;
            }
            updateTimeLabels();
        }, hour, minute, true).show();
    }

    private void updateTimeLabels() {
        morningTime.setText(String.format(Locale.SIMPLIFIED_CHINESE, "%02d:%02d",
                morningHour, morningMinute));
        eveningTime.setText(String.format(Locale.SIMPLIFIED_CHINESE, "%02d:%02d",
                eveningHour, eveningMinute));
    }

    private void save() {
        if (reminderSwitch.isChecked() && Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        if (reminderSwitch.isChecked() && Build.VERSION.SDK_INT >= 31) {
            AlarmManager manager = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (manager != null && !manager.canScheduleExactAlarms()) {
                new MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.exact_alarm_title)
                        .setMessage(R.string.exact_alarm_message)
                        .setNegativeButton(R.string.exact_alarm_later,
                                (dialog, which) -> saveSettings())
                        .setPositiveButton(R.string.exact_alarm_go, (dialog, which) -> {
                            try {
                                Intent intent = new Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:" + getPackageName()));
                                exactAlarmLauncher.launch(intent);
                            } catch (Exception e) {
                                saveSettings();
                            }
                        })
                        .show();
                return;
            }
        }
        saveSettings();
    }

    private void saveSettings() {
        AppPreferences.setReminderSettings(this, reminderSwitch.isChecked(),
                morningHour, morningMinute, eveningHour, eveningMinute);
        ReminderScheduler.reschedule(this);
        UiUtils.toast(this, reminderSwitch.isChecked()
                ? R.string.reminder_saved : R.string.reminder_off);
        finish();
    }
}
