package com.termux.view;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/** Animation frame selection precedence. */
public class RenderFramesTest {

    @Test
    public void animationFrameWins() {
        Map<Integer, Integer> frames = new HashMap<>();
        frames.put(7, 2);
        assertEquals(2, RenderFrames.frameFor(7, frames, 0));
    }

    @Test
    public void fallsBackToTheEngineFrame() {
        assertEquals(1, RenderFrames.frameFor(8, new HashMap<>(), 1));
    }

    @Test
    public void negativeFramesClampToZero() {
        Map<Integer, Integer> frames = new HashMap<>();
        frames.put(7, -3);
        assertEquals(0, RenderFrames.frameFor(7, frames, 0));
    }
}
