import algorithms.LogLinearSorts;
import algorithms.LogLinearSorts.RamReport;
import algorithms.LogLinearSorts.StackTrackable;
import core.DataGenerator;
import core.DataType;
import core.Metrics;
import core.SortingAlgorithm;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Pure-Java assertion test suite for Module 2 (LogLinearSorts, pivot sensitivity,
 * tail-call stack safety, core contract integrity, and RAM/stack profiling).
 * Run with: java -ea -cp out TestM2
 */
public class TestM2 {
    private static int passedCount = 0;

    private static void pass(String name) {
        passedCount++;
        System.out.println("[PASS] " + name);
    }

    public static void main(String[] args) throws Exception {
        boolean ea = false;
        assert (ea = true);
        if (!ea) {
            throw new IllegalStateException("Assertions must be enabled (-ea)");
        }

        testCoreContractUnchanged();
        testEdgeCasesAndNullSafety();
        testRandomizedFuzzing();
        testDistributionsAndLargeScale();
        testPivotSensitivityAndStackSafety();
        testRamAndStackProfiling();

        System.out.println("ALL TESTS PASSED: " + passedCount + " test groups verified.");
    }

    private static SortingAlgorithm algoByName(String expectedName) {
        for (SortingAlgorithm algo : LogLinearSorts.allVariants()) {
            if (expectedName.equals(algo.getName())) {
                return algo;
            }
        }
        throw new AssertionError("Algorithm not found in LogLinearSorts.allVariants(): " + expectedName);
    }

    private static void assertPublicFinalField(Class<?> cls, String fieldName, Class<?> expectedType)
            throws NoSuchFieldException {
        Field f = cls.getField(fieldName);
        int mod = f.getModifiers();
        assert Modifier.isPublic(mod) && Modifier.isFinal(mod) :
            cls.getSimpleName() + "." + fieldName + " must be public final";
        assert f.getType() == expectedType :
            cls.getSimpleName() + "." + fieldName + " expected type " + expectedType + ", got " + f.getType();
    }

    /**
     * 1. Core Contract Integrity: verifies core.* reflection signatures and LogLinearSorts API contracts.
     */
    private static void testCoreContractUnchanged() throws Exception {
        // Verify core.SortingAlgorithm contract
        assert SortingAlgorithm.class.isInterface() : "SortingAlgorithm must remain an interface";
        assert SortingAlgorithm.class.getDeclaredMethods().length == 2 :
            "SortingAlgorithm must declare exactly 2 methods";
        Method getName = SortingAlgorithm.class.getMethod("getName");
        Method sort = SortingAlgorithm.class.getMethod("sort", int[].class, Metrics.class);
        assert getName.getReturnType() == String.class : "getName() must return String";
        assert sort.getReturnType() == void.class : "sort(int[], Metrics) must return void";

        // Verify core.Metrics contract
        assert Metrics.class.getDeclaredFields().length == 3 : "Metrics must declare exactly 3 fields";
        Field comparisons = Metrics.class.getField("comparisons");
        Field swaps = Metrics.class.getField("swaps");
        Field timeMs = Metrics.class.getField("timeMs");
        assert Modifier.isPublic(comparisons.getModifiers()) && comparisons.getType() == long.class;
        assert Modifier.isPublic(swaps.getModifiers()) && swaps.getType() == long.class;
        assert Modifier.isPublic(timeMs.getModifiers()) && timeMs.getType() == double.class;
        Method reset = Metrics.class.getMethod("reset");
        assert Modifier.isPublic(reset.getModifiers()) && reset.getReturnType() == void.class;

        // Verify core.DataType contract (exact 5 enum constants in order)
        assert DataType.class.isEnum() : "DataType must be an enum";
        DataType[] constants = DataType.values();
        assert constants.length == 5 : "Expected 5 DataType constants, got " + constants.length;
        assert constants[0] == DataType.RANDOM;
        assert constants[1] == DataType.SORTED;
        assert constants[2] == DataType.NEARLY_SORTED;
        assert constants[3] == DataType.REVERSED;
        assert constants[4] == DataType.FEW_UNIQUE;

        // Verify LogLinearSorts.StackTrackable and RamReport reflection structure
        assert StackTrackable.class.isInterface() : "StackTrackable must be an interface";
        Method peakMethod = StackTrackable.class.getMethod("getLastPeakRecursionDepth");
        assert peakMethod.getReturnType() == int.class;

        assert Modifier.isPublic(RamReport.class.getModifiers()) && Modifier.isFinal(RamReport.class.getModifiers());
        assertPublicFinalField(RamReport.class, "algorithmName", String.class);
        assertPublicFinalField(RamReport.class, "inputSize", int.class);
        assertPublicFinalField(RamReport.class, "threadAllocatedBytes", long.class);
        assertPublicFinalField(RamReport.class, "heapUsedDeltaBytes", long.class);
        assertPublicFinalField(RamReport.class, "peakRecursionDepth", int.class);
        assertPublicFinalField(RamReport.class, "estimatedStackBytes", long.class);
        assertPublicFinalField(RamReport.class, "totalAuxiliaryBytes", long.class);

        // Verify variants() (5 elements) and allVariants() (6 elements) exact ordering & names
        String[] expectedVariants = {
            "QuickSort_MiddlePivot",
            "QuickSort_RandomPivot",
            "QuickSort_MedianOfThree",
            "MergeSort",
            "HeapSort"
        };
        List<SortingAlgorithm> variants = LogLinearSorts.variants();
        assert variants != null && variants.size() == 5 :
            "Expected 5 elements in variants(), got " + (variants == null ? "null" : variants.size());
        for (int i = 0; i < expectedVariants.length; i++) {
            SortingAlgorithm algo = variants.get(i);
            assert algo != null : "Null algorithm at variants()[" + i + "]";
            assert expectedVariants[i].equals(algo.getName()) :
                "variants()[" + i + "] expected " + expectedVariants[i] + ", got " + algo.getName();
            assert !LogLinearSorts.isWorstCaseQuadratic(algo) :
                "isWorstCaseQuadratic must be false for " + algo.getName();
        }

        String[] expectedAllVariants = {
            "QuickSort_FirstPivot",
            "QuickSort_MiddlePivot",
            "QuickSort_RandomPivot",
            "QuickSort_MedianOfThree",
            "MergeSort",
            "HeapSort"
        };
        List<SortingAlgorithm> allVariants = LogLinearSorts.allVariants();
        assert allVariants != null && allVariants.size() == 6 :
            "Expected 6 elements in allVariants(), got " + (allVariants == null ? "null" : allVariants.size());
        for (int i = 0; i < expectedAllVariants.length; i++) {
            SortingAlgorithm algo = allVariants.get(i);
            assert algo != null : "Null algorithm at allVariants()[" + i + "]";
            assert expectedAllVariants[i].equals(algo.getName()) :
                "allVariants()[" + i + "] expected " + expectedAllVariants[i] + ", got " + algo.getName();
            boolean expectedQuadratic = (i == 0);
            assert LogLinearSorts.isWorstCaseQuadratic(algo) == expectedQuadratic :
                "isWorstCaseQuadratic mismatch for " + algo.getName();
        }

        pass("Core contract integrity & LogLinearSorts variant registry (5 variants / 6 allVariants)");
    }

    /**
     * 2. Edge Cases & Null Safety: tests null array, null Metrics, empty/singleton, duplicates,
     * negatives, Integer.MIN_VALUE/MAX_VALUE boundaries, and analytical 0-op trivial cases.
     */
    private static void testEdgeCasesAndNullSafety() {
        List<SortingAlgorithm> all = LogLinearSorts.allVariants();
        int[][] edgeCases = {
            {},
            {42},
            {1, 2},
            {2, 1},
            {2, 2},
            {3, 2, 1},
            {1, 3, 2},
            {7, 7, 7, 7, 7},
            {-5, 0, -10, 3, -1, 2, -5},
            {Integer.MAX_VALUE, Integer.MIN_VALUE, 0, -1, 1, Integer.MAX_VALUE, Integer.MIN_VALUE}
        };

        int[] largerForNullMetrics = DataGenerator.generate(DataType.RANDOM, 64);
        int[] largerExpected = largerForNullMetrics.clone();
        Arrays.sort(largerExpected);

        Metrics m = new Metrics();
        for (SortingAlgorithm algo : all) {
            // Null array safety (with valid Metrics and null Metrics)
            m.reset();
            algo.sort(null, m);
            assert m.comparisons == 0L && m.swaps == 0L :
                algo.getName() + " modified Metrics on null array";
            algo.sort(null, null);

            for (int[] base : edgeCases) {
                int[] expected = base.clone();
                Arrays.sort(expected);

                // Standard call with Metrics
                int[] actual = base.clone();
                m.reset();
                algo.sort(actual, m);
                assert Arrays.equals(actual, expected) :
                    algo.getName() + " failed edge case: " + Arrays.toString(base)
                        + " -> got " + Arrays.toString(actual);

                if (base.length <= 1) {
                    assert m.comparisons == 0L && m.swaps == 0L :
                        algo.getName() + " expected 0 comparisons & 0 swaps on length " + base.length
                            + ", got cmp=" + m.comparisons + ", swp=" + m.swaps;
                } else if (base.length == 2 && base[0] > base[1]) {
                    assert m.comparisons >= 1L && m.swaps >= 1L :
                        algo.getName() + " expected >=1 comparison and >=1 swap on {2, 1}, got cmp="
                            + m.comparisons + ", swp=" + m.swaps;
                }

                // Null Metrics safety on every edge case
                int[] actualNullMetrics = base.clone();
                algo.sort(actualNullMetrics, null);
                assert Arrays.equals(actualNullMetrics, expected) :
                    algo.getName() + " failed with null Metrics on: " + Arrays.toString(base);
            }

            // Null Metrics safety on non-trivial 64-element random array
            int[] actual64 = largerForNullMetrics.clone();
            algo.sort(actual64, null);
            assert Arrays.equals(actual64, largerExpected) :
                algo.getName() + " failed 64-element sort when Metrics == null";
        }

        // Analytical MergeSort, HeapSort & QuickSortFirstPivot exact small-case counts
        SortingAlgorithm mergeSort = algoByName("MergeSort");
        m.reset();
        int[] msSorted4 = {1, 2, 3, 4};
        mergeSort.sort(msSorted4, m);
        assert Arrays.equals(msSorted4, new int[]{1, 2, 3, 4}) && m.comparisons == 4L :
            "MergeSort analytical comparisons on {1,2,3,4} expected 4, got " + m.comparisons;

        m.reset();
        int[] msInterleaved4 = {1, 3, 2, 4};
        mergeSort.sort(msInterleaved4, m);
        assert Arrays.equals(msInterleaved4, new int[]{1, 2, 3, 4}) && m.comparisons == 5L :
            "MergeSort analytical comparisons on {1,3,2,4} expected 5, got " + m.comparisons;

        SortingAlgorithm heapSort = algoByName("HeapSort");
        m.reset();
        int[] hsSorted3 = {1, 2, 3};
        heapSort.sort(hsSorted3, m);
        assert Arrays.equals(hsSorted3, new int[]{1, 2, 3}) && m.comparisons == 3L && m.swaps == 4L :
            "HeapSort analytical metrics on {1,2,3} expected cmp=3, swp=4, got cmp="
                + m.comparisons + ", swp=" + m.swaps;

        SortingAlgorithm firstPivot = algoByName("QuickSort_FirstPivot");
        m.reset();
        int[] qsSorted4 = {1, 2, 3, 4};
        firstPivot.sort(qsSorted4, m);
        assert Arrays.equals(qsSorted4, new int[]{1, 2, 3, 4}) && m.comparisons == 12L && m.swaps == 0L :
            "QuickSort_FirstPivot analytical metrics on {1,2,3,4} expected cmp=12, swp=0, got cmp="
                + m.comparisons + ", swp=" + m.swaps;

        // Analytical MergeSort comparison bounds on exact power-of-two N = 1024 (k = 10)
        int nPow2 = 1024;
        int kPow2 = 10;
        for (DataType type : DataType.values()) {
            int[] arr = DataGenerator.generate(type, nPow2);
            int[] exp = arr.clone();
            Arrays.sort(exp);
            m.reset();
            mergeSort.sort(arr, m);
            assert Arrays.equals(arr, exp);
            assert m.comparisons >= (nPow2 - 1) && m.comparisons <= (long) kPow2 * nPow2 :
                "MergeSort analytical comparisons out of [1023, 10240] on " + type + ": " + m.comparisons;
        }

        pass("Edge cases, Integer.MIN/MAX boundaries, analytical bounds & null safety");
    }

    /**
     * 3. Exhaustive Randomized Fuzzing: tests all 6 algorithms across sizes n = 0..129
     * for both narrow high-duplicate [-15, 15] values and full 32-bit int values.
     */
    private static void testRandomizedFuzzing() {
        List<SortingAlgorithm> all = LogLinearSorts.allVariants();
        Random rng = new Random(12345L);
        Metrics m = new Metrics();

        for (int n = 0; n <= 129; n++) {
            for (int trial = 0; trial < 2; trial++) {
                // Narrow range [-15, 15] (high duplicate density)
                int[] narrow = new int[n];
                for (int i = 0; i < n; i++) {
                    narrow[i] = rng.nextInt(31) - 15;
                }
                verifyAllAlgorithmsMatchArraysSort(all, narrow, m, "narrow n=" + n + " trial=" + trial);

                // Full 32-bit int range
                int[] fullRange = new int[n];
                for (int i = 0; i < n; i++) {
                    fullRange[i] = rng.nextInt();
                }
                verifyAllAlgorithmsMatchArraysSort(all, fullRange, m, "fullInt n=" + n + " trial=" + trial);
            }
        }

        pass("Exhaustive randomized fuzzing across sizes n=0..129 (narrow [-15,15] & full int range)");
    }

    private static void verifyAllAlgorithmsMatchArraysSort(
            List<SortingAlgorithm> algos, int[] base, Metrics m, String label) {
        int[] expected = base.clone();
        Arrays.sort(expected);
        for (SortingAlgorithm algo : algos) {
            int[] actual = base.clone();
            m.reset();
            algo.sort(actual, m);
            assert Arrays.equals(actual, expected) :
                algo.getName() + " mismatch on " + label;
            if (base.length <= 1) {
                assert m.comparisons == 0L && m.swaps == 0L :
                    algo.getName() + " non-zero ops on trivial " + label;
            } else {
                assert m.comparisons >= 1L && m.swaps >= 0L :
                    algo.getName() + " invalid metrics on " + label;
            }
        }
    }

    /**
     * 4. All 5 DataGenerator Distributions & Large-Scale Correctness:
     * - All 6 algorithms across all 5 DataTypes at N = 1,000 and N = 10,000.
     * - All 5 O(n log n) variants across all 5 DataTypes at N = 100,000.
     * - All 5 O(n log n) variants on RANDOM and FEW_UNIQUE at N = 1,000,000.
     */
    private static void testDistributionsAndLargeScale() {
        List<SortingAlgorithm> all6 = LogLinearSorts.allVariants();
        List<SortingAlgorithm> fast5 = LogLinearSorts.variants();
        Metrics m = new Metrics();

        // N = 1,000 and N = 10,000 for all 6 algorithms across all 5 DataTypes
        int[] mediumSizes = {1_000, 10_000};
        for (int size : mediumSizes) {
            for (DataType type : DataType.values()) {
                int[] base = DataGenerator.generate(type, size);
                int[] expected = base.clone();
                Arrays.sort(expected);

                for (SortingAlgorithm algo : all6) {
                    int[] actual = base.clone();
                    m.reset();
                    algo.sort(actual, m);
                    assert Arrays.equals(actual, expected) :
                        algo.getName() + " failed on " + type + " at N=" + size;
                    assert m.comparisons > 0L :
                        algo.getName() + " recorded 0 comparisons on " + type + " at N=" + size;
                }
            }
        }

        // N = 100,000 for all 5 O(n log n) variants across all 5 DataTypes
        int size100k = 100_000;
        for (DataType type : DataType.values()) {
            int[] base = DataGenerator.generate(type, size100k);
            int[] expected = base.clone();
            Arrays.sort(expected);

            for (SortingAlgorithm algo : fast5) {
                int[] actual = base.clone();
                m.reset();
                algo.sort(actual, m);
                assert Arrays.equals(actual, expected) :
                    algo.getName() + " failed on " + type + " at N=" + size100k;
                assert m.comparisons > 0L && m.comparisons < 10_000_000L :
                    algo.getName() + " unexpected comparison count on " + type
                        + " at N=100,000: " + m.comparisons;
            }
        }

        // N = 1,000,000 for all 5 O(n log n) variants on RANDOM and FEW_UNIQUE
        int size1M = 1_000_000;
        DataType[] millionTypes = {DataType.RANDOM, DataType.FEW_UNIQUE};
        for (DataType type : millionTypes) {
            int[] base = DataGenerator.generate(type, size1M);
            int[] expected = base.clone();
            Arrays.sort(expected);

            for (SortingAlgorithm algo : fast5) {
                int[] actual = base.clone();
                m.reset();
                algo.sort(actual, m);
                assert Arrays.equals(actual, expected) :
                    algo.getName() + " failed on " + type + " at N=" + size1M;
                assert m.comparisons > 0L && m.comparisons < 100_000_000L :
                    algo.getName() + " unexpected comparison count on " + type
                        + " at N=1,000,000: " + m.comparisons;
            }
        }

        pass("All 5 DataTypes at N=1K/10K (all 6 algos), N=100K (5 variants), and N=1M RANDOM & FEW_UNIQUE");
    }

    /**
     * 5. Stack-Overflow Immunity & Pivot Sensitivity:
     * - QuickSort_FirstPivot on SORTED & REVERSED at N = 25,000: finishes without StackOverflowError,
     *   exact sorted output, peakRecursionDepth <= 32, and O(n^2) comparisons (> 200,000,000).
     * - QuickSort_MiddlePivot, QuickSort_RandomPivot, QuickSort_MedianOfThree on SORTED N = 25,000:
     *   < 1,000,000 comparisons (> 200x fewer comparisons than QuickSort_FirstPivot).
     * - RANDOM N = 50,000: QuickSort_MedianOfThree has fewer comparisons than QuickSort_FirstPivot
     *   and QuickSort_RandomPivot, and far fewer swaps than HeapSort.
     */
    private static void testPivotSensitivityAndStackSafety() {
        SortingAlgorithm firstPivot = algoByName("QuickSort_FirstPivot");
        SortingAlgorithm middlePivot = algoByName("QuickSort_MiddlePivot");
        SortingAlgorithm randomPivot = algoByName("QuickSort_RandomPivot");
        SortingAlgorithm median3 = algoByName("QuickSort_MedianOfThree");
        SortingAlgorithm heapSort = algoByName("HeapSort");

        assert firstPivot instanceof StackTrackable :
            "QuickSort_FirstPivot must implement LogLinearSorts.StackTrackable";

        int n25k = 25_000;
        Metrics m = new Metrics();

        // QuickSort_FirstPivot on SORTED N = 25,000
        int[] sortedBase = DataGenerator.generate(DataType.SORTED, n25k);
        int[] expectedSorted = sortedBase.clone();
        Arrays.sort(expectedSorted);

        int[] actualFirstSorted = sortedBase.clone();
        m.reset();
        firstPivot.sort(actualFirstSorted, m);
        long firstSortedCmp = m.comparisons;
        int firstSortedDepth = ((StackTrackable) firstPivot).getLastPeakRecursionDepth();
        assert Arrays.equals(actualFirstSorted, expectedSorted) :
            "QuickSort_FirstPivot failed correctness on SORTED N=25,000";
        assert firstSortedDepth >= 0 && firstSortedDepth <= 32 :
            "QuickSort_FirstPivot tail-call elimination failed on SORTED N=25,000: depth=" + firstSortedDepth;
        assert firstSortedCmp > 200_000_000L :
            "Expected O(n^2) comparisons (>200M) for QuickSort_FirstPivot on SORTED N=25,000, got " + firstSortedCmp;

        // QuickSort_FirstPivot on REVERSED N = 25,000
        int[] reversedBase = DataGenerator.generate(DataType.REVERSED, n25k);
        int[] expectedReversed = reversedBase.clone();
        Arrays.sort(expectedReversed);

        int[] actualFirstReversed = reversedBase.clone();
        m.reset();
        firstPivot.sort(actualFirstReversed, m);
        long firstReversedCmp = m.comparisons;
        int firstReversedDepth = ((StackTrackable) firstPivot).getLastPeakRecursionDepth();
        assert Arrays.equals(actualFirstReversed, expectedReversed) :
            "QuickSort_FirstPivot failed correctness on REVERSED N=25,000";
        assert firstReversedDepth >= 0 && firstReversedDepth <= 32 :
            "QuickSort_FirstPivot tail-call elimination failed on REVERSED N=25,000: depth=" + firstReversedDepth;
        assert firstReversedCmp > 200_000_000L :
            "Expected O(n^2) comparisons (>200M) for QuickSort_FirstPivot on REVERSED N=25,000, got " + firstReversedCmp;

        // Safeguarded QuickSort variants on exact same SORTED N = 25,000 array
        SortingAlgorithm[] safeguardedQuicks = {middlePivot, randomPivot, median3};
        for (SortingAlgorithm qs : safeguardedQuicks) {
            int[] actual = sortedBase.clone();
            m.reset();
            qs.sort(actual, m);
            assert Arrays.equals(actual, expectedSorted) :
                qs.getName() + " failed correctness on SORTED N=25,000";
            assert m.comparisons < 1_000_000L :
                qs.getName() + " expected < 1,000,000 comparisons on SORTED N=25,000, got " + m.comparisons;
            assert firstSortedCmp > 200L * m.comparisons :
                qs.getName() + " did not achieve >200x fewer comparisons than FirstPivot ("
                    + m.comparisons + " vs " + firstSortedCmp + ")";
        }

        // RANDOM N = 50,000 comparison & swap sensitivity (Big-O paradox swap pillar)
        int n50k = 50_000;
        int[] random50k = DataGenerator.generate(DataType.RANDOM, n50k);
        int[] expected50k = random50k.clone();
        Arrays.sort(expected50k);

        int[] arrFirst = random50k.clone();
        m.reset();
        firstPivot.sort(arrFirst, m);
        long firstCmp50k = m.comparisons;
        assert Arrays.equals(arrFirst, expected50k);

        int[] arrRandom = random50k.clone();
        m.reset();
        randomPivot.sort(arrRandom, m);
        long randomCmp50k = m.comparisons;
        assert Arrays.equals(arrRandom, expected50k);

        int[] arrMed3 = random50k.clone();
        m.reset();
        median3.sort(arrMed3, m);
        long med3Cmp50k = m.comparisons;
        long med3Swp50k = m.swaps;
        assert Arrays.equals(arrMed3, expected50k);

        int[] arrHeap = random50k.clone();
        m.reset();
        heapSort.sort(arrHeap, m);
        long heapSwp50k = m.swaps;
        assert Arrays.equals(arrHeap, expected50k);

        assert med3Cmp50k < firstCmp50k :
            "Expected QuickSort_MedianOfThree comparisons (" + med3Cmp50k
                + ") < QuickSort_FirstPivot (" + firstCmp50k + ") on RANDOM N=50,000";
        assert med3Cmp50k < randomCmp50k :
            "Expected QuickSort_MedianOfThree comparisons (" + med3Cmp50k
                + ") < QuickSort_RandomPivot (" + randomCmp50k + ") on RANDOM N=50,000";
        assert med3Swp50k * 3L < heapSwp50k * 2L :
            "Expected QuickSort_MedianOfThree swaps (" + med3Swp50k
                + ") to be far fewer than HeapSort swaps (" + heapSwp50k + ") on RANDOM N=50,000";

        pass("Stack-overflow immunity (N=25,000 depth <= 32), >200x pivot speedup & HeapSort swap gap");
    }

    /**
     * 6. RAM & Stack Allocation Verification + Metrics Accumulation + RandomPivot Determinism.
     */
    private static void testRamAndStackProfiling() {
        SortingAlgorithm mergeSort = algoByName("MergeSort");
        SortingAlgorithm heapSort = algoByName("HeapSort");
        SortingAlgorithm median3 = algoByName("QuickSort_MedianOfThree");
        SortingAlgorithm middlePivot = algoByName("QuickSort_MiddlePivot");
        SortingAlgorithm randomPivot = algoByName("QuickSort_RandomPivot");

        // Warmup exact instances to guarantee zero class-init allocation during ThreadMXBean measurement
        int[] warmup = DataGenerator.generate(DataType.RANDOM, 1_000);
        mergeSort.sort(warmup.clone(), new Metrics());
        heapSort.sort(warmup.clone(), new Metrics());
        median3.sort(warmup.clone(), new Metrics());
        middlePivot.sort(warmup.clone(), new Metrics());

        int n100k = 100_000;
        int[] base100k = DataGenerator.generate(DataType.RANDOM, n100k);
        int[] expected100k = base100k.clone();
        Arrays.sort(expected100k);
        Metrics m = new Metrics();

        // MergeSort: O(n) heap buffer (~400,016 bytes) + O(log n) recursion stack (depth 15..25)
        int[] arrMerge = base100k.clone();
        m.reset();
        RamReport repMerge = LogLinearSorts.profileSortWithRam(mergeSort, arrMerge, m);
        assert Arrays.equals(arrMerge, expected100k) : "MergeSort failed sort inside profileSortWithRam";
        assert "MergeSort".equals(repMerge.algorithmName);
        assert repMerge.inputSize == n100k;
        assert repMerge.threadAllocatedBytes >= 400_000L && repMerge.threadAllocatedBytes < 450_000L :
            "MergeSort threadAllocatedBytes expected in [400000, 450000), got " + repMerge.threadAllocatedBytes;
        assert repMerge.peakRecursionDepth >= 15 && repMerge.peakRecursionDepth <= 25 :
            "MergeSort peakRecursionDepth expected in [15, 25], got " + repMerge.peakRecursionDepth;
        assert repMerge.estimatedStackBytes > 0L :
            "MergeSort estimatedStackBytes must be > 0, got " + repMerge.estimatedStackBytes;
        assert repMerge.totalAuxiliaryBytes >= repMerge.threadAllocatedBytes :
            "MergeSort totalAuxiliaryBytes (" + repMerge.totalAuxiliaryBytes
                + ") < threadAllocatedBytes (" + repMerge.threadAllocatedBytes + ")";

        // HeapSort: 0 bytes on heap, 0 recursion depth, 0 totalAuxiliaryBytes (true O(1) space)
        int[] arrHeap = base100k.clone();
        m.reset();
        RamReport repHeap = LogLinearSorts.profileSortWithRam(heapSort, arrHeap, m);
        assert Arrays.equals(arrHeap, expected100k) : "HeapSort failed sort inside profileSortWithRam";
        assert "HeapSort".equals(repHeap.algorithmName);
        assert repHeap.inputSize == n100k;
        assert repHeap.threadAllocatedBytes == 0L :
            "HeapSort expected 0 threadAllocatedBytes, got " + repHeap.threadAllocatedBytes;
        assert repHeap.peakRecursionDepth == 0 :
            "HeapSort expected 0 peakRecursionDepth, got " + repHeap.peakRecursionDepth;
        assert repHeap.estimatedStackBytes == 0L :
            "HeapSort expected 0 estimatedStackBytes, got " + repHeap.estimatedStackBytes;
        assert repHeap.totalAuxiliaryBytes == 0L :
            "HeapSort expected 0 totalAuxiliaryBytes, got " + repHeap.totalAuxiliaryBytes;

        // QuickSort_MedianOfThree: 0 bytes on heap, peakRecursionDepth in [1, 40]
        int[] arrMed3 = base100k.clone();
        m.reset();
        RamReport repMed3 = LogLinearSorts.profileSortWithRam(median3, arrMed3, m);
        assert Arrays.equals(arrMed3, expected100k) : "QuickSort_MedianOfThree failed sort inside profileSortWithRam";
        assert "QuickSort_MedianOfThree".equals(repMed3.algorithmName);
        assert repMed3.inputSize == n100k;
        assert repMed3.threadAllocatedBytes == 0L :
            "QuickSort_MedianOfThree expected 0 threadAllocatedBytes, got " + repMed3.threadAllocatedBytes;
        assert repMed3.peakRecursionDepth >= 1 && repMed3.peakRecursionDepth <= 40 :
            "QuickSort_MedianOfThree peakRecursionDepth expected in [1, 40], got " + repMed3.peakRecursionDepth;
        assert repMed3.estimatedStackBytes > 0L && repMed3.totalAuxiliaryBytes == repMed3.estimatedStackBytes :
            "QuickSort_MedianOfThree auxiliary stack bytes mismatch: stack=" + repMed3.estimatedStackBytes
                + ", total=" + repMed3.totalAuxiliaryBytes;

        // QuickSort_MiddlePivot: 0 bytes on heap, peakRecursionDepth in [1, 40]
        int[] arrMid = base100k.clone();
        m.reset();
        RamReport repMid = LogLinearSorts.profileSortWithRam(middlePivot, arrMid, m);
        assert Arrays.equals(arrMid, expected100k) : "QuickSort_MiddlePivot failed sort inside profileSortWithRam";
        assert "QuickSort_MiddlePivot".equals(repMid.algorithmName);
        assert repMid.inputSize == n100k;
        assert repMid.threadAllocatedBytes == 0L :
            "QuickSort_MiddlePivot expected 0 threadAllocatedBytes, got " + repMid.threadAllocatedBytes;
        assert repMid.peakRecursionDepth >= 1 && repMid.peakRecursionDepth <= 40 :
            "QuickSort_MiddlePivot peakRecursionDepth expected in [1, 40], got " + repMid.peakRecursionDepth;
        assert repMid.estimatedStackBytes > 0L && repMid.totalAuxiliaryBytes == repMid.estimatedStackBytes :
            "QuickSort_MiddlePivot auxiliary stack bytes mismatch: stack=" + repMid.estimatedStackBytes
                + ", total=" + repMid.totalAuxiliaryBytes;
        assert m.comparisons > 0L && m.timeMs > 0.0 :
            "profileSortWithRam must populate Metrics comparisons and positive timeMs";

        // profileSortWithRam null array & null Metrics safety
        RamReport repNullArr = LogLinearSorts.profileSortWithRam(heapSort, null, null);
        assert repNullArr.inputSize == 0 && repNullArr.totalAuxiliaryBytes == 0L;

        // Metrics accumulation (without reset()) and clean reset (with reset()) across all 6 algorithms
        int[] sample1k = DataGenerator.generate(DataType.RANDOM, 1_000);
        for (SortingAlgorithm algo : LogLinearSorts.allVariants()) {
            m.reset();
            algo.sort(sample1k.clone(), m);
            long cmp1 = m.comparisons;
            long swp1 = m.swaps;
            assert cmp1 > 0L && swp1 > 0L : algo.getName() + " expected positive metrics on RANDOM N=1,000";

            // Second sort WITHOUT reset() must accumulate
            algo.sort(sample1k.clone(), m);
            assert m.comparisons == 2L * cmp1 && m.swaps == 2L * swp1 :
                algo.getName() + " failed Metrics accumulation without reset(): expected cmp="
                    + (2L * cmp1) + ", got " + m.comparisons;

            // With reset(), counters return to 0 and subsequent run reproduces exact single-run counts
            m.timeMs = 12.34;
            m.reset();
            assert m.comparisons == 0L && m.swaps == 0L && m.timeMs == 0.0 :
                "Metrics.reset() failed to zero fields";
            algo.sort(sample1k.clone(), m);
            assert m.comparisons == cmp1 && m.swaps == swp1 :
                algo.getName() + " failed deterministic count after Metrics.reset()";
        }

        // QuickSort_RandomPivot strict determinism across all 5 DataTypes at N = 10,000
        for (DataType type : DataType.values()) {
            int[] input = DataGenerator.generate(type, 10_000);
            Metrics m1 = new Metrics();
            Metrics m2 = new Metrics();
            int[] run1 = input.clone();
            int[] run2 = input.clone();

            randomPivot.sort(run1, m1);
            randomPivot.sort(run2, m2);

            assert Arrays.equals(run1, run2) : "QuickSort_RandomPivot output mismatch on " + type;
            assert m1.comparisons == m2.comparisons && m1.swaps == m2.swaps :
                "QuickSort_RandomPivot non-deterministic metrics on " + type
                    + ": run1=(" + m1.comparisons + "," + m1.swaps + ") vs run2=("
                    + m2.comparisons + "," + m2.swaps + ")";
        }

        pass("RAM & stack profiling (MergeSort ~400KB, HeapSort 0B, QuickSort 0B heap), Metrics accumulation & determinism");
    }
}
