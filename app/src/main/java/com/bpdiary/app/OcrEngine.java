package com.bpdiary.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * On-device OCR with a conservative second pass over the detected text region.
 * A full-frame result is kept when it is at least as good as the cropped pass.
 */
public final class OcrEngine {

    private final TextRecognizer recognizer =
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);

    public BpParser.Result recognize(Bitmap bitmap) throws Exception {
        SevenSegmentRecognizer.Result sevenSegment = SevenSegmentRecognizer.recognize(bitmap);
        if (sevenSegment != null
                && sevenSegment.confidence == BpParser.Confidence.HIGH) {
            return sevenSegment.toParserResult();
        }

        Text fullText = run(bitmap);
        BpParser.Result best = BpParser.parse(toLines(fullText));
        if (sevenSegment != null && better(sevenSegment.toParserResult(), best)) {
            best = sevenSegment.toParserResult();
        }
        if (best.isComplete() && best.confidence == BpParser.Confidence.HIGH) {
            return best;
        }

        Rect union = textBounds(fullText);
        if (union == null) return best;
        Bitmap crop = cropAndUpscale(bitmap, union);
        if (crop == null) return best;

        try {
            BpParser.Result cropped = BpParser.parse(toLines(run(crop)));
            if (better(cropped, best)) {
                best = withFallbackText(cropped, best.recognizedText);
            }

            if (!best.isComplete()) {
                Bitmap enhanced = enhance(crop);
                try {
                    BpParser.Result enhancedResult = BpParser.parse(toLines(run(enhanced)));
                    if (better(enhancedResult, best)) {
                        best = withFallbackText(enhancedResult, best.recognizedText);
                    }
                } finally {
                    if (enhanced != crop && !enhanced.isRecycled()) enhanced.recycle();
                }
            }
        } finally {
            if (crop != bitmap && !crop.isRecycled()) crop.recycle();
        }

        return best;
    }

    private Text run(Bitmap bitmap) throws Exception {
        InputImage image = InputImage.fromBitmap(bitmap, 0);
        return Tasks.await(recognizer.process(image), 25, TimeUnit.SECONDS);
    }

    private static BpParser.Result withFallbackText(BpParser.Result primary, String fallback) {
        String text = primary.recognizedText;
        if (fallback != null && !fallback.isEmpty() && !text.contains(fallback)) {
            text = text + "\n" + fallback;
        }
        return new BpParser.Result(primary.systolic, primary.diastolic, primary.pulse,
                primary.confidence, text);
    }

    private static boolean better(BpParser.Result candidate, BpParser.Result current) {
        int candidateScore = score(candidate);
        int currentScore = score(current);
        if (candidateScore != currentScore) return candidateScore > currentScore;
        return candidate.foundCount() > current.foundCount();
    }

    private static int score(BpParser.Result result) {
        return result.foundCount() * 100 + result.confidence.ordinal() * 10
                + (result.isComplete() ? 5 : 0);
    }

    private static Rect textBounds(Text text) {
        Rect union = null;
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect box = line.getBoundingBox();
                if (box == null) continue;
                if (union == null) {
                    union = new Rect(box);
                } else {
                    union.union(box);
                }
            }
        }
        return union;
    }

    private static Bitmap cropAndUpscale(Bitmap source, Rect textBounds) {
        int width = source.getWidth();
        int height = source.getHeight();
        int marginX = Math.max(24, Math.round(textBounds.width() * 0.10f));
        int marginY = Math.max(24, Math.round(textBounds.height() * 0.10f));
        int left = Math.max(0, textBounds.left - marginX);
        int top = Math.max(0, textBounds.top - marginY);
        int right = Math.min(width, textBounds.right + marginX);
        int bottom = Math.min(height, textBounds.bottom + marginY);
        int cropW = right - left;
        int cropH = bottom - top;

        if (cropW < 80 || cropH < 80) return null;
        if (cropW >= width * 0.96f && cropH >= height * 0.96f) return null;

        Bitmap crop = Bitmap.createBitmap(source, left, top, cropW, cropH);
        if (cropW >= 1000) return crop;

        float scale = Math.min(2.0f, 1200f / cropW);
        if (scale <= 1.05f) return crop;
        Bitmap scaled = Bitmap.createScaledBitmap(crop,
                Math.round(cropW * scale), Math.round(cropH * scale), true);
        if (scaled != crop) crop.recycle();
        return scaled;
    }

    private static Bitmap enhance(Bitmap source) {
        Bitmap out = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ColorMatrix matrix = new ColorMatrix();
        matrix.setSaturation(0f);
        ColorMatrix contrast = new ColorMatrix(new float[]{
                1.45f, 0, 0, 0, -38,
                0, 1.45f, 0, 0, -38,
                0, 0, 1.45f, 0, -38,
                0, 0, 0, 1, 0
        });
        matrix.postConcat(contrast);
        paint.setColorFilter(new ColorMatrixColorFilter(matrix));
        canvas.drawBitmap(source, 0, 0, paint);
        return out;
    }

    private static List<BpParser.Line> toLines(Text text) {
        List<BpParser.Line> out = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                List<BpParser.Word> words = new ArrayList<>();
                for (Text.Element element : line.getElements()) {
                    words.add(new BpParser.Word(element.getText(), toBox(element.getBoundingBox())));
                }
                out.add(new BpParser.Line(line.getText(), toBox(line.getBoundingBox()), words));
            }
        }
        return out;
    }

    private static BpParser.Box toBox(Rect rect) {
        if (rect == null) return new BpParser.Box(0, 0, 1, 1);
        return new BpParser.Box(rect.left, rect.top, rect.right, rect.bottom);
    }
}
