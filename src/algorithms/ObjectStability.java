package algorithms;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public class ObjectStability {

    public record Student(String id, String name, int score, String payload) {}

    /**
     * QuickSort (Lomuto partition) on Student[] by score.
     * Unstable: equal-score elements may lose relative order.
     */
    public static void quickSortUnstableByScore(Student[] arr, int low, int high) {
        if (low >= high) {
            return;
        }
        int p = partition(arr, low, high);
        quickSortUnstableByScore(arr, low, p - 1);
        quickSortUnstableByScore(arr, p + 1, high);
    }

    private static int partition(Student[] arr, int low, int high) {
        int pivot = arr[high].score();
        int i = low - 1;
        for (int j = low; j < high; j++) {
            if (arr[j].score() <= pivot) {
                i++;
                swap(arr, i, j);
            }
        }
        swap(arr, i + 1, high);
        return i + 1;
    }

    private static void swap(Student[] arr, int i, int j) {
        Student tmp = arr[i];
        arr[i] = arr[j];
        arr[j] = tmp;
    }

    public static boolean isStableByScore(Student[] preSortedByName, Student[] resultSortedByScore) {
        List<String> expectedOrder = Arrays.stream(preSortedByName)
                .sorted(Comparator.comparingInt(Student::score))
                .map(Student::id)
                .toList();

        List<String> actualOrder = Arrays.stream(resultSortedByScore)
                .map(Student::id)
                .toList();

        return expectedOrder.equals(actualOrder);
    }

    public static boolean runStabilityCheck() {
        String heavyPayload = "X".repeat(512);
        Student[] base = {
            new Student("S1", "An",    85, heavyPayload),
            new Student("S2", "Binh",  90, heavyPayload),
            new Student("S3", "Chi",   85, heavyPayload),
            new Student("S4", "Dung",  90, heavyPayload),
            new Student("S5", "Em",    85, heavyPayload),
            new Student("S6", "Giang", 80, heavyPayload),
            new Student("S7", "Hoa",   85, heavyPayload)
        };

        Arrays.sort(base, Comparator.comparing(Student::name));

        Student[] timSorted = Arrays.copyOf(base, base.length);
        long t1 = System.nanoTime();
        Arrays.sort(timSorted, Comparator.comparingInt(Student::score));
        double timMs = (System.nanoTime() - t1) / 1_000_000.0;

        Student[] quickSorted = Arrays.copyOf(base, base.length);
        long t2 = System.nanoTime();
        quickSortUnstableByScore(quickSorted, 0, quickSorted.length - 1);
        double quickMs = (System.nanoTime() - t2) / 1_000_000.0;

        boolean timStable = isStableByScore(base, timSorted);
        boolean quickStable = isStableByScore(base, quickSorted);

        System.out.println("=== OBJECT STABILITY CHECK (Student with 512-byte payload) ===");
        System.out.printf("TimSort   (Arrays.sort): stable = %s (%.4f ms)%n", timStable ? "PASS" : "FAIL", timMs);
        System.out.printf("QuickSort (Custom)     : stable = %s (%.4f ms)%n", quickStable ? "PASS" : "FAIL", quickMs);

        return timStable && !quickStable;
    }

    public static void main(String[] args) {
        boolean verified = runStabilityCheck();
        System.out.println("Overall stability verification: " + (verified ? "VERIFIED" : "CHECK_MANUALLY"));
    }
}