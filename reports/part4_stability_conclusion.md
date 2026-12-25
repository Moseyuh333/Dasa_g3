# Phần 4: Sắp xếp đối tượng, Kiểm chứng tính ổn định & Kết luận

## 1. Kiểu nguyên thủy (`int[]`) vs. Đối tượng nặng (`Student[]`)
- **Mảng `int[]`:** Phần tử nằm liên tiếp trong bộ nhớ, tận dụng tốt L1/L2 cache và giảm chi phí truy xuất.
- **Mảng `Student[]`:** Java hoán vị tham chiếu thay vì sao chép toàn bộ payload 512 bytes, nhưng mỗi lần so sánh `score()` vẫn phải đi qua con trỏ (pointer chasing), dễ gây cache miss và tăng áp lực Heap/GC.

## 2. Kiểm chứng tính ổn định (Stability)
Sắp xếp danh sách `Student` (payload 512 bytes) theo `name` trước rồi theo `score` bằng `ObjectStability.runStabilityCheck()`:
- **`Arrays.sort` (TimSort):** `PASS` (`0.6323 ms`) — giữ nguyên thứ tự gốc của các phần tử bằng điểm.
- **`QuickSort` (Custom/Lomuto):** `FAIL` (`0.0045 ms`) — không giữ nguyên thứ tự tương đối của các phần tử bằng điểm.

## 3. Bảng tổng hợp thực nghiệm (`results/benchmark_data.csv`, phân bố `RANDOM`)

| Thuật toán | $N = 100{,}000$ (`Time_ms`) | $N = 100{,}000$ (`Comparisons` / `Swaps`) | $N = 1{,}000{,}000$ (`Time_ms`) | $N = 1{,}000{,}000$ (`Comparisons` / `Swaps`) |
| :--- | ---: | ---: | ---: | ---: |
| `BubbleSort` | 31165.4374 | 4,999,822,740 / 2,504,947,687 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `SelectionSort` | 5077.6399 | 4,999,950,000 / 99,983 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `InsertionSort` | 2937.1198 | 2,505,047,677 / 2,505,047,680 | `TIMEOUT_SKIPPED` | 0 / 0 |
| `ShellSort` | 22.3651 | 3,847,603 / 3,593,397 | 309.4587 | 67,008,240 / 64,212,106 |
| `QuickSort_FirstPivot` | 16.0806 | 2,674,027 / 399,366 | 191.4886 | 30,099,864 / 4,839,678 |
| `QuickSort_MiddlePivot` | 17.2135 | 2,338,669 / 404,326 | 196.4904 | 27,537,318 / 4,826,164 |
| `QuickSort_RandomPivot` | 18.4455 | 2,405,041 / 476,913 | 212.7155 | 29,144,004 / 5,514,198 |
| `QuickSort_MedianOfThree` | 16.3406 | 1,955,088 / 411,263 | 193.8564 | 23,373,199 / 4,915,412 |
| `MergeSort` | 19.5706 | 1,536,132 / 1,613,609 | 239.1245 | 18,674,681 / 19,345,417 |
| `HeapSort` | 19.9767 | 3,019,699 / 1,574,906 | 262.0533 | 36,796,732 / 19,050,153 |
| `CountingSort` | 1.7146 | 0 / 100,000 | 20.3875 | 0 / 1,000,000 |
| `RadixSortLSD` | 2.3549 | 0 / 400,000 | 20.4128 | 0 / 4,000,000 |
| `HybridQuick_K8` | 14.8356 | 1,996,125 / 436,828 | 170.0708 | 23,481,718 / 5,199,479 |
| `HybridQuick_K16` | 13.7488 | 1,999,487 / 544,575 | 163.4327 | 23,525,815 / 6,274,173 |
| `HybridQuick_K32` | 13.1401 | 2,144,807 / 789,744 | 158.9567 | 24,990,555 / 8,740,109 |
| `HybridQuick_K64` | 13.4227 | 2,565,907 / 1,310,425 | 159.6210 | 29,192,221 / 13,924,106 |
| `JavaBuiltinSort` | 12.0994 | -1 / -1 | 142.8136 | -1 / -1 |

## 4. Ma trận quyết định chọn thuật toán thực tế

| Tình huống | Thuật toán khuyến nghị | Lý do chính |
| :--- | :--- | :--- |
| Mảng nhỏ hoặc gần như đã sắp xếp | **Insertion Sort** | Overhead thấp, sát $O(n)$. |
| Dữ liệu lớn, mảng nguyên thủy, không cần ổn định | **QuickSort** (Median-of-Three / Random) hoặc **HybridQuick** | Ít bộ nhớ phụ, cache-friendly. |
| Cần giữ nguyên thứ tự gốc (Stability) | **MergeSort / TimSort** | Ổn định, đảm bảo $O(n \log n)$. |
| Số nguyên trong miền giá trị hẹp | **CountingSort / RadixSortLSD** | Không phụ thuộc so sánh cặp, đạt tốc độ tuyến tính. |
