package com.bpdiary.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class ReadingRepository extends SQLiteOpenHelper {

    private static final String DB_NAME = "bp_diary.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE = "readings";
    private static final String C_ID = "_id";
    private static final String C_SYS = "systolic";
    private static final String C_DIA = "diastolic";
    private static final String C_PULSE = "pulse";
    private static final String C_MEASURED_AT = "measured_at";
    private static final String C_NOTE = "note";
    private static final String C_IMAGE = "image_path";
    private static final String C_CREATED_AT = "created_at";

    public ReadingRepository(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + C_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + C_SYS + " INTEGER NOT NULL, "
                + C_DIA + " INTEGER NOT NULL, "
                + C_PULSE + " INTEGER NOT NULL, "
                + C_MEASURED_AT + " INTEGER NOT NULL, "
                + C_NOTE + " TEXT NOT NULL DEFAULT '', "
                + C_IMAGE + " TEXT, "
                + C_CREATED_AT + " INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX idx_measured_at ON " + TABLE + "(" + C_MEASURED_AT + " DESC)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Version 1 is the initial schema.
    }

    public long insert(Reading reading) {
        ContentValues values = new ContentValues();
        values.put(C_SYS, reading.systolic);
        values.put(C_DIA, reading.diastolic);
        values.put(C_PULSE, reading.pulse);
        values.put(C_MEASURED_AT, reading.measuredAt);
        values.put(C_NOTE, reading.note);
        values.put(C_IMAGE, reading.imagePath);
        values.put(C_CREATED_AT, System.currentTimeMillis());
        return getWritableDatabase().insert(TABLE, null, values);
    }

    public int update(Reading reading) {
        ContentValues values = new ContentValues();
        values.put(C_SYS, reading.systolic);
        values.put(C_DIA, reading.diastolic);
        values.put(C_PULSE, reading.pulse);
        values.put(C_MEASURED_AT, reading.measuredAt);
        values.put(C_NOTE, reading.note);
        values.put(C_IMAGE, reading.imagePath);
        return getWritableDatabase().update(TABLE, values, C_ID + "=?",
                new String[]{String.valueOf(reading.id)});
    }

    public int delete(long id) {
        return getWritableDatabase().delete(TABLE, C_ID + "=?", new String[]{String.valueOf(id)});
    }

    public boolean hasDuplicate(long measuredAt, int systolic, int diastolic, int pulse) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE, new String[]{C_ID},
                C_MEASURED_AT + "=? AND " + C_SYS + "=? AND " + C_DIA + "=? AND " + C_PULSE + "=?",
                new String[]{String.valueOf(measuredAt), String.valueOf(systolic),
                        String.valueOf(diastolic), String.valueOf(pulse)},
                null, null, null, "1")) {
            return c.moveToFirst();
        }
    }

    public List<Reading> getAll() {
        return query(null, null, null);
    }

    public List<Reading> getRecent(int limit) {
        return query(null, null, String.valueOf(Math.max(1, limit)));
    }

    public List<Reading> getSinceAsc(long sinceMillis) {
        return query(C_MEASURED_AT + ">=?", new String[]{String.valueOf(sinceMillis)},
                null, C_MEASURED_AT + " ASC, " + C_ID + " ASC");
    }

    @Nullable
    public Reading getById(long id) {
        List<Reading> list = query(C_ID + "=?", new String[]{String.valueOf(id)}, "1",
                C_MEASURED_AT + " DESC");
        return list.isEmpty() ? null : list.get(0);
    }

    private List<Reading> query(@Nullable String selection, @Nullable String[] args,
                                @Nullable String limit) {
        return query(selection, args, limit, C_MEASURED_AT + " DESC, " + C_ID + " DESC");
    }

    private List<Reading> query(@Nullable String selection, @Nullable String[] args,
                                @Nullable String limit, @NonNull String orderBy) {
        List<Reading> out = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE, null, selection, args, null, null, orderBy, limit)) {
            while (c.moveToNext()) {
                out.add(new Reading(
                        c.getLong(c.getColumnIndexOrThrow(C_ID)),
                        c.getInt(c.getColumnIndexOrThrow(C_SYS)),
                        c.getInt(c.getColumnIndexOrThrow(C_DIA)),
                        c.getInt(c.getColumnIndexOrThrow(C_PULSE)),
                        c.getLong(c.getColumnIndexOrThrow(C_MEASURED_AT)),
                        c.getString(c.getColumnIndexOrThrow(C_NOTE)),
                        c.getString(c.getColumnIndexOrThrow(C_IMAGE)),
                        c.getLong(c.getColumnIndexOrThrow(C_CREATED_AT))
                ));
            }
        }
        return out;
    }

    public static final class Summary {
        public final int count;
        public final int avgSystolic;
        public final int avgDiastolic;
        public final int avgPulse;

        private Summary(int count, int avgSystolic, int avgDiastolic, int avgPulse) {
            this.count = count;
            this.avgSystolic = avgSystolic;
            this.avgDiastolic = avgDiastolic;
            this.avgPulse = avgPulse;
        }

        public static Summary from(List<Reading> readings) {
            if (readings == null || readings.isEmpty()) {
                return new Summary(0, 0, 0, 0);
            }
            long sys = 0;
            long dia = 0;
            long pulse = 0;
            for (Reading r : readings) {
                sys += r.systolic;
                dia += r.diastolic;
                pulse += r.pulse;
            }
            int n = readings.size();
            return new Summary(n,
                    Math.round(sys / (float) n),
                    Math.round(dia / (float) n),
                    Math.round(pulse / (float) n));
        }

        public boolean hasData() {
            return count > 0;
        }
    }
}
