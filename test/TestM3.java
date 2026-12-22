package algorithms;

import core.DataGenerator;
import core.DataType;
import core.Metrics;
import core.SortingAlgorithm;
import java.io.*;
import java.util.*;

public class TestM3 {
    static final List<SortingAlgorithm> sorts = LinearAndHybrid.variants();
    static int checks;

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }

    static void verify(int[] input) {
        int[] expected = input.clone();
        Arrays.sort(expected);
        boolean wide = input.length > 1 && (long) expected[input.length-1] - expected[0] > 10_000_000;
        for (SortingAlgorithm s : sorts) {
            int[] a = input.clone();
            Metrics m = new Metrics();
            boolean reject = wide && s instanceof LinearAndHybrid.CountingSort;
            try {
                m.reset();
                s.sort(a, m);
                check(!reject && Arrays.equals(a, expected), s.getName());
            } catch (IllegalArgumentException e) {
                check(reject && Arrays.equals(a, input), "unexpected rejection");
            }
        }
    }

    static void testNullInputs() {
        int[] input = new Random(42).ints(128, -256, 257).toArray();
        int[] expected = input.clone();
        Arrays.sort(expected);
        for (SortingAlgorithm s : sorts) {
            Metrics m = new Metrics();
            m.comparisons = 5;
            m.swaps = 3;
            m.timeMs = 1.5;
            s.sort(null, m);
            check(m.comparisons == 5 && m.swaps == 3 && m.timeMs == 1.5,
                    s.getName() + " changed metrics for a null array");
            s.sort(null, null);

            int[] actual = input.clone();
            s.sort(actual, null);
            check(Arrays.equals(actual, expected), s.getName() + " failed without metrics");
        }
    }

    static void tests() {
        testNullInputs();
        int min = Integer.MIN_VALUE, max = Integer.MAX_VALUE;
        for (int[] a : new int[][]{{}, {1}, {2,1}, {0,0,0}, {min,min+1,min}, {max,max-2},
                {max,min,-1,0,256,-256,255,-255}, {-5,9999995}, {-5,9999996}}) verify(a);
        Random rng = new Random(7);
        for (int n = 0; n <= 256; n++) {
            verify(rng.ints(n,-32,33).toArray());
            verify(rng.ints(n).toArray());
        }
        Metrics m = new Metrics();
        new LinearAndHybrid.CountingSort().sort(new int[]{3,-2,3},m);
        check(m.swaps == 3 && m.comparisons == 0, "counting metrics");
        m.reset();
        new LinearAndHybrid.RadixSortLSD().sort(new int[]{3,-2,3},m);
        check(m.swaps == 12 && m.comparisons == 0, "radix metrics");
        for (int k : new int[]{8,16,32,64}) {
            int[] a = new int[k];
            for (int i=0; i<k; i++) a[i]=k-i;
            m.reset();
            new LinearAndHybrid.HybridQuickSort(k).sort(a,m);
            check(m.swaps == k*(k-1)/2 && m.comparisons == m.swaps, "threshold");
        }
        try {
            new LinearAndHybrid.HybridQuickSort(0);
            throw new AssertionError("K=0");
        } catch (IllegalArgumentException expected) { checks++; }
        System.out.println("Passed " + checks + " checks");
    }

    // Run without arguments for tests only, or give a CSV path to benchmark.
    public static void main(String[] args) throws IOException {
        tests();
        for (DataType type : DataType.values()) {
            verify(DataGenerator.generate(type, 1_000));
        }
        System.out.println("Passed all five core.DataGenerator distributions");
        if (args.length == 0) return;

        Random order = new Random(43);
        List<SortingAlgorithm> shuffled = new ArrayList<>(sorts);
        for (int i = 0; i < 3; i++) {
            for (DataType type : DataType.values()) {
                verify(DataGenerator.generate(type, 5_000));
            }
        }
        try (PrintWriter out = new PrintWriter(args[0])) {
            out.println("Algorithm,DataType,Size,Time_ms,Comparisons,Swaps");
            for (int n : DataGenerator.SUPPORTED_SIZES) {
                for (DataType type : DataType.values()) {
                    int[] input = DataGenerator.generate(type, n);
                    int[] expected = input.clone();
                    Arrays.sort(expected);
                    Metrics m = new Metrics();
                    for (int trial = 0; trial < 5; trial++) {
                        Collections.shuffle(shuffled, order);
                        for (SortingAlgorithm s : shuffled) {
                            int[] a = input.clone();
                            m.reset();
                            long start = System.nanoTime();
                            s.sort(a, m);
                            m.timeMs = (System.nanoTime() - start) / 1e6;
                            check(Arrays.equals(a, expected), s.getName());
                            out.printf(Locale.ROOT, "%s,%s,%d,%.6f,%d,%d%n",
                                    s.getName(), type, n, m.timeMs, m.comparisons, m.swaps);
                        }
                    }
                }
                out.flush();
                System.out.println("Verified n=" + n);
            }
            if (out.checkError()) throw new IOException("CSV write failed");
        }
    }
}
