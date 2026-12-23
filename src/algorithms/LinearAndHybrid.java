package algorithms;

import core.Metrics;
import core.SortingAlgorithm;
import java.util.Arrays;
import java.util.List;

/**
 * The runner owns timing and resets Metrics before each trial.
 * As in Modules 1 and 2, a null array is ignored and metrics are optional.
 */
public final class LinearAndHybrid {
    private LinearAndHybrid() {}

    public static List<SortingAlgorithm> variants() {
        return List.of(new CountingSort(), new RadixSortLSD(),
                new HybridQuickSort(8), new HybridQuickSort(16),
                new HybridQuickSort(32), new HybridQuickSort(64),
                new JavaBuiltinSort());
    }

    public static final class CountingSort implements SortingAlgorithm {
        public static final int MAX_SPAN = 10_000_000;

        @Override public String getName() { return "CountingSort"; }

        /** @throws IllegalArgumentException before modifying input if max - min exceeds MAX_SPAN */
        @Override public void sort(int[] arr, Metrics m) {
            if (arr == null) return;
            if (m == null) m = new Metrics();
            m.comparisons = 0;
            m.swaps = 0;
            if (arr.length < 2) return;

            int min = arr[0], max = arr[0];
            for (int value : arr) {
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
            long span = (long) max - min;
            if (span > MAX_SPAN) {
                throw new IllegalArgumentException("CountingSort: max - min = " + span
                        + " exceeds " + MAX_SPAN);
            }
            int[] counts = new int[(int) span + 1];
            for (int value : arr) counts[value - min]++;
            int out = 0;
            for (int i = 0; i < counts.length; i++) {
                for (int left = counts[i]; left > 0; left--) {
                    arr[out++] = i + min;
                }
            }
            m.swaps = out; // Output writes, excluding frequency updates.
        }
    }

    public static final class RadixSortLSD implements SortingAlgorithm {
        @Override public String getName() { return "RadixSortLSD"; }

        @Override public void sort(int[] arr, Metrics m) {
            if (arr == null) return;
            if (m == null) m = new Metrics();
            m.comparisons = 0;
            m.swaps = 0;
            if (arr.length < 2) return;
            int[] src = arr, dst = new int[arr.length];
            int[] next = new int[256];
            for (int shift = 0; shift < 32; shift += 8) {
                Arrays.fill(next, 0);
                // Flip the high bit of the final byte so negatives precede positives.
                int mask = shift == 24 ? 128 : 0;
                for (int value : src) next[((value >>> shift) & 255) ^ mask]++;
                int offset = 0;
                for (int i = 0; i < next.length; i++) {
                    int count = next[i];
                    next[i] = offset;
                    offset += count;
                }
                // Forward placement preserves the order of less significant bytes.
                for (int value : src) dst[next[((value >>> shift) & 255) ^ mask]++] = value;
                m.swaps += src.length;
                int[] tmp = src;
                src = dst;
                dst = tmp; // Four passes leave the result in arr.
            }
        }
    }

    public static final class HybridQuickSort implements SortingAlgorithm {
        private final int thresholdK;

        public HybridQuickSort(int thresholdK) {
            if (thresholdK < 1) throw new IllegalArgumentException("K must be positive");
            this.thresholdK = thresholdK;
        }

        @Override public String getName() { return "HybridQuick_K" + thresholdK; }

        @Override public void sort(int[] arr, Metrics m) {
            if (arr == null) return;
            if (m == null) m = new Metrics();
            m.comparisons = 0;
            m.swaps = 0;
            sortRange(arr, 0, arr.length - 1, m);
        }

        private static boolean less(int x, int y, Metrics m) {
            m.comparisons++;
            return x < y;
        }

        private static void swap(int[] a, int i, int j, Metrics m) {
            int tmp = a[i];
            a[i] = a[j];
            a[j] = tmp;
            m.swaps++;
        }

        private static int median(int a, int b, int c, Metrics m) {
            if (less(a, b, m)) {
                if (less(b, c, m)) return b;
                return less(a, c, m) ? c : a;
            }
            if (less(a, c, m)) return a;
            return less(b, c, m) ? c : b;
        }

        private void sortRange(int[] a, int lo, int hi, Metrics m) {
            while (hi - lo + 1 > thresholdK) {
                int pivot = median(a[lo], a[lo + (hi - lo) / 2], a[hi], m);
                int i = lo, j = hi;
                while (i <= j) {
                    while (less(a[i], pivot, m)) i++;
                    while (less(pivot, a[j], m)) j--;
                    if (i <= j) {
                        if (i < j) swap(a, i, j, m);
                        i++;
                        j--;
                    }
                }
                // Recurse only on the smaller partition to bound stack depth.
                if (j - lo < hi - i) {
                    sortRange(a, lo, j, m);
                    lo = i;
                } else {
                    sortRange(a, i, hi, m);
                    hi = j;
                }
            }
            // Adjacent exchanges make the swap count exact for insertion sort.
            for (int i = lo + 1; i <= hi; i++) {
                for (int j = i; j > lo && less(a[j], a[j - 1], m); j--) {
                    swap(a, j, j - 1, m);
                }
            }
        }
    }

    public static final class JavaBuiltinSort implements SortingAlgorithm {
        @Override public String getName() { return "JavaBuiltinSort"; }

        @Override public void sort(int[] arr, Metrics m) {
            if (arr == null) return;
            // Arrays.sort does not expose operation counts.
            if (m != null) m.comparisons = m.swaps = -1;
            Arrays.sort(arr);
        }
    }
}
