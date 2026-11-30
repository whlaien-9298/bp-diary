package com.bpdiary.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;

public final class UiUtils {

    public interface ReadingActions {
        void onEdit(Reading reading);

        void onDelete(Reading reading);
    }

    private UiUtils() {
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static int color(Context context, int res) {
        return ContextCompat.getColor(context, res);
    }

    public static String bp(int systolic, int diastolic) {
        return systolic + "/" + diastolic;
    }

    public static void styleCategoryChip(TextView view, BpCategory category, boolean onDark) {
        view.setText(category.labelRes);
        GradientDrawable background = new GradientDrawable();
        background.setCornerRadius(dp(view.getContext(), 50));
        if (onDark) {
            background.setColor(0x2BFFFFFF);
            view.setTextColor(Color.WHITE);
        } else {
            int container = color(view.getContext(), category.containerRes);
            background.setColor(container);
            view.setTextColor(color(view.getContext(), category.colorRes));
        }
        view.setBackground(background);
    }

    public static void showAbout(Activity activity) {
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.about_title)
                .setMessage(activity.getString(R.string.about_text) + "\n\n"
                        + activity.getString(R.string.about_author, AppInfo.AUTHOR))
                .setPositiveButton(R.string.got_it, null)
                .show();
    }

    public static void showMeasurementGuide(Activity activity) {
        TextView text = new TextView(activity);
        text.setText(R.string.guide_content);
        text.setTextSize(13);
        text.setTextColor(color(activity, R.color.ink));
        text.setLineSpacing(dp(activity, 3), 1f);
        int padding = dp(activity, 20);
        text.setPadding(padding, padding, padding, padding);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(text);

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.guide_title)
                .setView(scroll)
                .setPositiveButton(R.string.got_it, null)
                .show();
    }

    public static void showStandardDialog(Activity activity, Runnable onChange) {
        BpStandard current = AppPreferences.getStandard(activity);
        View content = LayoutInflater.from(activity).inflate(R.layout.dialog_standard, null);
        RadioGroup group = content.findViewById(R.id.standardGroup);
        MaterialRadioButton home = content.findViewById(R.id.standardHome);
        MaterialRadioButton clinic = content.findViewById(R.id.standardClinic);
        home.setChecked(current == BpStandard.HOME);
        clinic.setChecked(current == BpStandard.CLINIC);

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.standard_title)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save_choice, (dialog, which) -> {
                    BpStandard selected = group.getCheckedRadioButtonId() == R.id.standardClinic
                            ? BpStandard.CLINIC : BpStandard.HOME;
                    if (selected != current) {
                        AppPreferences.setStandard(activity, selected);
                        if (onChange != null) onChange.run();
                    }
                })
                .show();
    }

    public static void showPhotoSourceSheet(Activity activity, Runnable camera, Runnable gallery) {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View view = LayoutInflater.from(activity).inflate(R.layout.sheet_photo_source, null);
        view.findViewById(R.id.optionCamera).setOnClickListener(v -> {
            dialog.dismiss();
            camera.run();
        });
        view.findViewById(R.id.optionGallery).setOnClickListener(v -> {
            dialog.dismiss();
            gallery.run();
        });
        dialog.setContentView(view);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.show();
    }

    public static void showReadingSheet(Activity activity, Reading reading, ReadingActions actions) {
        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        View view = LayoutInflater.from(activity).inflate(R.layout.sheet_reading_detail, null);

        ((TextView) view.findViewById(R.id.sheetDate))
                .setText(Formats.relativeDateTime(activity, reading.measuredAt));
        ((TextView) view.findViewById(R.id.sheetSys)).setText(String.valueOf(reading.systolic));
        ((TextView) view.findViewById(R.id.sheetDia)).setText(String.valueOf(reading.diastolic));
        ((TextView) view.findViewById(R.id.sheetPulse)).setText(
                activity.getString(R.string.pulse_short) + " " + reading.pulse
                        + " " + activity.getString(R.string.unit_bpm));

        TextView category = view.findViewById(R.id.sheetCategory);
        styleCategoryChip(category, reading.category(AppPreferences.getStandard(activity)), false);

        TextView note = view.findViewById(R.id.sheetNote);
        TextView noteLabel = view.findViewById(R.id.sheetNoteLabel);
        if (reading.note.isEmpty()) {
            note.setVisibility(View.GONE);
            noteLabel.setVisibility(View.GONE);
        } else {
            note.setText(reading.note);
            note.setVisibility(View.VISIBLE);
            noteLabel.setVisibility(View.VISIBLE);
        }

        view.findViewById(R.id.sheetClose).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.sheetEdit).setOnClickListener(v -> {
            dialog.dismiss();
            actions.onEdit(reading);
        });
        view.findViewById(R.id.sheetDelete).setOnClickListener(v -> {
            dialog.dismiss();
            actions.onDelete(reading);
        });

        dialog.setContentView(view);
        dialog.getBehavior().setSkipCollapsed(true);
        dialog.show();
    }

    public static void toast(Context context, int messageRes) {
        Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show();
    }

    public static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }
}
