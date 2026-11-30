package com.bpdiary.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BpCategoryTest {

    @Test
    public void homeStandard_usesHomeThresholds() {
        assertEquals(BpCategory.NORMAL, BpCategory.of(125, 78, BpStandard.HOME));
        assertEquals(BpCategory.ELEVATED, BpCategory.of(132, 82, BpStandard.HOME));
        assertEquals(BpCategory.HIGH, BpCategory.of(135, 85, BpStandard.HOME));
        assertEquals(BpCategory.VERY_HIGH, BpCategory.of(160, 100, BpStandard.HOME));
    }

    @Test
    public void clinicStandard_usesClinicThresholdsAndGrades() {
        assertEquals(BpCategory.ELEVATED, BpCategory.of(135, 85, BpStandard.CLINIC));
        assertEquals(BpCategory.HIGH_1, BpCategory.of(140, 90, BpStandard.CLINIC));
        assertEquals(BpCategory.HIGH_2, BpCategory.of(160, 100, BpStandard.CLINIC));
        assertEquals(BpCategory.HIGH_3, BpCategory.of(180, 110, BpStandard.CLINIC));
    }

    @Test
    public void lowReading_winsOverHighThresholdBranches() {
        assertEquals(BpCategory.LOW, BpCategory.of(88, 55, BpStandard.HOME));
        assertEquals(BpCategory.LOW, BpCategory.of(88, 55, BpStandard.CLINIC));
    }

    @Test
    public void aboveNormal_includesHighNormalAndHypertension() {
        assertTrue(BpCategory.ELEVATED.isAboveNormal());
        assertTrue(BpCategory.HIGH.isAboveNormal());
        assertTrue(BpCategory.HIGH_1.isAboveNormal());
        assertFalse(BpCategory.NORMAL.isAboveNormal());
        assertFalse(BpCategory.LOW.isAboveNormal());
        assertTrue(BpCategory.HIGH.isHigh());
    }
}
