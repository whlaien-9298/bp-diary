package com.bpdiary.app;

import android.graphics.Bitmap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Decoder for the large seven-segment digits used by many home blood-pressure
 * monitors. The generic text recognizer often returns nothing for these
 * displays, so this pass works from the geometric segment pattern instead.
 *
 * It looks for three rows of large bright digits on a dark screen, decodes each
 * digit by sampling its seven segments, and validates the resulting 高压/低压/
 * 脉搏 ranges. It deliberately returns null when the layout is not convincing.
 */
public final class SevenSegmentRecognizer {

    private static final int PROCESS_MAX_SIDE = 900;
    private static final float MIN_ROW_HEIGHT_RATIO = 0.55f;

    public static final class Result {
        public final int systolic;
        public final int diastolic;
        public final int pulse;
        public final BpParser.Confidence confidence;
        public final int segmentErrors;

        Result(int systolic, int diastolic, int pulse,
               BpParser.Confidence confidence, int segmentErrors) {
            this.systolic = systolic;
            this.diastolic = diastolic;
            this.pulse = pulse;
            this.confidence = confidence;
            this.segmentErrors = segmentErrors;
        }

        BpParser.Result toParserResult() {
            String text = systolic + "/" + diastolic + "\nPUL " + pulse;
            return new BpParser.Result(systolic, diastolic, pulse, confidence, text);
        }
    }

    private static final class Component {
        final int left;
        final int top;
        final int right;
        final int bottom;
        final int pixels;

        Component(int left, int top, int right, int bottom, int pixels) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.pixels = pixels;
        }

        int width() {
            return right - left;
        }

        int height() {
            return bottom - top;
        }

        int centerY() {
            return (top + bottom) / 2;
        }

        int centerX() {
            return (left + right) / 2;
        }
    }

    private static final class Row {
        final List<Component> digits = new ArrayList<>();
        int centerY;

        Row(Component first) {
            digits.add(first);
            centerY = first.centerY();
        }

        void add(Component component) {
            digits.add(component);
            int sum = 0;
            for (Component digit : digits) sum += digit.centerY();
            centerY = sum / digits.size();
        }
    }

    private SevenSegmentRecognizer() {
    }

    public static Result recognize(Bitmap source) {
        if (source == null || source.getWidth() < 80 || source.getHeight() < 80) return null;

        float scale = Math.min(2.0f, PROCESS_MAX_SIDE / (float) Math.max(
                source.getWidth(), source.getHeight()));
        int width = Math.max(1, Math.round(source.getWidth() * scale));
        int height = Math.max(1, Math.round(source.getHeight() * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(source, width, height, true);
        try {
            boolean[] mask = buildBrightMask(scaled);
            int[][] radii = {{3, 2}, {5, 3}, {8, 5}};
            Result best = null;
            for (int[] radius : radii) {
                Result candidate = decodePass(mask, width, height, radius[0], radius[1]);
                if (candidate == null) continue;
                if (best == null || candidate.segmentErrors < best.segmentErrors) {
                    best = candidate;
                }
                if (candidate.confidence == BpParser.Confidence.HIGH) break;
            }
            return best;
        } finally {
            if (scaled != source && !scaled.isRecycled()) scaled.recycle();
        }
    }

    private static boolean[] buildBrightMask(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        boolean[] mask = new boolean[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int r = (color >> 16) & 0xff;
            int g = (color >> 8) & 0xff;
            int b = color & 0xff;
            int average = (r + g + b) / 3;
            int brightest = Math.max(r, Math.max(g, b));
            // Bright white/pink digits dominate most monitors, while a lower
            // channel average keeps dim red/green displays usable too.
            mask[i] = average >= 125 || brightest >= 160;
        }
        return mask;
    }

    private static Result decodePass(boolean[] mask, int width, int height,
                                     int dilateY, int dilateX) {
        boolean[] dilated = dilate(mask, width, height, dilateY, dilateX);
        List<Component> components = connectedComponents(dilated, width, height);
        List<Component> base = new ArrayList<>();
        for (Component c : components) {
            float aspect = c.height() / (float) Math.max(1, c.width());
            if (c.width() >= 6 && c.width() < width * 0.25f
                    && c.height() >= 20 && c.height() < height * 0.25f
                    && aspect >= 1.0f && aspect <= 8.0f) {
                base.add(c);
            }
        }
        if (base.size() < 6) return null;

        int maxHeight = 0;
        for (Component c : base) maxHeight = Math.max(maxHeight, c.height());
        if (maxHeight < 20) return null;

        float minHeight = Math.max(height * 0.05f, maxHeight * MIN_ROW_HEIGHT_RATIO);
        List<Component> candidates = new ArrayList<>();
        for (Component c : base) {
            if (c.height() >= minHeight) candidates.add(c);
        }
        if (candidates.size() < 6) return null;

        candidates.sort(Comparator.comparingInt(Component::centerY));
        List<Row> rows = new ArrayList<>();
        for (Component c : candidates) {
            Row row = rows.isEmpty() ? null : rows.get(rows.size() - 1);
            if (row != null && Math.abs(c.centerY() - row.centerY) < maxHeight * 0.38f) {
                row.add(c);
            } else {
                rows.add(new Row(c));
            }
        }

        List<Row> validRows = new ArrayList<>();
        for (Row row : rows) {
            if (row.digits.size() < 2 || row.digits.size() > 3) continue;
            float avgHeight = 0;
            for (Component c : row.digits) avgHeight += c.height();
            avgHeight /= row.digits.size();
            if (avgHeight < minHeight) continue;
            row.digits.sort(Comparator.comparingInt(c -> c.left));
            validRows.add(row);
        }
        if (validRows.size() < 3) return null;

        if (validRows.size() > 3) {
            validRows.sort((a, b) -> Float.compare(rowScore(b), rowScore(a)));
            validRows = new ArrayList<>(validRows.subList(0, 3));
        }
        validRows.sort(Comparator.comparingInt(row -> row.centerY));

        int[] values = new int[3];
        int totalErrors = 0;
        for (int i = 0; i < 3; i++) {
            Row row = validRows.get(i);
            int value = 0;
            for (Component digit : row.digits) {
                DigitResult decoded = decodeDigit(mask, width, height, digit, dilateX, dilateY);
                if (decoded == null || decoded.digit < 0) return null;
                value = value * 10 + decoded.digit;
                totalErrors += decoded.errors;
            }
            values[i] = value;
        }

        int sys = values[0];
        int dia = values[1];
        int pulse = values[2];
        if (sys < 60 || sys > 260 || dia < 30 || dia > 180
                || pulse < 30 || pulse > 220 || sys <= dia) {
            return null;
        }
        BpParser.Confidence confidence;
        if (totalErrors == 0) {
            confidence = BpParser.Confidence.HIGH;
        } else if (totalErrors <= 2) {
            confidence = BpParser.Confidence.MEDIUM;
        } else {
            confidence = BpParser.Confidence.LOW;
        }
        return new Result(sys, dia, pulse, confidence, totalErrors);
    }

    private static float rowScore(Row row) {
        float sum = 0;
        for (Component c : row.digits) sum += c.height();
        return sum + row.digits.size() * 4f;
    }

    private static final class DigitResult {
        final int digit;
        final int errors;

        DigitResult(int digit, int errors) {
            this.digit = digit;
            this.errors = errors;
        }
    }

    private static DigitResult decodeDigit(boolean[] mask, int width, int height,
                                           Component component, int insetX, int insetY) {
        int left = component.left + insetX + 1;
        int right = component.right - insetX - 1;
        int top = component.top + insetY + 1;
        int bottom = component.bottom - insetY - 1;
        int w = right - left;
        int h = bottom - top;
        if (w < 4 || h < 10) return null;

        // A seven-segment 1 is a narrow pair of vertical bars; sampling both
        // sides would otherwise turn it into a 0.
        if (w / (float) h < 0.35f) {
            return new DigitResult(1, 0);
        }

        boolean[] lit = new boolean[7]; // A B C D E F G
        float[] scores = new float[7];
        scores[0] = horizontalScore(mask, width, height, left, top, w, h, 0.12f);
        scores[6] = horizontalScore(mask, width, height, left, top, w, h, 0.50f);
        scores[3] = horizontalScore(mask, width, height, left, top, w, h, 0.88f);
        scores[5] = verticalScore(mask, width, height, left, top, w, h, 0.16f, 0.30f);
        scores[1] = verticalScore(mask, width, height, left, top, w, h, 0.84f, 0.30f);
        scores[4] = verticalScore(mask, width, height, left, top, w, h, 0.16f, 0.70f);
        scores[2] = verticalScore(mask, width, height, left, top, w, h, 0.84f, 0.70f);
        for (int i = 0; i < 7; i++) lit[i] = scores[i] >= 0.45f;

        int bestDigit = -1;
        int bestDistance = Integer.MAX_VALUE;
        for (int digit = 0; digit <= 9; digit++) {
            int distance = hamming(lit, digit);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestDigit = digit;
            }
        }
        if (bestDistance > 2) return null;
        return new DigitResult(bestDigit, bestDistance);
    }

    private static float horizontalScore(boolean[] mask, int width, int height,
                                         int left, int top, int w, int h, float yRatio) {
        int samples = 7;
        int hits = 0;
        int y = clamp(Math.round(top + h * yRatio), 0, height - 1);
        for (int i = 0; i < samples; i++) {
            float xf = 0.18f + (0.64f * i / (samples - 1f));
            int x = clamp(Math.round(left + w * xf), 0, width - 1);
            if (hasBright(mask, width, height, x, y)) hits++;
        }
        return hits / (float) samples;
    }

    private static float verticalScore(boolean[] mask, int width, int height,
                                       int left, int top, int w, int h,
                                       float xRatio, float yCenter) {
        int samples = 7;
        int hits = 0;
        int x = clamp(Math.round(left + w * xRatio), 0, width - 1);
        for (int i = 0; i < samples; i++) {
            float yf = yCenter - 0.15f + (0.30f * i / (samples - 1f));
            int y = clamp(Math.round(top + h * yf), 0, height - 1);
            if (hasBright(mask, width, height, x, y)) hits++;
        }
        return hits / (float) samples;
    }

    private static boolean hasBright(boolean[] mask, int width, int height, int x, int y) {
        for (int dy = -1; dy <= 1; dy++) {
            int yy = y + dy;
            if (yy < 0 || yy >= height) continue;
            for (int dx = -1; dx <= 1; dx++) {
                int xx = x + dx;
                if (xx < 0 || xx >= width) continue;
                if (mask[yy * width + xx]) return true;
            }
        }
        return false;
    }

    private static int hamming(boolean[] lit, int digit) {
        String pattern;
        switch (digit) {
            case 0: pattern = "ABCDEF"; break;
            case 1: pattern = "BC"; break;
            case 2: pattern = "ABGED"; break;
            case 3: pattern = "ABGCD"; break;
            case 4: pattern = "FGBC"; break;
            case 5: pattern = "AFGCD"; break;
            case 6: pattern = "AFGECD"; break;
            case 7: pattern = "ABC"; break;
            case 8: pattern = "ABCDEFG"; break;
            default: pattern = "ABCDFG"; break;
        }
        int distance = 0;
        for (int i = 0; i < 7; i++) {
            char segment = "ABCDEFG".charAt(i);
            boolean expected = pattern.indexOf(segment) >= 0;
            if (lit[i] != expected) distance++;
        }
        return distance;
    }

    private static boolean[] dilate(boolean[] mask, int width, int height,
                                    int radiusY, int radiusX) {
        boolean[] vertical = new boolean[mask.length];
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                if (!mask[row + x]) continue;
                int from = Math.max(0, y - radiusY);
                int to = Math.min(height - 1, y + radiusY);
                for (int yy = from; yy <= to; yy++) {
                    vertical[yy * width + x] = true;
                }
            }
        }

        boolean[] out = new boolean[mask.length];
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                if (!vertical[row + x]) continue;
                int from = Math.max(0, x - radiusX);
                int to = Math.min(width - 1, x + radiusX);
                for (int xx = from; xx <= to; xx++) {
                    out[row + xx] = true;
                }
            }
        }
        return out;
    }

    private static List<Component> connectedComponents(boolean[] mask, int width, int height) {
        List<Component> components = new ArrayList<>();
        boolean[] visited = new boolean[mask.length];
        int[] queue = new int[mask.length];
        for (int start = 0; start < mask.length; start++) {
            if (!mask[start] || visited[start]) continue;
            int head = 0;
            int tail = 0;
            queue[tail++] = start;
            visited[start] = true;
            int minX = start % width;
            int maxX = minX;
            int minY = start / width;
            int maxY = minY;
            int pixels = 0;
            while (head < tail) {
                int index = queue[head++];
                pixels++;
                int x = index % width;
                int y = index / width;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;

                if (x > 0) {
                    int next = index - 1;
                    if (mask[next] && !visited[next]) {
                        visited[next] = true;
                        queue[tail++] = next;
                    }
                }
                if (x + 1 < width) {
                    int next = index + 1;
                    if (mask[next] && !visited[next]) {
                        visited[next] = true;
                        queue[tail++] = next;
                    }
                }
                if (y > 0) {
                    int next = index - width;
                    if (mask[next] && !visited[next]) {
                        visited[next] = true;
                        queue[tail++] = next;
                    }
                }
                if (y + 1 < height) {
                    int next = index + width;
                    if (mask[next] && !visited[next]) {
                        visited[next] = true;
                        queue[tail++] = next;
                    }
                }
            }
            if (pixels > 40) {
                components.add(new Component(minX, minY, maxX + 1, maxY + 1, pixels));
            }
        }
        return components;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
