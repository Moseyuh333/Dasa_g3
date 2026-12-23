import algorithms.LinearAndHybrid;
import algorithms.LogLinearSorts;
import algorithms.ObjectStability;
import algorithms.QuadraticSorts;
import core.DataGenerator;
import core.DataType;
import core.Metrics;
import core.SortingAlgorithm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java integration test suite across Modules 1-4.
 * Run with: java -ea -cp out TestIntegration
 */
public class TestIntegration {
    private static int passedGroups = 0;

    private static void pass(String label) {
        passedGroups++;
        System.out.println("[PASS] " + label);
    }

    public static void main(String[] args) throws IOException {
        boolean ea = false;
        assert (ea = true);
        if (!ea) {
            throw new IllegalStateException("Assertions must be enabled (-ea)");
        }

        List<SortingAlgorithm> algorithms = collectAllAlgorithms();
        verifyRegistry(algorithms);
        verifyEdgeCases(algorithms);
        verifyAllDistributionsAt1000(algorithms);
        verifyObjectStability();
        verifyCheckpoints();

        System.out.println("ALL INTEGRATION TESTS PASSED: " + passedGroups + " test groups verified.");
    }

    private static List<SortingAlgorithm> collectAllAlgorithms() {
        List<SortingAlgorithm> m1 = List.of(
                new QuadraticSorts.BubbleSort(),
                new QuadraticSorts.SelectionSort(),
                new QuadraticSorts.InsertionSort(),
                new QuadraticSorts.ShellSort()
        );
        List<SortingAlgorithm> m2 = LogLinearSorts.allVariants();
        List<SortingAlgorithm> m3 = LinearAndHybrid.variants();

        assert m1.size() == 4 : "Expected 4 M1 algorithms, got " + m1.size();
        assert m2.size() == 6 : "Expected 6 M2 algorithms, got " + m2.size();
        assert m3.size() == 7 : "Expected 7 M3 algorithms, got " + m3.size();

        List<SortingAlgorithm> all = new ArrayList<>(17);
        all.addAll(m1);
        all.addAll(m2);
        all.addAll(m3);
        assert all.size() == 17 : "Expected 17 total algorithms, got " + all.size();
        return all;
    }

    private static void verifyRegistry(List<SortingAlgorithm> algorithms) {
        Set<String> names = new HashSet<>();
        for (SortingAlgorithm algo : algorithms) {
            assert algo != null : "Algorithm instance must not be null";
            assert algo instanceof SortingAlgorithm : "Must implement core.SortingAlgorithm";
            String name = algo.getName();
            assert name != null && !name.trim().isEmpty() : "Algorithm name must be non-empty";
            assert names.add(name) : "Duplicate algorithm name: " + name;
        }
        assert names.size() == 17 : "Expected 17 unique algorithm names, got " + names.size();
        pass("Registry & contracts (17 unique SortingAlgorithm implementations)");
    }

    private static void verifyEdgeCases(List<SortingAlgorithm> algorithms) {
        int[][] edgeCases = {
                {},
                {42},
                {2, 1},
                {1, 2},
                {5, 5, 5, 5, 5},
                {9, 7, 5, 3, 1, 0, -2, -4},
                {-10, 0, -10, 5, -3, 5, 2, -1}
        };

        Metrics m = new Metrics();
        for (SortingAlgorithm algo : algorithms) {
            // Null array must not throw
            m.reset();
            algo.sort(null, m);

            for (int[] sample : edgeCases) {
                int[] actual = sample.clone();
                int[] expected = sample.clone();
                Arrays.sort(expected);

                m.reset();
                algo.sort(actual, m);
                assert Arrays.equals(actual, expected)
                        : algo.getName() + " failed edge case " + Arrays.toString(sample)
                        + " -> got " + Arrays.toString(actual);
            }
        }
        pass("Edge cases (null, empty, single, two-element, duplicates, reversed, negatives) across all 17 algorithms");
    }

    private static void verifyAllDistributionsAt1000(List<SortingAlgorithm> algorithms) {
        final int size = 1_000;
        Metrics m = new Metrics();
        for (DataType type : DataType.values()) {
            int[] base = DataGenerator.generate(type, size);
            int[] expected = base.clone();
            Arrays.sort(expected);

            for (SortingAlgorithm algo : algorithms) {
                int[] actual = DataGenerator.cloneArray(base);
                m.reset();
                algo.sort(actual, m);
                assert Arrays.equals(actual, expected)
                        : algo.getName() + " failed " + type + " at size " + size;
            }
        }
        pass("All 5 DataTypes at N = 1,000 match Arrays.sort() across all 17 algorithms");
    }

    private static void verifyObjectStability() {
        boolean stableCheck = ObjectStability.runStabilityCheck();
        assert stableCheck : "ObjectStability.runStabilityCheck() returned false";
        pass("ObjectStability.runStabilityCheck() verified");
    }

    private static void verifyCheckpoints() throws IOException {
        for (int i = 1; i <= 4; i++) {
            Path cp = Path.of("checkpoints", "checkpoint_m" + i + ".json");
            assert Files.exists(cp) : "Missing checkpoint file: " + cp;
            String content = Files.readString(cp, StandardCharsets.UTF_8);
            assert content.contains("READY_FOR_MERGE")
                    : "Checkpoint " + cp + " does not contain READY_FOR_MERGE";
        }
        pass("All 4 module checkpoints exist and report READY_FOR_MERGE");
    }
}
