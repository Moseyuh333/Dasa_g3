# Part 4: Object Sorting, Stability Verification & Conclusion

## 1. Kiểu nguyên thủy (`int[]`) vs. Đối tượng nặng (`Student[]`)
- **Mảng `int[]`:** Phần tử nằm liên tiếp trong bộ nhớ, tận dụng tốt L1/L2 cache và giảm chi phí truy xuất.
- **Mảng `Student[]`:** Java hoán vị tham chiếu thay vì sao chép toàn bộ payload 512 bytes, nhưng mỗi lần so sánh `score()` vẫn phải đi qua con trỏ (pointer chasing), dễ gây cache miss và tăng áp lực Heap/GC.

## 2. Kiểm chứng tính ổn định (Stability)
Sắp xếp danh sách `Student` theo `name` trước rồi theo `score`:
- **`Arrays.sort` (TimSort):** `PASS` — giữ nguyên thứ tự gốc của các phần tử bằng điểm.
- **`QuickSort` (Lomuto):** `FAIL` — có thể đổi thứ tự tương đối của các phần tử bằng điểm.

## 3. Ma trận quyết định chọn thuật toán thực tế

| Tình huống | Thuật toán khuyến nghị | Lý do chính |
| :--- | :--- | :--- |
| Mảng nhỏ hoặc gần như đã sắp xếp | **Insertion Sort** | Overhead thấp, sát $O(n)$. |
| Dữ liệu lớn, mảng nguyên thủy, không cần ổn định | **QuickSort** (Median-of-Three / Random) hoặc **HybridQuick** | Ít bộ nhớ phụ, cache-friendly. |
| Cần giữ nguyên thứ tự gốc (Stability) | **MergeSort / TimSort** | Ổn định, đảm bảo $O(n \log n)$. |
| Số nguyên trong miền giá trị hẹp | **CountingSort / RadixSortLSD** | Không phụ thuộc so sánh cặp, đạt tốc độ tuyến tính. |
```[cite: 2]