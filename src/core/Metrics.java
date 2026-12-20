package core;

/**
 * Mutable metrics container for tracking sorting algorithm operations and timing.
 */
public class Metrics {
    public long comparisons = 0;
    public long swaps = 0;
    public double timeMs = 0.0;

    /**
     * Resets all metric counters and elapsed time to zero.
     */
    public void reset() {
        this.comparisons = 0;
        this.swaps = 0;
        this.timeMs = 0.0;
    }
}
