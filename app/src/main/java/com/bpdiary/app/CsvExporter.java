package com.bpdiary.app;

import android.content.ContentResolver;
import android.net.Uri;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class CsvExporter {

    private CsvExporter() {
    }

    public static void write(ContentResolver resolver, Uri uri, List<Reading> readings)
            throws IOException {
        OutputStream stream = resolver.openOutputStream(uri, "wt");
        if (stream == null) throw new IOException("Cannot open output");
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(stream, StandardCharsets.UTF_8))) {
            writer.write('\uFEFF');
            writer.write("测量时间,高压(mmHg),低压(mmHg),心率(次/分),备注");
            writer.newLine();
            for (Reading reading : readings) {
                writer.write(csv(Formats.csvDateTime(reading.measuredAt)));
                writer.write(',');
                writer.write(String.valueOf(reading.systolic));
                writer.write(',');
                writer.write(String.valueOf(reading.diastolic));
                writer.write(',');
                writer.write(String.valueOf(reading.pulse));
                writer.write(',');
                writer.write(csv(reading.note));
                writer.newLine();
            }
        }
    }

    private static String csv(String value) {
        if (value == null) return "";
        boolean quote = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        String escaped = value.replace("\"", "\"\"");
        return quote ? "\"" + escaped + "\"" : escaped;
    }
}
