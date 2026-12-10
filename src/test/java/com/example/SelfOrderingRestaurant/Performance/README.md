# Hướng dẫn chạy Performance Test (Maven & Apache JMeter)

## 1. Benchmark đa luồng nội bộ (Spring Boot + H2 + Hikari Pool)
```powershell
mvn test -Dtest=ConcurrencyAndLoadTest
```
Kiểm tra:
- `150` request đồng thời (`30` luồng × `5` vòng) tới `/api/dishes`, `/api/categories`, `/api/inventory/available`, `/api/reservations/tables`, `/graphql`.
- `12` luồng tranh chấp đặt cùng 1 bàn/khung giờ tại `/api/reservations`.

## 2. Chạy kịch bản Apache JMeter 5.6.3 và xuất báo cáo HTML
Khởi động backend (H2 mặc định trên port `8081` hoặc cấu hình port mong muốn), sau đó chạy:
```powershell
Remove-Item -Recurse -Force target\jmeter -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path target\jmeter | Out-Null
D:\jmeter\apache-jmeter-5.6.3\apache-jmeter-5.6.3\bin\jmeter.bat -n `
  -t src\test\java\com\example\SelfOrderingRestaurant\Performance\SelfOrderingLoadTest.jmx `
  "-Jhost=127.0.0.1" "-Jport=8081" "-Jthreads=30" "-Jloops=5" `
  -l target\jmeter\results.jtl `
  -e -o target\jmeter\html-report
```
Mở báo cáo chi tiết (`Throughput`, `Error %`, `p90/p95`) tại `target/jmeter/html-report/index.html`.
