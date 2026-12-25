package com.termux.view;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.termux.terminal.ImageAnimationInfo;
import com.termux.terminal.ImagePlacementInfo;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Reconcile decisions: version resets and finite-loop re-arm suppression. */
public class AnimationReconcileTest {

    private static ImageAnimationInfo info(long version, int loops, boolean running) {
        return new ImageAnimationInfo(7, version, 3, 0, loops, running, Arrays.asList(40, 40, 40));
    }

    private static ImagePlacementInfo placement(boolean virtual) {
        return new ImagePlacementInfo(7, 0, 0, 4, 2, 0, 0, 0, 0, 0, 0, 0, 0, virtual);
    }

    @Test
    public void versionChangeResetsTheClockState() {
        assertTrue(AnimationReconcile.resetOnVersionChange(1L, info(2L, 1, true)));
        assertFalse(AnimationReconcile.resetOnVersionChange(2L, info(2L, 1, true)));
        assertTrue(AnimationReconcile.resetOnVersionChange(null, info(2L, 1, true)));
    }

    @Test
    public void completedFiniteAnimationIsNotReArmed() {
        assertFalse(AnimationReconcile.canArm(info(1L, 2, true), 2, false));
        assertTrue(AnimationReconcile.canArm(info(1L, 2, true), 0, false));
        assertFalse(AnimationReconcile.canArm(info(1L, 2, true), 1, false));
    }

    @Test
    public void infiniteOrDefaultLoopsArmWhileRunning() {
        assertTrue(AnimationReconcile.canArm(info(1L, 1, true), 9, false));
        assertTrue(AnimationReconcile.canArm(info(1L, 0, true), 9, false));
        assertFalse(AnimationReconcile.canArm(info(1L, 1, false), 0, false));
        assertFalse(AnimationReconcile.canArm(info(1L, 1, true), 0, true));
    }

    @Test
    public void missingOrVirtualPlacementsNeedFullImageInvalidation() {
        assertTrue(TerminalAnimator.needsFullImageInvalidation(Collections.emptyList()));
        assertTrue(TerminalAnimator.needsFullImageInvalidation(
                Collections.singletonList(placement(true))));
        assertFalse(TerminalAnimator.needsFullImageInvalidation(
                Collections.singletonList(placement(false))));
        assertTrue(TerminalAnimator.needsFullImageInvalidation(
                Arrays.asList(placement(false), placement(true))));
    }
}
