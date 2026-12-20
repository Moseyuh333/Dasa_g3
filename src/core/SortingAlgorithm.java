package core;

/**
 * Common contract for all sorting algorithm implementations.
 *
 * <p>Callers are responsible for calling {@link Metrics#reset()} before invoking
 * {@link #sort(int[], Metrics)} and for measuring elapsed execution time via
 * {@link System#nanoTime()}. Implementations must increment {@code m.comparisons}
 * and {@code m.swaps} as appropriate during sorting.</p>
 */
public interface SortingAlgorithm {
    String getName();

    void sort(int[] arr, Metrics m);
}
