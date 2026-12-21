package algorithms;

import core.Metrics;
import core.SortingAlgorithm;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.SplittableRandom;

/**
 * Instrumented implementations of O(n log n) comparison-based sorting algorithms
 * (QuickSort pivot strategies, Top-Down MergeSort, Iterative Floyd HeapSort)
 * along with stack-depth tracking and per-thread auxiliary RAM profiling.
 */
public final class LogLinearSorts {

    private static final long ESTIMATED_BYTES_PER_STACK_FRAME = 64L;
    private static final com.sun.management.ThreadMXBean SUN_THREAD_MX_BEAN = initSunThreadMXBean();

    private LogLinearSorts() {
        // Utility container class; prevent instantiation.
    }

    private static com.sun.management.ThreadMXBean initSunThreadMXBean() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (bean instanceof com.sun.management.ThreadMXBean sunBean) {
            try {
                if (sunBean.isThreadAllocatedMemorySupported() && !sunBean.isThreadAllocatedMemoryEnabled()) {
                    sunBean.setThreadAllocatedMemoryEnabled(true);
                }
            } catch (SecurityException | UnsupportedOperationException ignored) {
                // Fall back gracefully if thread allocation tracking cannot be toggled.
            }
            return sunBean;
        }
        return null;
    }

    /**
     * Exposes peak recursion depth observed during the most recent {@code sort()} invocation.
     */
    public interface StackTrackable {
        int getLastPeakRecursionDepth();
    }

    /**
     * Returns the safe O(n log n) sorting variants suitable for all input sizes and distributions.
     */
    public static List<SortingAlgorithm> variants() {
        return List.of(
                new QuickSortMiddlePivot(),
                new QuickSortRandomPivot(),
                new QuickSortMedianOfThree(),
                new MergeSort(),
                new HeapSort()
        );
    }

    /**
     * Returns all log-linear sorting variants, including {@link QuickSortFirstPivot}
     * which degrades to O(n^2) time on pre-sorted or reverse-sorted inputs.
     */
    public static List<SortingAlgorithm> allVariants() {
        return List.of(
                new QuickSortFirstPivot(),
                new QuickSortMiddlePivot(),
                new QuickSortRandomPivot(),
                new QuickSortMedianOfThree(),
                new MergeSort(),
                new HeapSort()
        );
    }

    /**
     * Returns {@code true} if the given sorting algorithm has O(n^2) worst-case behavior
     * on structured inputs such as {@code SORTED} or {@code REVERSED} (i.e., {@link QuickSortFirstPivot}).
     */
    public static boolean isWorstCaseQuadratic(SortingAlgorithm algo) {
        return algo instanceof QuickSortFirstPivot;
    }

    private static void swap(int[] arr, int i, int j, Metrics m) {
        if (i != j) {
            int tmp = arr[i];
            arr[i] = arr[j];
            arr[j] = tmp;
            m.swaps++;
        }
    }

    private static int hoarePartition(int[] arr, int low, int high, int pivot, Metrics m) {
        int i = low - 1;
        int j = high + 1;
        while (true) {
            do {
                i++;
                m.comparisons++;
            } while (arr[i] < pivot);

            do {
                j--;
                m.comparisons++;
            } while (arr[j] > pivot);

            if (i >= j) {
                return j;
            }
            swap(arr, i, j, m);
        }
    }

    /**
     * QuickSort using {@code arr[low]} (first element) as pivot with Hoare partitioning
     * and smaller-first tail-call elimination.
     *
     * <p><strong>Complexity Warning:</strong> Exhibits worst-case {@code O(n^2)} time complexity
     * on {@code SORTED} and {@code REVERSED} distributions (skip when {@code Size > 100_000}
     * per {@code swarm_config.yaml}). Because smaller-first tail-call elimination always recurses
     * into the smaller partition and iterates on the larger partition, call-stack recursion depth
     * remains bounded by {@code O(log n)} (and {@code O(1)} on strictly sorted/reversed inputs),
     * preventing {@link StackOverflowError}.</p>
     */
    public static final class QuickSortFirstPivot implements SortingAlgorithm, StackTrackable {
        private int lastPeakRecursionDepth = 0;

        public QuickSortFirstPivot() {
        }

        @Override
        public String getName() {
            return "QuickSort_FirstPivot";
        }

        @Override
        public int getLastPeakRecursionDepth() {
            return lastPeakRecursionDepth;
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            lastPeakRecursionDepth = 0;
            if (m == null) {
                m = new Metrics();
            }
            if (arr == null || arr.length <= 1) {
                return;
            }
            quickSort(arr, 0, arr.length - 1, 1, m);
        }

        private void quickSort(int[] arr, int low, int high, int depth, Metrics m) {
            if (depth > lastPeakRecursionDepth) {
                lastPeakRecursionDepth = depth;
            }
            while (low < high) {
                int pivot = arr[low];
                int p = hoarePartition(arr, low, high, pivot, m);
                if (p - low < high - (p + 1)) {
                    if (low < p) {
                        quickSort(arr, low, p, depth + 1, m);
                    }
                    low = p + 1;
                } else {
                    if (p + 1 < high) {
                        quickSort(arr, p + 1, high, depth + 1, m);
                    }
                    high = p;
                }
            }
        }
    }

    /**
     * QuickSort using the middle element {@code arr[low + ((high - low) >>> 1)]} as pivot
     * with Hoare partitioning and smaller-first tail-call elimination.
     */
    public static final class QuickSortMiddlePivot implements SortingAlgorithm, StackTrackable {
        private int lastPeakRecursionDepth = 0;

        public QuickSortMiddlePivot() {
        }

        @Override
        public String getName() {
            return "QuickSort_MiddlePivot";
        }

        @Override
        public int getLastPeakRecursionDepth() {
            return lastPeakRecursionDepth;
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            lastPeakRecursionDepth = 0;
            if (m == null) {
                m = new Metrics();
            }
            if (arr == null || arr.length <= 1) {
                return;
            }
            quickSort(arr, 0, arr.length - 1, 1, m);
        }

        private void quickSort(int[] arr, int low, int high, int depth, Metrics m) {
            if (depth > lastPeakRecursionDepth) {
                lastPeakRecursionDepth = depth;
            }
            while (low < high) {
                int pivot = arr[low + ((high - low) >>> 1)];
                int p = hoarePartition(arr, low, high, pivot, m);
                if (p - low < high - (p + 1)) {
                    if (low < p) {
                        quickSort(arr, low, p, depth + 1, m);
                    }
                    low = p + 1;
                } else {
                    if (p + 1 < high) {
                        quickSort(arr, p + 1, high, depth + 1, m);
                    }
                    high = p;
                }
            }
        }
    }

    /**
     * QuickSort using a deterministic pseudo-random pivot ({@code SplittableRandom(42L)} per
     * {@code sort()} call) swapped into {@code arr[low]}, with Hoare partitioning and
     * smaller-first tail-call elimination.
     */
    public static final class QuickSortRandomPivot implements SortingAlgorithm, StackTrackable {
        private int lastPeakRecursionDepth = 0;

        public QuickSortRandomPivot() {
        }

        @Override
        public String getName() {
            return "QuickSort_RandomPivot";
        }

        @Override
        public int getLastPeakRecursionDepth() {
            return lastPeakRecursionDepth;
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            lastPeakRecursionDepth = 0;
            if (m == null) {
                m = new Metrics();
            }
            if (arr == null || arr.length <= 1) {
                return;
            }
            SplittableRandom rng = new SplittableRandom(42L);
            quickSort(arr, 0, arr.length - 1, 1, rng, m);
        }

        private void quickSort(int[] arr, int low, int high, int depth, SplittableRandom rng, Metrics m) {
            if (depth > lastPeakRecursionDepth) {
                lastPeakRecursionDepth = depth;
            }
            while (low < high) {
                int pivotIdx = low + rng.nextInt(high - low + 1);
                swap(arr, low, pivotIdx, m);
                int pivot = arr[low];
                int p = hoarePartition(arr, low, high, pivot, m);
                if (p - low < high - (p + 1)) {
                    if (low < p) {
                        quickSort(arr, low, p, depth + 1, rng, m);
                    }
                    low = p + 1;
                } else {
                    if (p + 1 < high) {
                        quickSort(arr, p + 1, high, depth + 1, rng, m);
                    }
                    high = p;
                }
            }
        }
    }

    /**
     * QuickSort using Sedgewick's Median-of-Three pivot selection (with {@code arr[low]} and
     * {@code arr[high]} acting as bounds sentinels), Hoare partitioning, and smaller-first
     * tail-call elimination.
     */
    public static final class QuickSortMedianOfThree implements SortingAlgorithm, StackTrackable {
        private int lastPeakRecursionDepth = 0;

        public QuickSortMedianOfThree() {
        }

        @Override
        public String getName() {
            return "QuickSort_MedianOfThree";
        }

        @Override
        public int getLastPeakRecursionDepth() {
            return lastPeakRecursionDepth;
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            lastPeakRecursionDepth = 0;
            if (m == null) {
                m = new Metrics();
            }
            if (arr == null || arr.length <= 1) {
                return;
            }
            quickSort(arr, 0, arr.length - 1, 1, m);
        }

        private void quickSort(int[] arr, int low, int high, int depth, Metrics m) {
            if (depth > lastPeakRecursionDepth) {
                lastPeakRecursionDepth = depth;
            }
            while (low < high) {
                if (high - low == 1) {
                    m.comparisons++;
                    if (arr[low] > arr[high]) {
                        swap(arr, low, high, m);
                    }
                    return;
                }

                int mid = low + ((high - low) >>> 1);
                m.comparisons++;
                if (arr[low] > arr[mid]) {
                    swap(arr, low, mid, m);
                }
                m.comparisons++;
                if (arr[low] > arr[high]) {
                    swap(arr, low, high, m);
                }
                m.comparisons++;
                if (arr[mid] > arr[high]) {
                    swap(arr, mid, high, m);
                }

                if (high - low == 2) {
                    return;
                }

                int pivot = arr[mid];
                int i = low;
                int j = high;
                while (true) {
                    do {
                        i++;
                        m.comparisons++;
                    } while (arr[i] < pivot);

                    do {
                        j--;
                        m.comparisons++;
                    } while (arr[j] > pivot);

                    if (i >= j) {
                        break;
                    }
                    swap(arr, i, j, m);
                }

                if (j - low < high - (j + 1)) {
                    if (low < j) {
                        quickSort(arr, low, j, depth + 1, m);
                    }
                    low = j + 1;
                } else {
                    if (j + 1 < high) {
                        quickSort(arr, j + 1, high, depth + 1, m);
                    }
                    high = j;
                }
            }
        }
    }

    /**
     * Stable Top-Down MergeSort allocating a single {@code O(n)} auxiliary buffer per {@code sort()} call.
     */
    public static final class MergeSort implements SortingAlgorithm, StackTrackable {
        private int lastPeakRecursionDepth = 0;

        public MergeSort() {
        }

        @Override
        public String getName() {
            return "MergeSort";
        }

        @Override
        public int getLastPeakRecursionDepth() {
            return lastPeakRecursionDepth;
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            lastPeakRecursionDepth = 0;
            if (m == null) {
                m = new Metrics();
            }
            if (arr == null || arr.length <= 1) {
                return;
            }
            int[] aux = new int[arr.length];
            mergeSort(arr, aux, 0, arr.length - 1, 1, m);
        }

        private void mergeSort(int[] arr, int[] aux, int low, int high, int depth, Metrics m) {
            if (depth > lastPeakRecursionDepth) {
                lastPeakRecursionDepth = depth;
            }
            if (low >= high) {
                return;
            }
            int mid = low + ((high - low) >>> 1);
            mergeSort(arr, aux, low, mid, depth + 1, m);
            mergeSort(arr, aux, mid + 1, high, depth + 1, m);
            merge(arr, aux, low, mid, high, m);
        }

        private static void merge(int[] arr, int[] aux, int low, int mid, int high, Metrics m) {
            System.arraycopy(arr, low, aux, low, high - low + 1);
            int i = low;
            int j = mid + 1;
            int k = low;
            while (i <= mid && j <= high) {
                m.comparisons++;
                if (aux[i] <= aux[j]) {
                    arr[k++] = aux[i++];
                } else {
                    arr[k++] = aux[j++];
                }
                m.swaps++;
            }
            while (i <= mid) {
                arr[k++] = aux[i++];
                m.swaps++;
            }
        }
    }

    /**
     * In-place iterative HeapSort using Floyd's bottom-up {@code O(n)} {@code buildMaxHeap}
     * and {@code O(1)} auxiliary stack/heap space.
     */
    public static final class HeapSort implements SortingAlgorithm, StackTrackable {

        public HeapSort() {
        }

        @Override
        public String getName() {
            return "HeapSort";
        }

        @Override
        public int getLastPeakRecursionDepth() {
            return 0;
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            if (m == null) {
                m = new Metrics();
            }
            if (arr == null || arr.length <= 1) {
                return;
            }
            int n = arr.length;
            for (int i = (n >>> 1) - 1; i >= 0; i--) {
                siftDown(arr, i, n, m);
            }
            for (int end = n - 1; end > 0; end--) {
                swap(arr, 0, end, m);
                siftDown(arr, 0, end, m);
            }
        }

        private static void siftDown(int[] arr, int root, int heapSize, Metrics m) {
            int half = heapSize >>> 1;
            while (root < half) {
                int left = (root << 1) + 1;
                int largest = left;
                int right = left + 1;
                if (right < heapSize) {
                    m.comparisons++;
                    if (arr[right] > arr[left]) {
                        largest = right;
                    }
                }
                m.comparisons++;
                if (arr[root] >= arr[largest]) {
                    break;
                }
                swap(arr, root, largest, m);
                root = largest;
            }
        }
    }

    /**
     * Immutable snapshot of heap allocation and call-stack auxiliary memory usage
     * recorded during a single sorting run.
     */
    public static final class RamReport {
        public final String algorithmName;
        public final int inputSize;
        public final long threadAllocatedBytes;
        public final long heapUsedDeltaBytes;
        public final int peakRecursionDepth;
        public final long estimatedStackBytes;
        public final long totalAuxiliaryBytes;

        public RamReport(
                String algorithmName,
                int inputSize,
                long threadAllocatedBytes,
                long heapUsedDeltaBytes,
                int peakRecursionDepth) {
            this(
                    algorithmName,
                    inputSize,
                    threadAllocatedBytes,
                    heapUsedDeltaBytes,
                    peakRecursionDepth,
                    Math.max(0, peakRecursionDepth) * ESTIMATED_BYTES_PER_STACK_FRAME,
                    Math.max(0L, threadAllocatedBytes)
                            + Math.max(0, peakRecursionDepth) * ESTIMATED_BYTES_PER_STACK_FRAME
            );
        }

        public RamReport(
                String algorithmName,
                int inputSize,
                long threadAllocatedBytes,
                long heapUsedDeltaBytes,
                int peakRecursionDepth,
                long estimatedStackBytes,
                long totalAuxiliaryBytes) {
            this.algorithmName = algorithmName;
            this.inputSize = inputSize;
            this.threadAllocatedBytes = threadAllocatedBytes;
            this.heapUsedDeltaBytes = heapUsedDeltaBytes;
            this.peakRecursionDepth = peakRecursionDepth;
            this.estimatedStackBytes = estimatedStackBytes;
            this.totalAuxiliaryBytes = totalAuxiliaryBytes;
        }

        @Override
        public String toString() {
            return String.format(
                    Locale.US,
                    "RamReport{algorithm='%s', inputSize=%d, threadAllocatedBytes=%d, "
                            + "heapUsedDeltaBytes=%d, peakRecursionDepth=%d, "
                            + "estimatedStackBytes=%d, totalAuxiliaryBytes=%d}",
                    algorithmName,
                    inputSize,
                    threadAllocatedBytes,
                    heapUsedDeltaBytes,
                    peakRecursionDepth,
                    estimatedStackBytes,
                    totalAuxiliaryBytes
            );
        }
    }

    /**
     * Executes {@code algo.sort(arr, m)} while profiling per-thread allocated heap bytes,
     * runtime heap delta, wall-clock execution time, and peak recursion stack usage.
     */
    public static RamReport profileSortWithRam(SortingAlgorithm algo, int[] arr, Metrics m) {
        Objects.requireNonNull(algo, "algo must not be null");
        if (m == null) {
            m = new Metrics();
        } else {
            m.reset();
        }

        int inputSize = (arr == null) ? 0 : arr.length;
        Runtime runtime = Runtime.getRuntime();
        long threadId = Thread.currentThread().getId();

        long heapUsedBefore = runtime.totalMemory() - runtime.freeMemory();
        long threadAllocBefore = (SUN_THREAD_MX_BEAN != null && SUN_THREAD_MX_BEAN.isThreadAllocatedMemorySupported())
                ? SUN_THREAD_MX_BEAN.getThreadAllocatedBytes(threadId)
                : -1L;

        long startNs = System.nanoTime();
        algo.sort(arr, m);
        long elapsedNs = System.nanoTime() - startNs;

        long threadAllocAfter = (SUN_THREAD_MX_BEAN != null && SUN_THREAD_MX_BEAN.isThreadAllocatedMemorySupported())
                ? SUN_THREAD_MX_BEAN.getThreadAllocatedBytes(threadId)
                : -1L;
        long heapUsedAfter = runtime.totalMemory() - runtime.freeMemory();

        m.timeMs = elapsedNs / 1_000_000.0;

        long threadAllocatedBytes = (threadAllocBefore >= 0L && threadAllocAfter >= 0L)
                ? Math.max(0L, threadAllocAfter - threadAllocBefore)
                : 0L;
        long heapUsedDeltaBytes = Math.max(0L, heapUsedAfter - heapUsedBefore);
        int peakDepth = (algo instanceof StackTrackable st) ? st.getLastPeakRecursionDepth() : 0;
        long estimatedStackBytes = peakDepth * ESTIMATED_BYTES_PER_STACK_FRAME;
        long totalAuxiliaryBytes = threadAllocatedBytes + estimatedStackBytes;

        return new RamReport(
                algo.getName(),
                inputSize,
                threadAllocatedBytes,
                heapUsedDeltaBytes,
                peakDepth,
                estimatedStackBytes,
                totalAuxiliaryBytes
        );
    }
}
