# Dasa_g3 — Empirical Sorting Benchmark & Stability Analysis

A 4-module Java & Python empirical benchmark suite comparing **17 sorting algorithm implementations** across 5 input distributions (`RANDOM`, `SORTED`, `NEARLY_SORTED`, `REVERSED`, `FEW_UNIQUE`), sizes up to `1,000,000`, and object stability verification (`TimSort` vs. custom `QuickSort`).

## Architecture (4 Modules)

| Path | Module | Responsibility |
| --- | --- | --- |
| `src/core/` | Module 1 (Core & Quadratic) | `SortingAlgorithm`, `Metrics`, `DataType`, `DataGenerator` (`Random(42)` deterministic templates) |
| `src/algorithms/` | Modules 1–4 (Algorithms) | `QuadraticSorts` (M1), `LogLinearSorts` (M2), `LinearAndHybrid` (M3), `ObjectStability` (M4) |
| `src/BenchmarkRunner.java` | Module 4 (Runner) | Unified benchmark harness writing `results/benchmark_data.csv` & `results/env_info.txt` (supports `--max-size`, `--runs`, `--warmup`) |
| `scripts/plot_results.py` | Module 4 (Visualization) | Generates 4 publication-ready PNG charts in `results/` from `results/benchmark_data.csv` |
| `reports/` | Modules 1–4 (Analysis) | Empirical reports (`part1_methodology_quadratic.md` .. `part4_stability_conclusion.md`) & module CSVs |
| `checkpoints/` | Modules 1–4 (Gates) | Module readiness checkpoints (`checkpoint_m1.json` .. `checkpoint_m4.json`) |

## Implemented Algorithms (17 Variants + Object Stability)

- **Module 1 — `QuadraticSorts` (4):**
  - `BubbleSort` (early-exit optimization)
  - `SelectionSort`
  - `InsertionSort`
  - `ShellSort` (Knuth gap sequence)
- **Module 2 — `LogLinearSorts.allVariants()` (6):**
  - `QuickSort_FirstPivot`
  - `QuickSort_MiddlePivot`
  - `QuickSort_RandomPivot`
  - `QuickSort_MedianOfThree`
  - `MergeSort` (top-down)
  - `HeapSort` (iterative Floyd heapify)
- **Module 3 — `LinearAndHybrid.variants()` (7):**
  - `CountingSort` (bounded by `MAX_SPAN = 10_000_000`)
  - `RadixSortLSD` (base-256 LSD radix sort, signed `int` support)
  - `HybridQuick_K8`, `HybridQuick_K16`, `HybridQuick_K32`, `HybridQuick_K64` (QuickSort + InsertionSort cutoff `K`)
  - `JavaBuiltinSort` (`Arrays.sort(int[])`)
- **Module 4 — `ObjectStability`:**
  - `ObjectStability.runStabilityCheck()` verifies that `Arrays.sort(Student[], Comparator)` (TimSort) preserves relative order of equal-score `Student` records while custom Lomuto `quickSortUnstableByScore` does not.

## Build & Run Commands

> **Note:** On Windows PowerShell 5.1, use `;` instead of `&&` if chaining commands.

### 1. Compile Everything

```bash
javac -d out src/core/*.java src/algorithms/*.java src/BenchmarkRunner.java test/TestM1.java test/TestM2.java test/TestM3.java test/TestIntegration.java
```

### 2. Run All 4 Test Suites (with `-ea`)

```bash
java -ea -cp out TestM1
java -ea -cp out TestM2
java -ea -cp out algorithms.TestM3
java -ea -cp out TestIntegration
```

### 3. Run Benchmarks (`BenchmarkRunner`)

**Smoke run (fast verification):**

```bash
java -cp out BenchmarkRunner --max-size 1000 --runs 2 --warmup 1
```

**Full benchmark run (all `DataGenerator.SUPPORTED_SIZES` up to `1,000,000`, 5 measured runs, 5 warm-up runs):**

```bash
java -cp out BenchmarkRunner
```

### 4. Generate Charts (`plot_results.py`)

```bash
python scripts/plot_results.py
```

Outputs `chart_time_loglog.png`, `chart_sensitivity_100k.png`, `chart_hybrid_k.png`, and `chart_ops_100k.png` in `results/`.
