import algorithms.QuadraticSorts.BubbleSort;
import algorithms.QuadraticSorts.InsertionSort;
import algorithms.QuadraticSorts.SelectionSort;
import core.DataGenerator;
import core.DataType;
import core.Metrics;
import core.SortingAlgorithm;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

/**
 * Pure-Java assertion test suite for Module 1 (core contracts, DataGenerator, QuadraticSorts).
 * Run with: java -ea -cp out TestM1
 */
public class TestM1 {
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

        testCoreContracts();
        testDataGeneratorDeterminismAndImmutability();
        testDataGeneratorInvariantsAndSizes();
        testSortEdgeCases();
        testSortAllDistributions();
        testMetricAccuracyAndReset();

        System.out.println("ALL TESTS PASSED: " + passedCount + " test groups verified.");
    }

    private static void testCoreContracts() throws Exception {
        // Metrics fields and reset()
        Field comparisons = Metrics.class.getField("comparisons");
        Field swaps = Metrics.class.getField("swaps");
        Field timeMs = Metrics.class.getField("timeMs");
        assert Modifier.isPublic(comparisons.getModifiers()) && comparisons.getType() == long.class;
        assert Modifier.isPublic(swaps.getModifiers()) && swaps.getType() == long.class;
        assert Modifier.isPublic(timeMs.getModifiers()) && timeMs.getType() == double.class;
        Method reset = Metrics.class.getMethod("reset");
        assert Modifier.isPublic(reset.getModifiers()) && reset.getReturnType() == void.class;

        // SortingAlgorithm interface methods
        Method getName = SortingAlgorithm.class.getMethod("getName");
        Method sort = SortingAlgorithm.class.getMethod("sort", int[].class, Metrics.class);
        assert getName.getReturnType() == String.class;
        assert sort.getReturnType() == void.class;

        // DataType exact 5 constants
        DataType[] constants = DataType.values();
        assert constants.length == 5 : "Expected 5 DataType constants, got " + constants.length;
        List<DataType> list = Arrays.asList(constants);
        assert list.contains(DataType.RANDOM);
        assert list.contains(DataType.SORTED);
        assert list.contains(DataType.NEARLY_SORTED);
        assert list.contains(DataType.REVERSED);
        assert list.contains(DataType.FEW_UNIQUE);
        assert constants[0] == DataType.RANDOM;
        assert constants[1] == DataType.SORTED;
        assert constants[2] == DataType.NEARLY_SORTED;
        assert constants[3] == DataType.REVERSED;
        assert constants[4] == DataType.FEW_UNIQUE;

        pass("Core contracts (Metrics, SortingAlgorithm, DataType)");
    }

    private static void testDataGeneratorDeterminismAndImmutability() {
        for (DataType type : DataType.values()) {
            int[] first = DataGenerator.generate(type, 1000);
            int[] second = DataGenerator.generate(type, 1000);
            assert first.length == 1000;
            assert second.length == 1000;
            assert first != second : "generate() must return a fresh array";
            assert Arrays.equals(first, second) : "Determinism failed for " + type;

            int[] snapshot = first.clone();
            first[0] = -999_999;
            first[first.length - 1] = 999_999;

            int[] third = DataGenerator.generate(type, 1000);
            assert Arrays.equals(snapshot, third) : "Cache mutation leaked for " + type;
        }
        pass("DataGenerator determinism & cloning immutability");
    }

    private static void testDataGeneratorInvariantsAndSizes() {
        // Check NEARLY_SORTED disorder vs RANDOM at size 1000
        int[] nearly = DataGenerator.generate(DataType.NEARLY_SORTED, 1000);
        int[] random = DataGenerator.generate(DataType.RANDOM, 1000);
        long nearlyInversions = countInversionsQuadratic(nearly);
        long randomInversions = countInversionsQuadratic(random);
        assert nearlyInversions > 0 : "NEARLY_SORTED should have non-zero inversions";
        assert nearlyInversions < randomInversions / 10 :
            "NEARLY_SORTED inversions (" + nearlyInversions + ") not far fewer than RANDOM (" + randomInversions + ")";

        // Check all 6 supported sizes
        int[] expectedSizes = {1_000, 10_000, 50_000, 100_000, 500_000, 1_000_000};
        assert Arrays.equals(DataGenerator.SUPPORTED_SIZES, expectedSizes) : "SUPPORTED_SIZES mismatch";

        for (int size : DataGenerator.SUPPORTED_SIZES) {
            for (DataType type : DataType.values()) {
                int[] arr = DataGenerator.generate(type, size);
                assert arr != null && arr.length == size : "Size mismatch for " + type + " at " + size;
                verifyDistributionInvariants(type, arr);
            }
        }
        pass("DataGenerator invariants across all 6 supported sizes");
    }

    private static void verifyDistributionInvariants(DataType type, int[] arr) {
        int n = arr.length;
        switch (type) {
            case SORTED:
                for (int i = 0; i < n - 1; i++) {
                    assert arr[i] <= arr[i + 1] : "SORTED violated at index " + i;
                }
                break;
            case REVERSED:
                for (int i = 0; i < n - 1; i++) {
                    assert arr[i] >= arr[i + 1] : "REVERSED violated at index " + i;
                }
                break;
            case FEW_UNIQUE:
                for (int v : arr) {
                    assert v >= 0 && v <= 10 : "FEW_UNIQUE out of [0, 10]: " + v;
                }
                break;
            case NEARLY_SORTED:
                boolean[] seen = new boolean[n];
                int outOfPlace = 0;
                for (int i = 0; i < n; i++) {
                    int v = arr[i];
                    assert v >= 0 && v < n : "NEARLY_SORTED value out of range: " + v;
                    assert !seen[v] : "NEARLY_SORTED duplicate value: " + v;
                    seen[v] = true;
                    if (v != i) {
                        outOfPlace++;
                    }
                }
                assert outOfPlace > 0 && outOfPlace <= Math.max(2, (int) Math.round(n * 0.15)) :
                    "NEARLY_SORTED unexpected disorder count: " + outOfPlace + " for n=" + n;
                break;
            case RANDOM:
                // Length and non-null already checked; ensure values are non-negative within [0, max(1, n))
                int bound = Math.max(1, n);
                for (int v : arr) {
                    assert v >= 0 && v < bound : "RANDOM value out of [0, " + bound + "): " + v;
                }
                break;
        }
    }

    private static long countInversionsQuadratic(int[] arr) {
        long inv = 0;
        for (int i = 0; i < arr.length; i++) {
            for (int j = i + 1; j < arr.length; j++) {
                if (arr[i] > arr[j]) {
                    inv++;
                }
            }
        }
        return inv;
    }

    private static void testSortEdgeCases() {
        SortingAlgorithm[] algos = {new BubbleSort(), new SelectionSort(), new InsertionSort()};
        int[][] edgeCases = {
            {},
            {42},
            {1, 2},
            {2, 1},
            {3, 1, 3, 2, 1, 2, 3},
            {-5, 0, -10, 3, -1, 2, -5}
        };

        Metrics m = new Metrics();
        for (SortingAlgorithm algo : algos) {
            assert algo.getName() != null && !algo.getName().isEmpty();
            for (int[] base : edgeCases) {
                int[] actual = base.clone();
                int[] expected = base.clone();
                Arrays.sort(expected);

                m.reset();
                algo.sort(actual, m);
                assert Arrays.equals(actual, expected) :
                    algo.getName() + " failed edge case: " + Arrays.toString(base);
            }
        }
        pass("QuadraticSorts edge cases (empty, 1-el, 2-el, duplicates, negatives)");
    }

    private static void testSortAllDistributions() {
        SortingAlgorithm[] algos = {new BubbleSort(), new SelectionSort(), new InsertionSort()};
        int[] sizes = {100, 1_000};
        Metrics m = new Metrics();

        for (int size : sizes) {
            for (DataType type : DataType.values()) {
                int[] base = DataGenerator.generate(type, size);
                int[] expected = base.clone();
                Arrays.sort(expected);

                for (SortingAlgorithm algo : algos) {
                    int[] actual = base.clone();
                    m.reset();
                    algo.sort(actual, m);
                    assert Arrays.equals(actual, expected) :
                        algo.getName() + " failed on " + type + " size=" + size;
                }
            }
        }
        pass("QuadraticSorts correctness on all 5 DataTypes at sizes 100 and 1,000");
    }

    private static void testMetricAccuracyAndReset() {
        BubbleSort bubble = new BubbleSort();
        SelectionSort selection = new SelectionSort();
        InsertionSort insertion = new InsertionSort();
        Metrics m = new Metrics();

        int[] sorted5 = {1, 2, 3, 4, 5};
        int[] reversed5 = {5, 4, 3, 2, 1};

        // Sorted [1, 2, 3, 4, 5]
        m.reset();
        bubble.sort(sorted5.clone(), m);
        assert m.comparisons == 4 && m.swaps == 0 :
            "BubbleSort sorted metrics mismatch: cmp=" + m.comparisons + ", swp=" + m.swaps;

        m.reset();
        selection.sort(sorted5.clone(), m);
        assert m.comparisons == 10 && m.swaps == 0 :
            "SelectionSort sorted metrics mismatch: cmp=" + m.comparisons + ", swp=" + m.swaps;

        m.reset();
        insertion.sort(sorted5.clone(), m);
        assert m.comparisons == 4 && m.swaps == 0 :
            "InsertionSort sorted metrics mismatch: cmp=" + m.comparisons + ", swp=" + m.swaps;

        // Reversed [5, 4, 3, 2, 1]
        m.reset();
        bubble.sort(reversed5.clone(), m);
        assert m.comparisons == 10 && m.swaps == 10 :
            "BubbleSort reversed metrics mismatch: cmp=" + m.comparisons + ", swp=" + m.swaps;

        m.reset();
        selection.sort(reversed5.clone(), m);
        assert m.comparisons == 10 && m.swaps == 2 :
            "SelectionSort reversed metrics mismatch: cmp=" + m.comparisons + ", swp=" + m.swaps;

        m.reset();
        insertion.sort(reversed5.clone(), m);
        assert m.comparisons == 10 && m.swaps == 14 :
            "InsertionSort reversed metrics mismatch: cmp=" + m.comparisons + ", swp=" + m.swaps;

        // Metrics.reset()
        m.comparisons = 123;
        m.swaps = 456;
        m.timeMs = 78.9;
        m.reset();
        assert m.comparisons == 0 && m.swaps == 0 && m.timeMs == 0.0 : "Metrics.reset() failed";

        pass("Metric accuracy on analytical cases & Metrics.reset()");
    }
}
