package com.bpdiary.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;

/**
 * A short, soft "ding" played only after a complete OCR result.
 *
 * @author laien
 */
public final class SuccessSound {

    private static SoundPool pool;
    private static int soundId;

    private SuccessSound() {
    }

    /** Load the tiny WAV early so the first successful OCR is not silent. */
    public static synchronized void preload(Context context) {
        if (pool != null) return;
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder()
                .setMaxStreams(1)
                .setAudioAttributes(attributes)
                .build();
        soundId = pool.load(context.getApplicationContext(), R.raw.ding, 1);
    }

    public static synchronized void play(Context context) {
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio != null) {
            if (audio.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
            if (audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0) return;
        }
        if (pool == null) preload(context);
        if (pool != null && soundId != 0) {
            pool.play(soundId, 1f, 1f, 1, 0, 1f);
        }
    }
}
