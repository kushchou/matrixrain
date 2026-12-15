package app.matrixrain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for StepPacer fixed-timestep pacing and VSYNC/render-time independence.
 */
public class StepPacerTest {

    @Test
    public void testFirstAdvanceReturnsOneAndResetsAccumulator() {
        StepPacer pacer = new StepPacer();
        int steps = pacer.advance(1000L, 32.0);
        assertEquals(1, steps);
        assertEquals(0.0, pacer.getAccumulatorMs(), 1e-6);
    }

    @Test
    public void test60HzVsyncIndependenceAndNoHighSpeedPlateau() {
        int[] speeds = {0, 50, 70, 80, 90, 100};
        int[] totalSteps = new int[speeds.length];
        double durationSeconds = 10.0;

        for (int s = 0; s < speeds.length; s++) {
            StepPacer pacer = new StepPacer();
            double interval = RainPreferences.calculateStepIntervalMs(speeds[s]);
            int steps = 0;

            // Simulate 10 seconds of 60Hz VSYNC frames (~16.67ms each)
            for (int frame = 0; frame <= 600; frame++) {
                long nowMs = Math.round(frame * (1000.0 / 60.0));
                steps += pacer.advance(nowMs, interval);
            }
            // Exclude initial step at t=0 when comparing steady-state steps/sec over 10.0s
            int steadySteps = steps - 1;
            totalSteps[s] = steadySteps;

            double expectedRate = 1000.0 / interval;
            double measuredRate = steadySteps / durationSeconds;
            double relativeError = Math.abs(measuredRate - expectedRate) / expectedRate;

            assertTrue("60Hz measured rate (" + measuredRate + ") drifted from target (" + expectedRate
                    + ") at speed " + speeds[s] + "%: relErr=" + relativeError, relativeError <= 0.015);
        }

        // Verify zero VSYNC plateau across 70%, 80%, 90%, 100%
        assertTrue("70% must be strictly slower than 80%", totalSteps[2] < totalSteps[3]);
        assertTrue("80% must be strictly slower than 90%", totalSteps[3] < totalSteps[4]);
        assertTrue("90% must be strictly slower than 100%", totalSteps[4] < totalSteps[5]);
    }

    @Test
    public void testRenderTimeIndependence() {
        int[] speeds = {70, 100};
        long[] renderTimesMs = {0L, 8L, 22L};

        for (int speed : speeds) {
            double interval = RainPreferences.calculateStepIntervalMs(speed);
            double expectedRate = 1000.0 / interval;

            for (long renderMs : renderTimesMs) {
                StepPacer pacer = new StepPacer();
                long t = 0L;
                pacer.advance(t, interval);
                int count = 0;
                long lastT = 0L;
                while (t < 10_000L) {
                    long after = t + renderMs;
                    t = after + pacer.nextFrameDelayMs(after, interval);
                    count += pacer.advance(t, interval);
                    lastT = t;
                }

                double measuredRate = count / (lastT / 1000.0);
                double relativeError = Math.abs(measuredRate - expectedRate) / expectedRate;
                assertTrue("Measured rate (" + measuredRate + ") with render=" + renderMs
                        + "ms drifted from target (" + expectedRate + ") at " + speed + "%",
                        relativeError <= 0.02);
            }
        }
    }

    @Test
    public void testNextFrameDelaySubtractsRenderOverheadAndClampsMin() {
        StepPacer pacer = new StepPacer();
        assertEquals(32L, pacer.nextFrameDelayMs(100L, 32.0));

        pacer.advance(1000L, 32.0);
        // 5ms elapsed rendering -> 27ms remaining
        assertEquals(27L, pacer.nextFrameDelayMs(1005L, 32.0));

        // Render exceeded full interval -> clamp to 1ms minimum
        assertEquals(1L, pacer.nextFrameDelayMs(1050L, 32.0));
    }

    @Test
    public void testOnIntervalChangedClampsAccumulatorWithoutBurst() {
        StepPacer pacer = new StepPacer();
        pacer.advance(1000L, 180.0);
        // Advance 120ms -> 0 steps, accumulator = 120ms
        assertEquals(0, pacer.advance(1120L, 180.0));
        assertEquals(120.0, pacer.getAccumulatorMs(), 1e-6);

        // Switch suddenly from slow (180ms) to blazing fast (15ms)
        pacer.onIntervalChanged(15.0);
        assertEquals(15.0, pacer.getAccumulatorMs(), 1e-6);

        // Next 1ms tick should emit 1 step, never an 8-step catch-up burst
        int steps = pacer.advance(1121L, 15.0);
        assertEquals(1, steps);
        assertTrue(pacer.getAccumulatorMs() < 15.0);

        // Switching from fast to slow keeps smaller accumulator intact
        pacer.onIntervalChanged(180.0);
        assertTrue(pacer.getAccumulatorMs() <= 15.0);
    }

    @Test
    public void testMaxDeltaClampingAndReset() {
        StepPacer pacer = new StepPacer();
        assertEquals(1, pacer.advance(1000L, 30.0));

        // 10-second sleep/standby gap should clamp to MAX_DELTA_MS (250ms) and MAX_STEPS_PER_FRAME (4)
        int steps = pacer.advance(11_000L, 30.0);
        assertEquals(StepPacer.MAX_STEPS_PER_FRAME, steps);
        assertTrue(pacer.getAccumulatorMs() < 30.0);

        pacer.reset();
        assertEquals(0.0, pacer.getAccumulatorMs(), 1e-6);
        assertEquals(1, pacer.advance(20_000L, 30.0));
    }

    @Test
    public void testOnIntervalChangedMidWaitPreventsCatchUpBurst() {
        StepPacer pacer = new StepPacer();
        assertEquals(1, pacer.advance(1000L, 180.0));

        // 150ms into a 180ms wait, user switches from 0% (180ms) to 100% (15ms)
        pacer.onIntervalChanged(1150L, 15.0);
        assertEquals(15.0, pacer.getAccumulatorMs(), 1e-6);

        // Next 1ms tick emits 1 step, never a 4-step catch-up burst
        int steps = pacer.advance(1151L, 15.0);
        assertEquals(1, steps);
        assertEquals(1.0, pacer.getAccumulatorMs(), 1e-6);

        // Switching from fast (15ms) to slow (180ms) mid-wait preserves smaller accumulator
        pacer.reset();
        assertEquals(1, pacer.advance(2000L, 15.0));
        pacer.onIntervalChanged(2010L, 180.0);
        assertEquals(10.0, pacer.getAccumulatorMs(), 1e-6);
        assertEquals(0, pacer.advance(2011L, 180.0));
        assertEquals(169L, pacer.nextFrameDelayMs(2011L, 180.0));
    }

    @Test
    public void testBackwardsTimestampAndInvalidIntervalAreClamped() {
        StepPacer pacer = new StepPacer();
        assertEquals(1, pacer.advance(1000L, 32.0));

        // Backwards clock must not throw or produce negative delta / steps
        assertEquals(0, pacer.advance(900L, 32.0));
        assertEquals(0.0, pacer.getAccumulatorMs(), 1e-6);

        // Zero, negative, NaN, and Infinite intervals clamp cleanly to >= 1.0ms
        int stepsZero = pacer.advance(1000L, 0.0);
        assertEquals(StepPacer.MAX_STEPS_PER_FRAME, stepsZero);
        assertTrue(pacer.getAccumulatorMs() < 1.0);

        assertEquals(1, pacer.advance(1001L, -10.0));
        assertEquals(1, pacer.advance(1002L, Double.NaN));
        assertEquals(1, pacer.advance(1003L, Double.POSITIVE_INFINITY));
        assertTrue(pacer.nextFrameDelayMs(1003L, Double.NaN) >= 1L);
        assertTrue(pacer.nextFrameDelayMs(1003L, -5.0) >= 1L);
    }

    @Test
    public void testNextFrameDelayMidInterval() {
        StepPacer pacer = new StepPacer();
        assertEquals(1, pacer.advance(1000L, 50.0));

        assertEquals(0, pacer.advance(1020L, 50.0));
        assertEquals(30L, pacer.nextFrameDelayMs(1020L, 50.0));
        assertEquals(25L, pacer.nextFrameDelayMs(1025L, 50.0));
    }
}
