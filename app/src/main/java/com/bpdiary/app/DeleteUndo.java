package com.bpdiary.app;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import com.google.android.material.snackbar.Snackbar;

/** Deletes the row immediately but keeps the photo alive for a short undo window. */
public final class DeleteUndo {

    private DeleteUndo() {
    }

    public static void show(Activity activity, View anchor, ReadingRepository repository,
                            Reading reading, Runnable refresh) {
        repository.delete(reading.id);
        refresh.run();

        Snackbar snackbar = Snackbar.make(anchor, R.string.deleted, Snackbar.LENGTH_INDEFINITE);
        final boolean[] undone = {false};
        snackbar.setAction(R.string.undo, v -> {
            undone[0] = true;
            long id = repository.insert(new Reading(0, reading.systolic, reading.diastolic,
                    reading.pulse, reading.measuredAt, reading.note, reading.imagePath,
                    reading.createdAt));
            refresh.run();
            if (id > 0) {
                UiUtils.toast(activity, R.string.restored);
            } else {
                UiUtils.toast(activity, R.string.save_failed);
            }
        });
        snackbar.addCallback(new Snackbar.Callback() {
            @Override
            public void onDismissed(Snackbar transientBottomBar, int event) {
                if (!undone[0]) {
                    ImageStore.deleteQuietly(reading.imagePath);
                }
            }
        });
        snackbar.show();
        new Handler(Looper.getMainLooper()).postDelayed(snackbar::dismiss, 15000);
    }
}
