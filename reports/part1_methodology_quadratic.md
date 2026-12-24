# Phần 1: Phương pháp thực nghiệm & Phân tích các thuật toán sắp xếp bậc hai

## 1. Tổng quan

Báo cáo này thiết lập phương pháp luận thực nghiệm để đo đạc hiệu năng các thuật toán sắp xếp trên Java (JDK 22), đồng thời trình bày phân tích lý thuyết và kết quả đo đạc thực nghiệm cho ba thuật toán sắp xếp dựa trên so sánh kinh điển có độ phức tạp $O(n^2)$—**Bubble Sort** (tối ưu dừng sớm), **Selection Sort**, và **Insertion Sort** (dịch chuyển phần tử)—cùng **Shell Sort** (chuỗi bước nhảy Knuth) như một mở rộng thích nghi dựa trên khoảng cách bước nhảy.

---

## 2. Phương pháp thực nghiệm

### 2.1 Môi trường thử nghiệm

| Thành phần | Thông số kỹ thuật |
|---|---|
| **Hệ điều hành (OS)** | Windows (x64, Build 26100) |
| **CPU** | 12th Gen Intel(R) Core(TM) i5-12450H |
| **Bộ nhớ (RAM)** | 15.63 GB RAM |
| **JDK / JVM** | Java(TM) SE Runtime Environment (build 22+36-2370), Java HotSpot(TM) 64-Bit Server VM (mixed mode, sharing) |

### 2.2 Lý do làm nóng JVM (JVM Warm-Up)

Việc đo hiệu năng trên máy ảo Java (JVM) đòi hỏi tách biệt giai đoạn khởi động nguội (*cold-start*) khỏi hiệu năng ổn định (*steady-state*):
- **Biên dịch phân tầng (Interpreted -> C1 -> C2 JIT):** Ban đầu HotSpot thực thi bytecode bằng trình thông dịch, sau đó thu thập hồ sơ các phương thức nóng để biên dịch C1 (client), và cuối cùng áp dụng tối ưu hóa chuyên sâu (nội tuyến hóa hàm, tháo cuộn vòng lặp, khử kiểm tra biên mảng) bằng trình biên dịch JIT C2 (server).
- **Giảm nhiễu nạp lớp & thu gom rác (GC):** Thực hiện 2–3 lượt chạy làm nóng không bấm giờ cho mỗi thuật toán trên mảng nhỏ ($n \in [1{,}000, 5{,}000]$) trước khi đo chính thức giúp các vòng lặp sắp xếp và bộ đếm `Metrics` được biên dịch JIT hoàn chỉnh, giảm độ lệch chuẩn giữa các lượt đo.

### 2.3 Đo thời gian độ phân giải cao & Lấy trung bình

- **`System.nanoTime()` so với `System.currentTimeMillis()`:** Mọi lượt đo đều sử dụng `System.nanoTime()`, cung cấp đồng hồ đơn điệu độ phân giải nano-giây phù hợp cho vi đo lường (*micro-benchmarking*), tránh độ phân giải thô (thường 10–15 ms trên Windows) và sai lệch đồng hồ hệ thống NTP/DST của `System.currentTimeMillis()`.
- **Trung bình nhiều lượt chạy:** Mỗi cấu hình `(Algorithm, DataType, Size)` được thực thi **5 lần** trong pha đo đạc, lấy giá trị trung bình cộng của thời gian chạy ($\text{ms} = \Delta t_{\text{ns}} / 10^6$), số phép so sánh và số phép hoán vị/ghi. Để giữ tổng thời gian chạy hợp lý, nếu một lượt đơn ở $n = 100{,}000$ vượt quá $15{,}000\text{ ms}$ (15 giây), cấu hình đó được giới hạn dừng sau lượt chạy đó (ghi nhận ở `BubbleSort` trên `RANDOM` mức $17{,}854.48\text{ ms}$ và `FEW_UNIQUE` mức $19{,}466.17\text{ ms}$).

### 2.4 Sinh dữ liệu tất định & Bảo toàn mảng đầu vào

- **Tập dữ liệu tất định:** `core.DataGenerator` sử dụng hạt giống cố định `DEFAULT_SEED = 42L` (`new Random(42L)`) cho từng cặp `(DataType, Size)` trên cả 5 phân phối đầu vào:
  - `RANDOM`: Số nguyên không âm phân phối đều trong $[0, \max(1, n))$.
  - `SORTED`: Dãy tăng nghiêm ngặt $0, 1, \dots, n - 1$.
  - `NEARLY_SORTED`: Dãy tăng dần sau đó thực hiện $\text{round}(0.05 \cdot n)$ phép hoán vị **liền kề** ngẫu nhiên (với $n \ge 2$), tạo ra các cặp nghịch thế cục bộ.
  - `REVERSED`: Dãy giảm nghiêm ngặt $n - 1, n - 2, \dots, 0$.
  - `FEW_UNIQUE`: Số nguyên có độ trùng lặp cao lấy đều trong đoạn $[0, 10]$.
- **Nhân bản mảng & Đặt lại `Metrics`:** Trước mỗi lượt chạy (cả làm nóng lẫn đo chính thức), mảng đầu vào được sao chép bằng `arr.clone()` và gọi `Metrics.reset()`. Điều này đảm bảo mọi lượt chạy và mọi thuật toán đều xử lý cùng một dữ liệu đầu vào nguyên bản, không bị biến đổi chéo hay cộng dồn bộ đếm cũ.

### 2.5 Chính sách giới hạn quy mô (`TIMEOUT_SKIPPED`)

Các phép đo thực nghiệm cho nhóm thuật toán $O(n^2)$ được thu thập tại các kích thước `1,000`, `10,000`, `50,000`, và `100,000`. Với các kích thước rất lớn (`500,000` và `1,000,000`), thuật toán bậc hai cần số phép toán gấp $\approx 25\times$ đến $100\times$ so với $n = 100{,}000$ (kéo dài hàng chục phút mỗi cấu hình), nên được chủ động bỏ qua trong `BenchmarkRunner` và ghi nhận là `TIMEOUT_SKIPPED`. *(Lưu ý: bản thân mã nguồn `QuadraticSorts` và `DataGenerator` vẫn hoạt động bình thường trên $n > 100{,}000$; riêng `ShellSort` được đo đầy đủ tới $n = 1{,}000{,}000$.)*

### 2.6 Lược đồ xuất CSV

Toàn bộ kết quả thực nghiệm tuân theo lược đồ chuẩn:
```text
Algorithm,DataType,Size,Time_ms,Comparisons,Swaps
```
Khi một cấu hình $O(n^2)$ bị bỏ qua theo chính sách quy mô ($n > 100{,}000$), các cột `Time_ms`, `Comparisons`, và `Swaps` được ghi nhận là `TIMEOUT_SKIPPED`.

---

## 3. Phân tích độ phức tạp lý thuyết

### 3.1 Bảng tổng hợp Độ phức tạp, Bộ nhớ, Tính ổn định & Tính thích nghi

| Thuật toán | So sánh Tốt nhất | So sánh Trung bình | So sánh Xấu nhất | Hoán vị / Ghi Tốt nhất | Hoán vị / Ghi Trung bình | Hoán vị / Ghi Xấu nhất | Bộ nhớ phụ | Ổn định (Stable) | Thích nghi (Adaptive) |
|---|---|---|---|---|---|---|---|---|---|
| **BubbleSort** (dừng sớm) | $\Theta(n)$ ($n - 1$) | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $0$ | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $O(1)$ | Có | Có |
| **SelectionSort** | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $0$ | $O(n)$ ($\le n - 1$) | $O(n)$ ($\le n - 1$) | $O(1)$ | Không | Không |
| **InsertionSort** (dịch chuyển) | $\Theta(n)$ ($n - 1$) | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2}$) | $0$ | $\Theta(n^2)$ | $\Theta(n^2)$ ($\frac{n(n-1)}{2} + n - 1$) | $O(1)$ | Có | Có |
| **ShellSort** (bước nhảy Knuth) | $O(n \log_3 n)$ | $\approx O(n^{1.25})\text{--}O(n^{1.5})$ | $O(n^{3/2})$ | $0$ | $\approx O(n^{1.25})\text{--}O(n^{1.5})$ | $O(n^{3/2})$ | $O(1)$ | Không | Có |

### 3.2 Ghi chú cấu trúc cài đặt và đo đếm phép toán

1. **BubbleSort (`algorithms.QuadraticSorts.BubbleSort`):**
   - Dùng phép so sánh nghiêm ngặt `arr[j] > arr[j + 1]` (giữ tính ổn định) và cờ dừng sớm `swapped` cho mỗi lượt duyệt ngoài.
   - Trên `SORTED`, chỉ một lượt duyệt thực hiện $n - 1$ phép so sánh và $0$ hoán vị rồi dừng ở $O(n)$.
   - Trên `REVERSED` hoặc `NEARLY_SORTED` khi có phần tử nhỏ nằm gần cuối dãy ("con rùa" — *turtles*), phần tử chỉ dịch chuyển tối đa 1 vị trí mỗi lượt, làm tăng mạnh số lượt duyệt và hoán vị.
2. **SelectionSort (`algorithms.QuadraticSorts.SelectionSort`):**
   - Luôn quét toàn bộ phần hậu tố chưa sắp xếp ở mỗi lượt bất kể thứ tự đầu vào, thực hiện đúng $\frac{n(n-1)}{2}$ phép so sánh trong mọi trường hợp (không nhạy cảm với thứ tự đầu vào về số lần so sánh).
   - Thực hiện tối đa 1 lần hoán vị ở mỗi vòng lặp ngoài khi `minIdx != i` (tổng số hoán vị $O(n)$). Hoán vị không liền kề làm mất tính ổn định.
3. **InsertionSort (`algorithms.QuadraticSorts.InsertionSort`):**
   - Vòng lặp trong theo kiểu dịch chuyển tăng `m.comparisons++` ngay trước `if (arr[j] > key)` để đếm chính xác cả phép so sánh kết thúc vòng lặp ($n - 1$ so sánh, $0$ lần ghi trên `SORTED`).
   - Mỗi lần dịch phần tử (`arr[j + 1] = arr[j]`) và mỗi lần chèn khóa cuối cùng khi `j + 1 != i` đều tăng `m.swaps`. Trên `NEARLY_SORTED`, các nghịch thế cục bộ giữ vòng lặp trong rất ngắn, giúp thuật toán đạt hiệu năng tiệm cận $O(n)$.
4. **ShellSort (`algorithms.QuadraticSorts.ShellSort`):**
   - Cài đặt chuỗi bước nhảy Knuth $h_k = \frac{3^k - 1}{2}$ (`h = 3*h + 1`, bắt đầu từ $h < n / 3$ lớn nhất và giảm dần bằng `h /= 3` về $h = 1$).
   - Mỗi lượt $h$-sort thực thi vòng lặp chèn dịch chuyển và cơ chế đếm `m.comparisons++` / `m.swaps++` đồng nhất với `InsertionSort`, giúp đối chiếu trực tiếp số phép toán. Các phép dịch chuyển tầm xa phá vỡ tính ổn định nhưng triệt tiêu nhanh các nghịch thế ở khoảng cách lớn trước lượt cuối $h = 1$.

---

## 4. Kết quả thực nghiệm

### 4.1 Bảng tổng hợp theo từng thuật toán

#### BubbleSort (`algorithms.QuadraticSorts.BubbleSort`)

| Phân phối (`DataType`) | Kích thước (`Size`) | Thời gian (ms) | Số so sánh (`Comparisons`) | Số hoán vị (`Swaps`) |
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

#### ShellSort (`algorithms.QuadraticSorts.ShellSort`, bước nhảy Knuth)

| Phân phối (`DataType`) | Kích thước (`Size`) | Thời gian (ms) | Số so sánh (`Comparisons`) | Số lần ghi / dịch (`Swaps`) |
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

*\* Giới hạn 1 lượt chạy do vượt ngưỡng $15{,}000\text{ ms}$ cho một lượt đơn.*

#### SelectionSort (`algorithms.QuadraticSorts.SelectionSort`)

| Phân phối (`DataType`) | Kích thước (`Size`) | Thời gian (ms) | Số so sánh (`Comparisons`) | Số hoán vị (`Swaps`) |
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

#### ShellSort (`algorithms.QuadraticSorts.ShellSort`, bước nhảy Knuth)

| Phân phối (`DataType`) | Kích thước (`Size`) | Thời gian (ms) | Số so sánh (`Comparisons`) | Số lần ghi / dịch (`Swaps`) |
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

| Phân phối (`DataType`) | Kích thước (`Size`) | Thời gian (ms) | Số so sánh (`Comparisons`) | Số lần ghi / dịch (`Swaps`) |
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

#### ShellSort (`algorithms.QuadraticSorts.ShellSort`, bước nhảy Knuth)

| Phân phối (`DataType`) | Kích thước (`Size`) | Thời gian (ms) | Số so sánh (`Comparisons`) | Số lần ghi / dịch (`Swaps`) |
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

### 4.2 Dữ liệu CSV tổng hợp thô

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

## 5. Phân tích độ nhạy lý thuyết so với thực nghiệm

### 5.1 Insertion Sort: Tính thích nghi thực thụ trên `SORTED` và `NEARLY_SORTED`
- **`SORTED` ($O(n)$):** Khớp hoàn toàn với lý thuyết—tại $n = 100{,}000$, `InsertionSort` chỉ thực hiện $n - 1 = 99{,}999$ phép so sánh và $0$ lần ghi trong $0.200\text{ ms}$.
- **`NEARLY_SORTED` (tiệm cận $O(n)$):** Do `DataGenerator` thực hiện $\text{round}(0.05n)$ phép hoán vị **liền kề** ngẫu nhiên, các nghịch thế được giữ ở phạm vi cục bộ. Tại $n = 100{,}000$, `InsertionSort` chỉ cần $104{,}757$ phép so sánh ($\approx 1.05n$) và $9{,}395$ lần ghi/dịch trong $0.246\text{ ms}$—nhanh hơn **$7{,}700\times$** so với trên `RANDOM` ($1{,}904.171\text{ ms}$).
- **`REVERSED` ($\Theta(n^2)$):** Mọi phần tử đều phải dịch về đầu mảng, tạo ra $\frac{n(n-1)}{2} = 4{,}999{,}950{,}000$ phép so sánh và $5{,}000{,}049{,}999$ lần ghi ở $n = 100{,}000$ ($3{,}761.751\text{ ms}$), nhưng vẫn nhanh hơn gần $2\times$ so với `BubbleSort` ($7{,}134.522\text{ ms}$) vì phép dịch chỉ ghi mảng 1 lần mỗi bước thay vì 3 lần ghi như một phép hoán vị đầy đủ.

### 5.2 Bubble Sort: Lợi ích dừng sớm so với chi phí hoán vị & phần tử "Rùa" (*Turtles*)
- **`SORTED` ($O(n)$):** Cờ `swapped` giúp kết thúc ngay sau 1 lượt duyệt ($99{,}999$ so sánh, $0$ hoán vị, $0.042\text{ ms}$ tại $n = 100{,}000$).
- **`NEARLY_SORTED`:** Vì các hoán vị liền kề chỉ làm lệch vị trí một khoảng nhỏ, chỉ cần 4 lượt duyệt ở $n = 100{,}000$ ($399{,}990$ so sánh, $4{,}758$ hoán vị, $0.193\text{ ms}$). Tuy nhiên, khác với `InsertionSort`, chỉ cần một phần tử nhỏ nằm lệch xa về cuối dãy (*turtle*) cũng buộc `BubbleSort` phải chạy thêm một lượt quét $O(n)$ đầy đủ.
- **`RANDOM` và `REVERSED` ($\Theta(n^2)$):** Trên `RANDOM` ($n = 100{,}000$), `BubbleSort` thực hiện $4.9998 \times 10^9$ phép so sánh và $2.5049 \times 10^9$ phép hoán vị 3 lần ghi, mất $17{,}854.479\text{ ms}$—chậm hơn $9.3\times$ so với `InsertionSort` ($1{,}904.171\text{ ms}$). Đáng chú ý, `RANDOM` chậm hơn `REVERSED` ($7{,}134.522\text{ ms}$) dù số hoán vị chỉ bằng một nửa, nguyên nhân là nhánh `arr[j] > arr[j + 1]` có xác suất rẽ nhánh ngẫu nhiên gây phạt dự đoán sai nhánh (*branch misprediction*) nặng trên đường ống CPU hiện đại, trong khi `REVERSED` có nhánh dự đoán đúng 100%.

### 5.3 Selection Sort: So sánh không phụ thuộc đầu vào & Hoán vị tối thiểu $O(n)$
- **Không nhạy cảm về số so sánh ($\Theta(n^2)$):** `SelectionSort` luôn thực hiện $\frac{n(n-1)}{2}$ phép so sánh bất kể thứ tự đầu vào ($499{,}500$ tại $n = 1{,}000$; $4{,}999{,}950{,}000$ tại $n = 100{,}000$ cho **cả 5** `DataType`). Trên `SORTED` ($n = 100{,}000$), thuật toán mất $5{,}356.417\text{ ms}$—chậm hơn **$26{,}000\times$** so với `InsertionSort` ($0.200\text{ ms}$).
- **Hoán vị tối thiểu ($O(n)$):** Số hoán vị không bao giờ vượt quá $n - 1$ ($0$ trên `SORTED`, $4{,}752$ trên `NEARLY_SORTED`, $50{,}000$ trên `REVERSED`, $99{,}983$ trên `RANDOM` tại $n = 100{,}000$). Do đó, `SelectionSort` thua kém `InsertionSort` trên mảng `int[]` trong RAM, nhưng vẫn có giá trị khi chi phí ghi/hoán vị đắt hơn rất nhiều lần so với phép so sánh khóa.

### 5.4 Ảnh hưởng trùng lặp `FEW_UNIQUE` (`[0, 10]`) & Kiểm chứng tỷ lệ tăng trưởng thực nghiệm
- **Ảnh hưởng giá trị trùng lặp (`FEW_UNIQUE`):** Với các giá trị phân bố đều trong 11 nhóm ($[0, 10]$), khoảng $\frac{1}{11} \approx 9.1\%$ cặp phần tử bằng nhau không cần hoán vị. Tại $n = 100{,}000$:
  - `InsertionSort` giảm $\approx 9.2\%$ số so sánh và dịch chuyển so với `RANDOM` ($2.505 \times 10^9 \to 2.275 \times 10^9$), giúp thời gian giảm từ $1{,}904.171\text{ ms}$ xuống $1{,}440.790\text{ ms}$.
  - `SelectionSort` giảm số hoán vị từ $99{,}983$ (`RANDOM`) xuống $90{,}983$ ($\approx 9.0\%$), trong khi số so sánh giữ nguyên $4{,}999{,}950{,}000$.
  - `BubbleSort` giảm $\approx 9.2\%$ số hoán vị ($2.505 \times 10^9 \to 2.275 \times 10^9$), nhưng thời gian tăng nhẹ ($17{,}854.479\text{ ms} \to 19{,}466.173\text{ ms}$) do xung đột dự đoán nhánh trên các cặp bằng/khác xen kẽ.
- **Kiểm chứng tỷ lệ tăng trưởng bậc hai so với tuyến tính ($T(10n) / T(n)$):**
  - **Bậc hai ($\approx 100\times$ khi kích thước tăng $10\times$):**
    - `SelectionSort` `RANDOM`: $0.506 \to 52.000\text{ ms}$ ($102.8\times$) và $52.000 \to 5{,}109.465\text{ ms}$ ($98.3\times$).
    - `InsertionSort` `REVERSED`: $0.373 \to 35.960\text{ ms}$ ($96.4\times$) và $35.960 \to 3{,}761.751\text{ ms}$ ($104.6\times$).
    - `BubbleSort` `REVERSED`: $0.726 \to 70.589\text{ ms}$ ($97.2\times$) và $70.589 \to 7{,}134.522\text{ ms}$ ($101.1\times$).
  - **Tuyến tính ($\approx 10\times$ khi kích thước tăng $10\times$):**
    - `InsertionSort` `SORTED`: $0.002 \to 0.022\text{ ms}$ ($\approx 11.0\times$) và $0.022 \to 0.200\text{ ms}$ ($9.1\times$).
    - `InsertionSort` `NEARLY_SORTED`: $0.002 \to 0.024\text{ ms}$ ($\approx 12.0\times$) và $0.024 \to 0.246\text{ ms}$ ($10.3\times$).
    - `BubbleSort` `NEARLY_SORTED`: $0.002 \to 0.021\text{ ms}$ ($\approx 10.5\times$) và $0.021 \to 0.193\text{ ms}$ ($9.2\times$).

### 5.5 InsertionSort so với ShellSort: Phá vỡ rào cản $O(n^2)$

Trong khi `InsertionSort` bị chặn bởi $\Theta(n^2)$ trên dữ liệu xáo trộn—vì mỗi phép dịch liền kề chỉ khử tối đa **một nghịch thế**—`ShellSort` sử dụng chuỗi bước nhảy Knuth ($h = 3h + 1$, bắt đầu từ $h < n/3$ lớn nhất) để sắp xếp sơ bộ các mảng con theo bước nhảy lớn trước khi thu hẹp về $h = 1$.

1. **Triệt tiêu nghịch thế tầm xa:** Trên mảng $n = 100{,}000$, `ShellSort` thực hiện 10 lượt bước nhảy ($h = 29524, 9841, 3280, 1093, 364, 121, 40, 13, 4, 1$). Các lượt $h$ lớn ban đầu đưa phần tử vượt hàng nghìn vị trí chỉ với $O(1)$ phép dịch, làm sụp đổ nhanh tổng số nghịch thế để lượt cuối $h = 1$ chỉ xử lý một mảng gần như đã có thứ tự.
2. **Đối chiếu thực nghiệm trực tiếp ($n = 100{,}000$, JDK 22):**

| Phân phối (`DataType`) | Thời gian InsertionSort (ms) | Thời gian ShellSort (ms) | Tăng tốc (`Speedup`) | So sánh InsertionSort | So sánh ShellSort |
|---|---:|---:|---:|---:|---:|
| `RANDOM` | 1,904.171 | 13.145 | **144.9$\times$** | 2,505,047,677 | 3,847,603 |
| `REVERSED` | 3,761.751 | 1.598 | **2,354.0$\times$** | 4,999,950,000 | 1,504,850 |
| `FEW_UNIQUE` | 1,440.790 | 3.300 | **436.6$\times$** | 2,275,080,326 | 1,338,640 |
| `SORTED` | 0.200 | 1.133 | 0.18$\times$ | 99,999 | 955,719 |
| `NEARLY_SORTED` | 0.246 | 0.838 | 0.29$\times$ | 104,757 | 960,477 |

3. **Phá vỡ tăng trưởng $O(n^2)$ & Khả năng mở rộng với $n$ lớn:**
   - **Tăng trưởng dưới bậc hai:** Trên `RANDOM`, số phép so sánh của `ShellSort` tăng $16.87\times$ từ $n = 10{,}000$ lên $100{,}000$ ($\log_{10} \approx 1.23$) và $17.42\times$ từ $100{,}000$ lên $1{,}000{,}000$ ($\log_{10} \approx 1.24$), với thời gian tăng $15.69\times$ ($0.838 \to 13.145\text{ ms}$) và $11.06\times$ ($13.145 \to 145.318\text{ ms}$)—khẳng định thực nghiệm độ phức tạp $\approx O(n^{1.23})\text{--}O(n^{1.25})$, thấp hơn rất nhiều so với $O(n^2)$ ($\approx 100\times$ mỗi khi tăng $10\times$ kích thước).
   - **Ngưỡng quy mô:** `InsertionSort` bị bỏ qua (`TIMEOUT_SKIPPED`) khi $n > 100{,}000$, trong khi `ShellSort` hoàn thành $n = 1{,}000{,}000$ `RANDOM` trong **$145.318\text{ ms}$** và `REVERSED` trong **$18.417\text{ ms}$**.
   - **Đánh đổi trên dữ liệu đã/gần có thứ tự:** Trên `SORTED` và `NEARLY_SORTED`, `InsertionSort` nhanh hơn ($0.200\text{ ms}$ so với $1.133\text{ ms}$ tại $n = 100{,}000$) vì chỉ chạy một lượt $O(n)$ ($n - 1$ so sánh), trong khi `ShellSort` phải trả chi phí duyệt qua toàn bộ các mức bước nhảy $\sum_{k}(n - h_k) = O(n \log_3 n)$ ($955{,}719$ so sánh, $0$ hoán vị).

