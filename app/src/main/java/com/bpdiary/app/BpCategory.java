package com.bpdiary.app;

import androidx.annotation.ColorRes;
import androidx.annotation.StringRes;

/**
 * Blood pressure category hints. Home and clinic measurements use different
 * thresholds, so the caller must choose the matching reference standard.
 * These labels are wellness guidance, not a diagnosis.
 */
public enum BpCategory {
    LOW(R.string.category_low, R.color.diastolic, R.color.primary_container),
    NORMAL(R.string.category_normal, R.color.success, R.color.success_container),
    ELEVATED(R.string.category_elevated, R.color.warning, R.color.warning_container),
    HIGH(R.string.category_high, R.color.accent, R.color.accent_container),
    VERY_HIGH(R.string.category_very_high, R.color.danger, R.color.danger_container),
    HIGH_1(R.string.category_high_1, R.color.accent, R.color.accent_container),
    HIGH_2(R.string.category_high_2, R.color.danger, R.color.danger_container),
    HIGH_3(R.string.category_high_3, R.color.danger, R.color.danger_container);

    @StringRes
    public final int labelRes;
    @ColorRes
    public final int colorRes;
    @ColorRes
    public final int containerRes;

    BpCategory(@StringRes int labelRes, @ColorRes int colorRes, @ColorRes int containerRes) {
        this.labelRes = labelRes;
        this.colorRes = colorRes;
        this.containerRes = containerRes;
    }

    public boolean isHigh() {
        return this == HIGH || this == VERY_HIGH
                || this == HIGH_1 || this == HIGH_2 || this == HIGH_3;
    }

    public boolean isAboveNormal() {
        return this == ELEVATED || isHigh();
    }

    public static BpCategory of(int systolic, int diastolic) {
        return of(systolic, diastolic, BpStandard.HOME);
    }

    public static BpCategory of(int systolic, int diastolic, BpStandard standard) {
        if (systolic < 90 || diastolic < 60) {
            return LOW;
        }

        if (standard == BpStandard.HOME) {
            if (systolic >= 160 || diastolic >= 100) return VERY_HIGH;
            if (systolic >= 135 || diastolic >= 85) return HIGH;
            if (systolic >= 130 || diastolic >= 80) return ELEVATED;
            return NORMAL;
        }

        if (systolic >= 180 || diastolic >= 110) return HIGH_3;
        if (systolic >= 160 || diastolic >= 100) return HIGH_2;
        if (systolic >= 140 || diastolic >= 90) return HIGH_1;
        if (systolic >= 120 || diastolic >= 80) return ELEVATED;
        return NORMAL;
    }
}
