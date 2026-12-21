# 2. Nhóm thuật toán O(n log n), Chiến lược chọn Pivot & Phân tích Phần cứng (CPU Cache & RAM)

## 2.1. Tổng quan & Cấu hình phần cứng thực nghiệm

Trong lý thuyết độ phức tạp tính toán cổ điển (mô hình máy RAM phẳng — *Flat Random-Access Machine*, nơi mọi thao tác truy xuất bộ nhớ đều được giả định có chi phí hằng số $O(1)$ như nhau), ba thuật toán sắp xếp dựa trên phép so sánh kinh điển gồm **Quick Sort**, **Merge Sort** và **Heap Sort** cùng hội tụ về tiệm cận trung bình $\Theta(n \log n)$. Tuy nhiên, trên các vi xử lý đa tầng bộ nhớ đệm (multi-level CPU cache) hiện đại, khoảng cách hiệu năng thực tế giữa chúng cũng như giữa các chiến lược chọn phần tử chốt (*pivot*) bên trong Quick Sort có thể chênh lệch từ vài chục phần trăm đến hàng nghìn lần.

Báo cáo Học phần 2 (`swarm_m2`) thực hiện phân tích lý thuyết kết hợp đo đạc thực nghiệm toàn diện trên **6 biến thể thuật toán** thuộc lớp `algorithms.LogLinearSorts` (`QuickSort_FirstPivot`, `QuickSort_MiddlePivot`, `QuickSort_RandomPivot`, `QuickSort_MedianOfThree`, `MergeSort`, `HeapSort`), giải mã **"Nghịch lý Big-O" (*The Big-O Paradox*)** thông qua kiến trúc bộ nhớ đệm `L1d / L2 / L3`, bộ nạp trước phần cứng (*hardware prefetcher*), bảng ánh xạ trang ảo (*dTLB*), dự đoán rẽ nhánh (*branch prediction*), số phép hoán vị thực tế và dấu chân bộ nhớ phụ trên Heap lẫn Call-Stack.

### Bảng 2.1. Cấu hình phần cứng, phân cấp bộ nhớ đệm và môi trường JVM thực nghiệm

| Thành phần hệ thống | Thông số kỹ thuật chi tiết trên máy thực nghiệm | Ý nghĩa vi kiến trúc đối với thuật toán sắp xếp mảng `int[]` (4 Bytes/phần tử) |
|---|---|---|
| **Vi xử lý (CPU)** | `Intel(R) Core(TM) i5-9300H CPU @ 2.40GHz` (4 nhân vật lý / 8 luồng logic, kiến trúc Coffee Lake Refresh 14nm) | Đường ống siêu vô hướng (*superscalar out-of-order*); phạt dự đoán sai nhánh (*branch misprediction*) $\approx 15\text{–}20$ chu kỳ xung nhịp |
| **Kích thước Cache Line** | `64 Bytes / line` | Mỗi lần nạp 1 dòng cache từ RAM/L3 vào L1d mang theo đúng **`16` phần tử `int` liên tiếp** ($16 \times 4\text{ B} = 64\text{ B}$) |
| **Bộ nhớ đệm L1 Data (`L1d`)** | `32 KB / nhân` (`32.768 B`; tổng L1 toàn chip `256 KB` gồm `4 × 32 KB L1d + 4 × 32 KB L1i`) | Chứa tối đa **`8.192` phần tử `int`** (độ trễ truy cập $\approx 4$ chu kỳ $\approx 1,2\text{ ns}$). Mốc `N = 1.000` (`4 KB` tại chỗ / `8 KB` MergeSort) nằm gọn 100% trong L1d |
| **Bộ nhớ đệm L2 (`L2`)** | `256 KB / nhân` (`262.144 B`; tổng L2 toàn chip `1.024 KB`) | Chứa tối đa **`65.536` phần tử `int`** (độ trễ $\approx 12$ chu kỳ $\approx 3,5\text{ ns}$). Mốc `N = 50.000` (`200 KB`) nằm vừa trong L2 cho sắp xếp tại chỗ nhưng tràn sang L3 với MergeSort (`400 KB`) |
| **Bộ nhớ đệm L3 (`L3`)** | `8.192 KB (8 MB)` dùng chung (*Shared Intel SmartCache*, `8.388.608 B`) | Chứa tối đa **`2.097.152` phần tử `int`** (độ trễ $\approx 40\text{–}45$ chu kỳ $\approx 14\text{–}18\text{ ns}$). Tại `N = 1.000.000`, tập làm việc `8,0 MB` của MergeSort (`arr + aux`) chạm ngưỡng bão hòa L3 dùng chung |
| **RAM hệ thống & Trang ảo** | `24 GB` (trang bộ nhớ ảo kích thước chuẩn `4 KB` = `1.024` phần tử `int`/trang) | Khi vượt ngưỡng L3 hoặc nhảy trang ngẫu nhiên (vượt `64` mục L1 dTLB / `1.536` mục L2 STLB), CPU chịu phạt tra cứu bảng trang và truy xuất DRAM ($\approx 60\text{–}80\text{ ns}$) |
| **Hệ điều hành (OS)** | `Windows 11 Home Single Language (Build 26300)` | Bộ lập lịch luồng 64-bit, đồng hồ đơn điệu độ phân giải nano-giây qua `QueryPerformanceCounter` |
| **JDK / JVM Runtime** | `Java(TM) SE Runtime Environment 21.0.10+8-LTS-217`, `Java HotSpot(TM) 64-Bit Server VM` | Biên dịch với `--release 17 -encoding UTF-8`; thực thi cố định vùng nhớ `-Xms512m -Xmx1024m` (kích hoạt Compressed OOPs với header mảng `16 Bytes`) |

### Quy trình đo lường chuẩn hóa (Experimental Protocol)

1. **Khởi động JIT hai pha (*Tier-4 C2 JIT Warm-up*)**: Trước khi bấm giờ, toàn bộ `6` thuật toán được chạy không tính giờ trên cả `5` phân phối dữ liệu tại kích thước `N = 5.000` với `5` lượt lặp/cấu hình (tổng cộng `150` lượt sắp xếp làm nóng). Quy trình này đảm bảo trình biên dịch động HotSpot C2 hoàn tất nội tuyến hóa (*method inlining*), tháo cuộn vòng lặp (*loop unrolling*) và khử kiểm tra biên mảng dư thừa (*range-check elimination*).
2. **Đo độc lập trên bản sao sạch & Cô lập nhiễu GC**: Mỗi tổ hợp `(Algorithm, DataType, Size)` trong `180` cấu hình của tệp `[results_m2.csv](results_m2.csv)` được đo **5 lượt độc lập**. Trước từng lượt, mảng gốc sinh tất định từ `DataGenerator` (`DEFAULT_SEED = 42L`) được nhân bản qua `base.clone()` và bộ đếm `Metrics.reset()` được đưa về `0`. Đồng hồ `System.nanoTime()` chỉ bao bọc duy nhất lời gọi `algo.sort(clone, m)`. Sau mỗi lượt, mảng kết quả được hậu kiểm tính tăng dần nghiêm ngặt (`isSorted`). Lệnh gợi ý thu gom rác `System.gc()` **chỉ được gọi giữa các mốc chuyển tiếp kích thước `Size`**, tuyệt đối không gọi xen giữa các lượt đo để tránh nhiễu tạm dừng *Stop-The-World*.
3. **Quy tắc bảo vệ suy biến bậc hai (`TIMEOUT_SKIPPED`)**: Theo cấu hình `swarm_config.yaml`, biến thể `QuickSort_FirstPivot` có độ phức tạp xấu nhất $\Theta(n^2)$ trên dữ liệu có cấu trúc được đo thực nghiệm đầy đủ tới `N = 100.000` (với trần an toàn `6.000 ms`/lượt; thực tế cả 5 lượt đều hoàn tất dưới trần, cao nhất `3.709,938 ms` trên `REVERSED`) và được đánh dấu `TIMEOUT_SKIPPED` khi `Size > 100.000` (`500.000` và `1.000.000` — nơi một lượt chạy trên `SORTED`/`REVERSED` sẽ tiêu tốn khoảng `80` đến `370 giây`). Tổng thời gian hoàn tất toàn bộ chiến dịch đo 180 cấu hình là **`88,67 giây`**.

> [!NOTE]
> **Quy ước ký hiệu số học**: Trong phần thuyết minh và các bảng phân tích học thuật tiếng Việt dưới đây, dấu chấm (`.`) được dùng để phân tách hàng nghìn và dấu phẩy (`,`) biểu diễn phần thập phân (ví dụ: `N = 1.000.000`, `94,196 ms`). Trong các khối lệnh mã nguồn và tệp dữ liệu gốc `[results_m2.csv](results_m2.csv)`, định dạng số giữ nguyên dấu chấm thập phân chuẩn `Locale.US` (`94.196`) để tương thích trực tiếp với pipeline vẽ biểu đồ tự động ở Học phần 4.

---

## 2.2. Thiết kế thuật toán, Độ phức tạp lý thuyết & Quy ước đo lường

### Bảng 2.2. So sánh đặc tính lý thuyết và không gian bộ nhớ của 6 thuật toán Học phần 2

| Thuật toán (`getName()`) | Thời gian Tốt nhất (Best) | Thời gian Trung bình (Average) | Thời gian Xấu nhất (Worst) | Bộ nhớ phụ trên Heap (Aux Heap) | Bộ nhớ Ngăn xếp đệ quy (Call-Stack) | Tính ổn định (Stable) | Tính thích nghi (Adaptive) |
|---|---|---|---|---|---|---|---|
| `QuickSort_FirstPivot` | $\Theta(n \log n)$ | $\Theta(n \log n)$ ($\approx 1,39\,n\log_2 n$ cmp) | **$\Theta(n^2)$** ($\frac{n^2+3n-4}{2}$ cmp trên `SORTED`) | $O(1)$ (`0 B`) | **$O(\log n)$** (`1–15` khung = `64–960 B` nhờ khử đệ quy đuôi) | Không | Không (suy biến $\Theta(n^2)$ khi mảng đã có thứ tự) |
| `QuickSort_MiddlePivot` | $\Theta(n \log n)$ | $\Theta(n \log n)$ ($\approx 1,39\,n\log_2 n$ cmp) | $\Theta(n^2)$ *(chỉ trên hoán vị đối kháng đặc thù)* | $O(1)$ (`0 B`) | $O(\log n)$ (`7–19` khung = `448–1.216 B`) | Không | Một phần (`0` hoán vị, chia đôi hoàn hảo trên `SORTED`) |
| `QuickSort_RandomPivot` | $\Theta(n \log n)$ | $\Theta(n \log n)$ kỳ vọng trên *mọi* đầu vào | $\Theta(n^2)$ *(xác suất tiệm cận $0$)* | $O(1)$ (`48 B` cho `SplittableRandom`) | $O(\log n)$ (`7–18` khung = `448–1.152 B`) | Không | Không (luôn đổi chỗ pivot ngẫu nhiên) |
| `QuickSort_MedianOfThree` | $\Theta(n \log n)$ | $\Theta(n \log n)$ ($\approx 1,19\,n\log_2 n$ cmp) | $\Theta(n^2)$ *(chỉ trên dãy McIlroy killer)* | $O(1)$ (`0 B`) | $O(\log n)$ (`7–19` khung = `448–1.216 B`) | Không | Một phần (lính canh biên tự nhiên, `0` hoán vị trên `SORTED`) |
| `MergeSort` *(Top-Down)* | $\Theta(n \log n)$ ($\approx 0,5\,n\log_2 n$ cmp) | $\Theta(n \log n)$ ($\approx n\log_2 n - 1,26n$ cmp) | **$\Theta(n \log n)$** ($\le n\lceil\log_2 n\rceil$ cmp) | **$\Theta(n)$** (`4N + 16 B`) | $\Theta(\log n)$ (`11–21` khung = `704–1.344 B`) | **Có** | Một phần về số so sánh; không thích nghi về băng thông chép mảng |
| `HeapSort` *(Iterative Floyd)* | $\Theta(n \log n)$ *(trên các khóa phân biệt)* | $\Theta(n \log n)$ ($\approx 2\,n\log_2 n$ cmp) | **$\Theta(n \log n)$** ($\le 2\,n\log_2 n + O(n)$ cmp) | **$O(1)$** (`0 B`) | **$O(1)$** (`0` khung = `0 B`, lặp hoàn toàn) | Không | Không (phản thích nghi: phá vỡ thứ tự `SORTED` để dựng Max-Heap) |

### Thiết kế kiểm soát biến độc lập cho 4 biến thể Quick Sort

Để đảm bảo mọi sự khác biệt về thời gian chạy và số phép toán giữa 4 biến thể Quick Sort **chỉ phản ánh duy nhất hiệu quả của chiến lược chọn Pivot**, cả 4 cài đặt trong `algorithms.LogLinearSorts` đều chia sẻ chung hai nền tảng cấu trúc cốt lõi:

1. **Lược đồ phân hoạch hai con trỏ đối xứng của Hoare (*Hoare Two-Pointer Partitioning*)**: Con trỏ trái `i` tiến lên (`i++`) chừng nào `arr[i] < pivot`, con trỏ phải `j` lùi xuống (`j--`) chừng nào `arr[j] > pivot`; khi cả hai dừng lại và `i < j`, cặp phần tử nghịch thế được hoán vị trực tiếp qua `swap(arr, i, j, m)`. So với phân hoạch một chiều Lomuto, phân hoạch Hoare thực hiện **ít hơn trung bình 3 lần số phép hoán vị** trên dữ liệu ngẫu nhiên ($\approx 0,231\,n\log_2 n$ so với $\approx 0,693\,n\log_2 n$) và giữ cân bằng phân hoạch ngay cả khi mảng chứa mật độ khóa trùng lặp cao (`FEW_UNIQUE`). Riêng `QuickSort_MedianOfThree` áp dụng mạng sắp xếp 3 phần tử của Sedgewick (`arr[low] <= arr[mid] <= arr[high]`), qua đó đặt `pivot = arr[mid]` đồng thời biến `arr[low]` và `arr[high]` thành hai **phần tử lính canh biên (*boundary sentinels*)** giúp thu hẹp miền quét ban đầu và xử lý tức thời các mảng con kích thước $2$ hoặc $3$ mà không cần phân hoạch tiếp.
2. **Khử đệ quy đuôi ưu tiên nhánh nhỏ (*Smaller-First Tail-Call Elimination*)**: Thay vì gọi đệ quy mù quáng lên cả hai nửa trái `[low..p]` và phải `[p+1..high]`, vòng lặp `while (low < high)` luôn so sánh kích thước hai phân vùng sau phân hoạch (`if (p - low < high - (p + 1))`):
   - **Chỉ gọi đệ quy** vào phân vùng có kích thước **nhỏ hơn** (kích thước tối đa $\le \lfloor n / 2 \rfloor$).
   - **Cập nhật cận biên tại chỗ** (`low = p + 1` hoặc `high = p`) để lặp tiếp trên phân vùng lớn hơn ngay trong khung ngăn xếp hiện hành.
   - Hệ quả toán học: Mỗi bước đệ quy làm giảm kích thước bài toán đi ít nhất một nửa, khóa chặt độ sâu Call-Stack ở mức $\le 1 + \lfloor \log_2 n \rfloor = O(\log n)$ trong **mọi trường hợp xấu nhất**, loại bỏ triệt để lỗi tràn ngăn xếp `java.lang.StackOverflowError` khi `QuickSort_FirstPivot` gặp dữ liệu suy biến `SORTED` hoặc `REVERSED`.

### Quy ước đo đếm phép toán (`Metrics`) và bộ nhớ (`profileSortWithRam`)

Để bảo toàn tuyệt đối hợp đồng giao diện lõi `src/core/*` từ Học phần 1 (`interface_hash = 83ec9dd600705b37ef0521b7a1ae6cc6b300c93a51c79b2d6a38216e07f9ca27`), hệ thống đo đạc tuân thủ nghiêm ngặt các quy ước sau:

- **Số phép so sánh (`m.comparisons`)**: Tăng `1` đơn vị cho mỗi lần so sánh trực tiếp giữa hai giá trị phần tử dữ liệu (bao gồm cả phép so sánh kết thúc vòng lặp `do..while` trong phân hoạch Hoare, 3 phép so sánh chọn trung vị trong `MedianOfThree`, phép so sánh `aux[i] <= aux[j]` trong `MergeSort`, cùng phép chọn con lớn hơn `arr[right] > arr[left]` và kiểm tra tính chất đống `arr[root] >= arr[largest]` trong `siftDown` của `HeapSort`). Các phép so sánh chỉ số vòng lặp (`i <= mid`, `low < high`, `right < heapSize`) không tính vào `m.comparisons`.
- **Số phép hoán vị / ghi đè phần tử (`m.swaps`)**:
  - Đối với các thuật toán sắp xếp tại chỗ dựa trên đổi chỗ (`QuickSort_*` và `HeapSort`), hàm `swap(arr, i, j, m)` chỉ thực thi và tăng `m.swaps++` khi `i != j`. Mỗi đơn vị `m.swaps` tương ứng một phép hoán vị 3 phép gán (`int tmp = arr[i]; arr[i] = arr[j]; arr[j] = tmp`, tức 2 lần đọc và 2 lần ghi mảng).
  - Đối với `MergeSort`, dữ liệu không đổi chỗ từng cặp mà được chép sang vùng đệm `aux` bằng `System.arraycopy(arr, low, aux, low, high - low + 1)` rồi trộn tuần tự trở lại mảng đích `arr`. Tuân theo quy ước thống nhất của lớp `core.Metrics` (tương tự cách đếm phép ghi dịch phần tử ở `InsertionSort` tại Học phần 1), mỗi phép ghi phần tử đã trộn vào mảng đích `arr[k++]` trong hàm `merge()` được ghi nhận là `1` đơn vị `m.swaps` (các phần tử nửa phải vốn đã nằm sẵn đúng vị trí ở cuối đoạn `arr` không cần chép lại). Sự khác biệt bản chất giữa *1 phép ghi trộn tuần tự* của `MergeSort` và *1 phép hoán vị 3 phép gán* của `QuickSort`/`HeapSort` được phân tích định lượng chi tiết tại Mục 2.4.
- **Đo lường RAM & Ngăn xếp đệ quy không xâm lấn (`LogLinearSorts.profileSortWithRam`)**: Phương thức bao bọc độc lập này kết hợp ba nguồn viễn trắc:
  1. `com.sun.management.ThreadMXBean.getThreadAllocatedBytes(threadId)`: Đo chính xác từng Byte cấp phát trên Heap của riêng luồng sắp xếp thông qua con trỏ TLAB (*Thread-Local Allocation Buffer*), loại bỏ hoàn toàn nhiễu từ các luồng nền JVM.
  2. `Runtime.getRuntime()` (`totalMemory() - freeMemory()`): Ghi nhận độ dôi vùng nhớ Heap mức tiến trình (`heapUsedDeltaBytes`).
  3. Giao diện `LogLinearSorts.StackTrackable` (`getLastPeakRecursionDepth()`): Theo dõi độ sâu đệ quy cực đại thực tế và ước lượng dung lượng khung ngăn xếp theo chuẩn HotSpot 64-bit x86_64 (`estimatedStackBytes = peakRecursionDepth × 64 Bytes`), từ đó tổng hợp tổng bộ nhớ phụ `totalAuxiliaryBytes = threadAllocatedBytes + estimatedStackBytes`.

---

## 2.3. Đánh giá thực nghiệm các chiến lược chọn Pivot của Quick Sort

### Bảng 2.3a. Ma trận thời gian thực thi trung bình (`Time_ms`) tại `N = 100.000` ( Cả 6 thuật toán × 5 phân phối)

| Thuật toán | `RANDOM` (ms) | `SORTED` (ms) | `NEARLY_SORTED` (ms) | `REVERSED` (ms) | `FEW_UNIQUE` (ms) |
|---|---:|---:|---:|---:|---:|
| `QuickSort_FirstPivot` | **7,894** | **3.188,187** | **3.165,718** | **3.709,938** | **3,333** |
| `QuickSort_MiddlePivot` | 8,340 | 1,820 | 1,967 | 1,851 | 4,237 |
| `QuickSort_RandomPivot` | 9,129 | 4,318 | 4,487 | 4,724 | 4,655 |
| `QuickSort_MedianOfThree` | 8,245 | **1,476** | **1,627** | **1,695** | 4,330 |
| `MergeSort` | 11,352 | 3,340 | 3,549 | 4,808 | 6,987 |
| `HeapSort` | 9,483 | 5,998 | 5,802 | 6,113 | 6,298 |

### Bảng 2.3b. Chi tiết các chỉ số thực nghiệm tại `N = 100.000` (5 lượt đo/cấu hình)

| Thuật toán | Phân phối (`DataType`) | Mean `Time_ms` | Median `Time_ms` | `ns / (N log2 N)` | Số phép so sánh (`Comparisons`) | Số hoán vị / ghi (`Swaps`) | Độ sâu Stack (`Peak Depth`) |
|---|---|---:|---:|---:|---:|---:|---:|
| `QuickSort_FirstPivot` | `RANDOM` | 7,894 | 7,919 | 4,753 | 2.674.027 | 399.366 | 11 |
| `QuickSort_MiddlePivot` | `RANDOM` | 8,340 | 8,422 | 5,021 | 2.338.669 | 404.326 | 12 |
| `QuickSort_RandomPivot` | `RANDOM` | 9,129 | 9,320 | 5,496 | 2.405.041 | 476.913 | 11 |
| `QuickSort_MedianOfThree` | `RANDOM` | 8,245 | 8,267 | 4,964 | 1.955.088 | 411.263 | 12 |
| `MergeSort` | `RANDOM` | 11,352 | 11,326 | 6,835 | 1.536.132 | 1.613.609 | 18 |
| `HeapSort` | `RANDOM` | 9,483 | 9,445 | 5,709 | 3.019.699 | 1.574.906 | 0 |
| `QuickSort_FirstPivot` | `SORTED` | **3.188,187** | 3.162,137 | **1.919,480** | **5.000.149.998** | 0 | **1** |
| `QuickSort_MiddlePivot` | `SORTED` | 1,820 | 1,821 | 1,096 | 1.768.927 | 0 | 16 |
| `QuickSort_RandomPivot` | `SORTED` | 4,318 | 4,287 | 2,599 | 2.317.022 | 143.866 | 11 |
| `QuickSort_MedianOfThree` | `SORTED` | **1,476** | 1,458 | **0,889** | 1.672.318 | 0 | 16 |
| `MergeSort` | `SORTED` | 3,340 | 3,342 | 2,011 | 853.904 | 853.904 | 18 |
| `HeapSort` | `SORTED` | 5,998 | 6,076 | 3,611 | 3.112.517 | 1.650.854 | 0 |
| `QuickSort_FirstPivot` | `NEARLY_SORTED` | **3.165,718** | 3.158,945 | **1.905,952** | **4.993.502.092** | 4.752 | **2** |
| `QuickSort_MiddlePivot` | `NEARLY_SORTED` | 1,967 | 1,969 | 1,184 | 1.773.855 | 4.752 | 16 |
| `QuickSort_RandomPivot` | `NEARLY_SORTED` | 4,487 | 4,449 | 2,701 | 2.352.374 | 143.630 | 11 |
| `QuickSort_MedianOfThree` | `NEARLY_SORTED` | **1,627** | 1,622 | **0,979** | 1.678.862 | 4.754 | 16 |
| `MergeSort` | `NEARLY_SORTED` | 3,549 | 3,509 | 2,137 | 855.489 | 858.577 | 18 |
| `HeapSort` | `NEARLY_SORTED` | 5,802 | 5,769 | 3,493 | 3.112.647 | 1.650.000 | 0 |
| `QuickSort_FirstPivot` | `REVERSED` | **3.709,938** | 3.696,792 | **2.233,605** | **5.000.199.998** | 50.000 | **1** |
| `QuickSort_MiddlePivot` | `REVERSED` | 1,851 | 1,836 | 1,114 | 1.768.928 | 50.000 | 16 |
| `QuickSort_RandomPivot` | `REVERSED` | 4,724 | 4,438 | 2,844 | 2.345.348 | 194.056 | 12 |
| `QuickSort_MedianOfThree` | `REVERSED` | **1,695** | 1,680 | **1,020** | 1.672.319 | 50.002 | 16 |
| `MergeSort` | `REVERSED` | 4,808 | 4,783 | 2,895 | 815.024 | 1.668.928 | 18 |
| `HeapSort` | `REVERSED` | 6,113 | 6,067 | 3,680 | 2.926.640 | 1.497.434 | 0 |
| `QuickSort_FirstPivot` | `FEW_UNIQUE` | **3,333** | 3,330 | **2,007** | 2.011.532 | 718.469 | 15 |
| `QuickSort_MiddlePivot` | `FEW_UNIQUE` | 4,237 | 4,225 | 2,551 | 1.936.816 | 722.106 | 14 |
| `QuickSort_RandomPivot` | `FEW_UNIQUE` | 4,655 | 4,686 | 2,803 | 1.949.584 | 788.613 | 14 |
| `QuickSort_MedianOfThree` | `FEW_UNIQUE` | 4,330 | 4,346 | 2,607 | 1.781.202 | 621.342 | 14 |
| `MergeSort` | `FEW_UNIQUE` | 6,987 | 6,975 | 4,207 | 1.489.453 | 1.552.822 | 18 |
| `HeapSort` | `FEW_UNIQUE` | 6,298 | 6,272 | 3,792 | 2.791.842 | 1.434.948 | 0 |

### Bảng 2.4a. Ma trận thời gian thực thi trung bình (`Time_ms`) tại `N = 1.000.000` (5 thuật toán $O(n \log n)$ × 5 phân phối)

| Thuật toán | `RANDOM` (ms) | `SORTED` (ms) | `NEARLY_SORTED` (ms) | `REVERSED` (ms) | `FEW_UNIQUE` (ms) |
|---|---:|---:|---:|---:|---:|
| `QuickSort_MiddlePivot` | **94,196** | 21,030 | 22,470 | **21,808** | **50,720** |
| `QuickSort_RandomPivot` | 100,630 | 47,581 | 49,431 | 48,566 | 51,798 |
| `QuickSort_MedianOfThree` | 98,801 | **19,706** | **20,192** | 21,816 | 52,848 |
| `MergeSort` | 129,973 | 39,967 | 41,802 | 60,195 | 88,843 |
| `HeapSort` | 127,743 | 66,103 | 65,961 | 68,685 | 68,202 |

### Bảng 2.4b. Chi tiết các chỉ số thực nghiệm tại `N = 1.000.000` (5 lượt đo/cấu hình)

| Thuật toán | Phân phối (`DataType`) | Mean `Time_ms` | Median `Time_ms` | `ns / (N log2 N)` | Số phép so sánh (`Comparisons`) | Số hoán vị / ghi (`Swaps`) | Độ sâu Stack (`Peak Depth`) |
|---|---|---:|---:|---:|---:|---:|---:|
| `QuickSort_MiddlePivot` | `RANDOM` | **94,196** | 94,194 | **4,726** | 27.537.318 | **4.826.164** | 14 |
| `QuickSort_RandomPivot` | `RANDOM` | 100,630 | 100,534 | 5,049 | 29.144.004 | 5.514.198 | 14 |
| `QuickSort_MedianOfThree` | `RANDOM` | 98,801 | 98,508 | 4,957 | **23.373.199** | 4.915.412 | 15 |
| `MergeSort` | `RANDOM` | 129,973 | 130,328 | 6,521 | **18.674.681** | 19.345.417 | 21 |
| `HeapSort` | `RANDOM` | 127,743 | 127,196 | 6,409 | 36.796.732 | 19.050.153 | 0 |
| `QuickSort_MiddlePivot` | `SORTED` | 21,030 | 21,144 | 1,055 | 20.951.423 | **0** | 19 |
| `QuickSort_RandomPivot` | `SORTED` | 47,581 | 47,681 | 2,387 | 28.336.728 | 1.435.930 | 13 |
| `QuickSort_MedianOfThree` | `SORTED` | **19,706** | 19,621 | **0,989** | 20.378.558 | **0** | 19 |
| `MergeSort` | `SORTED` | 39,967 | 39,800 | 2,005 | 10.066.432 | 10.066.432 | 21 |
| `HeapSort` | `SORTED` | 66,103 | 65,154 | 3,317 | 37.692.069 | 19.787.792 | 0 |
| `QuickSort_MiddlePivot` | `NEARLY_SORTED` | 22,470 | 22,833 | 1,127 | 21.013.156 | 47.570 | 19 |
| `QuickSort_RandomPivot` | `NEARLY_SORTED` | 49,431 | 49,545 | 2,480 | 28.349.753 | 1.438.296 | 13 |
| `QuickSort_MedianOfThree` | `NEARLY_SORTED` | **20,192** | 19,973 | **1,013** | 20.403.669 | 47.588 | 19 |
| `MergeSort` | `NEARLY_SORTED` | 41,802 | 42,263 | 2,097 | 10.089.363 | 10.113.516 | 21 |
| `HeapSort` | `NEARLY_SORTED` | 65,961 | 65,994 | 3,309 | 37.713.576 | 19.765.616 | 0 |
| `QuickSort_MiddlePivot` | `REVERSED` | **21,808** | 21,982 | **1,094** | 20.951.424 | 500.000 | 19 |
| `QuickSort_RandomPivot` | `REVERSED` | 48,566 | 48,557 | 2,437 | 29.770.103 | 1.936.720 | 13 |
| `QuickSort_MedianOfThree` | `REVERSED` | 21,816 | 21,480 | 1,095 | 20.378.559 | 500.002 | 19 |
| `MergeSort` | `REVERSED` | 60,195 | 60,105 | 3,020 | 9.884.992 | 19.951.424 | 21 |
| `HeapSort` | `REVERSED` | 68,685 | 68,598 | 3,446 | 36.001.436 | 18.333.408 | 0 |
| `QuickSort_MiddlePivot` | `FEW_UNIQUE` | **50,720** | 50,876 | **2,545** | 22.844.084 | 8.852.254 | 18 |
| `QuickSort_RandomPivot` | `FEW_UNIQUE` | 51,798 | 51,493 | 2,599 | 23.170.223 | 9.517.620 | 18 |
| `QuickSort_MedianOfThree` | `FEW_UNIQUE` | 52,848 | 52,826 | 2,651 | 20.959.399 | **7.903.692** | 18 |
| `MergeSort` | `FEW_UNIQUE` | 88,843 | 86,309 | 4,457 | 18.041.058 | 18.575.959 | 21 |
| `HeapSort` | `FEW_UNIQUE` | 68,202 | 68,201 | 3,422 | 33.797.028 | 17.289.264 | 0 |

### Phân tích chuyên sâu các hiện tượng thực nghiệm về chiến lược chọn Pivot

#### 1. Sự sụp đổ $\Theta(n^2)$ của `QuickSort_FirstPivot` và Hiệu quả bảo vệ Stack của Khử đệ quy đuôi

Trên phân phối ngẫu nhiên `RANDOM` tại `N = 100.000`, `QuickSort_FirstPivot` thậm chí dẫn đầu toàn bảng với **`7,894 ms`** (`2.674.027` phép so sánh, `399.366` phép hoán vị) nhờ không tốn bất kỳ chi phí phụ nào để tính chỉ số hay hoán đổi phần tử chốt (`int pivot = arr[low]`). Tuy nhiên, ngay khi gặp dữ liệu đã có trật tự hoặc gần có trật tự, việc chọn phần tử đầu tiên làm chốt gây ra **cây phân hoạch lệch tuyệt đối $1 : (n - 1)$**:

- **Trên `SORTED` (`N = 100.000`)**: Ở mỗi bước kích thước $k \in \{n, n-1, \dots, 2\}$, `pivot = arr[low]` luôn là phần tử nhỏ nhất đoạn. Con trỏ `i` dừng ngay tại `low` (`1` phép so sánh), trong khi con trỏ `j` phải quét lùi toàn bộ $k$ phần tử từ `high` về `low` ($k$ phép so sánh), tổng cộng tiêu tốn chính xác:
  $$C_{\text{SORTED}}(n) = \sum_{k=2}^{n} (k + 1) = \frac{n^2 + 3n - 4}{2}$$
  Thay $n = 100.000$, công thức cho kết quả **`5.000.149.998` phép so sánh** — trùng khớp tuyệt đối tới từng đơn vị với con số thực đo! Thời gian chạy vọt lên **`3.188,187 ms`**, tức **chậm hơn `2.160 lần`** so với `QuickSort_MedianOfThree` (`1,476 ms`, `1.672.318` phép so sánh) và **chậm hơn `403,9 lần`** so với chính nó trên dữ liệu `RANDOM` (`7,894 ms`). Xét theo chuỗi kích thước `1.000` (`0,293 ms`) $\to$ `10.000` (`35,238 ms`) $\to$ `50.000` (`773,314 ms`) $\to$ `100.000` (`3.188,187 ms`), khi kích thước tăng gấp đôi từ `50.000` lên `100.000`, thời gian chạy tăng **`4,12 lần`** ($\approx 2^2$), xác nhận sự thoái hóa hoàn toàn về lớp bậc hai $\Theta(n^2)$.
- **Trên `REVERSED` và `NEARLY_SORTED` (`N = 100.000`)**: Trên mảng giảm dần nghiêm ngặt `REVERSED`, các bước lẻ chọn trúng phần tử cực đại (đổi chỗ 2 đầu đoạn rồi quét hết đoạn, tạo đúng $\frac{n}{2} = \mathbf{50.000}$ phép hoán vị) xen kẽ các bước chẵn chọn trúng phần tử cực tiểu (`0` hoán vị), sinh ra chính xác $\frac{n^2 + 4n - 4}{2} = \mathbf{5.000.199.998}$ phép so sánh và tốn **`3.709,938 ms`** (**chậm hơn `2.189 lần`** so với `MedianOfThree` ở `1,695 ms`). Tương tự, chỉ `5%` hoán vị kề cục bộ ở `NEARLY_SORTED` vẫn khiến `FirstPivot` sa lầy ở **`3.165,718 ms`** (`4.993.502.092` phép so sánh).
- **Điểm sáng kiến trúc (`peakRecursionDepth = 1` $\implies$ `64 Bytes` Stack)**: Nếu cài đặt QuickSort đệ quy ngây thơ hai nhánh, cây lệch $100.000$ mức sẽ đòi hỏi $\approx 6,4\text{ MB}$ Call-Stack và lập tức làm sập tiến trình JVM với lỗi `StackOverflowError` (ngăn xếp mặc định `-Xss1m` chỉ chứa được khoảng `8.000–12.000` khung). Nhờ kỹ thuật **khử đệ quy đuôi ưu tiên nhánh nhỏ**, nhánh suy biến kích thước `1` (`low == p` trên `SORTED`) chạm ngay điều kiện dừng `low < p == false` mà **không phát sinh bất kỳ lời gọi đệ quy nào**, còn nhánh kích thước `n - 1` được lặp ngay trong vòng `while` của khung gốc. Kết quả là `peakRecursionDepth` thực đo bằng đúng **`1` khung (`64 Bytes`)** trên `SORTED`/`REVERSED` và **`2` khung (`128 Bytes`)** trên `NEARLY_SORTED`!

#### 2. Tại sao Phân hoạch Hoare bứt phá mạnh mẽ trên dữ liệu trùng lặp cao (`FEW_UNIQUE`)?

Một cạm bẫy phổ biến trong thiết kế Quick Sort là dữ liệu ít khóa phân biệt (`FEW_UNIQUE`, các số nguyên phân bố đều trong đoạn hẹp `[0..10]`, tức trung bình mỗi giá trị lặp lại hơn `90.900` lần tại `N = 1.000.000`). Nếu sử dụng phân hoạch Lomuto (`arr[j] <= pivot`), toàn bộ các phần tử bằng `pivot` đều bị gom dồn về một phía, đẩy thuật toán rơi xuống $\Theta(n^2)$ ngay cả khi dùng `RandomPivot` hay `MedianOfThree`.

Ngược lại, trong lược đồ Hoare của `LogLinearSorts`:
```java
do { i++; m.comparisons++; } while (arr[i] < pivot);
do { j--; m.comparisons++; } while (arr[j] > pivot);
```
Việc sử dụng dấu bất đẳng thức **nghiêm ngặt** (`<` và `>`) buộc **cả hai con trỏ `i` và `j` đều dừng lại mỗi khi gặp phần tử bằng `pivot`** và đổi chỗ chúng cho nhau. Dù thao tác hoán đổi hai phần tử bằng nhau làm tăng số lượng `Swaps` thực tế (tại `N = 1.000.000`, `QuickSort_MiddlePivot` thực hiện `8.852.254` hoán vị trên `FEW_UNIQUE` so với `4.826.164` trên `RANDOM`), cơ chế này lại **chia đôi hoàn hảo các khối phần tử trùng lặp sang hai nửa trái – phải**! Nhờ đó:
- Ngay cả `QuickSort_FirstPivot` tại `N = 100.000` cũng hoàn thành `FEW_UNIQUE` chỉ trong **`3,333 ms`** (`2.011.532` phép so sánh, `Peak Depth = 15`) — nhanh hơn gấp `2,37 lần` so với chính nó trên `RANDOM` (`7,894 ms`).
- Tại `N = 1.000.000`, cả ba biến thể Quick Sort an toàn (`MiddlePivot`: **`50,720 ms`**, `RandomPivot`: **`51,798 ms`**, `MedianOfThree`: **`52,848 ms`**) đều chạy nhanh gần gấp đôi so với trên `RANDOM` (`94,196–100,630 ms`) và bỏ xa cả `HeapSort` (`68,202 ms`) lẫn `MergeSort` (`88,843 ms`). *(Lưu ý mở rộng sang Học phần 3: Thuật toán Dual-Pivot QuickSort / 3-Way Partitioning của `Arrays.sort(int[])` sẽ tiến thêm một bước khi gom riêng vùng `== pivot` ở giữa để triệt tiêu luôn `7,9–9,5 triệu` phép hoán vị phần tử bằng nhau này).*

#### 3. Sự đánh đổi đa chiều giữa `MiddlePivot`, `MedianOfThree` và `RandomPivot` tại `N = 1.000.000`

- **`QuickSort_MiddlePivot` vs. `QuickSort_MedianOfThree` trên `RANDOM`**:
  Theo phân tích tiệm cận của Sedgewick, chọn chốt đơn ngẫu nhiên cần trung bình $2 n \ln n \approx 1,3863\, n \log_2 n$ phép so sánh ($\approx 27,63\text{ triệu}$ tại $N = 10^6$), trong khi chọn trung vị của 3 phần tử giảm hằng số này xuống $\frac{12}{7} n \ln n \approx 1,1882\, n \log_2 n$ ($\approx 23,68\text{ triệu}$). Số liệu thực đo tại `N = 1.000.000` khớp đáng kinh ngạc với lý thuyết: `QuickSort_MedianOfThree` cắt giảm được **`15,1%` số phép so sánh**, từ **`27.537.318`** (của `MiddlePivot`) xuống chỉ còn **`23.373.199`**. Ở các kích thước vừa và nhỏ nằm gọn trong L1d/L2/L3 sớm (`N = 1.000`, `10.000` và `100.000`), `MedianOfThree` nhanh hơn `MiddlePivot` (`0,046 ms` vs `0,052 ms` tại `1K`; `8,245 ms` vs `8,340 ms` tại `100K`). Tuy nhiên, tại `N = 1.000.000` trên mảng `int[]` nguyên thủy, `MiddlePivot` đạt **`94,196 ms`** — nhỉnh hơn `4,605 ms` (`4,7%`) so với `MedianOfThree` (`98,801 ms`). Nguyên nhân là với kiểu nguyên thủy `int` (so sánh chỉ tốn 1 chu kỳ thanh ghi ALU), việc giải mạng sắp xếp 3 phần tử đầu – giữa – cuối ở mỗi nút phân hoạch làm phát sinh 3 lệnh rẽ nhánh phụ thuộc dữ liệu khó đoán trên hai đầu mảng ngẫu nhiên cùng lượng hoán vị nhỉnh hơn (`4.915.412` so với `4.826.164`).
- **Ưu thế tuyệt đối của `MedianOfThree` trên dữ liệu có cấu trúc (`SORTED`, `NEARLY_SORTED`, `REVERSED`)**:
  Khi dữ liệu đã sắp xếp hoặc gần sắp xếp tại `N = 1.000.000`, `QuickSort_MedianOfThree` vươn lên dẫn đầu tuyệt đối toàn bộ Học phần 2 với **`19,706 ms`** trên `SORTED` (`0,989 ns / (N log2 N)`, `0` hoán vị) và **`20,192 ms`** trên `NEARLY_SORTED` (`1,013 ns / (N log2 N)`), vượt qua cả `MiddlePivot` (`21,030 ms` và `22,470 ms`). Lúc này, 3 phép kiểm tra `arr[low] > arr[mid]`, `arr[low] > arr[high]`, `arr[mid] > arr[high]` luôn nhận giá trị `false` (độ chính xác dự đoán nhánh ~100%), đồng thời hai lính canh biên tiết kiệm được 2 phép kiểm tra biên mỗi lần gọi phân hoạch (giảm gần `573.000` phép so sánh so với `MiddlePivot`: `20.378.558` vs `20.951.423`).
- **Chi phí bảo hiểm đối kháng của `QuickSort_RandomPivot`**:
  Trên `RANDOM` (`N = 1.000.000`), `RandomPivot` đạt **`100,630 ms`** (`29.144.004` phép so sánh, `5.514.198` hoán vị) — chỉ chậm hơn `MiddlePivot` khoảng `6,8%`. Trên `SORTED`, `RandomPivot` mất **`47,581 ms`** (chậm hơn `2,41 lần` so với `MedianOfThree`) vì hai lý do cơ học rõ rệt: (1) mỗi bước phân hoạch đều gọi bộ sinh số giả ngẫu nhiên `rng.nextInt(...)` và thực hiện `swap(arr, low, pivotIdx, m)`, chủ động xáo trộn mảng đã có thứ tự (`1.435.930` phép hoán vị so với **`0`** của `MiddlePivot`/`MedianOfThree`); và (2) chốt ngẫu nhiên phân phối đều tạo tỷ lệ chia kỳ vọng $\approx 25\% : 75\%$ thay vì chia đôi hoàn hảo $50\% : 50\%$ như phần tử chính giữa của mảng đơn điệu (`28.336.728` so với `20.378.558` phép so sánh). Đổi lại khoản chi phí cố định rất nhỏ này, `RandomPivot` mang lại **sự miễn nhiễm xác suất trước mọi đầu vào đối kháng** (kể cả các dãy *organ-pipe* hay *McIlroy Median-of-Three killer* được thiết kế cố ý để đánh sập các vị trí chốt tất định).

---

## 2.4. Giải mã "Nghịch lý Big-O" (The Big-O Paradox): Tại sao Quick Sort nhanh hơn hẳn Heap Sort (và Merge Sort) dù cùng $O(n \log n)$?

Xét thuần túy trên bảng độ phức tạp tiệm cận (Bảng 2.2), **Heap Sort** trông như một thuật toán hoàn hảo: đảm bảo $\Theta(n \log n)$ trong cả trường hợp xấu nhất, cài đặt lặp hoàn toàn không dùng đệ quy (`0 Bytes` Heap, `0 Bytes` Stack). Tương tự, **Merge Sort** đảm bảo $\Theta(n \log n)$ xấu nhất với số phép so sánh ít nhất về mặt lý thuyết thông tin ($\approx n \log_2 n$). Trong khi đó, **Quick Sort** lại mang rủi ro trường hợp xấu nhất $O(n^2)$ và tốn $O(\log n)$ ngăn xếp.

Thế nhưng, kết quả thực nghiệm tại `N = 1.000.000` chỉ ra một nghịch lý rõ rệt:
- Trên dữ liệu `RANDOM`, `QuickSort_MiddlePivot` (**`94,196 ms`**) và `QuickSort_MedianOfThree` (**`98,801 ms`**) chạy nhanh hơn đáng kể so với cả `HeapSort` (**`127,743 ms`** — chậm hơn **`1,36 lần`**) và `MergeSort` (**`129,973 ms`** — chậm hơn **`1,38 lần`**).
- Trên dữ liệu có cấu trúc (`SORTED`, `NEARLY_SORTED`, `REVERSED`), khoảng cách này nới rộng lên gấp **`3,14 – 3,35 lần`** so với `HeapSort` (`19,706 ms` vs `66,103 ms` trên `SORTED`) và gấp **`2,03 – 2,76 lần`** so với `MergeSort` (`19,706 ms` vs `39,967 ms` trên `SORTED`; `21,808 ms` vs `60,195 ms` trên `REVERSED`).

"Nghịch lý Big-O" này được giải mã trọn vẹn qua 3 trụ cột vật lý của kiến trúc máy tính hiện đại:

### (a) Tính cục bộ bộ nhớ đệm CPU (CPU Cache Locality), Hardware Prefetching & dTLB Misses

```mermaid
flowchart TD
    subgraph QS["Quick Sort (Phân hoạch Hoare: Quét tuần tự bước nhảy ±4 Bytes)"]
        Q1["Nạp 1 Cache Line 64 Bytes vào L1d (32 KB)"] --> Q2["Chứa 16 phần tử int liên tiếp: arr[i .. i+15]"]
        Q2 --> Q3["15/16 lần đọc kế tiếp (93,75%) TRÚNG L1d (~1,2 ns)"]
        Q3 --> Q4["L1/L2 Hardware Stream Prefetcher nạp trước dòng kế tiếp + Không trượt trang 4 KB dTLB"]
    end

    subgraph HS["Heap Sort (Cây nhị phân ẩn: Bước nhảy nhân đôi i -> 2i+1, 2i+2)"]
        H1["siftDown từ gốc xuống lá: khoảng cách địa chỉ Δ = 4 * 2^d Bytes"] --> H2["Từ tầng d >= 4 (Δ >= 64 B): MỖI bước nhảy sang 1 Cache Line khác"]
        H2 --> H3["Từ tầng d >= 10 (i >= 1.024, Δ >= 4 KB): MỖI bước nhảy sang 1 Trang ảo 4 KB khác"]
        H3 --> H4["Vô hiệu hóa Prefetcher + Trượt L1d/L2 + Trượt dTLB + Đổi gốc nóng arr[0] với lá lạnh arr[end]"]
    end
```

1. **Tính cục bộ không gian (*Spatial Locality*) & Hiệu suất Cache Line `64 Bytes`**:
   Trên vi xử lý `Intel Core i5-9300H`, đơn vị truyền tải nhỏ nhất giữa các tầng bộ nhớ đệm là **1 Cache Line = `64 Bytes` = `16` phần tử `int` 4-byte nằm liền kề**.
   - **Quick Sort**: Hai vòng lặp trong của Hoare (`i++` và `j--`) quét mảng theo bước nhảy đơn vị tuần tự nghiêm ngặt (`+4 Bytes` và `-4 Bytes`). Ngay sau lần truy cập đầu tiên nạp một dòng cache `64 Bytes` vào L1d, **15 lần đọc phần tử kế tiếp (`15 / 16 = 93,75%`) đều trúng trực tiếp trong L1d (`32 KB`)** với độ trễ chỉ ~4 chu kỳ xung nhịp. Hơn nữa, bộ nạp trước luồng phần cứng (*L1d DCU Streamer* và *L2 Spatial/Streamer Prefetcher* của kiến trúc Coffee Lake) lập tức nhận diện hai luồng địa chỉ đơn điệu ngược chiều nhau và chủ động nạp trước các dòng cache tiếp theo từ L3/DRAM vào L2/L1d trước cả khi lệnh so sánh `arr[i] < pivot` được thực thi, che giấu gần như hoàn toàn độ trễ bộ nhớ.
   - **Heap Sort**: Cấu trúc đống nhị phân ẩn ánh xạ nút cha tại chỉ số $i$ tới hai nút con tại $2i + 1$ và $2i + 2$. Ở độ sâu cây $d$, khoảng cách bộ nhớ giữa cha và con là $\Delta \text{Bytes} \approx 4 \cdot 2^d\text{ Bytes}$. Ngay khi vượt quá tầng $d = 4$ ($i \ge 16$, $\Delta \ge 64\text{ B}$), **mỗi bước hạ đống `siftDown` đều nhảy vọt sang một Cache Line hoàn toàn khác**. Trong 16 số `int` vừa tốn công nạp vào dòng cache `64 Bytes`, `siftDown` chỉ đọc tối đa 2 nút anh em `arr[left]` và `arr[right]` (**hiệu suất tận dụng dòng cache chỉ đạt `2 / 16 = 12,5%`**, lãng phí `87,5%` băng thông!). Vì bước nhảy nhân đôi theo cấp số nhân ($4\text{ B} \to 8\text{ B} \to 16\text{ B} \to \dots \to 2\text{ MB}$) và nhánh rẽ trái/phải phụ thuộc dữ liệu động `arr[right] > arr[left]`, bộ nạp trước phần cứng hoàn toàn bị vô hiệu hóa.
2. **Trượt bảng ánh xạ trang ảo (*dTLB Misses*) & Phá hủy tính cục bộ thời gian (*Temporal Locality*)**:
   - Với kích thước trang ảo chuẩn `4 KB` (`1.024` phần tử `int`/trang), hai con trỏ tuần tự của Quick Sort chỉ làm việc trên đúng **2 trang bộ nhớ ảo** tại mọi thời điểm, gần như không bao giờ gây trượt dTLB. Hơn nữa, bản chất chia để trị giúp Quick Sort thu hẹp dần mảng con: ngay khi mảng con giảm xuống dưới `N <= 65.536` (`256 KB`), toàn bộ cây đệ quy con nằm gọn 100% trong **L2 Cache riêng của nhân**, và khi xuống dưới `N <= 8.192` (`32 KB`), nó khóa chặt hoàn toàn trong **L1d Cache** cho tới khi sắp xếp xong!
   - Trái lại, ở `HeapSort` tại `N = 1.000.000` (`4.000.000 B` trải trên **`977` trang ảo `4 KB`**), từ tầng cây $d \ge 10$ ($i \ge 1.024$), mỗi bước `siftDown` nhảy qua một trang `4 KB` khác nhau, làm tràn bộ đệm `64` mục L1 dTLB và kích hoạt tra cứu bảng trang liên tục. Tệ hơn nữa, ở pha trích xuất (`for (int end = n - 1; end > 0; end--)`), lệnh `swap(arr, 0, end, m)` liên tục **đổi chỗ phần tử gốc cực nóng `arr[0]` (luôn nằm trong L1d) với phần tử lá cực lạnh `arr[end]` ở tận cuối mảng `4 MB`**, sau đó đẩy giá trị lá nhỏ này chìm sâu gần hết chiều cao cây ($\approx 20$ tầng), liên tục trục xuất (*evict*) các dòng cache tầng trên!

#### Bằng chứng thực nghiệm trực tiếp: Điểm giao cắt hiệu năng theo ranh giới L1d / L2 / L3 của Intel i5-9300H

Để tách bỏ yếu tố quy mô $N \log_2 N$ và quan sát trực tiếp chi phí vi kiến trúc trên mỗi đơn vị công việc cơ sở, Bảng 2.5 chuẩn hóa thời gian chạy trên phân phối `RANDOM` theo đại lượng **`ns / (N log2 N)`** ($\frac{\text{Time\_ms} \times 10^6}{N \log_2 N}$):

### Bảng 2.5. Độ trễ chuẩn hóa `ns / (N log2 N)` trên dữ liệu `RANDOM` qua các tầng bộ nhớ đệm Intel Core i5-9300H

| Kích thước `N` | Tập làm việc tại chỗ (`4N`) | Tập làm việc `MergeSort` (`8N`) | Tầng cư trú Cache trên i5-9300H (`32KB L1d / 256KB L2 / 8MB L3`) | `QS_First` (`ns/NlgN`) | `QS_Middle` (`ns/NlgN`) | `QS_Random` (`ns/NlgN`) | `QS_Med3` (`ns/NlgN`) | `MergeSort` (`ns/NlgN`) | `HeapSort` (`ns/NlgN`) |
|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|
| **1.000** | `3,9 KB` (`4.000 B`) | `7,8 KB` (`8.000 B`) | **Nằm trọn trong `L1d` (`<= 32 KB`)** | 4,800 | 5,206 | 6,205 | **4,630** | 6,916 | **4,959** |
| **10.000** | `39,1 KB` (`40.000 B`) | `78,1 KB` (`80.000 B`) | **Vượt `L1d`, cư trú trong `L2` (`32–256 KB`)** | 4,970 | 5,123 | 6,009 | **4,938** | 6,582 | 5,462 |
| **50.000** | `195,3 KB` (`200.000 B`) | `390,6 KB` (`400.000 B`) | **Tại chỗ trong `L2` / `MergeSort` tràn sang `L3`** | **4,636** | 5,100 | 5,593 | 5,159 | 6,750 | 5,788 |
| **100.000** | `390,6 KB` (`400.000 B`) | `781,3 KB` (`800.000 B`) | **Vượt `L2`, cư trú trong `L3` (`256 KB – 8 MB`)** | **4,753** | 5,021 | 5,496 | 4,964 | 6,835 | 5,709 |
| **500.000** | `1,91 MB` (`2.000.000 B`) | `3,81 MB` (`4.000.000 B`) | **Cư trú trong `L3` (`256 KB – 8 MB`)** | `SKIPPED` | **4,972** | 5,732 | 5,162 | 6,502 | 6,187 |
| **1.000.000** | `3,81 MB` (`4.000.000 B`) | `7,63 MB` (`8.000.000 B`) | **Sát biên `L3` (`8 MB`) + Trượt dTLB / DRAM** | `SKIPPED` | **4,726** | 5,049 | 4,957 | 6,521 | **6,409** |
| *Biến thiên `1K -> 1M`* | *`4 KB -> 4 MB`* | *`8 KB -> 8 MB`* | *Hiệu ứng mở rộng quy mô bộ nhớ* | — | **`-9,2%` (Nhanh lên)** | **`-18,6%` (Nhanh lên)** | **`+7,1%` (Ổn định)** | **`-5,7%` (Ổn định)** | **`+29,2%` (Suy giảm nặng)** |

> [!IMPORTANT]
> **Phát hiện thực nghiệm đắt giá tại điểm giao cắt `L1d` (`N = 1.000`) so với `L3/TLB` (`N = 1.000.000`)**:
> - Tại **`N = 1.000`** (`4.000 Bytes <= 32 KB L1d`), khi toàn bộ cây đống nằm gọn trong bộ nhớ đệm L1d nên mọi bước nhảy chỉ số $2i+1, 2i+2$ đều trúng cache 100%, **`HeapSort` đạt `4,959 ns / (N log2 N)` (`0,049 ms`) — thực sự đánh bại `QuickSort_MiddlePivot` (`5,206 ns / (N log2 N)`, `0,052 ms`)**, `QuickSort_RandomPivot` (`6,205 ns`) và `MergeSort` (`6,916 ns`)!
> - Thế nhưng ngay khi tập làm việc vượt ngưỡng `32 KB L1d` (tại `N = 10.000`, `39,1 KB` $\to$ `5,462 ns`), vượt ngưỡng `256 KB L2` (tại `N = 50.000–100.000` $\to$ `5,788–5,709 ns`) và tiến tới `4 MB` trong `L3` kèm trượt trang `dTLB` (tại `N = 1.000.000` $\to$ **`6,409 ns / (N log2 N)`**, `127,743 ms`), độ trễ chuẩn hóa của `HeapSort` **phình to thêm `+29,2%`**!
> - Ngược lại hoàn toàn, nhờ quét tuần tự và thu hẹp tập làm việc đệ quy vào L2/L1d, `QuickSort_MiddlePivot` **cải thiện `-9,2%`** từ `5,206` xuống còn **`4,726 ns / (N log2 N)`** (`94,196 ms`) tại `N = 1.000.000` khi chi phí khởi tạo được khấu hao và bộ nạp trước phần cứng phát huy tối đa công suất. Sự đảo chiều ngoạn mục này chứng minh thực nghiệm rằng bất lợi của `HeapSort` ở quy mô lớn đến trực tiếp từ **phạt trễ phân cấp bộ nhớ đệm (CPU Cache & dTLB Misses)** chứ không phải do chi phí vòng lặp ALU!

### (b) Số phép hoán vị thực tế (`Actual Swaps`), Số phép so sánh & Dự đoán rẽ nhánh

Bên cạnh hiệu ứng bộ nhớ đệm, ký hiệu $O(n \log n)$ còn che khuất sự chênh lệch lớn về hằng số phép toán cơ sở và hành vi rẽ nhánh đường ống CPU:

1. **Chênh lệch gấp gần `4 lần` số phép hoán vị trên `RANDOM` (`N = 1.000.000`)**:
   - Trong mỗi bước hạ đống `siftDown` của `HeapSort` chuẩn, thuật toán cần **2 phép so sánh mỗi tầng** (1 phép so hai con `arr[right] > arr[left]` và 1 phép so cha với con lớn nhất `arr[root] >= arr[largest]`), dẫn tới tổng cộng **`36.796.732` phép so sánh** tại `N = 1.000.000` — **nhiều hơn `1,57 lần`** so với `QuickSort_MedianOfThree` (`23.373.199`) và **nhiều hơn `1,34 lần`** so với `QuickSort_MiddlePivot` (`27.537.318`).
   - Quan trọng hơn, trong pha trích xuất, phần tử lá nhỏ được đưa lên đỉnh `arr[0]` hầu như luôn phải hoán vị xuyên suốt chiều cao $\approx \log_2 n$ tầng cây để chìm trở lại đáy đống ($\approx n \log_2 n$ phép hoán vị). Ngược lại, phân hoạch Hoare chỉ hoán vị những cặp phần tử *nằm sai phía đối diện qua chốt* ($\approx 0,231\, n \log_2 n$ phép hoán vị). Tại `N = 1.000.000` (`RANDOM`), `HeapSort` thực hiện tới **`19.050.153` phép hoán vị** (~`57,15 triệu` phép gán bộ nhớ) — **nhiều gấp `3,95 lần`** so với `QuickSort_MiddlePivot` (**`4.826.164`**) và **gấp `3,88 lần`** so với `QuickSort_MedianOfThree` (**`4.915.412`**)! Mỗi phép hoán vị của `HeapSort` lại làm bẩn (*dirty*) hai dòng cache nằm cách xa nhau hàng Megabyte, nhân kép áp lực ghi ngược (*write-back*) lên bus L2/L3.
2. **Tính "phản thích nghi" (*Anti-Adaptivity*) của `HeapSort` trên dữ liệu `SORTED` (`N = 1.000.000`)**:
   - Khi mảng đầu vào đã tăng dần sẵn (`0, 1, ..., 999.999`), `QuickSort_MedianOfThree` (**`19,706 ms`**) và `QuickSort_MiddlePivot` (**`21,030 ms`**) thực hiện chính xác **`0` phép hoán vị**: không một dòng cache nào bị đánh dấu bẩn (*dirty line*), và các nhánh quét `arr[i] < pivot`, `arr[j] > pivot` đạt tỷ lệ dự đoán trúng gần tuyệt đối (kéo độ trễ chuẩn hóa sụt mạnh `5 lần`, từ `4,957` xuống chỉ còn **`0,989 ns / (N log2 N)`**).
   - Ngược lại, để sắp xếp tăng dần tại chỗ, `HeapSort` bắt buộc phải xây dựng cấu trúc **Max-Heap** (đưa các phần tử lớn nhất về đầu mảng — tức ngược chiều hoàn toàn với thứ tự tăng dần ban đầu!). Do đó, giai đoạn `buildMaxHeap` phải **chủ động đập vỡ trật tự đã sắp xếp sẵn**, rồi giai đoạn trích xuất lại hoán vị toàn bộ chúng ngược về cuối mảng. Kết quả là trên `SORTED` tại `N = 1.000.000`, `HeapSort` thực hiện tới **`37.692.069` phép so sánh** và **`19.787.792` phép hoán vị** (thậm chí *nhiều hơn* cả mức `19.050.153` hoán vị trên `RANDOM`!), tiêu tốn **`66,103 ms`** — **chậm hơn `3,35 lần`** so với `QuickSort_MedianOfThree`.

### (c) Đối chiếu với `MergeSort`: Nghịch lý "Ít phép so sánh nhất nhưng chậm nhất trên `RANDOM`"

Số liệu của `MergeSort` tại `N = 1.000.000` (`RANDOM`) phơi bày góc khuất thứ ba của ký hiệu Big-O: `MergeSort` thực hiện **ít phép so sánh nhất trong toàn bộ 6 thuật toán** (**`18.674.681` phép so sánh** — ít hơn `20,1%` so với `QuickSort_MedianOfThree` ở `23.373.199`, ít hơn `32,2%` so với `QuickSort_MiddlePivot` ở `27.537.318`, và **ít hơn tới `49,2%`** so với `HeapSort` ở `36.796.732`), đồng thời truy cập mảng hoàn toàn tuần tự. Thế nhưng, `MergeSort` lại ghi nhận thời gian chậm nhất trên `RANDOM` ở cả `N = 100.000` (**`11,352 ms`**) lẫn `N = 1.000.000` (**`129,973 ms`**, `6,521 ns / (N log2 N)`). Ba nút thắt phần cứng giải thích hiện tượng này gồm:

1. **Chi phí cấp phát & xóa trắng (`Zero-Initialization`) vùng đệm `4 MB` trên JVM Heap**: Mỗi lệnh gọi `MergeSort.sort()` khởi tạo mảng phụ `int[] aux = new int[1_000_000]` (`4.000.016 Bytes`). Theo đặc tả an toàn bộ nhớ Java, JVM buộc phải ghi toàn bộ `4 MB` này về `0` trước khi bàn giao tham chiếu, gây tốn băng thông RAM ban đầu.
2. **Lưu lượng di chuyển dữ liệu gấp đôi (*Double Memory Traffic*)**: Qua $\lceil \log_2(1.000.000) \rceil = 20$ tầng cây chia để trị, ở mỗi bước `merge()`, dữ liệu phải được sao chép toàn bộ từ `arr` sang `aux` qua `System.arraycopy` ($\approx 20 \times 10^6$ phần tử đọc + ghi $\approx 160\text{ MB}$ lưu lượng) rồi mới được trộn ghi ngược từ `aux` về `arr` (`19.345.417` lượt ghi đích trên `RANDOM`, `19.951.424` lượt trên `REVERSED`). Tổng khối lượng đọc/ghi bộ nhớ vượt ngưỡng **`310 MB`**, lớn hơn nhiều lần so với `4.826.164` phép đổi chỗ tại chỗ của `QuickSort_MiddlePivot`.
3. **Nhân đôi tập làm việc (`8,0 MB`) gây bão hòa bộ nhớ đệm `8 MB` Shared L3**: Tại `N = 50.000`, mảng tại chỗ `4N = 200 KB` của `QuickSort` nằm gọn trong `256 KB L2`, trong khi `arr + aux` của `MergeSort` chiếm `8N = 400 KB` đã bị tràn ra `L3`. Tới `N = 1.000.000`, tập làm việc đồng thời của `MergeSort` đạt **`8.000.000 Bytes` ($\approx 7,63\text{ MiB}$)**, chạm ngưỡng dung lượng vật lý **`8 MB` L3 SmartCache dùng chung** của i5-9300H (vốn đang phải chia sẻ cho mã JIT JVM, ngăn xếp và các trang hệ điều hành Windows 11), dẫn tới hiện tượng trục xuất dòng cache xuống DRAM.

> [!TIP]
> **Khi nào `MergeSort` và `HeapSort` giành lại ưu thế thiết kế?**
> - **`MergeSort`** là thuật toán **ổn định (*Stable*) duy nhất** trong nhóm $O(n \log n)$ của Học phần 2 và tối thiểu hóa số phép so sánh. Khi sắp xếp mảng đối tượng `Object[]` (nơi phép so sánh `compareTo()` đắt gấp hàng chục lần phép gán tham chiếu 4–8 byte và yêu cầu bảo toàn thứ tự khóa bằng nhau), biến thể của MergeSort (như *TimSort* trong `java.util.Arrays.sort(Object[])`) là lựa chọn tối ưu; ngược lại với mảng nguyên thủy `int[]`, `Arrays.sort(int[])` dùng *Dual-Pivot QuickSort* vì ưu thế tuyệt đối về Cache Locality và không gian tại chỗ.
> - **`HeapSort`** tỏa sáng trong các hệ thống nhúng thời gian thực ngặt nghèo (*hard real-time / safety-critical*), nơi yêu cầu đồng thời **cận trên thời gian xấu nhất $\Theta(n \log n)$ tất định** và **không gian bộ nhớ phụ bằng `0 Bytes` tuyệt đối** (đây cũng chính là lý do *IntroSort* trong C++ `std::sort` dùng QuickSort làm chủ đạo nhưng tự động chuyển sang HeapSort nếu độ sâu đệ quy vượt ngưỡng $2 \lfloor \log_2 n \rfloor$).

---

## 2.5. Phân tích Đo lường RAM & Call-Stack (`RamReport`)

Một điểm mù kinh điển khi đánh giá bộ nhớ thuật toán trên Java là chỉ đo độ chênh lệch `Runtime.totalMemory() - Runtime.freeMemory()`, dẫn tới hai sai số lớn: (1) bỏ sót hoàn toàn bộ nhớ $O(\log n)$ trên **Call-Stack** (vốn nằm ở vùng nhớ ngăn xếp luồng gốc `-Xss` ngoài Java Heap), và (2) bị nhiễu bởi cơ chế cấp phát theo lô **TLAB (*Thread-Local Allocation Buffer*)** của HotSpot. Bộ đo `LogLinearSorts.profileSortWithRam` khắc phục triệt để cả hai hạn chế này.

### Bảng 2.6. Kết quả đo lường RAM Heap & Call-Stack theo quy mô `N = 1.000` đến `1.000.000` trên phân phối `RANDOM`

*(Tất cả các thể hiện thuật toán đều đã được khởi động trước để loại trừ nhiễu nạp lớp lần đầu; riêng `QuickSort_FirstPivot` vẫn được đo đơn lẻ trên `RANDOM` tới `1.000.000` vì trên dữ liệu ngẫu nhiên nó chạy $O(n \log n)$ chỉ mất `87,701 ms`).*

| Kích thước `N` | Thuật toán | `threadAllocatedBytes` (B) | `heapUsedDeltaBytes` (B) | `peakRecursionDepth` (khung) | `estimatedStackBytes` (B) | `totalAuxiliaryBytes` (B) | Thời gian lượt đo `Time_ms` |
|---:|---|---:|---:|---:|---:|---:|---:|
| **1.000** | `QuickSort_FirstPivot` | 0 | 0 | 6 | 384 | **384** | 0,074 |
| **1.000** | `QuickSort_MiddlePivot` | 0 | 0 | 7 | 448 | **448** | 0,063 |
| **1.000** | `QuickSort_RandomPivot` | 48 | 469.832 | 7 | 448 | **496** | 0,102 |
| **1.000** | `QuickSort_MedianOfThree` | 0 | 0 | 7 | 448 | **448** | 0,057 |
| **1.000** | `MergeSort` | 4.016 | 473.816 | 11 | 704 | **4.720** | 0,117 |
| **1.000** | `HeapSort` | **0** | **0** | **0** | **0** | **0** | 0,075 |
| **10.000** | `QuickSort_FirstPivot` | 0 | 0 | 9 | 576 | **576** | 0,635 |
| **10.000** | `QuickSort_MiddlePivot` | 0 | 0 | 9 | 576 | **576** | 0,685 |
| **10.000** | `QuickSort_RandomPivot` | 48 | 469.832 | 9 | 576 | **624** | 0,812 |
| **10.000** | `QuickSort_MedianOfThree` | 0 | 0 | 10 | 640 | **640** | 0,674 |
| **10.000** | `MergeSort` | 40.016 | 509.816 | 15 | 960 | **40.976** | 0,856 |
| **10.000** | `HeapSort` | **0** | **0** | **0** | **0** | **0** | 0,711 |
| **50.000** | `QuickSort_FirstPivot` | 0 | 0 | 10 | 640 | **640** | 3,669 |
| **50.000** | `QuickSort_MiddlePivot` | 0 | 0 | 11 | 704 | **704** | 3,769 |
| **50.000** | `QuickSort_RandomPivot` | 48 | 469.832 | 11 | 704 | **752** | 4,191 |
| **50.000** | `QuickSort_MedianOfThree` | 0 | 0 | 11 | 704 | **704** | 3,962 |
| **50.000** | `MergeSort` | 200.016 | 524.288 | 17 | 1.088 | **201.104** | 5,030 |
| **50.000** | `HeapSort` | **0** | **0** | **0** | **0** | **0** | 4,295 |
| **100.000** | `QuickSort_FirstPivot` | 0 | 0 | 11 | 704 | **704** | 7,628 |
| **100.000** | `QuickSort_MiddlePivot` | 0 | 0 | 12 | 768 | **768** | 8,031 |
| **100.000** | `QuickSort_RandomPivot` | 48 | 469.832 | 11 | 704 | **752** | 8,685 |
| **100.000** | `QuickSort_MedianOfThree` | 0 | 0 | 12 | 768 | **768** | 7,927 |
| **100.000** | `MergeSort` | 400.016 | 524.288 | 18 | 1.152 | **401.168** | 10,430 |
| **100.000** | `HeapSort` | **0** | **0** | **0** | **0** | **0** | 9,424 |
| **500.000** | `QuickSort_FirstPivot` | 0 | 0 | 13 | 832 | **832** | 41,688 |
| **500.000** | `QuickSort_MiddlePivot` | 0 | 0 | 13 | 832 | **832** | 46,048 |
| **500.000** | `QuickSort_RandomPivot` | 48 | 469.832 | 13 | 832 | **880** | 48,049 |
| **500.000** | `QuickSort_MedianOfThree` | 0 | 0 | 13 | 832 | **832** | 44,349 |
| **500.000** | `MergeSort` | 2.000.016 | 2.097.152 | 20 | 1.280 | **2.001.296** | 61,896 |
| **500.000** | `HeapSort` | **0** | **0** | **0** | **0** | **0** | 56,832 |
| **1.000.000** | `QuickSort_FirstPivot` | 0 | 0 | 14 | 896 | **896** | 87,701 |
| **1.000.000** | `QuickSort_MiddlePivot` | 0 | 0 | 14 | 896 | **896** | 94,640 |
| **1.000.000** | `QuickSort_RandomPivot` | 48 | 469.832 | 14 | 896 | **944** | 99,603 |
| **1.000.000** | `QuickSort_MedianOfThree` | 0 | 0 | 15 | 960 | **960** | 94,566 |
| **1.000.000** | `MergeSort` | **4.000.016** | 4.194.304 | 21 | 1.344 | **4.001.360** | 126,009 |
| **1.000.000** | `HeapSort` | **0** | **0** | **0** | **0** | **0** | 127,512 |

### Bảng 2.7. Độ nhạy của độ sâu Call-Stack và bộ nhớ phụ theo phân phối dữ liệu tại `N = 100.000`

| Phân phối (`DataType`) | Thuật toán | `threadAllocatedBytes` (B) | `heapUsedDeltaBytes` (B) | `peakRecursionDepth` (khung) | `estimatedStackBytes` (B) | `totalAuxiliaryBytes` (B) | Thời gian lượt đo `Time_ms` |
|---|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | `QuickSort_FirstPivot` | 0 | 0 | 11 | 704 | 704 | 7,589 |
| `RANDOM` | `QuickSort_MiddlePivot` | 0 | 0 | 12 | 768 | 768 | 8,025 |
| `RANDOM` | `QuickSort_RandomPivot` | 48 | 469.832 | 11 | 704 | 752 | 8,599 |
| `RANDOM` | `QuickSort_MedianOfThree` | 0 | 0 | 12 | 768 | 768 | 9,096 |
| `RANDOM` | `MergeSort` | 400.016 | 524.288 | 18 | 1.152 | 401.168 | 11,024 |
| `RANDOM` | `HeapSort` | 0 | 0 | 0 | 0 | 0 | 9,444 |
| `SORTED` | `QuickSort_FirstPivot` | 0 | 0 | **1** | **64** | **64** | 3.184,404 |
| `SORTED` | `QuickSort_MiddlePivot` | 0 | 0 | 16 | 1.024 | 1.024 | 1,755 |
| `SORTED` | `QuickSort_RandomPivot` | 48 | 469.832 | 11 | 704 | 752 | 4,430 |
| `SORTED` | `QuickSort_MedianOfThree` | 0 | 0 | 16 | 1.024 | 1.024 | 1,504 |
| `SORTED` | `MergeSort` | 400.016 | 524.288 | 18 | 1.152 | 401.168 | 3,262 |
| `SORTED` | `HeapSort` | 0 | 0 | 0 | 0 | 0 | 5,746 |
| `NEARLY_SORTED` | `QuickSort_FirstPivot` | 0 | 0 | **2** | **128** | **128** | 3.180,558 |
| `NEARLY_SORTED` | `QuickSort_MiddlePivot` | 0 | 0 | 16 | 1.024 | 1.024 | 1,849 |
| `NEARLY_SORTED` | `QuickSort_RandomPivot` | 48 | 469.832 | 11 | 704 | 752 | 4,420 |
| `NEARLY_SORTED` | `QuickSort_MedianOfThree` | 0 | 0 | 16 | 1.024 | 1.024 | 1,602 |
| `NEARLY_SORTED` | `MergeSort` | 400.016 | 524.288 | 18 | 1.152 | 401.168 | 3,822 |
| `NEARLY_SORTED` | `HeapSort` | 0 | 0 | 0 | 0 | 0 | 5,879 |
| `REVERSED` | `QuickSort_FirstPivot` | 0 | 0 | **1** | **64** | **64** | 3.644,960 |
| `REVERSED` | `QuickSort_MiddlePivot` | 0 | 0 | 16 | 1.024 | 1.024 | 1,753 |
| `REVERSED` | `QuickSort_RandomPivot` | 48 | 469.832 | 12 | 768 | 816 | 4,296 |
| `REVERSED` | `QuickSort_MedianOfThree` | 0 | 0 | 16 | 1.024 | 1.024 | 1,613 |
| `REVERSED` | `MergeSort` | 400.016 | 524.288 | 18 | 1.152 | 401.168 | 4,661 |
| `REVERSED` | `HeapSort` | 0 | 0 | 0 | 0 | 0 | 5,955 |
| `FEW_UNIQUE` | `QuickSort_FirstPivot` | 0 | 0 | 15 | 960 | 960 | 3,318 |
| `FEW_UNIQUE` | `QuickSort_MiddlePivot` | 0 | 0 | 14 | 896 | 896 | 4,325 |
| `FEW_UNIQUE` | `QuickSort_RandomPivot` | 48 | 469.832 | 14 | 896 | 944 | 4,487 |
| `FEW_UNIQUE` | `QuickSort_MedianOfThree` | 0 | 0 | 14 | 896 | 896 | 4,222 |
| `FEW_UNIQUE` | `MergeSort` | 400.016 | 524.288 | 18 | 1.152 | 401.168 | 6,813 |
| `FEW_UNIQUE` | `HeapSort` | 0 | 0 | 0 | 0 | 0 | 6,242 |

### Giải thích vi kiến trúc JVM từ số liệu `RamReport`

1. **`HeapSort` — Chuẩn mực không gian $O(1)$ tuyệt đối (`0 Bytes`)**: Trên toàn bộ dải kích thước từ `1.000` đến `1.000.000` và trên cả 5 phân phối, `HeapSort` ghi nhận chính xác `threadAllocatedBytes = 0 B`, `heapUsedDeltaBytes = 0 B` và `peakRecursionDepth = 0` (`totalAuxiliaryBytes = 0 B`).
2. **`QuickSort` — `0 B` Heap và tăng trưởng logarit $O(\log n)$ trên Call-Stack**:
   - Ba biến thể tất định (`FirstPivot`, `MiddlePivot`, `MedianOfThree`) hoàn toàn không cấp phát một Byte nào trên Java Heap (`threadAllocatedBytes = 0 B`). Độ sâu ngăn xếp trên `RANDOM` tăng tuyến tính theo $\log_2 N$: từ `6–7` khung (`384–448 B`) tại `N = 1.000`, lên `11–12` khung (`704–768 B`) tại `N = 100.000`, và chỉ dừng ở **`14–15` khung (`896–960 B`)** tại `N = 1.000.000` (trên `SORTED`/`REVERSED` tại `1M`, cây chia đôi hoàn hảo đạt `19` khung = `1.216 B` $\approx \lfloor \log_2(10^6) \rfloor$).
   - Riêng `QuickSort_RandomPivot` ghi nhận mức cấp phát hằng số bất biến **`48 Bytes`** trên Heap ở mọi kích thước `N` (tương ứng đối tượng `new SplittableRandom(42L)` khởi tạo 1 lần mỗi lượt gọi `sort()`). Đáng chú ý, cột `heapUsedDeltaBytes = 469.832 B` cho thấy khi luồng yêu cầu `48 B` đầu tiên sau `System.gc()`, JVM HotSpot mở sẵn một vùng đệm TLAB khoảng `~458 KB` trong Eden Space — minh chứng sống động vì sao phải dùng `ThreadMXBean.getThreadAllocatedBytes` mới đo đúng `48 B` thực tế thay vì lầm tưởng thuật toán tốn `470 KB`!
3. **`MergeSort` — Định luật `4N + 16 Bytes` chính xác tới từng Byte trên HotSpot 64-bit**:
   - Quan sát cột `threadAllocatedBytes` của `MergeSort` qua 6 mốc kích thước: `4.016 B` (`1K`), `40.016 B` (`10K`), `200.016 B` (`50K`), `400.016 B` (`100K`), `2.000.016 B` (`500K`), và **`4.000.016 B`** (`1M`). Mọi phép đo đều tuân theo phương trình chính xác tuyệt đối:
     $$\text{Allocated}_{\text{MergeSort}}(N) = 4N + 16\text{ (Bytes)}$$
   - Trong đó, `4N` là tải trọng mảng `int[N]`, còn **`16 Bytes`** chính là kích thước tiêu đề mảng (*JVM Array Object Header*) trên kiến trúc HotSpot 64-bit dùng con trỏ nén (`-XX:+UseCompressedClassPointers`, mặc định với `-Xmx1024m`): gồm `8 Bytes` *Mark Word* + `4 Bytes` *Compressed Klass Pointer* + `4 Bytes` trường độ dài `array.length`. Cộng thêm cây đệ quy chia đôi cố định $\lceil \log_2 N \rceil + 1 = 21$ khung ngăn xếp (`1.344 B` tại `N = 1.000.000`, hoàn toàn bất biến trước mọi phân phối dữ liệu), tổng bộ nhớ phụ của `MergeSort` tại `1.000.000` phần tử là **`4.001.360 Bytes` ($\approx 3,82\text{ MiB}$)** — lớn gấp **`4.168 lần`** so với `QuickSort_MedianOfThree` (`960 B`).

---

## 2.6. Điểm neo biểu đồ & Hướng dẫn tái lập / tích hợp Module 4

### Hệ thống điểm neo trực quan hóa cho Học phần 4 (`swarm_m4`)

Toàn bộ dữ liệu thô chuẩn hóa (`180` dòng cấu hình theo lược đồ `Algorithm,DataType,Size,Time_ms,Comparisons,Swaps`) được lưu trữ tại tệp `[results_m2.csv](results_m2.csv)`. Học phần 4 sử dụng 3 điểm neo dưới đây để nhúng biểu đồ phân tích:

- **Biểu đồ 2.1 — Độ nhạy chiến lược chọn Pivot của Quick Sort trên 5 phân phối dữ liệu** *(Trục hoành: 5 `DataType`; Trục tung log-scale: `Time_ms` tại `N = 100.000` và `N = 1.000.000`; làm nổi bật đỉnh suy biến `3.188,187 ms` / `3.709,938 ms` của `QuickSort_FirstPivot` trên `SORTED`/`REVERSED` so với `1,476 ms` / `1,695 ms` của `QuickSort_MedianOfThree`, cũng như ưu thế của Hoare trên `FEW_UNIQUE`)*:

[INSERT_CHART_M2_PIVOT_SENSITIVITY]

- **Biểu đồ 2.2 — Hiệu ứng ranh giới bộ nhớ đệm CPU (`ns / (N log2 N)` theo `Size` trên `RANDOM`)** *(Trục hoành log-scale: `N = 1.000` đến `1.000.000` kèm các vạch đứng ranh giới phần cứng i5-9300H `L1d = 32 KB [N = 8.192]`, `L2 = 256 KB [N = 65.536]`, `L3 = 8 MB`; Trục tung: `ns / (N log2 N)`; minh họa điểm giao cắt nơi `HeapSort` thắng ở `N = 1.000` [`4,959 ns`] nhưng leo dốc `+29,2%` lên `6,409 ns` ở `N = 1.000.000` trong khi `QuickSort_MiddlePivot` giảm xuống `4,726 ns`)*:

[INSERT_CHART_M2_CACHE_LOCALITY_NS_NLGN]

- **Biểu đồ 2.3 — Đối chiếu Số phép hoán vị / ghi (`Swaps`) và Dấu chân bộ nhớ phụ (`totalAuxiliaryBytes`) tại `N = 1.000.000`** *(Biểu đồ cột ghép đôi so sánh `4,83–5,51 triệu` hoán vị và `< 1 KB` bộ nhớ phụ của `QuickSort` với `19,05 triệu` hoán vị / `0 B` của `HeapSort` và `19,35 triệu` lượt ghi trộn / `4.001.360 B` bộ nhớ phụ của `MergeSort`)*:

[INSERT_CHART_M2_SWAPS_AND_RAM]

### Hướng dẫn biên dịch, kiểm thử xác nhận (`TestM2`) & tích hợp `BenchmarkRunner`

#### 1. Tái lập bộ kiểm thử đơn vị và kiểm chứng hợp đồng lõi (`TestM2`)

Từ thư mục gốc dự án `Dasa_g3`, thực thi hai lệnh chuẩn JDK 17+ sau (bắt buộc bật cờ `-ea` để kích hoạt toàn bộ hệ thống `assert`):

```powershell
javac --release 17 -encoding UTF-8 -d out src/core/*.java src/algorithms/*.java test/TestM2.java
java -ea -Xms512m -Xmx1024m -cp out TestM2
```

Bộ kiểm thử `TestM2` tự động xác minh **6 nhóm kiểm chứng độc lập** (`ALL TESTS PASSED: 6 test groups verified.`):
1. Toàn vẹn phản chiếu (*reflection*) giao diện `core.*` và danh mục `LogLinearSorts.variants()` (5 thuật toán) / `allVariants()` (6 thuật toán).
2. Các trường hợp biên (`null`, mảng rỗng, 1 phần tử, `Integer.MIN_VALUE / MAX_VALUE`, `Metrics == null`) và cận giải tích chính xác trên cỡ nhỏ.
3. Kiểm thử ngẫu nhiên vét cạn (*fuzzing*) mọi kích thước `n = 0..129` trên miền trùng lặp hẹp `[-15, 15]` và miền `int` 32-bit đầy đủ đối chiếu với `java.util.Arrays.sort`.
4. Tính đúng đắn đa phân phối ở quy mô lớn (`N = 1.000`, `10.000`, `100.000` và `1.000.000`).
5. Miễn nhiễm tràn ngăn xếp (`QuickSort_FirstPivot` tại `N = 25.000` trên `SORTED`/`REVERSED` đạt `peakRecursionDepth <= 32`) và độ nhạy chọn chốt (`> 200x` giảm phép so sánh).
6. Độ chính xác viễn trắc RAM & Call-Stack (`MergeSort` `~400 KB` tại `100K`, `HeapSort` `0 B`, `QuickSort` `0 B` Heap, tính cộng dồn/đặt lại `Metrics.reset()` và tính tất định tuyệt đối của `QuickSort_RandomPivot`).

#### 2. Hướng dẫn tích hợp API cho `BenchmarkRunner` ở Học phần 4 (`swarm_m4`)

- **Chế độ chạy toàn dải kích thước an toàn $O(n \log n)$ (`N` lên tới `1.000.000` hoặc lớn hơn)**: Gọi `LogLinearSorts.variants()` để nhận danh sách 5 thuật toán an toàn (`QuickSort_MiddlePivot`, `QuickSort_RandomPivot`, `QuickSort_MedianOfThree`, `MergeSort`, `HeapSort`).
- **Chế độ chạy đầy đủ bao gồm đối chứng suy biến bậc hai (`QuickSort_FirstPivot`)**: Gọi `LogLinearSorts.allVariants()` (6 thuật toán) kết hợp hàm kiểm tra `LogLinearSorts.isWorstCaseQuadratic(algo)`:
  ```java
  if (LogLinearSorts.isWorstCaseQuadratic(algo) && size > 100_000) {
      // Ghi nhận dòng CSV: Algorithm,DataType,Size,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED,TIMEOUT_SKIPPED
      continue;
  }
  ```
- **Thu thập viễn trắc RAM & Stack thống nhất**: Khởi động mỗi thể hiện `SortingAlgorithm` tối thiểu 1 lần trên mảng nháp (`N = 1.000`) trước khi gọi `LogLinearSorts.profileSortWithRam(algo, input.clone(), metrics)` để loại bỏ hoàn toàn nhiễu cấp phát nạp lớp lần đầu khỏi `threadAllocatedBytes`.

---

## Phụ lục 2.A. Bảng tổng hợp toàn bộ 180 cấu hình thực nghiệm theo từng thuật toán (`N = 1.000` – `1.000.000`)

*(Số liệu trích xuất nguyên bản 100% từ `[results_m2.csv](results_m2.csv)` và báo cáo viễn trắc Học phần 2).*

### 1. `QuickSort_FirstPivot` (`algorithms.LogLinearSorts.QuickSortFirstPivot`)

| Phân phối (`DataType`) | Kích thước (`Size`) | `Time_ms` | `Comparisons` | `Swaps` | `ns / (N log2 N)` | `Peak Depth` |
|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | 1.000 | 0,048 | 14.716 | 2.516 | 4,800 | 6 |
| `RANDOM` | 10.000 | 0,660 | 205.382 | 32.555 | 4,970 | 9 |
| `RANDOM` | 50.000 | 3,619 | 1.204.303 | 190.072 | 4,636 | 10 |
| `RANDOM` | 100.000 | 7,894 | 2.674.027 | 399.366 | 4,753 | 11 |
| `RANDOM` | 500.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `RANDOM` | 1.000.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1.000 | 0,293 | 501.498 | 0 | 29,449 | 1 |
| `SORTED` | 10.000 | 35,238 | 50.014.998 | 0 | 265,193 | 1 |
| `SORTED` | 50.000 | 773,314 | 1.250.074.998 | 0 | 990,816 | 1 |
| `SORTED` | 100.000 | 3.188,187 | 5.000.149.998 | 0 | 1.919,480 | 1 |
| `SORTED` | 500.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `SORTED` | 1.000.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1.000 | 0,297 | 501.094 | 48 | 29,776 | 2 |
| `NEARLY_SORTED` | 10.000 | 32,693 | 49.933.066 | 478 | 246,036 | 2 |
| `NEARLY_SORTED` | 50.000 | 780,078 | 1.248.613.166 | 2.362 | 999,483 | 2 |
| `NEARLY_SORTED` | 100.000 | 3.165,718 | 4.993.502.092 | 4.752 | 1.905,952 | 2 |
| `NEARLY_SORTED` | 500.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `NEARLY_SORTED` | 1.000.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1.000 | 0,377 | 501.998 | 500 | 37,841 | 1 |
| `REVERSED` | 10.000 | 36,086 | 50.019.998 | 5.000 | 271,571 | 1 |
| `REVERSED` | 50.000 | 917,893 | 1.250.099.998 | 25.000 | 1.176,059 | 1 |
| `REVERSED` | 100.000 | 3.709,938 | 5.000.199.998 | 50.000 | 2.233,605 | 1 |
| `REVERSED` | 500.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `REVERSED` | 1.000.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1.000 | 0,029 | 12.713 | 3.901 | 2,940 | 8 |
| `FEW_UNIQUE` | 10.000 | 0,320 | 156.833 | 55.893 | 2,405 | 12 |
| `FEW_UNIQUE` | 50.000 | 1,728 | 918.468 | 335.279 | 2,215 | 14 |
| `FEW_UNIQUE` | 100.000 | 3,333 | 2.011.532 | 718.469 | 2,007 | 15 |
| `FEW_UNIQUE` | 500.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |
| `FEW_UNIQUE` | 1.000.000 | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` | `TIMEOUT_SKIPPED` |

### 2. `QuickSort_MiddlePivot` (`algorithms.LogLinearSorts.QuickSortMiddlePivot`)

| Phân phối (`DataType`) | Kích thước (`Size`) | `Time_ms` | `Comparisons` | `Swaps` | `ns / (N log2 N)` | `Peak Depth` |
|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | 1.000 | 0,052 | 13.471 | 2.573 | 5,206 | 7 |
| `RANDOM` | 10.000 | 0,681 | 190.028 | 32.487 | 5,123 | 9 |
| `RANDOM` | 50.000 | 3,980 | 1.067.420 | 191.804 | 5,100 | 11 |
| `RANDOM` | 100.000 | 8,340 | 2.338.669 | 404.326 | 5,021 | 12 |
| `RANDOM` | 500.000 | 47,069 | 13.521.750 | 2.292.005 | 4,972 | 13 |
| `RANDOM` | 1.000.000 | 94,196 | 27.537.318 | 4.826.164 | 4,726 | 14 |
| `SORTED` | 1.000 | 0,012 | 10.975 | 0 | 1,250 | 9 |
| `SORTED` | 10.000 | 0,287 | 143.615 | 0 | 2,156 | 13 |
| `SORTED` | 50.000 | 0,846 | 834.463 | 0 | 1,084 | 15 |
| `SORTED` | 100.000 | 1,820 | 1.768.927 | 0 | 1,096 | 16 |
| `SORTED` | 500.000 | 9,884 | 9.975.711 | 0 | 1,044 | 18 |
| `SORTED` | 1.000.000 | 21,030 | 20.951.423 | 0 | 1,055 | 19 |
| `NEARLY_SORTED` | 1.000 | 0,014 | 11.041 | 48 | 1,443 | 9 |
| `NEARLY_SORTED` | 10.000 | 0,165 | 144.107 | 478 | 1,242 | 12 |
| `NEARLY_SORTED` | 50.000 | 0,988 | 836.900 | 2.362 | 1,265 | 15 |
| `NEARLY_SORTED` | 100.000 | 1,967 | 1.773.855 | 4.752 | 1,184 | 16 |
| `NEARLY_SORTED` | 500.000 | 10,279 | 10.006.729 | 23.886 | 1,086 | 18 |
| `NEARLY_SORTED` | 1.000.000 | 22,470 | 21.013.156 | 47.570 | 1,127 | 19 |
| `REVERSED` | 1.000 | 0,013 | 10.976 | 500 | 1,327 | 9 |
| `REVERSED` | 10.000 | 0,149 | 143.616 | 5.000 | 1,125 | 13 |
| `REVERSED` | 50.000 | 0,923 | 834.464 | 25.000 | 1,183 | 15 |
| `REVERSED` | 100.000 | 1,851 | 1.768.928 | 50.000 | 1,114 | 16 |
| `REVERSED` | 500.000 | 10,355 | 9.975.712 | 250.000 | 1,094 | 18 |
| `REVERSED` | 1.000.000 | 21,808 | 20.951.424 | 500.000 | 1,094 | 19 |
| `FEW_UNIQUE` | 1.000 | 0,035 | 12.384 | 3.926 | 3,508 | 8 |
| `FEW_UNIQUE` | 10.000 | 0,388 | 161.435 | 55.591 | 2,920 | 12 |
| `FEW_UNIQUE` | 50.000 | 2,158 | 905.430 | 335.769 | 2,764 | 13 |
| `FEW_UNIQUE` | 100.000 | 4,237 | 1.936.816 | 722.106 | 2,551 | 14 |
| `FEW_UNIQUE` | 500.000 | 26,343 | 10.769.108 | 4.186.509 | 2,783 | 17 |
| `FEW_UNIQUE` | 1.000.000 | 50,720 | 22.844.084 | 8.852.254 | 2,545 | 18 |

### 3. `QuickSort_RandomPivot` (`algorithms.LogLinearSorts.QuickSortRandomPivot`)

| Phân phối (`DataType`) | Kích thước (`Size`) | `Time_ms` | `Comparisons` | `Swaps` | `ns / (N log2 N)` | `Peak Depth` |
|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | 1.000 | 0,062 | 14.868 | 3.247 | 6,205 | 7 |
| `RANDOM` | 10.000 | 0,799 | 187.054 | 40.301 | 6,009 | 9 |
| `RANDOM` | 50.000 | 4,365 | 1.109.875 | 227.143 | 5,593 | 11 |
| `RANDOM` | 100.000 | 9,129 | 2.405.041 | 476.913 | 5,496 | 11 |
| `RANDOM` | 500.000 | 54,254 | 13.407.201 | 2.665.819 | 5,732 | 13 |
| `RANDOM` | 1.000.000 | 100,630 | 29.144.004 | 5.514.198 | 5,049 | 14 |
| `SORTED` | 1.000 | 0,034 | 16.283 | 1.406 | 3,426 | 7 |
| `SORTED` | 10.000 | 0,670 | 191.549 | 14.444 | 5,042 | 9 |
| `SORTED` | 50.000 | 2,152 | 1.168.747 | 72.172 | 2,757 | 10 |
| `SORTED` | 100.000 | 4,318 | 2.317.022 | 143.866 | 2,599 | 11 |
| `SORTED` | 500.000 | 22,885 | 13.515.304 | 719.170 | 2,418 | 12 |
| `SORTED` | 1.000.000 | 47,581 | 28.336.728 | 1.435.930 | 2,387 | 13 |
| `NEARLY_SORTED` | 1.000 | 0,035 | 15.547 | 1.468 | 3,526 | 7 |
| `NEARLY_SORTED` | 10.000 | 0,430 | 191.586 | 14.390 | 3,236 | 9 |
| `NEARLY_SORTED` | 50.000 | 2,417 | 1.152.145 | 71.806 | 3,096 | 10 |
| `NEARLY_SORTED` | 100.000 | 4,487 | 2.352.374 | 143.630 | 2,701 | 11 |
| `NEARLY_SORTED` | 500.000 | 24,149 | 13.495.100 | 718.600 | 2,551 | 13 |
| `NEARLY_SORTED` | 1.000.000 | 49,431 | 28.349.753 | 1.438.296 | 2,480 | 13 |
| `REVERSED` | 1.000 | 0,035 | 15.348 | 1.906 | 3,518 | 7 |
| `REVERSED` | 10.000 | 0,379 | 189.969 | 19.310 | 2,849 | 9 |
| `REVERSED` | 50.000 | 2,150 | 1.149.338 | 96.712 | 2,755 | 10 |
| `REVERSED` | 100.000 | 4,724 | 2.345.348 | 194.056 | 2,844 | 12 |
| `REVERSED` | 500.000 | 23,504 | 13.832.014 | 968.128 | 2,483 | 12 |
| `REVERSED` | 1.000.000 | 48,566 | 29.770.103 | 1.936.720 | 2,437 | 13 |
| `FEW_UNIQUE` | 1.000 | 0,039 | 12.190 | 4.622 | 3,881 | 8 |
| `FEW_UNIQUE` | 10.000 | 0,431 | 171.002 | 61.849 | 3,247 | 11 |
| `FEW_UNIQUE` | 50.000 | 2,225 | 934.852 | 368.833 | 2,850 | 13 |
| `FEW_UNIQUE` | 100.000 | 4,655 | 1.949.584 | 788.613 | 2,803 | 14 |
| `FEW_UNIQUE` | 500.000 | 26,136 | 10.693.101 | 4.539.326 | 2,761 | 17 |
| `FEW_UNIQUE` | 1.000.000 | 51,798 | 23.170.223 | 9.517.620 | 2,599 | 18 |

### 4. `QuickSort_MedianOfThree` (`algorithms.LogLinearSorts.QuickSortMedianOfThree`)

| Phân phối (`DataType`) | Kích thước (`Size`) | `Time_ms` | `Comparisons` | `Swaps` | `ns / (N log2 N)` | `Peak Depth` |
|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | 1.000 | 0,046 | 12.023 | 2.552 | 4,630 | 7 |
| `RANDOM` | 10.000 | 0,656 | 167.857 | 32.465 | 4,938 | 10 |
| `RANDOM` | 50.000 | 4,027 | 911.308 | 194.295 | 5,159 | 11 |
| `RANDOM` | 100.000 | 8,245 | 1.955.088 | 411.263 | 4,964 | 12 |
| `RANDOM` | 500.000 | 48,860 | 11.570.884 | 2.309.912 | 5,162 | 13 |
| `RANDOM` | 1.000.000 | 98,801 | 23.373.199 | 4.915.412 | 4,957 | 15 |
| `SORTED` | 1.000 | 0,011 | 10.438 | 0 | 1,104 | 9 |
| `SORTED` | 10.000 | 0,330 | 135.902 | 0 | 2,486 | 13 |
| `SORTED` | 50.000 | 0,750 | 786.158 | 0 | 0,961 | 15 |
| `SORTED` | 100.000 | 1,476 | 1.672.318 | 0 | 0,889 | 16 |
| `SORTED` | 500.000 | 9,317 | 9.689.278 | 0 | 0,984 | 18 |
| `SORTED` | 1.000.000 | 19,706 | 20.378.558 | 0 | 0,989 | 19 |
| `NEARLY_SORTED` | 1.000 | 0,012 | 10.452 | 48 | 1,198 | 9 |
| `NEARLY_SORTED` | 10.000 | 0,142 | 136.275 | 478 | 1,070 | 12 |
| `NEARLY_SORTED` | 50.000 | 0,815 | 789.329 | 2.362 | 1,044 | 15 |
| `NEARLY_SORTED` | 100.000 | 1,627 | 1.678.862 | 4.754 | 0,979 | 16 |
| `NEARLY_SORTED` | 500.000 | 9,154 | 9.701.781 | 23.892 | 0,967 | 18 |
| `NEARLY_SORTED` | 1.000.000 | 20,192 | 20.403.669 | 47.588 | 1,013 | 19 |
| `REVERSED` | 1.000 | 0,018 | 10.439 | 502 | 1,806 | 9 |
| `REVERSED` | 10.000 | 0,135 | 135.903 | 5.002 | 1,015 | 13 |
| `REVERSED` | 50.000 | 0,746 | 786.159 | 25.002 | 0,955 | 15 |
| `REVERSED` | 100.000 | 1,695 | 1.672.319 | 50.002 | 1,020 | 16 |
| `REVERSED` | 500.000 | 9,556 | 9.689.279 | 250.002 | 1,010 | 18 |
| `REVERSED` | 1.000.000 | 21,816 | 20.378.559 | 500.002 | 1,095 | 19 |
| `FEW_UNIQUE` | 1.000 | 0,030 | 11.155 | 3.002 | 2,978 | 9 |
| `FEW_UNIQUE` | 10.000 | 0,383 | 142.650 | 45.882 | 2,879 | 11 |
| `FEW_UNIQUE` | 50.000 | 2,040 | 833.954 | 286.536 | 2,614 | 14 |
| `FEW_UNIQUE` | 100.000 | 4,330 | 1.781.202 | 621.342 | 2,607 | 14 |
| `FEW_UNIQUE` | 500.000 | 23,561 | 9.934.844 | 3.708.102 | 2,489 | 17 |
| `FEW_UNIQUE` | 1.000.000 | 52,848 | 20.959.399 | 7.903.692 | 2,651 | 18 |

### 5. `MergeSort` (`algorithms.LogLinearSorts.MergeSort`)

| Phân phối (`DataType`) | Kích thước (`Size`) | `Time_ms` | `Comparisons` | `Swaps` *(Ghi đích)* | `ns / (N log2 N)` | `Peak Depth` |
|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | 1.000 | 0,069 | 8.690 | 9.333 | 6,916 | 11 |
| `RANDOM` | 10.000 | 0,875 | 120.545 | 128.209 | 6,582 | 15 |
| `RANDOM` | 50.000 | 5,268 | 718.241 | 757.139 | 6,750 | 17 |
| `RANDOM` | 100.000 | 11,352 | 1.536.132 | 1.613.609 | 6,835 | 18 |
| `RANDOM` | 500.000 | 61,550 | 8.837.289 | 9.172.483 | 6,502 | 20 |
| `RANDOM` | 1.000.000 | 129,973 | 18.674.681 | 19.345.417 | 6,521 | 21 |
| `SORTED` | 1.000 | 0,029 | 5.044 | 5.044 | 2,904 | 11 |
| `SORTED` | 10.000 | 0,539 | 69.008 | 69.008 | 4,054 | 15 |
| `SORTED` | 50.000 | 1,698 | 401.952 | 401.952 | 2,175 | 17 |
| `SORTED` | 100.000 | 3,340 | 853.904 | 853.904 | 2,011 | 18 |
| `SORTED` | 500.000 | 19,033 | 4.783.216 | 4.783.216 | 2,011 | 20 |
| `SORTED` | 1.000.000 | 39,967 | 10.066.432 | 10.066.432 | 2,005 | 21 |
| `NEARLY_SORTED` | 1.000 | 0,028 | 5.067 | 5.090 | 2,763 | 11 |
| `NEARLY_SORTED` | 10.000 | 0,305 | 69.207 | 69.483 | 2,292 | 15 |
| `NEARLY_SORTED` | 50.000 | 1,864 | 402.785 | 404.283 | 2,388 | 17 |
| `NEARLY_SORTED` | 100.000 | 3,549 | 855.489 | 858.577 | 2,137 | 18 |
| `NEARLY_SORTED` | 500.000 | 19,748 | 4.794.625 | 4.806.828 | 2,086 | 20 |
| `NEARLY_SORTED` | 1.000.000 | 41,802 | 10.089.363 | 10.113.516 | 2,097 | 21 |
| `REVERSED` | 1.000 | 0,055 | 4.932 | 9.976 | 5,551 | 11 |
| `REVERSED` | 10.000 | 0,402 | 64.608 | 133.616 | 3,023 | 15 |
| `REVERSED` | 50.000 | 2,223 | 382.512 | 784.464 | 2,849 | 17 |
| `REVERSED` | 100.000 | 4,808 | 815.024 | 1.668.928 | 2,895 | 18 |
| `REVERSED` | 500.000 | 27,533 | 4.692.496 | 9.475.712 | 2,909 | 20 |
| `REVERSED` | 1.000.000 | 60,195 | 9.884.992 | 19.951.424 | 3,020 | 21 |
| `FEW_UNIQUE` | 1.000 | 0,057 | 8.524 | 9.068 | 5,685 | 11 |
| `FEW_UNIQUE` | 10.000 | 0,624 | 117.410 | 123.682 | 4,692 | 15 |
| `FEW_UNIQUE` | 50.000 | 3,490 | 697.158 | 728.723 | 4,472 | 17 |
| `FEW_UNIQUE` | 100.000 | 6,987 | 1.489.453 | 1.552.822 | 4,207 | 18 |
| `FEW_UNIQUE` | 500.000 | 37,105 | 8.542.484 | 8.809.536 | 3,920 | 20 |
| `FEW_UNIQUE` | 1.000.000 | 88,843 | 18.041.058 | 18.575.959 | 4,457 | 21 |

### 6. `HeapSort` (`algorithms.LogLinearSorts.HeapSort`)

| Phân phối (`DataType`) | Kích thước (`Size`) | `Time_ms` | `Comparisons` | `Swaps` | `ns / (N log2 N)` | `Peak Depth` |
|---|---:|---:|---:|---:|---:|---:|
| `RANDOM` | 1.000 | 0,049 | 16.898 | 9.104 | 4,959 | 0 |
| `RANDOM` | 10.000 | 0,726 | 235.462 | 124.196 | 5,462 | 0 |
| `RANDOM` | 50.000 | 4,517 | 1.409.984 | 737.404 | 5,788 | 0 |
| `RANDOM` | 100.000 | 9,483 | 3.019.699 | 1.574.906 | 5,709 | 0 |
| `RANDOM` | 500.000 | 58,565 | 17.398.541 | 9.025.014 | 6,187 | 0 |
| `RANDOM` | 1.000.000 | 127,743 | 36.796.732 | 19.050.153 | 6,409 | 0 |
| `SORTED` | 1.000 | 0,046 | 17.583 | 9.708 | 4,594 | 0 |
| `SORTED` | 10.000 | 0,857 | 244.460 | 131.956 | 6,451 | 0 |
| `SORTED` | 50.000 | 2,852 | 1.455.438 | 773.304 | 3,655 | 0 |
| `SORTED` | 100.000 | 5,998 | 3.112.517 | 1.650.854 | 3,611 | 0 |
| `SORTED` | 500.000 | 31,819 | 17.837.785 | 9.355.700 | 3,361 | 0 |
| `SORTED` | 1.000.000 | 66,103 | 37.692.069 | 19.787.792 | 3,317 | 0 |
| `NEARLY_SORTED` | 1.000 | 0,046 | 17.563 | 9.690 | 4,580 | 0 |
| `NEARLY_SORTED` | 10.000 | 0,570 | 244.475 | 131.570 | 4,288 | 0 |
| `NEARLY_SORTED` | 50.000 | 3,053 | 1.455.814 | 774.206 | 3,911 | 0 |
| `NEARLY_SORTED` | 100.000 | 5,802 | 3.112.647 | 1.650.000 | 3,493 | 0 |
| `NEARLY_SORTED` | 500.000 | 31,546 | 17.840.679 | 9.364.022 | 3,333 | 0 |
| `NEARLY_SORTED` | 1.000.000 | 65,961 | 37.713.576 | 19.765.616 | 3,309 | 0 |
| `REVERSED` | 1.000 | 0,055 | 15.965 | 8.316 | 5,567 | 0 |
| `REVERSED` | 10.000 | 0,543 | 226.682 | 116.696 | 4,089 | 0 |
| `REVERSED` | 50.000 | 3,081 | 1.366.047 | 698.892 | 3,948 | 0 |
| `REVERSED` | 100.000 | 6,113 | 2.926.640 | 1.497.434 | 3,680 | 0 |
| `REVERSED` | 500.000 | 34,564 | 16.977.997 | 8.668.450 | 3,651 | 0 |
| `REVERSED` | 1.000.000 | 68,685 | 36.001.436 | 18.333.408 | 3,446 | 0 |
| `FEW_UNIQUE` | 1.000 | 0,042 | 15.774 | 8.264 | 4,263 | 0 |
| `FEW_UNIQUE` | 10.000 | 0,633 | 218.703 | 113.290 | 4,760 | 0 |
| `FEW_UNIQUE` | 50.000 | 3,279 | 1.305.056 | 672.342 | 4,201 | 0 |
| `FEW_UNIQUE` | 100.000 | 6,298 | 2.791.842 | 1.434.948 | 3,792 | 0 |
| `FEW_UNIQUE` | 500.000 | 32,394 | 16.003.569 | 8.196.535 | 3,422 | 0 |
| `FEW_UNIQUE` | 1.000.000 | 68,202 | 33.797.028 | 17.289.264 | 3,422 | 0 |
