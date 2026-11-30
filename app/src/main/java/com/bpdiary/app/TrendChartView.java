package com.bpdiary.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class TrendChartView extends View {

    private static final class DayPoint {
        final int index;
        final int systolic;
        final int diastolic;
        final int pulse;
        final LocalDate date;

        DayPoint(int index, int systolic, int diastolic, int pulse, LocalDate date) {
            this.index = index;
            this.systolic = systolic;
            this.diastolic = diastolic;
            this.pulse = pulse;
            this.date = date;
        }
    }

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sysPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint diaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pulsePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private List<DayPoint> points = new ArrayList<>();
    private int days = 7;
    private int yMin = 40;
    private int yMax = 200;

    public TrendChartView(Context context) {
        this(context, null);
    }

    public TrendChartView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public TrendChartView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);

        gridPaint.setColor(ContextCompat.getColor(context, R.color.divider));
        gridPaint.setStrokeWidth(dp(1));
        gridPaint.setStyle(Paint.Style.STROKE);

        axisPaint.setColor(ContextCompat.getColor(context, R.color.ink_tertiary));
        axisPaint.setTextSize(sp(9.5f));
        axisPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));

        sysPaint.setColor(ContextCompat.getColor(context, R.color.systolic));
        sysPaint.setStrokeWidth(dp(2.4f));
        sysPaint.setStyle(Paint.Style.STROKE);
        sysPaint.setStrokeCap(Paint.Cap.ROUND);
        sysPaint.setStrokeJoin(Paint.Join.ROUND);

        diaPaint.setColor(ContextCompat.getColor(context, R.color.diastolic));
        diaPaint.setStrokeWidth(dp(2f));
        diaPaint.setStyle(Paint.Style.STROKE);
        diaPaint.setStrokeCap(Paint.Cap.ROUND);
        diaPaint.setStrokeJoin(Paint.Join.ROUND);

        pulsePaint.setColor(ContextCompat.getColor(context, R.color.pulse));
        pulsePaint.setStrokeWidth(dp(1.4f));
        pulsePaint.setStyle(Paint.Style.STROKE);
        pulsePaint.setStrokeCap(Paint.Cap.ROUND);
        pulsePaint.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(4)}, 0));

        emptyPaint.setColor(ContextCompat.getColor(context, R.color.ink_tertiary));
        emptyPaint.setTextSize(sp(12));
        emptyPaint.setTextAlign(Paint.Align.CENTER);

        dotPaint.setStyle(Paint.Style.FILL);
        dotInnerPaint.setStyle(Paint.Style.FILL);
        dotInnerPaint.setColor(ContextCompat.getColor(context, R.color.surface));
    }

    public void setData(List<Reading> readings, int days) {
        this.days = days == 30 ? 30 : 7;
        this.points = aggregate(readings, this.days);
        updateRange();
        updateContentDescription();
        invalidate();
    }

    private List<DayPoint> aggregate(List<Reading> readings, int days) {
        List<DayPoint> result = new ArrayList<>();
        if (readings == null || readings.isEmpty()) return result;

        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(days - 1L);
        Map<LocalDate, int[]> values = new HashMap<>();
        for (Reading reading : readings) {
            LocalDate date = Formats.toLocal(reading.measuredAt).toLocalDate();
            if (date.isBefore(start) || date.isAfter(today)) continue;
            int[] sum = values.get(date);
            if (sum == null) {
                sum = new int[]{0, 0, 0, 0};
                values.put(date, sum);
            }
            sum[0] += reading.systolic;
            sum[1] += reading.diastolic;
            sum[2] += reading.pulse;
            sum[3]++;
        }

        for (int i = 0; i < days; i++) {
            LocalDate date = start.plusDays(i);
            int[] sum = values.get(date);
            if (sum != null && sum[3] > 0) {
                result.add(new DayPoint(i,
                        Math.round(sum[0] / (float) sum[3]),
                        Math.round(sum[1] / (float) sum[3]),
                        Math.round(sum[2] / (float) sum[3]),
                        date));
            }
        }
        return result;
    }

    private void updateRange() {
        if (points.isEmpty()) {
            yMin = 40;
            yMax = 200;
            return;
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (DayPoint p : points) {
            min = Math.min(min, Math.min(p.diastolic, Math.min(p.systolic, p.pulse)));
            max = Math.max(max, Math.max(p.diastolic, Math.max(p.systolic, p.pulse)));
        }
        min = Math.max(30, (min / 20) * 20 - 20);
        max = Math.min(240, ((max + 19) / 20) * 20 + 20);
        if (max - min < 90) {
            int center = (max + min) / 2;
            min = Math.max(30, center - 45);
            max = Math.min(240, min + 90);
        }
        yMin = min;
        yMax = max;
    }

    private void updateContentDescription() {
        if (points.isEmpty()) {
            setContentDescription(getContext().getString(R.string.chart_empty));
            return;
        }
        StringBuilder text = new StringBuilder("血压趋势图，共 ").append(points.size()).append(" 天数据");
        for (DayPoint p : points) {
            text.append("，").append(Formats.dayLabelShort(p.date)).append(" ")
                    .append(p.systolic).append("/").append(p.diastolic);
        }
        setContentDescription(text.toString());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        float left = dp(34);
        float top = dp(10);
        float right = width - dp(24);
        float bottom = height - dp(25);
        if (right <= left || bottom <= top) return;

        if (points.isEmpty()) {
            canvas.drawText(getContext().getString(R.string.chart_empty),
                    width / 2f, height / 2f, emptyPaint);
            return;
        }

        // Horizontal grid and y-axis labels.
        int gridLines = 4;
        for (int i = 0; i <= gridLines; i++) {
            float y = top + (bottom - top) * i / gridLines;
            canvas.drawLine(left, y, right, y, gridPaint);
            int value = Math.round(yMax - (yMax - yMin) * i / (float) gridLines);
            axisPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(String.valueOf(value), left - dp(6), y + dp(3), axisPaint);
        }

        // Date labels.
        axisPaint.setTextAlign(Paint.Align.CENTER);
        int step = days == 30 ? 5 : 1;
        LocalDate start = LocalDate.now().minusDays(days - 1L);
        for (int i = 0; i < days; i += step) {
            LocalDate date = start.plusDays(i);
            float x = xFor(i, left, right);
            canvas.drawText(Formats.dayLabelShort(date), x, height - dp(6), axisPaint);
        }

        drawSeries(canvas, left, top, right, bottom, false);
        drawSeries(canvas, left, top, right, bottom, true);
        drawDots(canvas, left, top, right, bottom);
    }

    private void drawSeries(Canvas canvas, float left, float top, float right, float bottom,
                            boolean diastolic) {
        Path path = new Path();
        boolean started = false;
        for (DayPoint p : points) {
            float x = xFor(p.index, left, right);
            int value = diastolic ? p.diastolic : p.systolic;
            float y = yFor(value, top, bottom);
            if (!started) {
                path.moveTo(x, y);
                started = true;
            } else {
                path.lineTo(x, y);
            }
        }
        if (!started) return;

        if (!diastolic) {
            Path fill = new Path(path);
            DayPoint last = points.get(points.size() - 1);
            fill.lineTo(xFor(last.index, left, right), bottom);
            fill.lineTo(xFor(points.get(0).index, left, right), bottom);
            fill.close();
            fillPaint.setShader(new LinearGradient(0, top, 0, bottom,
                    0x22C6553F, 0x00C6553F, Shader.TileMode.CLAMP));
            canvas.drawPath(fill, fillPaint);
        }
        canvas.drawPath(path, diastolic ? diaPaint : sysPaint);
    }

    private void drawDots(Canvas canvas, float left, float top, float right, float bottom) {
        float radius = dp(days == 30 ? 2.2f : 2.8f);
        pulsePaint.setPathEffect(new DashPathEffect(new float[]{dp(3.5f), dp(3.5f)}, 0));
        Path pulsePath = new Path();
        boolean started = false;
        for (DayPoint p : points) {
            float x = xFor(p.index, left, right);
            float y = yFor(p.pulse, top, bottom);
            if (!started) {
                pulsePath.moveTo(x, y);
                started = true;
            } else {
                pulsePath.lineTo(x, y);
            }
        }
        if (started) canvas.drawPath(pulsePath, pulsePaint);

        for (DayPoint p : points) {
            float x = xFor(p.index, left, right);

            dotPaint.setColor(ContextCompat.getColor(getContext(), R.color.systolic));
            float ys = yFor(p.systolic, top, bottom);
            canvas.drawCircle(x, ys, radius, dotPaint);
            canvas.drawCircle(x, ys, radius * 0.4f, dotInnerPaint);

            dotPaint.setColor(ContextCompat.getColor(getContext(), R.color.diastolic));
            float yd = yFor(p.diastolic, top, bottom);
            canvas.drawCircle(x, yd, radius, dotPaint);
            canvas.drawCircle(x, yd, radius * 0.4f, dotInnerPaint);

            dotPaint.setColor(ContextCompat.getColor(getContext(), R.color.pulse));
            float yp = yFor(p.pulse, top, bottom);
            canvas.drawCircle(x, yp, radius * 0.8f, dotPaint);
        }
    }

    private float xFor(int index, float left, float right) {
        if (days <= 1) return (left + right) / 2f;
        return left + (right - left) * index / (float) (days - 1);
    }

    private float yFor(int value, float top, float bottom) {
        float ratio = (value - yMin) / (float) Math.max(1, yMax - yMin);
        ratio = Math.max(0f, Math.min(1f, ratio));
        return bottom - (bottom - top) * ratio;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }
}
