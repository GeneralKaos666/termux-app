package com.termux.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.termux.terminal.ImageAnimationInfo;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Pure frame/loop policy for kitty animation. */
public class KittyAnimationClockTest {

    private static ImageAnimationInfo info(int frames, int current, int loops, boolean running) {
        List<Integer> gaps = new ArrayList<>();
        for (int i = 0; i < frames; i++) gaps.add(40);
        return new ImageAnimationInfo(7, 1L, frames, current, loops, running, gaps);
    }

    @Test
    public void startUsesTheCurrentFrameAndGap() {
        KittyAnimationClock.Step step = KittyAnimationClock.start(info(3, 1, 0, true));
        assertEquals(1, step.frameIndex);
        assertEquals(40L, step.delayMs);
        assertEquals(0, step.loopsCompleted);
        assertFalse(step.stop);
    }

    @Test
    public void advanceStepsAndWraps() {
        KittyAnimationClock.Step toLast = KittyAnimationClock.advance(info(3, 0, 0, true), 1, 0);
        assertEquals(2, toLast.frameIndex);
        assertFalse(toLast.stop);

        KittyAnimationClock.Step wrapped = KittyAnimationClock.advance(info(3, 0, 0, true), 2, 0);
        assertEquals(0, wrapped.frameIndex);
        assertEquals(1, wrapped.loopsCompleted);
        assertFalse(wrapped.stop);
    }

    @Test
    public void finiteLoopStopsOnTheLastFrame() {
        ImageAnimationInfo finite = info(3, 0, 3, true);
        KittyAnimationClock.Step step = KittyAnimationClock.advance(finite, 2, 1);
        assertTrue(step.stop);
        assertEquals("the last frame stays visible", 2, step.frameIndex);
        assertEquals(2, step.loopsCompleted);
    }

    @Test
    public void loopCountOneIsInfinite() {
        KittyAnimationClock.Step step = KittyAnimationClock.advance(info(3, 0, 1, true), 2, 5);
        assertEquals(0, step.frameIndex);
        assertFalse(step.stop);
    }

    @Test
    public void loopCountZeroNeverStops() {
        KittyAnimationClock.Step step = KittyAnimationClock.advance(info(3, 0, 0, true), 2, 9);
        assertFalse(step.stop);
    }

    @Test
    public void stoppedImageDoesNotAdvance() {
        KittyAnimationClock.Step step = KittyAnimationClock.advance(info(3, 1, 0, false), 1, 0);
        assertTrue(step.stop);
        assertEquals(1, step.frameIndex);
    }

    @Test
    public void nextFrameUsesItsOwnGap() {
        ImageAnimationInfo varying = new ImageAnimationInfo(7, 1L, 3, 0, 0, true,
                Arrays.asList(10, 100, 250));
        assertEquals(100L, KittyAnimationClock.advance(varying, 0, 0).delayMs);
        assertEquals(250L, KittyAnimationClock.advance(varying, 1, 0).delayMs);
    }

    @Test
    public void tinyGapsAreClamped() {
        ImageAnimationInfo fast = new ImageAnimationInfo(7, 1L, 2, 0, 0, true, Arrays.asList(1, 1));
        assertEquals(16L, KittyAnimationClock.start(fast).delayMs);
    }
}
