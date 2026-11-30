package com.bpdiary.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A compact, printable A4 report for a clinic visit. */
public final class ReportGenerator {

    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final float MARGIN = 40f;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2;
    private static final int INK = Color.rgb(23, 35, 34);
    private static final int MUTED = Color.rgb(93, 108, 106);
    private static final int PRIMARY = Color.rgb(13, 92, 99);
    private static final int ACCENT = Color.rgb(198, 85, 63);
    private static final int LINE = Color.rgb(232, 225, 214);
    private static final int SOFT = Color.rgb(241, 236, 227);

    private ReportGenerator() {
    }

    public static void write(Context context, OutputStream output, List<Reading> source,
                             BpStandard standard, String periodLabel) throws IOException {
        List<Reading> readings = new ArrayList<>(source);
        readings.sort(Comparator.comparingLong(r -> r.measuredAt));

        PdfDocument document = new PdfDocument();
        int pageNumber = 1;
        try {
            PageState state = newPage(document, context, pageNumber, periodLabel, false);
            float y = state.y;
            y = drawSummary(context, state.canvas, readings, standard, y);
            if (readings.size() >= 2) {
                y = drawChart(context, state.canvas, readings, y + 8);
            }
            y += 10;
            drawTableHeader(state.canvas, y);
            y += 20;

            for (Reading reading : readings) {
                if (y > PAGE_HEIGHT - 70) {
                    document.finishPage(state.page);
                    pageNumber++;
                    state = newPage(document, context, pageNumber, periodLabel, true);
                    y = state.y;
                    drawTableHeader(state.canvas, y);
                    y += 20;
                }
                drawTableRow(context, state.canvas, reading, standard, y);
                y += 22;
            }
            document.finishPage(state.page);
            document.writeTo(output);
        } finally {
            document.close();
        }
    }

    private static final class PageState {
        final PdfDocument.Page page;
        final Canvas canvas;
        final float y;

        PageState(PdfDocument.Page page, float y) {
            this.page = page;
            this.canvas = page.getCanvas();
            this.y = y;
        }
    }

    private static PageState newPage(PdfDocument document, Context context, int pageNumber,
                                     String periodLabel, boolean continuation) {
        PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(
                PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create();
        PdfDocument.Page page = document.startPage(info);
        Canvas canvas = page.getCanvas();
        canvas.drawColor(Color.WHITE);

        Paint paint = textPaint(continuation ? 10 : 22, INK, true);
        canvas.drawText(continuation ? context.getString(R.string.report_title_short)
                : context.getString(R.string.report_title), MARGIN, 52, paint);
        paint = textPaint(9, MUTED, false);
        canvas.drawText(context.getString(R.string.report_generated,
                Formats.fullDateTime(System.currentTimeMillis())), MARGIN, 68, paint);
        canvas.drawText(periodLabel, MARGIN, 82, paint);
        canvas.drawLine(MARGIN, 92, PAGE_WIDTH - MARGIN, 92, strokePaint(LINE, 0.8f));
        drawFooter(canvas, pageNumber, context.getString(R.string.report_disclaimer)
                + " · 作者：" + AppInfo.AUTHOR);
        return new PageState(page, 112);
    }

    private static float drawSummary(Context context, Canvas canvas, List<Reading> readings,
                                     BpStandard standard, float y) {
        ReadingRepository.Summary summary = ReadingRepository.Summary.from(readings);
        int above = 0;
        for (Reading reading : readings) {
            if (reading.category(standard).isAboveNormal()) above++;
        }

        Paint label = textPaint(9, MUTED, false);
        Paint value = textPaint(20, INK, true);
        Paint small = textPaint(10, INK, false);
        canvas.drawText(context.getString(R.string.report_summary), MARGIN, y, label);
        y += 24;
        canvas.drawText(summary.hasData()
                        ? UiUtils.bp(summary.avgSystolic, summary.avgDiastolic) : "—/—",
                MARGIN, y, value);
        canvas.drawText(context.getString(R.string.unit_mmhg), MARGIN + 88, y - 2, label);

        canvas.drawText(context.getString(R.string.report_count, readings.size()),
                MARGIN + 180, y - 8, small);
        canvas.drawText(context.getString(R.string.report_above, above),
                MARGIN + 180, y + 6, small);

        if (readings.size() > 0) {
            Reading highest = readings.get(0);
            Reading lowest = readings.get(0);
            for (Reading reading : readings) {
                if (reading.systolic > highest.systolic) highest = reading;
                if (reading.systolic < lowest.systolic) lowest = reading;
            }
            canvas.drawText(context.getString(R.string.report_range,
                            highest.systolic, highest.diastolic,
                            lowest.systolic, lowest.diastolic),
                    MARGIN, y + 24, small);
        }

        float bottom = y + 34;
        canvas.drawLine(MARGIN, bottom, PAGE_WIDTH - MARGIN, bottom, strokePaint(LINE, 0.8f));
        return bottom + 16;
    }

    private static float drawChart(Context context, Canvas canvas, List<Reading> readings, float y) {
        Paint label = textPaint(8, MUTED, false);
        Paint line = strokePaint(ACCENT, 1.7f);
        Paint line2 = strokePaint(PRIMARY, 1.7f);
        float top = y + 14;
        float bottom = top + 112;
        float left = MARGIN + 22;
        float right = PAGE_WIDTH - MARGIN;
        canvas.drawText(context.getString(R.string.trend_title), MARGIN, y + 4, label);
        canvas.drawText("200", MARGIN - 2, top + 4, label);
        canvas.drawText("40", MARGIN - 2, bottom, label);
        canvas.drawLine(left, top, left, bottom, strokePaint(LINE, 0.6f));
        canvas.drawLine(left, bottom, right, bottom, strokePaint(LINE, 0.6f));
        canvas.drawLine(left, top, right, top, strokePaint(LINE, 0.4f));

        long min = readings.get(0).measuredAt;
        long max = readings.get(readings.size() - 1).measuredAt;
        if (max <= min) max = min + 1;
        float lastX = left;
        float lastSysY = 0;
        float lastDiaY = 0;
        for (int i = 0; i < readings.size(); i++) {
            Reading r = readings.get(i);
            float x = left + (right - left) * (r.measuredAt - min) / (float) (max - min);
            float sysY = bottom - (bottom - top) * (r.systolic - 40) / 160f;
            float diaY = bottom - (bottom - top) * (r.diastolic - 40) / 160f;
            if (i > 0) {
                canvas.drawLine(lastX, lastSysY, x, sysY, line);
                canvas.drawLine(lastX, lastDiaY, x, diaY, line2);
            }
            lastX = x;
            lastSysY = sysY;
            lastDiaY = diaY;
        }
        canvas.drawText("高压", right - 48, top + 10, textPaint(8, ACCENT, true));
        canvas.drawText("低压", right - 48, top + 22, textPaint(8, PRIMARY, true));
        return bottom + 18;
    }

    private static void drawTableHeader(Canvas canvas, float y) {
        canvas.drawRect(MARGIN, y - 14, PAGE_WIDTH - MARGIN, y + 5, fillPaint(SOFT));
        Paint paint = textPaint(8, MUTED, true);
        canvas.drawText("日期", MARGIN + 4, y, paint);
        canvas.drawText("时间", MARGIN + 85, y, paint);
        canvas.drawText("血压 (mmHg)", MARGIN + 130, y, paint);
        canvas.drawText("心率", MARGIN + 230, y, paint);
        canvas.drawText("分级", MARGIN + 280, y, paint);
        canvas.drawText("备注", MARGIN + 355, y, paint);
    }

    private static void drawTableRow(Context context, Canvas canvas, Reading reading,
                                     BpStandard standard, float y) {
        Paint paint = textPaint(8, INK, false);
        canvas.drawText(Formats.toLocal(reading.measuredAt).toLocalDate().toString(),
                MARGIN + 4, y, paint);
        canvas.drawText(Formats.time(reading.measuredAt), MARGIN + 85, y, paint);
        canvas.drawText(UiUtils.bp(reading.systolic, reading.diastolic),
                MARGIN + 130, y, paint);
        canvas.drawText(String.valueOf(reading.pulse), MARGIN + 230, y, paint);
        canvas.drawText(context.getString(reading.category(standard).labelRes),
                MARGIN + 280, y, paint);
        String note = reading.note == null ? "" : reading.note;
        if (note.length() > 18) note = note.substring(0, 18) + "…";
        canvas.drawText(note, MARGIN + 355, y, paint);
        canvas.drawLine(MARGIN, y + 6, PAGE_WIDTH - MARGIN, y + 6, strokePaint(LINE, 0.4f));
    }

    private static void drawFooter(Canvas canvas, int pageNumber, String disclaimer) {
        Paint paint = textPaint(7, MUTED, false);
        canvas.drawText(disclaimer, MARGIN, PAGE_HEIGHT - 24, paint);
        String page = "第 " + pageNumber + " 页";
        canvas.drawText(page, PAGE_WIDTH - MARGIN - paint.measureText(page),
                PAGE_HEIGHT - 24, paint);
    }

    private static Paint textPaint(float size, int color, boolean bold) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setTypeface(Typeface.create("sans-serif", bold
                ? Typeface.BOLD : Typeface.NORMAL));
        return paint;
    }

    private static Paint strokePaint(int color, float width) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        return paint;
    }

    private static Paint fillPaint(int color) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        return paint;
    }
}
