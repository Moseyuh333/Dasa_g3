# 3. Sắp xếp tuyến tính và Quick Sort kết hợp Insertion Sort

## 3.1. Thiết kế và chi phí

Gọi n là số phần tử, R = max − min + 1 là số giá trị nguyên trong miền khóa và K là ngưỡng chuyển thuật toán.

| Thuật toán | Thời gian | Bộ nhớ phụ | Cách xử lý |
|---|---|---|---|
| Counting Sort | O(n + R) | O(R) | Đếm tại chỉ số x − min, sau đó ghi lại theo tần suất. |
| Radix Sort LSD | O(4(n + 256)) | O(n + 256) | Phân phối ổn định qua 4 byte từ thấp đến cao. Đảo bit dấu ở lượt cuối để số âm đứng trước số không âm. |
| Hybrid Quick Sort | Trung bình O(n log n) khi K cố định, xấu nhất O(n²) | O(log n) | Chọn trung vị của phần tử đầu, giữa, cuối. Chỉ đệ quy trên nửa nhỏ hơn và lặp trên nửa còn lại. |

Counting và Radix dùng giá trị khóa để xác định vị trí nên có thể tránh chi phí so sánh từng cặp khóa. Với miền thưa, Counting vẫn phải cấp phát và duyệt cả R ô. Mã tính hiệu bằng long và ném IllegalArgumentException trước khi sửa mảng nếu max − min > 10.000.000. Khi tích hợp, chương trình đo cần ghi nhận trường hợp bị bỏ qua. Radix xử lý được toàn miền int nhưng cần thêm mảng n phần tử.

## 3.2. Phương pháp đo riêng Module 3

Dùng Temurin 23.0.2, biên dịch với --release 17, heap tối đa 512 MiB. Chạy khởi động 3 lượt cho mỗi kiểu dữ liệu ở cỡ 5.000. Với mỗi cặp kiểu dữ liệu và kích thước, lấy một mảng từ `core.DataGenerator` (seed 42), sao chép riêng và đặt lại Metrics trước mỗi lần sắp xếp. Xáo thứ tự chạy 7 cấu hình bằng seed 43. Chỉ đo lời gọi sort bằng System.nanoTime(), sau đó đối chiếu với Arrays.sort. Báo cáo lấy trung bình cộng 5 lượt theo phương pháp của Module 1.

Thử ở 6 kích thước từ 1.000 đến 1.000.000. RANDOM có giá trị từ 0 đến n − 1. SORTED và REVERSED là dãy từ 0 đến n − 1 theo thứ tự tăng và giảm. NEARLY_SORTED đổi chỗ 5% × n cặp liền kề chọn ngẫu nhiên trên dãy tăng. FEW_UNIQUE có 11 giá trị từ 0 đến 10.

Hybrid đếm so sánh khóa và hoán đổi thực, kể cả đổi chỗ liền kề trong Insertion Sort. Với Counting và Radix, Comparisons = 0 theo quy ước, bỏ qua bước tìm min/max. Swaps đếm số lần ghi giá trị vào mảng đích, lần lượt là n và 4n khi n ≥ 2. Không so trực tiếp các số này với số hoán đổi của Hybrid. Arrays.sort() không công bố bộ đếm nên cả hai cột ghi −1. Thời gian của mã tự viết bao gồm chi phí đếm.

## 3.3. Chọn ngưỡng K

Khi đoạn còn tối đa K phần tử, Hybrid dùng Insertion Sort. Tăng K giúp giảm số lần chọn chốt và phân hoạch, nhưng Insertion Sort có thể phải đổi chỗ nhiều hơn nếu đoạn có nhiều cặp nghịch thế.

**Thời gian trung bình tính bằng ms tại n = 1.000.000**

| Dữ liệu | K=8 | K=16 | K=32 | K=64 | Arrays.sort | Counting | Radix |
|---|---:|---:|---:|---:|---:|---:|---:|
| RANDOM | 69,095 | 67,146 | 65,564 | 63,989 | 61,469 | 8,264 | 8,638 |
| SORTED | 21,904 | 23,080 | 23,585 | 21,401 | 0,502 | 5,532 | 21,762 |
| NEARLY_SORTED | 26,771 | 27,077 | 26,597 | 24,933 | 13,030 | 5,378 | 23,635 |
| REVERSED | 27,430 | 31,625 | 28,892 | 18,853 | 1,993 | 5,712 | 25,067 |
| FEW_UNIQUE | 57,959 | 55,054 | 52,986 | 54,458 | 20,835 | 2,130 | 9,457 |

[INSERT_CHART_M3_HYBRID_K]

K = 64 nhanh nhất trong bốn biến thể Hybrid ở 27/30 tổ hợp. K = 32 dẫn đầu ở RANDOM cỡ 1.000 và FEW_UNIQUE cỡ 1.000.000. K = 8 dẫn đầu ở FEW_UNIQUE cỡ 1.000. Chọn K = 64 trong phạm vi đã thử. Vì đây là ngưỡng lớn nhất đã đo, chưa thể kết luận tăng K thêm sẽ làm thuật toán chậm đi.

### Kiểm tra lựa chọn K bằng trung vị

BenchmarkRunner của nhóm dùng trung vị thời gian, còn bảng trên dùng trung bình cộng. Để kiểm tra ảnh hưởng của cách tổng hợp, nhóm lại 1.050 dòng trong [results_m3.csv](results_m3.csv) theo thuật toán, kiểu dữ liệu và kích thước. Với mỗi tổ hợp, lấy giá trị thứ ba sau khi sắp tăng 5 thời gian. Sau đó so sánh riêng 4 ngưỡng Hybrid trên từng cặp kiểu dữ liệu và kích thước.

| Cách tính thời gian | K=8 thắng | K=16 thắng | K=32 thắng | K=64 thắng |
|---|---:|---:|---:|---:|
| Trung bình cộng | 1 | 0 | 2 | 27 |
| Trung vị | 3 | 0 | 3 | 24 |

Ba trường hợp đổi ngưỡng dẫn đầu từ K = 64 là NEARLY_SORTED cỡ 50.000 (K = 8), RANDOM cỡ 100.000 (K = 32) và SORTED cỡ 1.000.000 (K = 8). K = 64 vẫn thắng nhiều nhất theo cả hai cách tính. Đây là hai cách tổng hợp cùng dữ liệu Module 3. Khi so với kết quả chạy chung, cần lưu ý khác biệt về máy, JVM và thứ tự chạy.

## 3.4. Đối chiếu kết quả

[INSERT_CHART_M3_LINEAR_VS_LOG]

Ở một triệu số ngẫu nhiên, Hybrid K = 64 chậm hơn Arrays.sort khoảng 4,1%. Counting và Radix đều hoàn thành trong dưới 9 ms vì miền khóa của Counting không lớn hơn n và Radix luôn xử lý bốn byte. Với FEW_UNIQUE, Counting chỉ cần 11 ô đếm và đạt 2,130 ms. Trên SORTED, Hybrid vẫn phân hoạch nhiều lần và Radix vẫn chạy đủ bốn lượt, trong khi Arrays.sort chỉ mất 0,502 ms.

Mỗi tổ hợp chỉ dùng một mẫu đầu vào và năm lần đo trên cùng JVM. Kết quả có thể dao động theo tải máy. Khi tổng hợp số liệu của các thành viên, cần đo trên cùng máy và cùng JDK.

## Tái lập và tích hợp

Chạy từ thư mục gốc của repo với JDK 17 trở lên. Bỏ đối số CSV để chỉ chạy kiểm thử.

```powershell
javac --release 17 -encoding UTF-8 -d out src/core/*.java src/algorithms/*.java test/TestM3.java
java -Xmx512m -cp out algorithms.TestM3 out/results_m3.csv
```

- [CSV gốc gồm 1.050 lượt đo](results_m3.csv). Khi vẽ biểu đồ, nhóm theo Algorithm, DataType, Size và lấy trung bình Time_ms.
- Trong BenchmarkRunner, duyệt `LinearAndHybrid.variants()` để nhận đủ 7 cấu hình. Đặt lại Metrics trước mỗi lượt và tính timeMs bên ngoài sort.
- Khai báo AI cho báo cáo nhóm. OpenAI Codex hỗ trợ viết mã Module 3, tạo kiểm thử, chạy thực nghiệm và soạn phân tích từ CSV. Yêu cầu lấy từ đề tài 4 và phân công Module 3 của nhóm.
