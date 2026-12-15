package app.matrixrain;

/**
 * Pure Java fixed-timestep clock pacer for deterministic rain cadence
 * independent of frame render time or display refresh rate.
 */
public class StepPacer {

    public static final long MAX_DELTA_MS = 250L;
    public static final int MAX_STEPS_PER_FRAME = 4;

    private long lastTimestampMs = -1L;
    private double accumulatorMs = 0.0;

    /**
     * Resets the pacer timing baseline and accumulated time.
     */
    public void reset() {
        lastTimestampMs = -1L;
        accumulatorMs = 0.0;
    }

    private static double sanitizeInterval(double stepIntervalMs) {
        if (Double.isNaN(stepIntervalMs) || Double.isInfinite(stepIntervalMs)) {
            return 1.0;
        }
        return Math.max(1.0, stepIntervalMs);
    }

    /**
     * Clamps accumulated carry-over time when the target step interval changes
     * so transitions do not cause sudden catch-up bursts.
     */
    public void onIntervalChanged(double newStepIntervalMs) {
        double clamped = sanitizeInterval(newStepIntervalMs);
        if (accumulatorMs > clamped) {
            accumulatorMs = clamped;
        }
    }

    /**
     * Advances carry-over to {@code nowMs} before clamping against the new target step interval,
     * preventing mid-wait slow-to-fast transitions from triggering a catch-up burst.
     */
    public void onIntervalChanged(long nowMs, double newStepIntervalMs) {
        double clamped = sanitizeInterval(newStepIntervalMs);
        if (lastTimestampMs >= 0L) {
            long deltaMs = nowMs - lastTimestampMs;
            if (deltaMs < 0L) {
                deltaMs = 0L;
            } else if (deltaMs > MAX_DELTA_MS) {
                deltaMs = MAX_DELTA_MS;
            }
            lastTimestampMs = nowMs;
            accumulatorMs += deltaMs;
        }
        if (accumulatorMs > clamped) {
            accumulatorMs = clamped;
        }
    }

    /**
     * Advances the pacer to {@code nowMs} and returns how many simulation steps
     * should execute for this frame.
     */
    public int advance(long nowMs, double stepIntervalMs) {
        double interval = sanitizeInterval(stepIntervalMs);
        if (lastTimestampMs < 0L) {
            lastTimestampMs = nowMs;
            accumulatorMs = 0.0;
            return 1;
        }

        long deltaMs = nowMs - lastTimestampMs;
        if (deltaMs < 0L) {
            deltaMs = 0L;
        } else if (deltaMs > MAX_DELTA_MS) {
            deltaMs = MAX_DELTA_MS;
        }

        lastTimestampMs = nowMs;
        accumulatorMs += deltaMs;

        int steps = 0;
        while (accumulatorMs >= interval && steps < MAX_STEPS_PER_FRAME) {
            accumulatorMs -= interval;
            steps++;
        }
        if (accumulatorMs >= interval) {
            accumulatorMs = accumulatorMs % interval;
        }
        return steps;
    }

    /**
     * Computes the delay in milliseconds from {@code afterRenderMs} until the next
     * step boundary, subtracting any render overhead since {@code lastTimestampMs}.
     */
    public long nextFrameDelayMs(long afterRenderMs, double stepIntervalMs) {
        double interval = sanitizeInterval(stepIntervalMs);
        if (lastTimestampMs < 0L) {
            return Math.max(1L, Math.round(interval));
        }

        long renderElapsedMs = Math.max(0L, afterRenderMs - lastTimestampMs);
        double remainingMs = (interval - accumulatorMs) - renderElapsedMs;
        return Math.max(1L, (long) Math.ceil(remainingMs));
    }

    /**
     * Returns the current fractional millisecond carry-over accumulator.
     */
    public double getAccumulatorMs() {
        return accumulatorMs;
    }
}
