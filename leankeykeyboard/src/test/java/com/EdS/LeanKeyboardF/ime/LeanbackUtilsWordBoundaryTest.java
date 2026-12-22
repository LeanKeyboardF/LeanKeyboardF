package com.EdS.LeanKeyboardF.ime;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LeanbackUtilsWordBoundaryTest {
    @Test
    public void recognizesJapaneseWordSeparators() {
        assertTrue(LeanbackUtils.isWordBoundary('、'));
        assertTrue(LeanbackUtils.isWordBoundary('。'));
        assertTrue(LeanbackUtils.isWordBoundary('！'));
        assertTrue(LeanbackUtils.isWordBoundary('「'));
        assertFalse(LeanbackUtils.isWordBoundary('猫'));
    }
}
