package com.bpdiary.app;

import android.content.Context;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

public final class Formats {

    private static final Locale LOCALE = Locale.SIMPLIFIED_CHINESE;
    private static final ZoneId ZONE = ZoneId.systemDefault();

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", LOCALE);
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("M月d日", LOCALE);
    private static final DateTimeFormatter FULL_DATE = DateTimeFormatter.ofPattern("yyyy年M月d日", LOCALE);
    private static final DateTimeFormatter FULL_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", LOCALE);
    private static final DateTimeFormatter CSV_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", LOCALE);
    private static final DateTimeFormatter FILE_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd", LOCALE);

    private Formats() {
    }

    public static LocalDateTime toLocal(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZONE);
    }

    public static long toMillis(LocalDateTime dateTime) {
        return dateTime.atZone(ZONE).toInstant().toEpochMilli();
    }

    public static long startOfDay(LocalDate date) {
        return date.atStartOfDay(ZONE).toInstant().toEpochMilli();
    }

    public static long todayStart() {
        return startOfDay(LocalDate.now(ZONE));
    }

    public static long daysAgoStart(int days) {
        return startOfDay(LocalDate.now(ZONE).minusDays(days));
    }

    public static String time(long millis) {
        return TIME.format(toLocal(millis));
    }

    public static String fullDateTime(long millis) {
        return FULL_DATE_TIME.format(toLocal(millis));
    }

    public static String csvDateTime(long millis) {
        return CSV_TIME.format(toLocal(millis));
    }

    public static String fileDate() {
        return FILE_DATE.format(LocalDate.now(ZONE));
    }

    public static String mainDate() {
        LocalDate today = LocalDate.now(ZONE);
        return MONTH_DAY.format(today) + " · " + weekday(today);
    }

    public static String weekday(LocalDate date) {
        return date.getDayOfWeek().getDisplayName(TextStyle.SHORT, LOCALE);
    }

    public static String relativeDateTime(Context context, long millis) {
        LocalDate date = toLocal(millis).toLocalDate();
        LocalDate today = LocalDate.now(ZONE);
        String clock = TIME.format(toLocal(millis));
        if (date.equals(today)) {
            return context.getString(R.string.today) + " " + clock;
        }
        if (date.equals(today.minusDays(1))) {
            return context.getString(R.string.yesterday) + " " + clock;
        }
        if (date.getYear() == today.getYear()) {
            return MONTH_DAY.format(date) + " " + clock;
        }
        return FULL_DATE.format(date) + " " + clock;
    }

    public static String dayHeader(Context context, long millis) {
        LocalDate date = toLocal(millis).toLocalDate();
        LocalDate today = LocalDate.now(ZONE);
        if (date.equals(today)) {
            return context.getString(R.string.today) + " · " + MONTH_DAY.format(date);
        }
        if (date.equals(today.minusDays(1))) {
            return context.getString(R.string.yesterday) + " · " + MONTH_DAY.format(date);
        }
        if (date.getYear() == today.getYear()) {
            return MONTH_DAY.format(date) + " · " + weekday(date);
        }
        return FULL_DATE.format(date);
    }

    public static String dayLabelShort(LocalDate date) {
        return MONTH_DAY.format(date);
    }
}
