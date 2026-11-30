package com.bpdiary.app;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java parser that turns OCR words into blood-pressure readings.
 *
 * It first trusts explicit labels (SYS / DIA / PUL, Chinese equivalents), then
 * common "120/80" pairs, and finally a conservative geometric fallback. Keeping
 * this class free of Android dependencies makes the heuristics unit-testable.
 */
public final class BpParser {

    public enum Confidence {NONE, LOW, MEDIUM, HIGH}

    public static final class Box {
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        public Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public int width() {
            return Math.max(1, right - left);
        }

        public int height() {
            return Math.max(1, bottom - top);
        }

        public int centerX() {
            return (left + right) / 2;
        }

        public int centerY() {
            return (top + bottom) / 2;
        }

        public static int horizontalGap(Box a, Box b) {
            if (a.right < b.left) return b.left - a.right;
            if (b.right < a.left) return a.left - b.right;
            return 0;
        }

        public static int verticalGap(Box a, Box b) {
            if (a.bottom < b.top) return b.top - a.bottom;
            if (b.bottom < a.top) return a.top - b.bottom;
            return 0;
        }
    }

    public static final class Word {
        public final String text;
        public final Box box;

        public Word(String text, Box box) {
            this.text = text == null ? "" : text;
            this.box = box;
        }
    }

    public static final class Line {
        public final String text;
        public final Box box;
        public final List<Word> words;

        public Line(String text, Box box, List<Word> words) {
            this.text = text == null ? "" : text;
            this.box = box;
            this.words = words == null ? new ArrayList<>() : words;
        }
    }

    public static final class Result {
        public final Integer systolic;
        public final Integer diastolic;
        public final Integer pulse;
        public final Confidence confidence;
        public final String recognizedText;

        Result(Integer systolic, Integer diastolic, Integer pulse,
               Confidence confidence, String recognizedText) {
            this.systolic = systolic;
            this.diastolic = diastolic;
            this.pulse = pulse;
            this.confidence = confidence;
            this.recognizedText = recognizedText;
        }

        public int foundCount() {
            int n = 0;
            if (systolic != null) n++;
            if (diastolic != null) n++;
            if (pulse != null) n++;
            return n;
        }

        public boolean isComplete() {
            return systolic != null && diastolic != null && pulse != null;
        }
    }

    private enum Field {SYS, DIA, PULSE}

    private static final class Hit {
        final Field field;
        final int start;
        final int end;
        final Box box;
        final int lineIndex;

        Hit(Field field, int start, int end, Box box, int lineIndex) {
            this.field = field;
            this.start = start;
            this.end = end;
            this.box = box;
            this.lineIndex = lineIndex;
        }
    }

    private static final class Num {
        final int value;
        final Box box;
        final int lineIndex;
        boolean used;

        Num(int value, Box box, int lineIndex) {
            this.value = value;
            this.box = box;
            this.lineIndex = lineIndex;
        }
    }

    private static final Pattern LABEL_PATTERN = Pattern.compile(
            "(SYSTOLIC|SYS|DIASTOLIC|DIA|PULSE|PUL|BPM|HR|收缩压|高压|舒张压|低压|心率|脉搏|心跳)",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(?<!\\d)(\\d{2,3})(?!\\d)");
    private static final Pattern PAIR_PATTERN = Pattern.compile(
            "(?<!\\d)(\\d{2,3})\\s*[/／|]\\s*(\\d{2,3})(?!\\d)");
    private static final Pattern DATE_TIME_PATTERN = Pattern.compile(
            "(?<!\\d)((?:19|20)\\d{2})\\s*[年./-]\\s*(\\d{1,2})\\s*[月./-]\\s*(\\d{1,2})\\s*日?"
                    + "\\s*[T\\s]?\\s*(\\d{1,2})\\s*[:：]\\s*(\\d{2})(?!\\d)");
    private static final Pattern DATE_MARKER = Pattern.compile(
            "\\d{4}\\s*[年./-]\\s*\\d{1,2}\\s*[月./-]\\s*\\d{1,2}");

    private BpParser() {
    }

    public static Result parse(List<Line> lines) {
        if (lines == null || lines.isEmpty()) {
            return new Result(null, null, null, Confidence.NONE, "");
        }

        StringBuilder allText = new StringBuilder();
        List<Num> numbers = new ArrayList<>();
        List<Hit> hits = new ArrayList<>();

        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            String normalized = normalise(line.text);
            if (allText.length() > 0) allText.append('\n');
            allText.append(normalized);

            for (Word word : line.words) {
                for (int value : numbersIn(word.text)) {
                    numbers.add(new Num(value, word.box, i));
                }
            }
            if (line.words.isEmpty()) {
                for (int value : numbersIn(normalized)) {
                    numbers.add(new Num(value, line.box, i));
                }
            }

            Matcher lm = LABEL_PATTERN.matcher(normalized);
            while (lm.find()) {
                Field field = fieldFor(lm.group(1));
                Box labelBox = labelBox(line, lm.group(1));
                hits.add(new Hit(field, lm.start(), lm.end(), labelBox, i));
            }
        }

        Integer sys = null;
        Integer dia = null;
        Integer pulse = null;
        boolean sysLabeled = false;
        boolean diaLabeled = false;
        boolean pulseLabeled = false;

        // 1. Label and value on the same OCR line.
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            String normalized = normalise(line.text);
            List<Hit> lineHits = new ArrayList<>();
            for (Hit hit : hits) {
                if (hit.lineIndex == i) lineHits.add(hit);
            }
            if (lineHits.isEmpty()) continue;

            for (Hit hit : lineHits) {
                int nextLabelStart = normalized.length();
                for (Hit other : lineHits) {
                    if (other.start > hit.start) {
                        nextLabelStart = Math.min(nextLabelStart, other.start);
                    }
                }
                Integer value = valueInRange(normalized, hit.end, nextLabelStart, hit.field);
                if (value == null) {
                    value = valueInRange(normalized, 0, hit.start, hit.field);
                }
                if (value == null) continue;

                if (hit.field == Field.SYS && sys == null) {
                    sys = value;
                    sysLabeled = true;
                    takeNumber(numbers, value, i);
                } else if (hit.field == Field.DIA && dia == null) {
                    dia = value;
                    diaLabeled = true;
                    takeNumber(numbers, value, i);
                } else if (hit.field == Field.PULSE && pulse == null) {
                    pulse = value;
                    pulseLabeled = true;
                    takeNumber(numbers, value, i);
                }
            }
        }

        // 2. A nearby number for a label that was on its own OCR line.
        for (Hit hit : hits) {
            if (get(hit.field, sys, dia, pulse) != null) continue;
            Num best = null;
            int bestScore = Integer.MAX_VALUE;
            int h = hit.box.height();
            for (Num n : numbers) {
                if (n.used || !inRange(n.value, hit.field)) continue;
                int dy = Box.verticalGap(hit.box, n.box);
                int dx = Box.horizontalGap(hit.box, n.box);
                if (dy > h * 2.5f || dx > h * 7f) continue;
                int score = dy * 2 + dx + (n.box.centerY() < hit.box.centerY() ? h * 4 : 0);
                if (score < bestScore) {
                    bestScore = score;
                    best = n;
                }
            }
            if (best != null) {
                best.used = true;
                if (hit.field == Field.SYS) {
                    sys = best.value;
                    sysLabeled = true;
                } else if (hit.field == Field.DIA) {
                    dia = best.value;
                    diaLabeled = true;
                } else {
                    pulse = best.value;
                    pulseLabeled = true;
                }
            }
        }

        // 3. A conventional "120/80" pair.
        String pairText = DATE_MARKER.matcher(normalise(allText.toString())).replaceAll(" ");
        Matcher pm = PAIR_PATTERN.matcher(pairText);
        while (pm.find()) {
            int a = parseInt(pm.group(1));
            int b = parseInt(pm.group(2));
            if (inRange(a, Field.SYS) && inRange(b, Field.DIA) && a > b) {
                if (sys == null && dia == null) {
                    sys = a;
                    dia = b;
                    takeNumber(numbers, a, -1);
                    takeNumber(numbers, b, -1);
                    break;
                } else if (sys == null && dia != null && a > dia) {
                    sys = a;
                    takeNumber(numbers, a, -1);
                } else if (dia == null && sys != null && b < sys) {
                    dia = b;
                    takeNumber(numbers, b, -1);
                }
            }
        }

        // 4. Conservative geometric fallback. Only here do we use unlabelled numbers.
        List<Num> available = new ArrayList<>();
        for (Num n : numbers) {
            if (!n.used) available.add(n);
        }
        available.sort(Comparator
                .comparingInt((Num n) -> n.box.top)
                .thenComparingInt(n -> n.box.left));

        if (sys == null && dia == null && available.size() >= 2) {
            if (available.size() >= 3) {
                Num top = available.get(0);
                Num middle = available.get(1);
                if (inRange(top.value, Field.SYS) && inRange(middle.value, Field.DIA)
                        && top.value > middle.value) {
                    sys = top.value;
                    dia = middle.value;
                    top.used = true;
                    middle.used = true;
                }
            }
            if (sys == null) {
                Num highest = null;
                Num lowest = null;
                for (Num n : available) {
                    if (!inRange(n.value, Field.SYS)) continue;
                    if (highest == null || n.value > highest.value) highest = n;
                }
                for (Num n : available) {
                    if (n == highest || !inRange(n.value, Field.DIA)) continue;
                    if (lowest == null || n.value < lowest.value) lowest = n;
                }
                if (highest != null && lowest != null && highest.value > lowest.value) {
                    sys = highest.value;
                    dia = lowest.value;
                    highest.used = true;
                    lowest.used = true;
                }
            }
        }

        if (sys != null && dia == null) {
            Num best = null;
            float target = sys * 0.66f;
            for (Num n : available) {
                if (n.used || !inRange(n.value, Field.DIA) || n.value >= sys) continue;
                if (best == null || Math.abs(n.value - target) < Math.abs(best.value - target)) {
                    best = n;
                }
            }
            if (best != null) {
                dia = best.value;
                best.used = true;
            }
        }

        if (dia != null && sys == null) {
            Num best = null;
            float target = dia * 1.5f;
            for (Num n : available) {
                if (n.used || !inRange(n.value, Field.SYS) || n.value <= dia) continue;
                if (best == null || Math.abs(n.value - target) < Math.abs(best.value - target)) {
                    best = n;
                }
            }
            if (best != null) {
                sys = best.value;
                best.used = true;
            }
        }

        if (pulse == null) {
            Num best = null;
            for (Num n : available) {
                if (n.used || !inRange(n.value, Field.PULSE)) continue;
                if (n.value == (sys == null ? -1 : sys) || n.value == (dia == null ? -1 : dia)) {
                    continue;
                }
                if (best == null || Math.abs(n.value - 72) < Math.abs(best.value - 72)) {
                    best = n;
                }
            }
            if (best != null) {
                pulse = best.value;
                best.used = true;
            }
        }

        if (sys != null && dia != null && sys <= dia && !sysLabeled && !diaLabeled) {
            int temp = sys;
            sys = dia;
            dia = temp;
        }

        if (sys != null && !inRange(sys, Field.SYS)) sys = null;
        if (dia != null && !inRange(dia, Field.DIA)) dia = null;
        if (pulse != null && !inRange(pulse, Field.PULSE)) pulse = null;

        int found = (sys == null ? 0 : 1) + (dia == null ? 0 : 1) + (pulse == null ? 0 : 1);
        Confidence confidence;
        if (found < 3) {
            confidence = found == 0 ? Confidence.NONE : Confidence.LOW;
        } else if (sysLabeled && diaLabeled && (pulseLabeled || hasPair(pairText))) {
            confidence = Confidence.HIGH;
        } else {
            confidence = Confidence.MEDIUM;
        }

        return new Result(sys, dia, pulse, confidence,
                allText.length() > 4000 ? allText.substring(0, 4000) : allText.toString());
    }

    /**
     * Parses a full date and time printed on a monitor, e.g. 2026-11-10 08:30.
     * Returns null rather than guessing when the date is incomplete.
     */
    public static LocalDateTime parseDateTime(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        Matcher m = DATE_TIME_PATTERN.matcher(normalise(raw));
        if (!m.find()) return null;
        try {
            int year = parseInt(m.group(1));
            int month = parseInt(m.group(2));
            int day = parseInt(m.group(3));
            int hour = parseInt(m.group(4));
            int minute = parseInt(m.group(5));
            if (year < 2000 || year > 2099 || hour > 23 || minute > 59) return null;
            LocalDate date = LocalDate.of(year, month, day);
            return date.atTime(hour, minute);
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
    }

    private static boolean hasPair(String text) {
        Matcher m = PAIR_PATTERN.matcher(text);
        while (m.find()) {
            int a = parseInt(m.group(1));
            int b = parseInt(m.group(2));
            if (inRange(a, Field.SYS) && inRange(b, Field.DIA) && a > b) return true;
        }
        return false;
    }

    private static Integer get(Field field, Integer sys, Integer dia, Integer pulse) {
        if (field == Field.SYS) return sys;
        if (field == Field.DIA) return dia;
        return pulse;
    }

    private static Integer valueInRange(String line, int from, int to, Field field) {
        if (from < 0) from = 0;
        if (to > line.length()) to = line.length();
        if (from >= to) return null;
        Matcher m = NUMBER_PATTERN.matcher(line.substring(from, to));
        while (m.find()) {
            int value = parseInt(m.group(1));
            if (inRange(value, field)) return value;
        }
        return null;
    }

    private static Box labelBox(Line line, String label) {
        String upper = normalise(label);
        for (Word w : line.words) {
            if (normalise(w.text).contains(upper)) return w.box;
        }
        return line.box;
    }

    private static Field fieldFor(String label) {
        String s = label.toUpperCase(Locale.ROOT);
        if (s.contains("SYS") || s.contains("收缩") || s.contains("高压")) return Field.SYS;
        if (s.contains("DIA") || s.contains("舒张") || s.contains("低压")) return Field.DIA;
        return Field.PULSE;
    }

    private static boolean inRange(int value, Field field) {
        switch (field) {
            case SYS:
                return value >= 60 && value <= 260;
            case DIA:
                return value >= 30 && value <= 180;
            case PULSE:
            default:
                return value >= 30 && value <= 220;
        }
    }

    private static void takeNumber(List<Num> numbers, int value, int lineIndex) {
        for (Num n : numbers) {
            if (!n.used && n.value == value && (lineIndex < 0 || n.lineIndex == lineIndex)) {
                n.used = true;
                return;
            }
        }
        for (Num n : numbers) {
            if (!n.used && n.value == value) {
                n.used = true;
                return;
            }
        }
    }

    private static List<Integer> numbersIn(String text) {
        List<Integer> values = new ArrayList<>();
        String normalized = normalise(text);
        Matcher m = NUMBER_PATTERN.matcher(normalized);
        while (m.find()) {
            values.add(parseInt(m.group(1)));
        }
        if (!values.isEmpty()) return values;

        String repaired = repairDigits(normalized);
        if (repaired.length() >= 2 && repaired.length() <= 3 && !repaired.equals(normalized)) {
            boolean allDigits = true;
            for (int i = 0; i < repaired.length(); i++) {
                if (!Character.isDigit(repaired.charAt(i))) {
                    allDigits = false;
                    break;
                }
            }
            if (allDigits) values.add(parseInt(repaired));
        }
        return values;
    }

    private static String repairDigits(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isDigit(c)) {
                out.append(c);
                continue;
            }
            switch (c) {
                case 'O':
                case 'o':
                case 'Q':
                case 'D':
                    out.append('0');
                    break;
                case 'I':
                case 'l':
                case '|':
                case '!':
                    out.append('1');
                    break;
                case 'Z':
                case 'z':
                    out.append('2');
                    break;
                case 'A':
                    out.append('4');
                    break;
                case 'S':
                case 's':
                    out.append('5');
                    break;
                case 'G':
                    out.append('6');
                    break;
                case 'T':
                    out.append('7');
                    break;
                case 'B':
                    out.append('8');
                    break;
                case 'g':
                case 'q':
                    out.append('9');
                    break;
                default:
                    // A real word (for example "Hello") must never become a number.
                    return text;
            }
        }
        return out.toString();
    }

    private static String normalise(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '０' && c <= '９') {
                out.append((char) ('0' + (c - '０')));
            } else if (c == '：') {
                out.append(':');
            } else if (c == '／') {
                out.append('/');
            } else if (c == '　') {
                out.append(' ');
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
