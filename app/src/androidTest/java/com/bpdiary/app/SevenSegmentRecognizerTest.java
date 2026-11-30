package com.bpdiary.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.InputStream;

@RunWith(AndroidJUnit4.class)
public class SevenSegmentRecognizerTest {

    @Test
    public void realMonitorPhoto_decodesLargeSevenSegmentDigits() throws Exception {
        Context testContext = InstrumentationRegistry.getInstrumentation().getContext();
        try (InputStream in = testContext.getAssets().open("real-monitor.jpg")) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            assertNotNull(bitmap);
            SevenSegmentRecognizer.Result result = SevenSegmentRecognizer.recognize(bitmap);
            assertNotNull(result);
            assertEquals(136, result.systolic);
            assertEquals(85, result.diastolic);
            assertEquals(82, result.pulse);
            assertEquals(BpParser.Confidence.HIGH, result.confidence);
            bitmap.recycle();
        }
    }
}
