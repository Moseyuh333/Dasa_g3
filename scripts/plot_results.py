from pathlib import Path
import matplotlib.pyplot as plt
import pandas as pd

RESULTS_DIR = Path("results")
RESULTS_DIR.mkdir(exist_ok=True)
CSV_PATH = RESULTS_DIR / "benchmark_data.csv"

if not CSV_PATH.exists():
    dummy_rows = [
        ("InsertionSort", "RANDOM", 1000, 0.80, 250000, 240000),
        ("InsertionSort", "RANDOM", 10000, 65.00, 25000000, 24900000),
        ("InsertionSort", "RANDOM", 100000, 6400.00, 2500000000, 2499000000),
        ("InsertionSort", "RANDOM", 500000, "TIMEOUT_SKIPPED", 0, 0),
        ("QuickSort_MedianOfThree", "RANDOM", 1000, 0.12, 11000, 4000),
        ("QuickSort_MedianOfThree", "RANDOM", 10000, 1.40, 145000, 52000),
        ("QuickSort_MedianOfThree", "RANDOM", 100000, 16.50, 1820000, 610000),
        ("QuickSort_MedianOfThree", "RANDOM", 1000000, 185.00, 21500000, 7200000),
        ("QuickSort_MedianOfThree", "SORTED", 100000, 18.20, 1900000, 620000),
        ("MergeSort", "RANDOM", 100000, 19.10, 1680000, 1680000),
        ("MergeSort", "SORTED", 100000, 15.40, 1100000, 1680000),
        ("HybridQuick_K8", "RANDOM", 100000, 15.10, 1710000, 590000),
        ("HybridQuick_K16", "RANDOM", 100000, 14.20, 1650000, 550000),
        ("HybridQuick_K32", "RANDOM", 100000, 13.80, 1610000, 540000),
        ("HybridQuick_K64", "RANDOM", 100000, 14.90, 1690000, 580000),
        ("JavaBuiltinSort", "RANDOM", 100000, 11.20, -1, -1),
    ]
    pd.DataFrame(
        dummy_rows,
        columns=["Algorithm", "DataType", "Size", "Time_ms", "Comparisons", "Swaps"],
    ).to_csv(CSV_PATH, index=False)
    print(f"Created dummy CSV at {CSV_PATH}")

df = pd.read_csv(CSV_PATH)
valid = df[~df["Time_ms"].isin(["TIMEOUT_SKIPPED", "UNSUPPORTED_SPAN"])].copy()
valid["Time_ms"] = valid["Time_ms"].astype(float)

# (a) Time vs. N (Log-Log) on RANDOM
rand_df = valid[valid["DataType"] == "RANDOM"]
if not rand_df.empty:
    plt.figure(figsize=(9, 5))
    for algo, grp in rand_df.groupby("Algorithm"):
        grp = grp.sort_values("Size")
        plt.plot(grp["Size"], grp["Time_ms"], marker="o", linewidth=2, label=algo)
    plt.xscale("log")
    plt.yscale("log")
    plt.xlabel("Array Size (N)")
    plt.ylabel("Execution Time (ms)")
    plt.title("Time vs. N (Log-Log Scale, RANDOM)")
    plt.grid(True, which="both", linestyle="--", alpha=0.5)
    plt.legend(fontsize=8, ncol=2)
    plt.tight_layout()
    plt.savefig(RESULTS_DIR / "chart_time_loglog.png", dpi=300)
    plt.close()

# (b) Input Sensitivity at target_size (100,000 if present, else max Size)
target_size = None
sub_target = pd.DataFrame()
if not valid.empty:
    target_size = 100000 if (valid["Size"] == 100000).any() else int(valid["Size"].max())
    sub_target = valid[valid["Size"] == target_size]

if not sub_target.empty:
    piv = sub_target.pivot_table(
        index="DataType", columns="Algorithm", values="Time_ms", aggfunc="median"
    )
    piv.plot(kind="bar", figsize=(11, 5.5), logy=True)
    plt.ylabel("Execution Time (ms, log scale)")
    plt.title(f"Input Sensitivity at N = {target_size:,}")
    plt.grid(axis="y", linestyle="--", alpha=0.5)
    plt.legend(fontsize=8, ncol=2)
    plt.tight_layout()
    plt.savefig(RESULTS_DIR / "chart_sensitivity_100k.png", dpi=300)
    plt.close()

# (c) Hybrid K-threshold curve
hyb = valid[valid["Algorithm"].str.startswith("HybridQuick_K", na=False)]
if not hyb.empty:
    plt.figure(figsize=(8, 4.5))
    for size, grp in hyb.groupby("Size"):
        grp = grp.assign(
            K=grp["Algorithm"].str.extract(r"HybridQuick_K(\d+)")[0].astype(int)
        ).sort_values("K")
        plt.plot(grp["K"], grp["Time_ms"], marker="o", linewidth=2, label=f"N={size}")
    plt.xlabel("Hybrid Threshold K")
    plt.ylabel("Execution Time (ms)")
    plt.title("HybridQuick K-Threshold Tuning")
    plt.grid(True, linestyle="--", alpha=0.5)
    plt.legend()
    plt.tight_layout()
    plt.savefig(RESULTS_DIR / "chart_hybrid_k.png", dpi=300)
    plt.close()

# (d) Comparisons vs. Swaps breakdown (exclude uncounted sentinels like JavaBuiltinSort = -1)
if not sub_target.empty:
    ops = sub_target.groupby("Algorithm")[["Comparisons", "Swaps"]].mean()
    ops = ops[(ops["Comparisons"] > 0) & (ops["Swaps"] > 0)]
    if not ops.empty:
        ops.plot(kind="bar", figsize=(10, 5), logy=True)
        plt.ylabel("Operation Count (log scale)")
        plt.title(f"Comparisons vs. Swaps at N = {target_size:,}")
        plt.grid(axis="y", linestyle="--", alpha=0.5)
        plt.tight_layout()
        plt.savefig(RESULTS_DIR / "chart_ops_breakdown.png", dpi=300)
        plt.close()

print("Saved charts to results/ directory.")