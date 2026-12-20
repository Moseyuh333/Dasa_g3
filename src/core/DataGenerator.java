package core;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deterministic dataset generator for empirical sorting benchmarks.
 *
 * <p>Base templates generated with {@link #DEFAULT_SEED} are cached per
 * {@code (DataType, size)} pair and cloned on every {@link #generate(DataType, int)}
 * call so callers never mutate shared input arrays across runs.</p>
 */
public final class DataGenerator {
    public static final long DEFAULT_SEED = 42L;
    public static final int[] SUPPORTED_SIZES = {
        1_000, 10_000, 50_000, 100_000, 500_000, 1_000_000
    };

    private static final double NEARLY_SORTED_SWAP_RATIO = 0.05;
    private static final int FEW_UNIQUE_BOUND = 11; // [0, 10] inclusive
    private static final Map<String, int[]> TEMPLATE_CACHE = new ConcurrentHashMap<>();

    private DataGenerator() {
        // Utility class
    }

    /**
     * Generates a deterministic dataset for the given distribution and size using {@link #DEFAULT_SEED}.
     * Always returns a fresh clone of the underlying array.
     *
     * @param type input distribution type (must not be null)
     * @param size array length (must be {@code >= 0})
     * @return a newly allocated array matching the requested distribution and size
     */
    public static int[] generate(DataType type, int size) {
        validateInputs(type, size);
        if (size == 0) {
            return new int[0];
        }
        String key = type.name() + ":" + size;
        int[] template = TEMPLATE_CACHE.computeIfAbsent(
            key, k -> generateInternal(type, size, DEFAULT_SEED)
        );
        return template.clone();
    }

    /**
     * Generates a fresh dataset for the given distribution, size, and explicit seed.
     *
     * @param type input distribution type (must not be null)
     * @param size array length (must be {@code >= 0})
     * @param seed PRNG seed for randomized distributions
     * @return a newly allocated array matching the requested distribution and size
     */
    public static int[] generate(DataType type, int size, long seed) {
        validateInputs(type, size);
        if (size == 0) {
            return new int[0];
        }
        return generateInternal(type, size, seed);
    }

    /**
     * Returns a shallow copy of the given array, or {@code null} if {@code arr} is {@code null}.
     *
     * @param arr array to clone
     * @return cloned array or {@code null}
     */
    public static int[] cloneArray(int[] arr) {
        return arr == null ? null : arr.clone();
    }

    private static void validateInputs(DataType type, int size) {
        if (type == null) {
            throw new IllegalArgumentException("DataType must not be null");
        }
        if (size < 0) {
            throw new IllegalArgumentException("Size must be >= 0, got: " + size);
        }
    }

    private static int[] generateInternal(DataType type, int size, long seed) {
        int[] arr = new int[size];
        Random rng = new Random(seed);

        switch (type) {
            case RANDOM:
                int bound = Math.max(1, size);
                for (int i = 0; i < size; i++) {
                    arr[i] = rng.nextInt(bound);
                }
                break;

            case SORTED:
                for (int i = 0; i < size; i++) {
                    arr[i] = i;
                }
                break;

            case REVERSED:
                for (int i = 0; i < size; i++) {
                    arr[i] = size - 1 - i;
                }
                break;

            case NEARLY_SORTED:
                for (int i = 0; i < size; i++) {
                    arr[i] = i;
                }
                if (size >= 2) {
                    int swaps = (int) Math.round(size * NEARLY_SORTED_SWAP_RATIO);
                    for (int s = 0; s < swaps; s++) {
                        int idx = rng.nextInt(size - 1);
                        swap(arr, idx, idx + 1);
                    }
                }
                break;

            case FEW_UNIQUE:
                for (int i = 0; i < size; i++) {
                    arr[i] = rng.nextInt(FEW_UNIQUE_BOUND);
                }
                break;

            default:
                throw new IllegalArgumentException("Unsupported DataType: " + type);
        }

        return arr;
    }

    private static void swap(int[] arr, int i, int j) {
        int tmp = arr[i];
        arr[i] = arr[j];
        arr[j] = tmp;
    }
}
