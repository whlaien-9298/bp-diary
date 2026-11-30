package com.bpdiary.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RunWith(AndroidJUnit4.class)
public class BackupManagerTest {

    @Test
    public void backupAndRestore_roundTripsRecordsAndImages() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        ReadingRepository repository = new ReadingRepository(context);
        List<Reading> source = new ArrayList<>();
        String imagePath = null;
        long id1 = -1;
        long id2 = -1;

        try {
            File dir = new File(context.getFilesDir(), "readings");
            assertTrue(dir.isDirectory() || dir.mkdirs());
            File image = new File(dir, "backup_test_" + UUID.randomUUID() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(image)) {
                out.write(new byte[]{1, 2, 3, 4, 5, 6, 7, 8});
            }
            imagePath = image.getAbsolutePath();

            long base = System.currentTimeMillis() - 3_600_000;
            Reading first = new Reading(0, 128, 82, 71, base,
                    "备份测试，晨起", imagePath, base);
            Reading second = new Reading(0, 136, 86, 74, base + 60_000,
                    "备份测试，服药后", null, base + 60_000);
            id1 = repository.insert(first);
            id2 = repository.insert(second);
            source.add(new Reading(id1, first.systolic, first.diastolic, first.pulse,
                    first.measuredAt, first.note, imagePath, first.createdAt));
            source.add(new Reading(id2, second.systolic, second.diastolic, second.pulse,
                    second.measuredAt, second.note, null, second.createdAt));

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            BackupManager.Result backup = BackupManager.backup(context, bytes, source);
            assertEquals(2, backup.records);
            assertEquals(1, backup.images);
            assertTrue(bytes.size() > 0);

            repository.delete(id1);
            repository.delete(id2);
            ImageStore.deleteQuietly(imagePath);

            BackupManager.Result restored = BackupManager.restore(
                    context, new ByteArrayInputStream(bytes.toByteArray()));
            assertEquals(2, restored.records);
            assertEquals(0, restored.skipped);

            List<Reading> all = repository.getAll();
            Reading restoredImageReading = null;
            int found = 0;
            for (Reading reading : all) {
                if (reading.measuredAt == first.measuredAt
                        && reading.systolic == first.systolic
                        && reading.diastolic == first.diastolic) {
                    found++;
                    restoredImageReading = reading;
                }
                if (reading.measuredAt == second.measuredAt
                        && reading.systolic == second.systolic
                        && reading.diastolic == second.diastolic) {
                    found++;
                }
            }
            assertEquals(2, found);
            assertNotNull(restoredImageReading);
            assertTrue(restoredImageReading.hasImage());
            assertTrue(new File(restoredImageReading.imagePath).isFile());

            BackupManager.Result duplicate = BackupManager.restore(
                    context, new ByteArrayInputStream(bytes.toByteArray()));
            assertEquals(0, duplicate.records);
            assertEquals(2, duplicate.skipped);

            for (Reading reading : all) {
                if (reading.measuredAt == first.measuredAt || reading.measuredAt == second.measuredAt) {
                    repository.delete(reading.id);
                    ImageStore.deleteQuietly(reading.imagePath);
                }
            }
        } finally {
            if (id1 > 0) repository.delete(id1);
            if (id2 > 0) repository.delete(id2);
            ImageStore.deleteQuietly(imagePath);
            repository.close();
        }
    }
}
