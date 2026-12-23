# Phân tích thực nghiệm các thuật toán sắp xếp

- **Tên nhóm:** Nhóm số 3
- **Tên đề tài:** Phân tích thực nghiệm các thuật toán sắp xếp
- **Danh sách thành viên:**

| MSSV | Họ và tên |
| :--- | :--- |
| 23162012 | Phạm Lê Anh Duy |
| 23162030 | Nguyễn Quốc Huy |
| 23162038 | Nguyễn Hoàng Khang |
| 23162046 | Nguyễn Minh Khôi |

---

## 1. Giới thiệu

Dự án xây dựng bộ khung thực nghiệm bằng **Java** và **Python** để đo đạc, đối chiếu và trực quan hóa hiệu năng của **17 biến thể thuật toán sắp xếp** trên 5 phân phối dữ liệu đầu vào (`RANDOM`, `SORTED`, `NEARLY_SORTED`, `REVERSED`, `FEW_UNIQUE`) với kích thước mảng từ `1,000` đến `1,000,000` phần tử, kết hợp kiểm chứng tính ổn định trên dữ liệu đối tượng (`ObjectStability`: `TimSort` qua `Arrays.sort` so với `QuickSort` tự cài đặt).

---

## 2. Cấu trúc thư mục dự án (28 tệp)

```text
Dasa_g3/
├── .gitignore
├── README.md
├── reports/
│   ├── dasa230179_nhom03_de04_bao_cao.docx
│   ├── dasa230179_nhom03_de04_bao_cao.pdf
│   ├── dasa230179_nhom03_de04_slide.pdf
│   ├── dasa230179_nhom03_de04_slide.pptx
│   ├── part1_methodology_quadratic.md
│   ├── part2_loglinear_cache.md
│   ├── part3_linear_hybrid.md
│   ├── part4_stability_conclusion.md
│   ├── results_m2.csv
│   └── results_m3.csv
├── results/
│   ├── benchmark_data.csv
│   ├── chart_hybrid_k.png
│   ├── chart_ops_breakdown.png
│   ├── chart_sensitivity_100k.png
│   ├── chart_time_loglog.png
│   └── env_info.txt
├── scripts/
│   └── plot_results.py
└── src/
    ├── BenchmarkRunner.java
    ├── algorithms/
    │   ├── LinearAndHybrid.java
    │   ├── LogLinearSorts.java
    │   ├── ObjectStability.java
    │   └── QuadraticSorts.java
    └── core/
        ├── DataGenerator.java
        ├── DataType.java
        ├── Metrics.java
        └── SortingAlgorithm.java
```

---

## 3. Tổng quan 4 Module & 17 Thuật toán

- **Module 1 — Nền tảng & Nhóm thuật toán $O(n^2)$ (`src/core/`, `src/algorithms/QuadraticSorts.java`):**
  - Hợp đồng lõi: `SortingAlgorithm`, `Metrics`, `DataType`, `DataGenerator` (sinh dữ liệu nhất quán với `Random(42)`).
  - **4 thuật toán:** `BubbleSort` (có tối ưu dừng sớm), `SelectionSort`, `InsertionSort`, `ShellSort` (dãy khoảng cách Knuth).
- **Module 2 — Nhóm $O(n \log n)$ & Phân tích bộ nhớ (`src/algorithms/LogLinearSorts.java`):**
  - **6 biến thể (`LogLinearSorts.allVariants()`):** `QuickSort_FirstPivot`, `QuickSort_MiddlePivot`, `QuickSort_RandomPivot`, `QuickSort_MedianOfThree`, `MergeSort` (top-down), `HeapSort` (Floyd heapify lặp).
- **Module 3 — Nhóm Tuyến tính & Lai ghép (`src/algorithms/LinearAndHybrid.java`):**
  - **7 biến thể (`LinearAndHybrid.variants()`):** `CountingSort` (giới hạn `MAX_SPAN = 10_000_000`), `RadixSortLSD` (cơ số 256, hỗ trợ số nguyên có dấu), `HybridQuick_K8`, `HybridQuick_K16`, `HybridQuick_K32`, `HybridQuick_K64` (QuickSort kết hợp InsertionSort theo ngưỡng `K`), và `JavaBuiltinSort` (`Arrays.sort(int[])`).
- **Module 4 — Kiểm chứng ổn định, Runner & Trực quan hóa (`src/algorithms/ObjectStability.java`, `src/BenchmarkRunner.java`, `scripts/plot_results.py`):**
  - `ObjectStability.runStabilityCheck()`: kiểm chứng `Arrays.sort(Student[], Comparator)` (`TimSort`) bảo toàn thứ tự tương đối của các bản ghi `Student` có điểm bằng nhau (`PASS`), trong khi `quickSortUnstableByScore` tự cài đặt không bảo toàn (`FAIL`).
  - `BenchmarkRunner`: chạy toàn bộ 17 thuật toán trên 5 phân phối và 6 mức kích thước (`1,000` đến `1,000,000`), ghi kết quả ra `results/benchmark_data.csv` và `results/env_info.txt`.

---

## 4. Hướng dẫn biên dịch và chạy thực nghiệm

> **Lưu ý trên Windows PowerShell 5.1:** sử dụng dấu `;` thay cho `&&` nếu ghép nhiều lệnh trên cùng một dòng.

### 4.1. Biên dịch mã nguồn Java

```powershell
javac -d out src/core/*.java src/algorithms/*.java src/BenchmarkRunner.java
```

### 4.2. Chạy bộ đo hiệu năng toàn phần (`BenchmarkRunner`)

```powershell
java -cp out BenchmarkRunner
```

Lệnh trên sẽ thực thi kiểm chứng `ObjectStability` và chạy benchmark đầy đủ (5 lần đo chính thức + 5 lần warm-up cho mỗi cấu hình), xuất dữ liệu ra `results/benchmark_data.csv` và thông tin môi trường ra `results/env_info.txt`.

### 4.3. Vẽ biểu đồ từ dữ liệu thực nghiệm (`plot_results.py`)

```powershell
python scripts/plot_results.py
```

---

## 5. Tổng hợp sản phẩm bàn giao (`reports/` & `results/`)

### Thư mục `reports/`

| Tài liệu của Nhóm 03 | Bản chỉnh sửa | Bản xem nhanh |
| --- | --- | --- |
| Báo cáo đề tài 04 | [Word](reports/dasa230179_nhom03_de04_bao_cao.docx) | [PDF, 15 trang](reports/dasa230179_nhom03_de04_bao_cao.pdf) |
| Bài thuyết trình | [PowerPoint](reports/dasa230179_nhom03_de04_slide.pptx) | [PDF, 12 slide](reports/dasa230179_nhom03_de04_slide.pdf) |

Báo cáo và slide dùng [số liệu thực nghiệm](results/benchmark_data.csv) và [thông tin môi trường tại phiên bản b9510fa](https://github.com/Moseyuh333/Dasa_g3/blob/b9510fab1a6e3c52200f2578a7091d2ccd0bdddc/results/env_info.txt).

**Các phần phân tích theo module**

- `part1_methodology_quadratic.md`: Phương pháp luận thực nghiệm và phân tích nhóm thuật toán bậc hai (`QuadraticSorts`).
- `part2_loglinear_cache.md`: Phân tích nhóm $O(n \log n)$, chiến lược chọn pivot, hành vi cache và bộ nhớ (kèm phụ lục số liệu `results_m2.csv`).
- `part3_linear_hybrid.md`: Phân tích nhóm sắp xếp tuyến tính (`CountingSort`, `RadixSortLSD`) và thuật toán lai ghép `HybridQuick_K` (kèm phụ lục số liệu `results_m3.csv`).
- `part4_stability_conclusion.md`: Kiểm chứng tính ổn định trên đối tượng (`ObjectStability`), bảng tổng hợp thực nghiệm toàn phần tại $N = 100,000$ và $N = 1,000,000$, cùng kết luận khuyến nghị.

### Thư mục `results/`
- `benchmark_data.csv`: Tập dữ liệu thực nghiệm đầy đủ (511 dòng: 1 dòng tiêu đề + 510 dòng kết quả cho 17 thuật toán $\times$ 5 phân phối $\times$ 6 kích thước).
- `env_info.txt`: Thông số phần cứng và phiên bản Java của môi trường chạy thực nghiệm.
- `chart_time_loglog.png`: Biểu đồ log-log thời gian thực thi theo kích thước mảng $N$.
- `chart_sensitivity_100k.png`: Biểu đồ độ nhạy của các thuật toán theo 5 phân phối dữ liệu tại $N = 100,000$.
- `chart_ops_breakdown.png`: Biểu đồ phân rã số phép so sánh (`Comparisons`) và hoán đổi (`Swaps`).
- `chart_hybrid_k.png`: Biểu đồ khảo sát ngưỡng chuyển đổi `K` (`8, 16, 32, 64`) của `HybridQuick`.
