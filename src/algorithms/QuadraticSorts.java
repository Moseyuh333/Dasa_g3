package algorithms;

import core.Metrics;
import core.SortingAlgorithm;

/**
 * Instrumented implementations of O(n^2) comparison-based sorting algorithms,
 * plus Knuth-gap ShellSort as an adaptive gap-based insertion sort extension.
 */
public class QuadraticSorts {

    private static void swap(int[] arr, int i, int j) {
        int tmp = arr[i];
        arr[i] = arr[j];
        arr[j] = tmp;
    }

    /**
     * Bubble Sort with early-exit optimization when a pass performs no swaps.
     */
    public static class BubbleSort implements SortingAlgorithm {
        @Override
        public String getName() {
            return "BubbleSort";
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            if (arr == null || arr.length <= 1) {
                return;
            }
            if (m == null) {
                m = new Metrics();
            }

            int n = arr.length;
            for (int i = 0; i < n - 1; i++) {
                boolean swapped = false;
                for (int j = 0; j < n - 1 - i; j++) {
                    m.comparisons++;
                    if (arr[j] > arr[j + 1]) {
                        swap(arr, j, j + 1);
                        m.swaps++;
                        swapped = true;
                    }
                }
                if (!swapped) {
                    break;
                }
            }
        }
    }

    /**
     * Selection Sort performing at most n - 1 swaps.
     */
    public static class SelectionSort implements SortingAlgorithm {
        @Override
        public String getName() {
            return "SelectionSort";
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            if (arr == null || arr.length <= 1) {
                return;
            }
            if (m == null) {
                m = new Metrics();
            }

            int n = arr.length;
            for (int i = 0; i < n - 1; i++) {
                int minIdx = i;
                for (int j = i + 1; j < n; j++) {
                    m.comparisons++;
                    if (arr[j] < arr[minIdx]) {
                        minIdx = j;
                    }
                }
                if (minIdx != i) {
                    swap(arr, i, minIdx);
                    m.swaps++;
                }
            }
        }
    }

    /**
     * Shift-based Insertion Sort with exact terminating-comparison and write instrumentation.
     */
    public static class InsertionSort implements SortingAlgorithm {
        @Override
        public String getName() {
            return "InsertionSort";
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            if (arr == null || arr.length <= 1) {
                return;
            }
            if (m == null) {
                m = new Metrics();
            }

            int n = arr.length;
            for (int i = 1; i < n; i++) {
                int key = arr[i];
                int j = i - 1;
                while (j >= 0) {
                    m.comparisons++;
                    if (arr[j] > key) {
                        arr[j + 1] = arr[j];
                        m.swaps++;
                        j--;
                    } else {
                        break;
                    }
                }
                if (j + 1 != i) {
                    arr[j + 1] = key;
                    m.swaps++;
                }
            }
        }
    }

    /**
     * Shell Sort using Knuth's gap sequence (h = 3*h + 1, starting from largest h &lt; n / 3).
     * Instrumented consistently with {@link InsertionSort}.
     */
    public static class ShellSort implements SortingAlgorithm {
        @Override
        public String getName() {
            return "ShellSort";
        }

        @Override
        public void sort(int[] arr, Metrics m) {
            if (arr == null || arr.length <= 1) {
                return;
            }
            if (m == null) {
                m = new Metrics();
            }

            int n = arr.length;
            int h = 1;
            while (3L * h + 1 < n / 3) {
                h = 3 * h + 1;
            }

            while (h >= 1) {
                for (int i = h; i < n; i++) {
                    int key = arr[i];
                    int j = i - h;
                    while (j >= 0) {
                        m.comparisons++;
                        if (arr[j] > key) {
                            arr[j + h] = arr[j];
                            m.swaps++;
                            j -= h;
                        } else {
                            break;
                        }
                    }
                    if (j + h != i) {
                        arr[j + h] = key;
                        m.swaps++;
                    }
                }
                h /= 3;
            }
        }
    }
}
