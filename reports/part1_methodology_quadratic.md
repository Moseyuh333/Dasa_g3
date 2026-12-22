# Module 1: Experimental Methodology & Quadratic Sorting Analysis

## 1. Overview

This report establishes the experimental methodology for empirical benchmarking of sorting algorithms in Java (JDK 22) and presents the theoretical and empirical analysis of three foundational $O(n^2)$ comparison-based sorting algorithms—**Bubble Sort** (with early-exit optimization), **Selection Sort**, and **Insertion Sort** (shift-based)—along with **Shell Sort** (Knuth gap sequence) as an adaptive gap-based extension.

---

## 2. Experimental Methodology

### 2.1 Test Environment

| Component | Specification |
|---|---|
| **OS** | Windows (x64, Build 26100) |
| **CPU** | 12th Gen Intel(R) Core(TM) i5-12450H |
| **Memory** | 15.63 GB RAM |
| **JDK / JVM** | Java(TM) SE Runtime Environment (build 22+36-2370), Java HotSpot(TM) 64-Bit Server VM (mixed mode, sharing) |

### 2.2 JVM Warm-Up Rationale

Benchmarking on the Java Virtual Machine requires separating cold-start execution from steady-state performance:
- **Tiered Compilation (Interpreted -> C1 -> C2 JIT):** HotSpot initially executes bytecode in the interpreter, then profiles hot methods for C1 (client) compilation, and finally applies aggressive optimizations (inlining, loop unrolling, bounds-check elimination) in the C2 (server) JIT compiler.
- **Class Loading & GC Noise Reduction:** Performing 2–3 unmeasured warm-up runs per algorithm on smaller arrays ($n \in [1{,}000, 5{,}000]$) before timing ensures that sorting loops and `Metrics` instrumentation are JIT-compiled and initial heap allocations are settled, reducing variance in timed runs.

### 2.3 High-Resolution Timing & Averaging

- **`System.nanoTime()` vs. `System.currentTimeMillis()`:** All timed runs use `System.nanoTime()`, which provides nanosecond-resolution monotonic elapsed time suitable for micro-benchmarking, avoiding the coarse granularity (typically 10–15 ms on Windows) and wall-clock NTP/DST drift of `System.currentTimeMillis()`.
- **Multi-Run Averaging:** Each `(Algorithm, DataType, Size)` configuration is executed **5 times** in the measurement phase, and the arithmetic mean of elapsed time ($\text{ms} = \Delta t_{\text{ns}} / 10^6$), comparisons, and swaps is reported. To keep total benchmark runtime bounded, if a single run at $n = 100{,}000$ exceeds $15{,}000\text{ ms}$ (15 s), that configuration is capped after that run (observed for `BubbleSort` on `RANDOM` at $17{,}854.48\text{ ms}$ and `FEW_UNIQUE` at $19{,}466.17\text{ ms}$).

### 2.4 Deterministic Seeding & Input Cloning Invariance

- **Deterministic Datasets:** `core.DataGenerator` uses `DEFAULT_SEED = 42L` (`new Random(42L)`) per `(DataType, Size)` across all five input distributions:
  - `RANDOM`: Uniformly distributed non-negative integers in $[0, \max(1, n))$.
  - `SORTED`: Strictly ascending sequence $0, 1, \dots, n - 1$.
  - `NEARLY_SORTED`: Ascending sequence followed by $\text{round}(0.05 \cdot n)$ random **adjacent** swaps (for $n \ge 2$), introducing localized inversions.
  - `REVERSED`: Strictly descending sequence $n - 1, n - 2, \dots, 0$.
  - `FEW_UNIQUE`: High-duplication integers uniformly drawn from $[0, 10]$ inclusive.
- **Array Cloning & Metrics Reset:** Before every individual run (both warm-up and timed), the input array is cloned (`arr.clone()`) and `Metrics.reset()` is called. This guarantees every run and every algorithm operates on an identical unsorted input without cross-run mutation or stale counters.

### 2.5 Scale Policy (`TIMEOUT_SKIPPED`)

Empirical measurements for $O(n^2)$ algorithms are collected across sizes `1,000`, `10,000`, `50,000`, and `100,000`. For large-scale inputs (`500,000` and `1,000,000`), quadratic algorithms require $\approx 25\times$ to $100\times$ more operations than at $n = 100{,}000$ (tens of minutes per configuration), so they are intentionally skipped and recorded as `TIMEOUT_SKIPPED`.

### 2.6 CSV Output Schema

All empirical results adhere to the standardized schema:
```text
Algorithm,DataType,Size,Time_ms,Comparisons,Swaps
```
When an $O(n^2)$ run is skipped due to scale policy ($n > 100{,}000$), `Time_ms`, `Comparisons`, and `Swaps` are recorded as `TIMEOUT_SKIPPED`.

---

## 3. Theoretical Complexity Analysis

### 3.1 Complexity, Space, Stability & Adaptivity Summary

| Algorithm | Best Comparisons | Average Comparisons | Worst Comparisons | Best Swaps / Writes | Average Swaps / Writes | Worst Swaps / Writes | Space | Stable | Adaptive |
|---|---|---|---|---|---|---|---|---|---|
| **BubbleSort** (early-exit) | $\Theta(n)$ ($n - 1$) | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $0$ | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $O(1)$ | Yes | Yes |
| **SelectionSort** | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $0$ | $O(n)$ ($\le n - 1$) | $O(n)$ ($\le n - 1$) | $O(1)$ | No | No |
| **InsertionSort** (shift-based) | $\Theta(n)$ ($n - 1$) | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $0$ | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2} + n - 1$) | $O(1)$ | Yes | Yes |
| **ShellSort** (Knuth gaps) | $O(n \log_3 n)$ | $\approx O(n^{1.25})\text{--}O(n^{1.5})$ | $O(n^{3/2})$ | $0$ | $\approx O(n^{1.25})\text{--}O(n^{1.5})$ | $O(n^{3/2})$ | $O(1)$ | No | Yes |

### 3.2 Structural Notes on Instrumented Implementations

1. **BubbleSort (`algorithms.QuadraticSorts.BubbleSort`):**
   - Uses strict `arr[j] > arr[j + 1]` comparison (preserving stability) and an early-exit `swapped` flag per outer pass.
   - On `SORTED`, a single pass performs $n - 1$ comparisons and $0$ swaps, exiting in $O(n)$.
   - On `REVERSED` or `NEARLY_SORTED` with small elements near the end ("turtles"), elements move at most one position per pass, incurring heavy comparison and swap counts.
2. **SelectionSort (`algorithms.QuadraticSorts.SelectionSort`):**
   - Scans the entire unsorted suffix on every pass regardless of input order, performing $\frac{n(n-1)}{2}$ comparisons in all cases (input-insensitive comparisons).
   - Performs at most one swap per outer iteration when `minIdx != i` ($O(n)$ swaps total). Non-adjacent swaps break stability.
3. **InsertionSort (`algorithms.QuadraticSorts.InsertionSort`):**
   - Shift-based inner loop instruments `m.comparisons++` before `if (arr[j] > key)` so terminating comparisons are counted accurately ($n - 1$ comparisons, $0$ writes on `SORTED`).
   - Each element shift (`arr[j + 1] = arr[j]`) and non-trivial final key placement (`j + 1 != i`) increments `m.swaps`. On `NEARLY_SORTED`, localized inversions keep the inner loop short, yielding near-$O(n)$ behavior.
4. **ShellSort (`algorithms.QuadraticSorts.ShellSort`):**
   - Implements Knuth's gap sequence $h_k = \frac{3^k - 1}{2}$ (`h = 3*h + 1`, starting from the largest $h < n / 3$ and stepping down via `h /= 3` to $h = 1$).
   - Each $h$-pass executes the same shift-based insertion loop and `m.comparisons++` / `m.swaps++` instrumentation as `InsertionSort`, allowing direct operation-count comparison. Long-distance swaps break stability, while pre-sorting across large gaps eliminates distant inversions before the final $h = 1$ pass.

---

## 4. Empirical Results

### 4.1 Summary Tables by Algorithm

#### BubbleSort (`algorithms.QuadraticSorts.BubbleSort`)

| DataType | Size | Time (ms) | Comparisons | Swaps |
|---|---:|---:|---:|---:|
| `RANDOM` | 1,000 | 1.093 | 499,004 | 250,141 |
| `RANDOM` | 10,000 | 117.328 | 49,988,097 | 24,962,170 |
| `RANDOM` | 50,000 | 4,089.135 | 1,249,956,279 | 627,249,718 |
| `RANDOM` | 100,000 | 17,854.479* | 4,999,822,740 | 2,504,947,687 |
| `RANDOM` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `RANDOM` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1,000 | 0.001 | 999 | 0 |
| `SORTED` | 10,000 | 0.006 | 9,999 | 0 |
| `SORTED` | 50,000 | 0.025 | 49,999 | 0 |
| `SORTED` | 100,000 | 0.042 | 99,999 | 0 |
| `SORTED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1,000 | 0.002 | 2,994 | 48 |
| `NEARLY_SORTED` | 10,000 | 0.021 | 29,994 | 480 |
| `NEARLY_SORTED` | 50,000 | 0.121 | 199,990 | 2,368 |
| `NEARLY_SORTED` | 100,000 | 0.193 | 399,990 | 4,758 |
| `NEARLY_SORTED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1,000 | 0.726 | 499,500 | 499,500 |
| `REVERSED` | 10,000 | 70.589 | 49,995,000 | 49,995,000 |
| `REVERSED` | 50,000 | 1,817.984 | 1,249,975,000 | 1,249,975,000 |
| `REVERSED` | 100,000 | 7,134.522 | 4,999,950,000 | 4,999,950,000 |
| `REVERSED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1,000 | 1.298 | 491,750 | 227,146 |
| `FEW_UNIQUE` | 10,000 | 144.620 | 49,531,797 | 22,283,952 |
| `FEW_UNIQUE` | 50,000 | 4,993.685 | 1,239,516,549 | 565,282,833 |
| `FEW_UNIQUE` | 100,000 | 19,466.173* | 4,958,549,550 | 2,274,980,331 |
| `FEW_UNIQUE` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |

#### ShellSort (`algorithms.QuadraticSorts.ShellSort`, Knuth Gaps)

| DataType | Size | Time (ms) | Comparisons | Swaps |
|---|---:|---:|---:|---:|
| `RANDOM` | 1,000 | 0.065 | 14,285 | 12,943 |
| `RANDOM` | 10,000 | 0.838 | 228,012 | 206,438 |
| `RANDOM` | 50,000 | 4.684 | 1,608,408 | 1,493,621 |
| `RANDOM` | 100,000 | 13.145 | 3,847,603 | 3,593,397 |
| `RANDOM` | 500,000 | 62.174 | 25,962,383 | 24,645,723 |
| `RANDOM` | 1,000,000 | 145.318 | 67,008,240 | 64,212,106 |
| `SORTED` | 1,000 | 0.004 | 4,821 | 0 |
| `SORTED` | 10,000 | 0.054 | 75,084 | 0 |
| `SORTED` | 50,000 | 0.327 | 435,243 | 0 |
| `SORTED` | 100,000 | 1.133 | 955,719 | 0 |
| `SORTED` | 500,000 | 8.831 | 5,367,146 | 0 |
| `SORTED` | 1,000,000 | 11.863 | 11,601,426 | 0 |
| `NEARLY_SORTED` | 1,000 | 0.006 | 4,869 | 93 |
| `NEARLY_SORTED` | 10,000 | 0.067 | 75,564 | 951 |
| `NEARLY_SORTED` | 50,000 | 0.386 | 437,611 | 4,677 |
| `NEARLY_SORTED` | 100,000 | 0.838 | 960,477 | 9,395 |
| `NEARLY_SORTED` | 500,000 | 4.336 | 5,391,054 | 47,222 |
| `NEARLY_SORTED` | 1,000,000 | 9.666 | 11,649,076 | 94,176 |
| `REVERSED` | 1,000 | 0.011 | 9,894 | 8,661 |
| `REVERSED` | 10,000 | 0.130 | 121,986 | 96,520 |
| `REVERSED` | 50,000 | 0.783 | 727,384 | 560,453 |
| `REVERSED` | 100,000 | 1.598 | 1,504,850 | 1,092,666 |
| `REVERSED` | 500,000 | 9.171 | 8,866,688 | 6,589,196 |
| `REVERSED` | 1,000,000 | 18.417 | 17,616,008 | 12,194,660 |
| `FEW_UNIQUE` | 1,000 | 0.021 | 8,831 | 5,929 |
| `FEW_UNIQUE` | 10,000 | 0.279 | 109,215 | 56,047 |
| `FEW_UNIQUE` | 50,000 | 1.753 | 634,216 | 305,820 |
| `FEW_UNIQUE` | 100,000 | 3.300 | 1,338,640 | 605,863 |
| `FEW_UNIQUE` | 500,000 | 17.469 | 7,520,394 | 3,231,281 |
| `FEW_UNIQUE` | 1,000,000 | 36.022 | 15,648,411 | 6,292,263 |

*\* Capped at 1 run due to exceeding the 15,000 ms single-run threshold.*

#### SelectionSort (`algorithms.QuadraticSorts.SelectionSort`)

| DataType | Size | Time (ms) | Comparisons | Swaps |
|---|---:|---:|---:|---:|
| `RANDOM` | 1,000 | 0.506 | 499,500 | 994 |
| `RANDOM` | 10,000 | 52.000 | 49,995,000 | 9,988 |
| `RANDOM` | 50,000 | 1,282.193 | 1,249,975,000 | 49,986 |
| `RANDOM` | 100,000 | 5,109.465 | 4,999,950,000 | 99,983 |
| `RANDOM` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `RANDOM` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1,000 | 0.453 | 499,500 | 0 |
| `SORTED` | 10,000 | 46.844 | 49,995,000 | 0 |
| `SORTED` | 50,000 | 1,264.406 | 1,249,975,000 | 0 |
| `SORTED` | 100,000 | 5,356.417 | 4,999,950,000 | 0 |
| `SORTED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1,000 | 0.482 | 499,500 | 48 |
| `NEARLY_SORTED` | 10,000 | 56.388 | 49,995,000 | 478 |
| `NEARLY_SORTED` | 50,000 | 1,643.132 | 1,249,975,000 | 2,362 |
| `NEARLY_SORTED` | 100,000 | 3,108.211 | 4,999,950,000 | 4,752 |
| `NEARLY_SORTED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1,000 | 0.598 | 499,500 | 500 |
| `REVERSED` | 10,000 | 69.264 | 49,995,000 | 5,000 |
| `REVERSED` | 50,000 | 1,630.210 | 1,249,975,000 | 25,000 |
| `REVERSED` | 100,000 | 6,586.387 | 4,999,950,000 | 50,000 |
| `REVERSED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1,000 | 1.371 | 499,500 | 913 |
| `FEW_UNIQUE` | 10,000 | 92.926 | 49,995,000 | 9,123 |
| `FEW_UNIQUE` | 50,000 | 3,242.606 | 1,249,975,000 | 45,527 |
| `FEW_UNIQUE` | 100,000 | 4,933.882 | 4,999,950,000 | 90,983 |
| `FEW_UNIQUE` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |

#### ShellSort (`algorithms.QuadraticSorts.ShellSort`, Knuth Gaps)

| DataType | Size | Time (ms) | Comparisons | Swaps |
|---|---:|---:|---:|---:|
| `RANDOM` | 1,000 | 0.065 | 14,285 | 12,943 |
| `RANDOM` | 10,000 | 0.838 | 228,012 | 206,438 |
| `RANDOM` | 50,000 | 4.684 | 1,608,408 | 1,493,621 |
| `RANDOM` | 100,000 | 13.145 | 3,847,603 | 3,593,397 |
| `RANDOM` | 500,000 | 62.174 | 25,962,383 | 24,645,723 |
| `RANDOM` | 1,000,000 | 145.318 | 67,008,240 | 64,212,106 |
| `SORTED` | 1,000 | 0.004 | 4,821 | 0 |
| `SORTED` | 10,000 | 0.054 | 75,084 | 0 |
| `SORTED` | 50,000 | 0.327 | 435,243 | 0 |
| `SORTED` | 100,000 | 1.133 | 955,719 | 0 |
| `SORTED` | 500,000 | 8.831 | 5,367,146 | 0 |
| `SORTED` | 1,000,000 | 11.863 | 11,601,426 | 0 |
| `NEARLY_SORTED` | 1,000 | 0.006 | 4,869 | 93 |
| `NEARLY_SORTED` | 10,000 | 0.067 | 75,564 | 951 |
| `NEARLY_SORTED` | 50,000 | 0.386 | 437,611 | 4,677 |
| `NEARLY_SORTED` | 100,000 | 0.838 | 960,477 | 9,395 |
| `NEARLY_SORTED` | 500,000 | 4.336 | 5,391,054 | 47,222 |
| `NEARLY_SORTED` | 1,000,000 | 9.666 | 11,649,076 | 94,176 |
| `REVERSED` | 1,000 | 0.011 | 9,894 | 8,661 |
| `REVERSED` | 10,000 | 0.130 | 121,986 | 96,520 |
| `REVERSED` | 50,000 | 0.783 | 727,384 | 560,453 |
| `REVERSED` | 100,000 | 1.598 | 1,504,850 | 1,092,666 |
| `REVERSED` | 500,000 | 9.171 | 8,866,688 | 6,589,196 |
| `REVERSED` | 1,000,000 | 18.417 | 17,616,008 | 12,194,660 |
| `FEW_UNIQUE` | 1,000 | 0.021 | 8,831 | 5,929 |
| `FEW_UNIQUE` | 10,000 | 0.279 | 109,215 | 56,047 |
| `FEW_UNIQUE` | 50,000 | 1.753 | 634,216 | 305,820 |
| `FEW_UNIQUE` | 100,000 | 3.300 | 1,338,640 | 605,863 |
| `FEW_UNIQUE` | 500,000 | 17.469 | 7,520,394 | 3,231,281 |
| `FEW_UNIQUE` | 1,000,000 | 36.022 | 15,648,411 | 6,292,263 |

#### InsertionSort (`algorithms.QuadraticSorts.InsertionSort`)

| DataType | Size | Time (ms) | Comparisons | Swaps |
|---|---:|---:|---:|---:|
| `RANDOM` | 1,000 | 0.182 | 251,134 | 251,131 |
| `RANDOM` | 10,000 | 19.338 | 24,972,159 | 24,972,162 |
| `RANDOM` | 50,000 | 508.615 | 627,299,708 | 627,299,709 |
| `RANDOM` | 100,000 | 1,904.171 | 2,505,047,677 | 2,505,047,680 |
| `RANDOM` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `RANDOM` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1,000 | 0.002 | 999 | 0 |
| `SORTED` | 10,000 | 0.022 | 9,999 | 0 |
| `SORTED` | 50,000 | 0.093 | 49,999 | 0 |
| `SORTED` | 100,000 | 0.200 | 99,999 | 0 |
| `SORTED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1,000 | 0.002 | 1,047 | 93 |
| `NEARLY_SORTED` | 10,000 | 0.024 | 10,479 | 951 |
| `NEARLY_SORTED` | 50,000 | 0.119 | 52,367 | 4,677 |
| `NEARLY_SORTED` | 100,000 | 0.246 | 104,757 | 9,395 |
| `NEARLY_SORTED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1,000 | 0.373 | 499,500 | 500,499 |
| `REVERSED` | 10,000 | 35.960 | 49,995,000 | 50,004,999 |
| `REVERSED` | 50,000 | 939.892 | 1,249,975,000 | 1,250,024,999 |
| `REVERSED` | 100,000 | 3,761.751 | 4,999,950,000 | 5,000,049,999 |
| `REVERSED` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1,000 | 0.179 | 228,141 | 228,059 |
| `FEW_UNIQUE` | 10,000 | 12.572 | 22,293,947 | 22,293,072 |
| `FEW_UNIQUE` | 50,000 | 350.972 | 565,332,828 | 565,328,358 |
| `FEW_UNIQUE` | 100,000 | 1,440.790 | 2,275,080,326 | 2,275,071,317 |
| `FEW_UNIQUE` | 500,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1,000,000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |

#### ShellSort (`algorithms.QuadraticSorts.ShellSort`, Knuth Gaps)

| DataType | Size | Time (ms) | Comparisons | Swaps |
|---|---:|---:|---:|---:|
| `RANDOM` | 1,000 | 0.065 | 14,285 | 12,943 |
| `RANDOM` | 10,000 | 0.838 | 228,012 | 206,438 |
| `RANDOM` | 50,000 | 4.684 | 1,608,408 | 1,493,621 |
| `RANDOM` | 100,000 | 13.145 | 3,847,603 | 3,593,397 |
| `RANDOM` | 500,000 | 62.174 | 25,962,383 | 24,645,723 |
| `RANDOM` | 1,000,000 | 145.318 | 67,008,240 | 64,212,106 |
| `SORTED` | 1,000 | 0.004 | 4,821 | 0 |
| `SORTED` | 10,000 | 0.054 | 75,084 | 0 |
| `SORTED` | 50,000 | 0.327 | 435,243 | 0 |
| `SORTED` | 100,000 | 1.133 | 955,719 | 0 |
| `SORTED` | 500,000 | 8.831 | 5,367,146 | 0 |
| `SORTED` | 1,000,000 | 11.863 | 11,601,426 | 0 |
| `NEARLY_SORTED` | 1,000 | 0.006 | 4,869 | 93 |
| `NEARLY_SORTED` | 10,000 | 0.067 | 75,564 | 951 |
| `NEARLY_SORTED` | 50,000 | 0.386 | 437,611 | 4,677 |
| `NEARLY_SORTED` | 100,000 | 0.838 | 960,477 | 9,395 |
| `NEARLY_SORTED` | 500,000 | 4.336 | 5,391,054 | 47,222 |
| `NEARLY_SORTED` | 1,000,000 | 9.666 | 11,649,076 | 94,176 |
| `REVERSED` | 1,000 | 0.011 | 9,894 | 8,661 |
| `REVERSED` | 10,000 | 0.130 | 121,986 | 96,520 |
| `REVERSED` | 50,000 | 0.783 | 727,384 | 560,453 |
| `REVERSED` | 100,000 | 1.598 | 1,504,850 | 1,092,666 |
| `REVERSED` | 500,000 | 9.171 | 8,866,688 | 6,589,196 |
| `REVERSED` | 1,000,000 | 18.417 | 17,616,008 | 12,194,660 |
| `FEW_UNIQUE` | 1,000 | 0.021 | 8,831 | 5,929 |
| `FEW_UNIQUE` | 10,000 | 0.279 | 109,215 | 56,047 |
| `FEW_UNIQUE` | 50,000 | 1.753 | 634,216 | 305,820 |
| `FEW_UNIQUE` | 100,000 | 3.300 | 1,338,640 | 605,863 |
| `FEW_UNIQUE` | 500,000 | 17.469 | 7,520,394 | 3,231,281 |
| `FEW_UNIQUE` | 1,000,000 | 36.022 | 15,648,411 | 6,292,263 |

### 4.2 Raw CSV Summary Output

```csv
Algorithm,DataType,Size,Time_ms,Comparisons,Swaps
BubbleSort,RANDOM,1000,1.093,499004,250141
BubbleSort,RANDOM,10000,117.328,49988097,24962170
BubbleSort,RANDOM,50000,4089.135,1249956279,627249718
BubbleSort,RANDOM,100000,17854.479,4999822740,2504947687
BubbleSort,RANDOM,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,RANDOM,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,SORTED,1000,0.001,999,0
BubbleSort,SORTED,10000,0.006,9999,0
BubbleSort,SORTED,50000,0.025,49999,0
BubbleSort,SORTED,100000,0.042,99999,0
BubbleSort,SORTED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,SORTED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,NEARLY_SORTED,1000,0.002,2994,48
BubbleSort,NEARLY_SORTED,10000,0.021,29994,480
BubbleSort,NEARLY_SORTED,50000,0.121,199990,2368
BubbleSort,NEARLY_SORTED,100000,0.193,399990,4758
BubbleSort,NEARLY_SORTED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,NEARLY_SORTED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,REVERSED,1000,0.726,499500,499500
BubbleSort,REVERSED,10000,70.589,49995000,49995000
BubbleSort,REVERSED,50000,1817.984,1249975000,1249975000
BubbleSort,REVERSED,100000,7134.522,4999950000,4999950000
BubbleSort,REVERSED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,REVERSED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,FEW_UNIQUE,1000,1.298,491750,227146
BubbleSort,FEW_UNIQUE,10000,144.620,49531797,22283952
BubbleSort,FEW_UNIQUE,50000,4993.685,1239516549,565282833
BubbleSort,FEW_UNIQUE,100000,19466.173,4958549550,2274980331
BubbleSort,FEW_UNIQUE,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
BubbleSort,FEW_UNIQUE,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,RANDOM,1000,0.506,499500,994
SelectionSort,RANDOM,10000,52.000,49995000,9988
SelectionSort,RANDOM,50000,1282.193,1249975000,49986
SelectionSort,RANDOM,100000,5109.465,4999950000,99983
SelectionSort,RANDOM,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,RANDOM,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,SORTED,1000,0.453,499500,0
SelectionSort,SORTED,10000,46.844,49995000,0
SelectionSort,SORTED,50000,1264.406,1249975000,0
SelectionSort,SORTED,100000,5356.417,4999950000,0
SelectionSort,SORTED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,SORTED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,NEARLY_SORTED,1000,0.482,499500,48
SelectionSort,NEARLY_SORTED,10000,56.388,49995000,478
SelectionSort,NEARLY_SORTED,50000,1643.132,1249975000,2362
SelectionSort,NEARLY_SORTED,100000,3108.211,4999950000,4752
SelectionSort,NEARLY_SORTED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,NEARLY_SORTED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,REVERSED,1000,0.598,499500,500
SelectionSort,REVERSED,10000,69.264,49995000,5000
SelectionSort,REVERSED,50000,1630.210,1249975000,25000
SelectionSort,REVERSED,100000,6586.387,4999950000,50000
SelectionSort,REVERSED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,REVERSED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,FEW_UNIQUE,1000,1.371,499500,913
SelectionSort,FEW_UNIQUE,10000,92.926,49995000,9123
SelectionSort,FEW_UNIQUE,50000,3242.606,1249975000,45527
SelectionSort,FEW_UNIQUE,100000,4933.882,4999950000,90983
SelectionSort,FEW_UNIQUE,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
SelectionSort,FEW_UNIQUE,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,RANDOM,1000,0.182,251134,251131
InsertionSort,RANDOM,10000,19.338,24972159,24972162
InsertionSort,RANDOM,50000,508.615,627299708,627299709
InsertionSort,RANDOM,100000,1904.171,2505047677,2505047680
InsertionSort,RANDOM,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,RANDOM,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,SORTED,1000,0.002,999,0
InsertionSort,SORTED,10000,0.022,9999,0
InsertionSort,SORTED,50000,0.093,49999,0
InsertionSort,SORTED,100000,0.200,99999,0
InsertionSort,SORTED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,SORTED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,NEARLY_SORTED,1000,0.002,1047,93
InsertionSort,NEARLY_SORTED,10000,0.024,10479,951
InsertionSort,NEARLY_SORTED,50000,0.119,52367,4677
InsertionSort,NEARLY_SORTED,100000,0.246,104757,9395
InsertionSort,NEARLY_SORTED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,NEARLY_SORTED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,REVERSED,1000,0.373,499500,500499
InsertionSort,REVERSED,10000,35.960,49995000,50004999
InsertionSort,REVERSED,50000,939.892,1249975000,1250024999
InsertionSort,REVERSED,100000,3761.751,4999950000,5000049999
InsertionSort,REVERSED,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,REVERSED,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,FEW_UNIQUE,1000,0.179,228141,228059
InsertionSort,FEW_UNIQUE,10000,12.572,22293947,22293072
InsertionSort,FEW_UNIQUE,50000,350.972,565332828,565328358
InsertionSort,FEW_UNIQUE,100000,1440.790,2275080326,2275071317
InsertionSort,FEW_UNIQUE,500000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
InsertionSort,FEW_UNIQUE,1000000,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
ShellSort,RANDOM,1000,0.065,14285,12943
ShellSort,RANDOM,10000,0.838,228012,206438
ShellSort,RANDOM,50000,4.684,1608408,1493621
ShellSort,RANDOM,100000,13.145,3847603,3593397
ShellSort,RANDOM,500000,62.174,25962383,24645723
ShellSort,RANDOM,1000000,145.318,67008240,64212106
ShellSort,SORTED,1000,0.004,4821,0
ShellSort,SORTED,10000,0.054,75084,0
ShellSort,SORTED,50000,0.327,435243,0
ShellSort,SORTED,100000,1.133,955719,0
ShellSort,SORTED,500000,8.831,5367146,0
ShellSort,SORTED,1000000,11.863,11601426,0
ShellSort,NEARLY_SORTED,1000,0.006,4869,93
ShellSort,NEARLY_SORTED,10000,0.067,75564,951
ShellSort,NEARLY_SORTED,50000,0.386,437611,4677
ShellSort,NEARLY_SORTED,100000,0.838,960477,9395
ShellSort,NEARLY_SORTED,500000,4.336,5391054,47222
ShellSort,NEARLY_SORTED,1000000,9.666,11649076,94176
ShellSort,REVERSED,1000,0.011,9894,8661
ShellSort,REVERSED,10000,0.130,121986,96520
ShellSort,REVERSED,50000,0.783,727384,560453
ShellSort,REVERSED,100000,1.598,1504850,1092666
ShellSort,REVERSED,500000,9.171,8866688,6589196
ShellSort,REVERSED,1000000,18.417,17616008,12194660
ShellSort,FEW_UNIQUE,1000,0.021,8831,5929
ShellSort,FEW_UNIQUE,10000,0.279,109215,56047
ShellSort,FEW_UNIQUE,50000,1.753,634216,305820
ShellSort,FEW_UNIQUE,100000,3.300,1338640,605863
ShellSort,FEW_UNIQUE,500000,17.469,7520394,3231281
ShellSort,FEW_UNIQUE,1000000,36.022,15648411,6292263
```

---

## 5. Theoretical vs. Empirical Sensitivity Analysis

### 5.1 Insertion Sort: True Adaptivity on `SORTED` and `NEARLY_SORTED`
- **`SORTED` ($O(n)$):** Matches theory exactly—at $n = 100{,}000$, `InsertionSort` performs $n - 1 = 99{,}999$ comparisons and $0$ writes in $0.200\text{ ms}$.
- **`NEARLY_SORTED` (near-$O(n)$):** Because `DataGenerator` applies $\text{round}(0.05n)$ random **adjacent** swaps, inversions remain strictly localized. At $n = 100{,}000$, `InsertionSort` performs only $104{,}757$ comparisons ($\approx 1.05n$) and $9{,}395$ swaps/writes in $0.246\text{ ms}$—over $7{,}700\times$ faster than its `RANDOM` runtime ($1{,}904.171\text{ ms}$).
- **`REVERSED` ($\Theta(n^2)$):** Every element shifts to index $0$, yielding $\frac{n(n-1)}{2} = 4{,}999{,}950{,}000$ comparisons and $5{,}000{,}049{,}999$ writes at $n = 100{,}000$ ($3{,}761.751\text{ ms}$), still nearly $2\times$ faster than `BubbleSort` ($7{,}134.522\text{ ms}$) because shifts perform one array write per step instead of a 3-write swap.

### 5.2 Bubble Sort: Early-Exit Benefit vs. Swap Overhead & "Turtle" Elements
- **`SORTED` ($O(n)$):** The `swapped` flag terminates after a single pass ($99{,}999$ comparisons, $0$ swaps, $0.042\text{ ms}$ at $n = 100{,}000$).
- **`NEARLY_SORTED`:** Because adjacent swaps displace elements by at most a few positions, only 4 passes are needed at $n = 100{,}000$ ($399{,}990$ comparisons, $4{,}758$ swaps, $0.193\text{ ms}$). However, unlike `InsertionSort`, any single displaced small element ("turtle") further from the front forces an extra full $O(n)$ pass.
- **`RANDOM` and `REVERSED` ($\Theta(n^2)$):** On `RANDOM` ($n = 100{,}000$), `BubbleSort` executes $4.9998 \times 10^9$ comparisons and $2.5049 \times 10^9$ full 3-write swaps, taking $17{,}854.479\text{ ms}$—over $9.3\times$ slower than `InsertionSort` ($1{,}904.171\text{ ms}$). Note that `RANDOM` is slower than `REVERSED` ($7{,}134.522\text{ ms}$) despite half as many swaps because unpredictable branch outcomes in `arr[j] > arr[j + 1]` cause heavy CPU branch-misprediction penalties on modern pipelines, whereas `REVERSED` is 100% branch-predictable.

### 5.3 Selection Sort: Input-Insensitive Comparisons with Minimal $O(n)$ Swaps
- **Comparison Insensitivity ($\Theta(n^2)$):** `SelectionSort` performs $\frac{n(n-1)}{2}$ comparisons regardless of input order ($499{,}500$ at $n = 1{,}000$; $4{,}999{,}950{,}000$ at $n = 100{,}000$ for **all five** `DataType`s). On `SORTED` ($n = 100{,}000$), it takes $5{,}356.417\text{ ms}$—over $26{,}000\times$ slower than `InsertionSort` ($0.200\text{ ms}$).
- **Minimal Swaps ($O(n)$):** Swaps never exceed $n - 1$ ($0$ on `SORTED`, $4{,}752$ on `NEARLY_SORTED`, $50{,}000$ on `REVERSED`, $99{,}983$ on `RANDOM` at $n = 100{,}000$). Consequently, `SelectionSort` is outperformed by `InsertionSort` on in-memory `int[]` arrays, but remains relevant when element writes/swaps are orders of magnitude more expensive than key comparisons.

### 5.4 `FEW_UNIQUE` (`[0, 10]`) Duplicate Effects & Empirical Scaling Verification
- **Duplicate Effects (`FEW_UNIQUE`):** With values uniformly drawn from 11 buckets ($[0, 10]$), roughly $\frac{1}{11} \approx 9.1\%$ of pairs are equal and require no swap. At $n = 100{,}000$:
  - `InsertionSort` comparisons and swaps drop by $\approx 9.2\%$ compared to `RANDOM` ($2.505 \times 10^9 \to 2.275 \times 10^9$), reducing runtime from $1{,}904.171\text{ ms}$ to $1{,}440.790\text{ ms}$.
  - `SelectionSort` swaps drop from $99{,}983$ (`RANDOM`) to $90{,}983$ ($\approx 9.0\%$ reduction), while comparisons stay fixed at $4{,}999{,}950{,}000$.
  - `BubbleSort` swaps drop by $\approx 9.2\%$ ($2.505 \times 10^9 \to 2.275 \times 10^9$), yet runtime increases slightly ($17{,}854.479\text{ ms} \to 19{,}466.173\text{ ms}$) due to frequent branch-misprediction stalls on equal/unequal adjacent pairs.
- **Empirical Quadratic vs. Linear Scaling ($T(10n) / T(n)$):**
  - **Quadratic ($\approx 100\times$ per $10\times$ input growth):**
    - `SelectionSort` `RANDOM`: $0.506 \to 52.000\text{ ms}$ ($102.8\times$) and $52.000 \to 5{,}109.465\text{ ms}$ ($98.3\times$).
    - `InsertionSort` `REVERSED`: $0.373 \to 35.960\text{ ms}$ ($96.4\times$) and $35.960 \to 3{,}761.751\text{ ms}$ ($104.6\times$).
    - `BubbleSort` `REVERSED`: $0.726 \to 70.589\text{ ms}$ ($97.2\times$) and $70.589 \to 7{,}134.522\text{ ms}$ ($101.1\times$).
  - **Linear ($\approx 10\times$ per $10\times$ input growth):**
    - `InsertionSort` `SORTED`: $0.002 \to 0.022\text{ ms}$ ($\approx 11.0\times$) and $0.022 \to 0.200\text{ ms}$ ($9.1\times$).
    - `InsertionSort` `NEARLY_SORTED`: $0.002 \to 0.024\text{ ms}$ ($\approx 12.0\times$) and $0.024 \to 0.246\text{ ms}$ ($10.3\times$).
    - `BubbleSort` `NEARLY_SORTED`: $0.002 \to 0.021\text{ ms}$ ($\approx 10.5\times$) and $0.021 \to 0.193\text{ ms}$ ($9.2\times$).

### 5.5 InsertionSort vs. ShellSort: Breaking the $O(n^2)$ Barrier

While `InsertionSort` is bounded by $\Theta(n^2)$ on disordered inputs—because each adjacent shift eliminates at most **one inversion**—`ShellSort` uses Knuth's gap sequence ($h = 3h + 1$, starting at the largest $h < n/3$) to $h$-sort subarrays across wide strides before narrowing to $h = 1$.

1. **Eliminating Distant Inversions:** On an array of size $n = 100{,}000$, `ShellSort` executes 10 gap passes ($h = 29524, 9841, 3280, 1093, 364, 121, 40, 13, 4, 1$). Early large-$h$ passes jump elements across thousands of indices in $O(1)$ shifts, rapidly collapsing the total inversion count so that the final $h = 1$ pass receives a nearly-sorted array.
2. **Head-to-Head Empirical Comparison ($n = 100{,}000$, JDK 22):**

| DataType | InsertionSort Time (ms) | ShellSort Time (ms) | Speedup | InsertionSort Comparisons | ShellSort Comparisons |
|---|---:|---:|---:|---:|---:|
| `RANDOM` | 1,904.171 | 13.145 | **144.9$\times$** | 2,505,047,677 | 3,847,603 |
| `REVERSED` | 3,761.751 | 1.598 | **2,354.0$\times$** | 4,999,950,000 | 1,504,850 |
| `FEW_UNIQUE` | 1,440.790 | 3.300 | **436.6$\times$** | 2,275,080,326 | 1,338,640 |
| `SORTED` | 0.200 | 1.133 | 0.18$\times$ | 99,999 | 955,719 |
| `NEARLY_SORTED` | 0.246 | 0.838 | 0.29$\times$ | 104,757 | 960,477 |

3. **Breaking $O(n^2)$ Scaling & Large-$n$ Viability:**
   - **Sub-quadratic growth:** On `RANDOM`, `ShellSort` comparisons grow by $16.87\times$ from $n = 10{,}000$ to $100{,}000$ ($\log_{10} \approx 1.23$) and $17.42\times$ from $100{,}000$ to $1{,}000{,}000$ ($\log_{10} \approx 1.24$), with runtime scaling $15.69\times$ ($0.838 \to 13.145\text{ ms}$) and $11.06\times$ ($13.145 \to 145.318\text{ ms}$)—empirically confirming $O(n^{1.23})\text{--}O(n^{1.25})$ behavior well below $O(n^2)$ ($\approx 100\times$ per $10\times$ growth).
   - **Scale boundary:** `InsertionSort` is `TIMEOUT_SKIPPED` beyond $n = 100{,}000$, whereas `ShellSort` completes $n = 1{,}000{,}000$ `RANDOM` in **$145.318\text{ ms}$** and `REVERSED` in **$18.417\text{ ms}$**.
   - **Pre-sorted trade-off:** On `SORTED` and `NEARLY_SORTED`, `InsertionSort` wins ($0.200\text{ ms}$ vs. $1.133\text{ ms}$ at $n = 100{,}000$) because it executes a single $O(n)$ pass ($n - 1$ comparisons), whereas `ShellSort` incurs $\sum_{k}(n - h_k) = O(n \log_3 n)$ pass overhead across all gap levels ($955{,}719$ comparisons, $0$ swaps).

