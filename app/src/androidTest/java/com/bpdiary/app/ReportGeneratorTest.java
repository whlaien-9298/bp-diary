package com.bpdiary.app;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class ReportGeneratorTest {

    @Test
    public void report_startsWithPdfHeader() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        List<Reading> readings = new ArrayList<>();
        long now = System.currentTimeMillis();
        readings.add(new Reading(1, 136, 85, 82, now - 86_400_000L,
                "晨起，服药前", null, now));
        readings.add(new Reading(2, 128, 80, 74, now,
                "睡前", null, now));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ReportGenerator.write(context, out, readings, BpStandard.HOME, "近 30 天");
        byte[] bytes = out.toByteArray();
        assertTrue(bytes.length > 1000);
        String header = new String(bytes, 0, 5, java.nio.charset.StandardCharsets.US_ASCII);
        assertTrue(header.startsWith("%PDF-"));

        File pdf = new File(context.getCacheDir(), "report-test.pdf");
        try (FileOutputStream file = new FileOutputStream(pdf)) {
            file.write(bytes);
        }
        try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(
                pdf, ParcelFileDescriptor.MODE_READ_ONLY);
             PdfRenderer renderer = new PdfRenderer(descriptor)) {
            Bitmap bitmap = Bitmap.createBitmap(595, 842, Bitmap.Config.ARGB_8888);
            PdfRenderer.Page page = renderer.openPage(0);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            page.close();
            try (FileOutputStream image = new FileOutputStream(
                    new File(context.getCacheDir(), "report-page.png"))) {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, image);
            }
            bitmap.recycle();
        }
    }
}
