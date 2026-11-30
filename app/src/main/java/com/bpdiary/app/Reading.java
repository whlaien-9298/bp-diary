package com.bpdiary.app;

import java.util.Objects;

public final class Reading {
    public final long id;
    public final int systolic;
    public final int diastolic;
    public final int pulse;
    public final long measuredAt;
    public final String note;
    public final String imagePath;
    public final long createdAt;

    public Reading(long id, int systolic, int diastolic, int pulse, long measuredAt,
                   String note, String imagePath, long createdAt) {
        this.id = id;
        this.systolic = systolic;
        this.diastolic = diastolic;
        this.pulse = pulse;
        this.measuredAt = measuredAt;
        this.note = note == null ? "" : note;
        this.imagePath = imagePath;
        this.createdAt = createdAt;
    }

    public BpCategory category() {
        return BpCategory.of(systolic, diastolic, BpStandard.HOME);
    }

    public BpCategory category(BpStandard standard) {
        return BpCategory.of(systolic, diastolic, standard);
    }

    public boolean hasImage() {
        return imagePath != null && !imagePath.isEmpty();
    }

    public Reading withId(long newId) {
        return new Reading(newId, systolic, diastolic, pulse, measuredAt, note, imagePath, createdAt);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Reading)) return false;
        Reading reading = (Reading) o;
        return id == reading.id;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
