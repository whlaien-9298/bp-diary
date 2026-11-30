package com.bpdiary.app;

import android.content.Context;
import android.content.SharedPreferences;

public final class AppPreferences {

    private static final String FILE = "bp_diary_settings";
    private static final String KEY_STANDARD = "bp_standard";
    private static final String KEY_REMINDER_ENABLED = "reminder_enabled";
    private static final String KEY_REMINDER_MORNING_HOUR = "reminder_morning_hour";
    private static final String KEY_REMINDER_MORNING_MINUTE = "reminder_morning_minute";
    private static final String KEY_REMINDER_EVENING_HOUR = "reminder_evening_hour";
    private static final String KEY_REMINDER_EVENING_MINUTE = "reminder_evening_minute";
    private static final String KEY_ONLINE_TIPS = "online_tips";
    private static final String KEY_TIP_TEXT = "cached_tip_text";
    private static final String KEY_TIP_SOURCE = "cached_tip_source";
    private static final String KEY_TIP_AT = "cached_tip_at";
    private static final String KEY_DISCLAIMER_VERSION = "disclaimer_version";
    public static final int DISCLAIMER_VERSION = 1;

    private AppPreferences() {
    }

    public static BpStandard getStandard(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        String value = prefs.getString(KEY_STANDARD, "home");
        return "clinic".equals(value) ? BpStandard.CLINIC : BpStandard.HOME;
    }

    public static void setStandard(Context context, BpStandard standard) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_STANDARD, standard == BpStandard.CLINIC ? "clinic" : "home")
                .apply();
    }

    public static int labelRes(BpStandard standard) {
        return standard == BpStandard.CLINIC
                ? R.string.standard_clinic
                : R.string.standard_home;
    }

    public static boolean remindersEnabled(Context context) {
        return prefs(context).getBoolean(KEY_REMINDER_ENABLED, false);
    }

    public static int reminderHour(Context context, boolean morning) {
        return prefs(context).getInt(
                morning ? KEY_REMINDER_MORNING_HOUR : KEY_REMINDER_EVENING_HOUR,
                morning ? 7 : 19);
    }

    public static int reminderMinute(Context context, boolean morning) {
        return prefs(context).getInt(
                morning ? KEY_REMINDER_MORNING_MINUTE : KEY_REMINDER_EVENING_MINUTE,
                0);
    }

    public static void setReminderSettings(Context context, boolean enabled,
                                           int morningHour, int morningMinute,
                                           int eveningHour, int eveningMinute) {
        prefs(context).edit()
                .putBoolean(KEY_REMINDER_ENABLED, enabled)
                .putInt(KEY_REMINDER_MORNING_HOUR, morningHour)
                .putInt(KEY_REMINDER_MORNING_MINUTE, morningMinute)
                .putInt(KEY_REMINDER_EVENING_HOUR, eveningHour)
                .putInt(KEY_REMINDER_EVENING_MINUTE, eveningMinute)
                .apply();
    }

    public static boolean onlineTipsEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ONLINE_TIPS, false);
    }

    public static void setOnlineTipsEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ONLINE_TIPS, enabled).apply();
    }

    public static String cachedTipText(Context context) {
        return prefs(context).getString(KEY_TIP_TEXT, "");
    }

    public static String cachedTipSource(Context context) {
        return prefs(context).getString(KEY_TIP_SOURCE, "");
    }

    public static long cachedTipAt(Context context) {
        return prefs(context).getLong(KEY_TIP_AT, 0);
    }

    public static void setCachedTip(Context context, String text, String source, long at) {
        prefs(context).edit()
                .putString(KEY_TIP_TEXT, text)
                .putString(KEY_TIP_SOURCE, source)
                .putLong(KEY_TIP_AT, at)
                .apply();
    }

    public static boolean hasAcceptedDisclaimer(Context context) {
        return prefs(context).getInt(KEY_DISCLAIMER_VERSION, 0) >= DISCLAIMER_VERSION;
    }

    public static void acceptDisclaimer(Context context) {
        prefs(context).edit().putInt(KEY_DISCLAIMER_VERSION, DISCLAIMER_VERSION).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
