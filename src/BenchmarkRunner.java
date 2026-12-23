import algorithms.LinearAndHybrid;
import algorithms.LogLinearSorts;
import algorithms.ObjectStability;
import algorithms.QuadraticSorts;
import core.DataGenerator;
import core.DataType;
import core.Metrics;
import core.SortingAlgorithm;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class BenchmarkRunner {
    private static final int WARMUP_RUNS = 5;
    private static final int WARMUP_SIZE = 5_000;
    private static final int MEASURED_RUNS = 5;
    private static final int QUADRATIC_SIZE_LIMIT = 100_000;

    public static void main(String[] args) throws IOException {
        Files.createDirectories(Path.of("results"));
        writeEnvInfo(Path.of("results/env_info.txt"));

        ObjectStability.runStabilityCheck();

        List<SortingAlgorithm> algorithms = new ArrayList<>();
        algorithms.add(new QuadraticSorts.BubbleSort());
        algorithms.add(new QuadraticSorts.SelectionSort());
        algorithms.add(new QuadraticSorts.InsertionSort());
        algorithms.addAll(LogLinearSorts.allVariants());
        algorithms.addAll(LinearAndHybrid.variants());

        Path csvPath = Path.of("results/benchmark_data.csv");
        try (PrintWriter out = new PrintWriter(new FileWriter(csvPath.toFile()))) {
            out.println("Algorithm,DataType,Size,Time_ms,Comparisons,Swaps");

            for (int size : DataGenerator.SUPPORTED_SIZES) {
                for (DataType type : DataType.values()) {
                    int[] baseArray = DataGenerator.generate(type, size);

                    for (SortingAlgorithm algo : algorithms) {
                        String algoName = algo.getName();

                        if (shouldSkipQuadratic(algo, algoName) && size > QUADRATIC_SIZE_LIMIT) {
                            out.printf("%s,%s,%d,TIMEOUT_SKIPPED,0,0%n", algoName, type.name(), size);
                            continue;
                        }

                        // JVM warm-up (discard metrics)
                        int[] warmupBase = DataGenerator.generate(type, WARMUP_SIZE);
                        Metrics dummy = new Metrics();
                        boolean unsupported = false;
                        for (int w = 0; w < WARMUP_RUNS; w++) {
                            dummy.reset();
                            try {
                                algo.sort(DataGenerator.cloneArray(warmupBase), dummy);
                            } catch (IllegalArgumentException ex) {
                                out.printf("%s,%s,%d,UNSUPPORTED_SPAN,0,0%n", algoName, type.name(), size);
                                unsupported = true;
                                break;
                            }
                        }
                        if (unsupported) {
                            continue;
                        }

                        // Measured trials
                        double[] times = new double[MEASURED_RUNS];
                        long totalComparisons = 0;
                        long totalSwaps = 0;

                        for (int r = 0; r < MEASURED_RUNS; r++) {
                            int[] copy = DataGenerator.cloneArray(baseArray);
                            Metrics m = new Metrics();
                            m.reset();

                            long startNs = System.nanoTime();
                            try {
                                algo.sort(copy, m);
                            } catch (IllegalArgumentException ex) {
                                out.printf("%s,%s,%d,UNSUPPORTED_SPAN,0,0%n", algoName, type.name(), size);
                                unsupported = true;
                                break;
                            }
                            long elapsedNs = System.nanoTime() - startNs;

                            times[r] = elapsedNs / 1_000_000.0;
                            totalComparisons += m.comparisons;
                            totalSwaps += m.swaps;
                        }
                        if (unsupported) {
                            continue;
                        }

                        Arrays.sort(times);
                        double medianMs = times[MEASURED_RUNS / 2];

                        long avgCmp = (totalComparisons < 0) ? -1 : (totalComparisons / MEASURED_RUNS);
                        long avgSwap = (totalSwaps < 0) ? -1 : (totalSwaps / MEASURED_RUNS);

                        out.printf(Locale.US, "%s,%s,%d,%.4f,%d,%d%n",
                                algoName, type.name(), size, medianMs, avgCmp, avgSwap);
                    }
                }
                System.gc();
            }
        }

        System.out.println("Benchmark complete. Saved to " + csvPath.toAbsolutePath());
    }

    private static boolean shouldSkipQuadratic(SortingAlgorithm algo, String name) {
        if (LogLinearSorts.isWorstCaseQuadratic(algo)) {
            return true;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("bubble") || lower.contains("selection") || lower.contains("insertion");
    }

    private static void writeEnvInfo(Path target) throws IOException {
        String info = String.join(System.lineSeparator(),
                "OS: " + System.getProperty("os.name") + " " + System.getProperty("os.version"),
                "Arch: " + System.getProperty("os.arch"),
                "Available CPUs: " + Runtime.getRuntime().availableProcessors(),
                "Java Version: " + System.runtimeVersion()
        );
        Files.writeString(target, info);
    }
}