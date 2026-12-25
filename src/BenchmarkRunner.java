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
        int maxSize = Integer.MAX_VALUE;
        int measuredRuns = MEASURED_RUNS;
        int warmupRuns = WARMUP_RUNS;
        boolean skipQuadratic = true;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--max-size":
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --max-size");
                    }
                    maxSize = Integer.parseInt(args[++i]);
                    if (maxSize <= 0) {
                        throw new IllegalArgumentException("--max-size must be > 0");
                    }
                    break;
                case "--runs":
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --runs");
                    }
                    measuredRuns = Integer.parseInt(args[++i]);
                    if (measuredRuns <= 0) {
                        throw new IllegalArgumentException("--runs must be > 0");
                    }
                    break;
                case "--warmup":
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for --warmup");
                    }
                    warmupRuns = Integer.parseInt(args[++i]);
                    if (warmupRuns < 0) {
                        throw new IllegalArgumentException("--warmup must be >= 0");
                    }
                    break;
                case "--no-skip":
                    skipQuadratic = false;
                    break;
                default:
                    throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        Files.createDirectories(Path.of("results"));
        writeEnvInfo(Path.of("results/env_info.txt"));

        ObjectStability.runStabilityCheck();

        List<SortingAlgorithm> algorithms = new ArrayList<>();
        algorithms.add(new QuadraticSorts.BubbleSort());
        algorithms.add(new QuadraticSorts.SelectionSort());
        algorithms.add(new QuadraticSorts.InsertionSort());
        algorithms.add(new QuadraticSorts.ShellSort());
        algorithms.addAll(LogLinearSorts.allVariants());
        algorithms.addAll(LinearAndHybrid.variants());

        int warmupSize = Math.min(WARMUP_SIZE, maxSize);
        Path csvPath = Path.of("results/benchmark_data.csv");
        try (PrintWriter out = new PrintWriter(new FileWriter(csvPath.toFile()))) {
            out.println("Algorithm,DataType,Size,Time_ms,Comparisons,Swaps");

            for (int size : DataGenerator.SUPPORTED_SIZES) {
                if (size > maxSize) {
                    continue;
                }
                for (DataType type : DataType.values()) {
                    int[] baseArray = DataGenerator.generate(type, size);

                    for (SortingAlgorithm algo : algorithms) {
                        String algoName = algo.getName();

                        if (skipQuadratic && shouldSkipQuadratic(algo, algoName, type) && size > QUADRATIC_SIZE_LIMIT) {
                            out.printf("%s,%s,%d,TIMEOUT_SKIPPED,0,0%n", algoName, type.name(), size);
                            continue;
                        }

                        // JVM warm-up (discard metrics)
                        boolean unsupported = false;
                        if (warmupRuns > 0) {
                            int[] warmupBase = DataGenerator.generate(type, warmupSize);
                            Metrics dummy = new Metrics();
                            for (int w = 0; w < warmupRuns; w++) {
                                dummy.reset();
                                try {
                                    algo.sort(DataGenerator.cloneArray(warmupBase), dummy);
                                } catch (IllegalArgumentException ex) {
                                    out.printf("%s,%s,%d,UNSUPPORTED_SPAN,0,0%n", algoName, type.name(), size);
                                    unsupported = true;
                                    break;
                                }
                            }
                        }
                        if (unsupported) {
                            continue;
                        }

                        // Measured trials
                        double[] times = new double[measuredRuns];
                        long totalComparisons = 0;
                        long totalSwaps = 0;

                        for (int r = 0; r < measuredRuns; r++) {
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
                        double medianMs = times[measuredRuns / 2];

                        long avgCmp = (totalComparisons < 0) ? -1 : (totalComparisons / measuredRuns);
                        long avgSwap = (totalSwaps < 0) ? -1 : (totalSwaps / measuredRuns);

                        out.printf(Locale.US, "%s,%s,%d,%.4f,%d,%d%n",
                                algoName, type.name(), size, medianMs, avgCmp, avgSwap);
                    }
                }
                System.gc();
                System.out.printf("[Benchmark] Completed N=%d%n", size);
                System.out.flush();
            }
        }

        System.out.println("Benchmark complete. Saved to " + csvPath.toAbsolutePath());
    }

    private static boolean shouldSkipQuadratic(SortingAlgorithm algo, String name, DataType type) {
        if (LogLinearSorts.isWorstCaseQuadratic(algo)) {
            return type == DataType.SORTED
                    || type == DataType.NEARLY_SORTED
                    || type == DataType.REVERSED;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("selection")) {
            return true;
        }
        if (lower.contains("bubble") || lower.contains("insertion")) {
            return type == DataType.RANDOM
                    || type == DataType.REVERSED
                    || type == DataType.FEW_UNIQUE;
        }
        return false;
    }

    private static void writeEnvInfo(Path target) throws IOException {
        String info = String.join(System.lineSeparator(),
                "OS: " + System.getProperty("os.name") + " " + System.getProperty("os.version"),
                "Arch: " + System.getProperty("os.arch"),
                "Available CPUs: " + Runtime.getRuntime().availableProcessors(),
                "Java Version: " + Runtime.version()
        );
        Files.writeString(target, info);
    }
}