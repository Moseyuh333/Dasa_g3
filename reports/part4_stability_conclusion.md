# Phần 4: Sắp xếp đối tượng, Kiểm chứng tính ổn định & Kết luận

## 1. Kiểu nguyên thủy (`int[]`) vs. Đối tượng nặng (`Student[]`)
- **Mảng `int[]`:** Phần tử nằm liên tiếp trong bộ nhớ, tận dụng tốt L1/L2 cache và giảm chi phí truy xuất.
- **Mảng `Student[]`:** Java hoán vị tham chiếu thay vì sao chép toàn bộ payload 512 bytes, nhưng mỗi lần so sánh `score()` vẫn phải đi qua con trỏ (pointer chasing), dễ gây cache miss và tăng áp lực Heap/GC.

## 2. Kiểm chứng tính ổn định (Stability)
Sắp xếp danh sách `Student` (payload 512 bytes) theo `name` trước rồi theo `score` bằng `ObjectStability.runStabilityCheck()`:
- **`Arrays.sort` (TimSort):** `PASS` (`1.0049 ms`) — giữ nguyên thứ tự gốc của các phần tử bằng điểm.
- **`QuickSort` (Custom/Lomuto):** `FAIL` (`0.0064 ms`) — không giữ nguyên thứ tự tương đối của các phần tử bằng điểm.

## 3. Bảng tổng hợp thực nghiệm (`results/benchmark_data.csv`, phân bố `RANDOM`)

| Thuật toán | $N = 100{,}000$ (`Time_ms`) | $N = 100{,}000$ (`Comparisons` / `Swaps`) | $N = 1{,}000{,}000$ (`Time_ms`) | $N = 1{,}000{,}000$ (`Comparisons` / `Swaps`) |
| :--- | ---: | ---: | ---: | ---: |
| `BubbleSort` | 14117.8865 | 4,999,822,740 / 2,504,947,687 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `SelectionSort` | 2364.1345 | 4,999,950,000 / 99,983 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `InsertionSort` | 1334.4194 | 2,505,047,677 / 2,505,047,680 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `ShellSort` | 12.1854 | 3,847,603 / 3,593,397 | 144.3971 | 67,008,240 / 64,212,106 |
| `QuickSort_FirstPivot` | 7.5659 | 2,674,027 / 399,366 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `QuickSort_MiddlePivot` | 8.5777 | 2,338,669 / 404,326 | 88.8555 | 27,537,318 / 4,826,164 |
| `QuickSort_RandomPivot` | 8.4465 | 2,405,041 / 476,913 | 95.0722 | 29,144,004 / 5,514,198 |
| `QuickSort_MedianOfThree` | 8.0223 | 1,955,088 / 411,263 | 87.7846 | 23,373,199 / 4,915,412 |
| `MergeSort` | 8.9008 | 1,536,132 / 1,613,609 | 111.0035 | 18,674,681 / 19,345,417 |
| `HeapSort` | 8.7628 | 3,019,699 / 1,574,906 | 131.7816 | 36,796,732 / 19,050,153 |
| `CountingSort` | 0.7599 | 0 / 100,000 | 10.6184 | 0 / 1,000,000 |
| `RadixSortLSD` | 0.9363 | 0 / 400,000 | 10.1107 | 0 / 4,000,000 |
| `HybridQuick_K8` | 6.4177 | 1,996,125 / 436,828 | 77.0481 | 23,481,718 / 5,199,479 |
| `HybridQuick_K16` | 5.9449 | 1,999,487 / 544,575 | 73.2957 | 23,525,815 / 6,274,173 |
| `HybridQuick_K32` | 5.6373 | 2,144,807 / 789,744 | 69.9616 | 24,990,555 / 8,740,109 |
| `HybridQuick_K64` | 5.8268 | 2,565,907 / 1,310,425 | 72.6982 | 29,192,221 / 13,924,106 |
| `JavaBuiltinSort` | 5.7035 | -1 / -1 | 62.2735 | -1 / -1 |

## 4. Ma trận quyết định chọn thuật toán thực tế

| Tình huống | Thuật toán khuyến nghị | Lý do chính |
| :--- | :--- | :--- |
| Mảng nhỏ hoặc gần như đã sắp xếp | **Insertion Sort** | Overhead thấp, sát $O(n)$. |
| Dữ liệu lớn, mảng nguyên thủy, không cần ổn định | **QuickSort** (Median-of-Three / Random) hoặc **HybridQuick** | Ít bộ nhớ phụ, cache-friendly. |
| Cần giữ nguyên thứ tự gốc (Stability) | **MergeSort / TimSort** | Ổn định, đảm bảo $O(n \log n)$. |
| Số nguyên trong miền giá trị hẹp | **CountingSort / RadixSortLSD** | Không phụ thuộc so sánh cặp, đạt tốc độ tuyến tính. |
