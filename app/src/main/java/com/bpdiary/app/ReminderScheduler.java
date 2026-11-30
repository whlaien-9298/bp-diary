package com.bpdiary.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.time.LocalTime;
import java.time.ZonedDateTime;

/** Schedules two inexact daily reminders without requiring exact-alarm permission. */
public final class ReminderScheduler {

    public static final String ACTION_REMINDER = "com.bpdiary.app.action.REMINDER";
    public static final String EXTRA_MORNING = "extra_morning";
    private static final int REQUEST_MORNING = 4101;
    private static final int REQUEST_EVENING = 4102;

    private ReminderScheduler() {
    }

    public static void reschedule(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        cancel(manager, context, true);
        cancel(manager, context, false);
        if (!AppPreferences.remindersEnabled(context)) return;
        scheduleNext(context, true);
        scheduleNext(context, false);
    }

    public static void scheduleNext(Context context, boolean morning) {
        if (!AppPreferences.remindersEnabled(context)) return;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;

        LocalTime time = LocalTime.of(
                AppPreferences.reminderHour(context, morning),
                AppPreferences.reminderMinute(context, morning));
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime next = now.with(time);
        if (!next.isAfter(now)) next = next.plusDays(1);

        PendingIntent pending = pendingIntent(context, morning,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // Use an exact alarm when the user has granted the special permission.
        // Otherwise fall back to the inexact idle-safe form; the settings screen
        // explains that Android may delay it by a few minutes.
        long triggerAt = next.toInstant().toEpochMilli();
        if (android.os.Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending);
        }
    }

    private static void cancel(AlarmManager manager, Context context, boolean morning) {
        PendingIntent pending = pendingIntent(context, morning,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            manager.cancel(pending);
            pending.cancel();
        }
    }

    private static PendingIntent pendingIntent(Context context, boolean morning, int flags) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ACTION_REMINDER);
        intent.putExtra(EXTRA_MORNING, morning);
        return PendingIntent.getBroadcast(context,
                morning ? REQUEST_MORNING : REQUEST_EVENING, intent, flags);
    }
}
