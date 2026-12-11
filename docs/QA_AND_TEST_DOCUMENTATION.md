# Tài liệu Tổng hợp Kiểm thử, Cấu trúc Thư mục Test & Trạng thái Đáp ứng Yêu cầu Đồ án

> Tài liệu này tổng hợp toàn bộ công việc kiểm thử, cấu trúc thư mục Backend & Frontend, bộ 7 báo cáo QA, cấu hình Deploy/CI-CD thực tế trong repository **SelfOrderingRestaurant**, và bảng đối chiếu chi tiết với các yêu cầu chấm điểm của giảng viên.

---

## 1. Cấu trúc thư mục Kiểm thử (Backend & Frontend)

### 1.1. Backend (`src/test/`)
```text
src/test/
├── README.md
└── java/com/example/SelfOrderingRestaurant/
    ├── SelfOrderingRestaurantApplicationTests.java   # Smoke test khởi động Spring Boot Context
    ├── Unit/                                         # Unit Test bổ sung chuyên phủ nhánh (JaCoCo Branch > 90%)
    │   ├── GraphQLExceptionAndVNPayConfigTest.java
    │   └── OrderAndPaymentBranchUnitTest.java
    ├── Service/                                      # Unit Test tầng Service (Mockito + Clock cố định GMT+7)
    │   ├── AttendanceServiceTest.java
    │   ├── AuthAndDishExtraUnitTest.java
    │   ├── AuthServiceUnitTest.java
    │   ├── CatalogAndStaffCoreUnitTest.java
    │   ├── CustomerOpsServiceUnitTest.java
    │   ├── DishServiceUnitTest.java
    │   ├── EmailServiceTest.java
    │   ├── FaceVerificationClientTest.java
    │   ├── InventoryAndReceiptUnitTest.java
    │   ├── JwtTokenServiceTest.java
    │   ├── NotificationAndReservationUnitTest.java
    │   ├── OrderServiceUnitTest.java
    │   ├── PaymentServiceUnitTest.java
    │   ├── ReservationPolicyTest.java
    │   ├── RevenueServiceTest.java
    │   ├── StaffAndTableUnitTest.java
    │   ├── StaffShiftServiceUnitTest.java
    │   ├── StorageAndCleanupServiceUnitTest.java
    │   ├── WebSocketServiceTest.java
    │   └── WorkingHoursCalculatorTest.java
    ├── Controller/                                   # Unit/MockMvc Controller riêng lẻ
    │   ├── AttendanceControllerTest.java
    │   └── NotificationControllerTest.java
    ├── Config/, Exception/, Security/, WebSocket/    # Unit Test cấu hình, xử lý lỗi toàn cục, bảo mật & WS
    │   ├── AdminBootstrapTest.java
    │   ├── ClockConfigTest.java
    │   ├── GlobalExceptionHandlerUnitTest.java
    │   ├── SecurityUnitTest.java
    │   └── NotificationWebSocketHandlerTest.java
    ├── Integration/                                  # Integration Test (@SpringBootTest + H2 + @Transactional, 9 files / 50 tests)
    │   ├── AttendanceApprovalIntegrationTest.java
    │   ├── AuthJwtFlowIntegrationTest.java
    │   ├── CustomerPointsAndHistoryIntegrationTest.java
    │   ├── OrderCancelIntegrationTest.java
    │   ├── PaymentConfirmIntegrationTest.java
    │   ├── ReservationApiIntegrationTest.java
    │   ├── ReservationOrderFlowIntegrationTest.java
    │   ├── StaffShiftScheduleIntegrationTest.java
    │   └── VNPayPaymentUrlIntegrationTest.java
    ├── Api/                                          # API Test (REST & GraphQL với MockMvc) + Postman
    │   ├── AdminApiTest.java
    │   ├── AuthApiTest.java
    │   ├── CustomerAndFeedbackApiTest.java
    │   ├── DishAndCategoryApiTest.java
    │   ├── InventoryAndSupplyApiTest.java
    │   ├── NotificationAttendanceCategoryApiTest.java
    │   ├── OrderAndCaptiveApiTest.java
    │   ├── OrderGraphQLApiTest.java
    │   ├── PaymentAndGraphQLExtraApiTest.java
    │   ├── PaymentAndReceiptApiTest.java
    │   ├── ResidualBranchSweepTest.java
    │   ├── ServiceAndControllerBranchBoostTest.java
    │   ├── StaffShiftAndSalaryApiTest.java
    │   ├── TableUserChatbotQrApiTest.java
    │   └── postman/
    │       ├── SelfOrderingRestaurant.postman_collection.json
    │       └── SelfOrderingRestaurant_Local.postman_environment.json
    ├── Performance/                                  # Tầng Performance Test (Maven Concurrency + Apache JMeter)
    │   ├── ConcurrencyAndLoadTest.java
    │   ├── SelfOrderingLoadTest.jmx
    │   └── README.md
    └── Report/                                       # Bộ 7 tài liệu báo cáo QA (4 Excel + 3 Word)
        ├── 01_General_TestCase_Report.xlsx
        ├── 02_TestCase_Viewpoint.xlsx
        ├── 03_TestCase_Screen.xlsx
        ├── 04_TestCase_API.xlsx
        ├── 05_Frontend_Unit_Test_Report.docx
        ├── 06_Backend_Unit_Test_Report.docx
        └── 07_Frontend_Code_Review_Report.docx
```

### 1.2. Frontend (`frontend/test/`)
```text
frontend/
├── playwright.config.js                              # Cấu hình Playwright + Allure Reporter + Vite webServer (port 4173)
├── package.json                                      # Scripts: test, test:coverage, lint, test:e2e, test:e2e:report, allure:open
└── test/
    ├── unit/                                         # Unit Test tiện ích FE (Vitest + jsdom)
    │   ├── apiError.test.js
    │   ├── config.test.js
    │   ├── inventory.test.js
    │   ├── reservation.test.js
    │   └── voiceOrder.test.js
    ├── services/                                     # Unit Test tầng gọi API/Service FE (9/9 files = 100%)
    │   ├── api.test.js
    │   ├── attendanceAPI.test.js
    │   ├── authService.test.js
    │   ├── customerOrder.test.js
    │   ├── notificationService.test.js
    │   ├── paymentAPI.test.js
    │   ├── paymentService.test.js
    │   ├── paymentStatusPoller.test.js
    │   └── reservationAPI.test.js
    └── e2e/                                          # Automation UI / E2E Test (Playwright + Allure, 30 kịch bản)
        ├── support/mockApi.js                        # Giả lập REST/GraphQL/WebSocket giúp E2E chạy độc lập Backend
        ├── customer-entry.spec.js                    # 4 tests (SR_001, SR_002)
        ├── customer-order-payment.spec.js            # 6 tests (SR_003 - SR_007 + Cart Edge + VNPay)
        ├── customer-reservation-evaluate.spec.js     # 3 tests (SR_008 + Negative + SR_009)
        ├── staff-auth-operations.spec.js             # 4 tests (SR_010 - SR_015 + Admin Login + OrderHistory)
        ├── admin-operations.spec.js                  # 3 tests (SR_016 - SR_020 + RBAC Guard)
        └── admin-extended-operations.spec.js         # 10 tests (lọc bàn, CRUD modal, StaffMgmt, Kitchen, Evaluate, Profile, QR, ManualOrderModal, ReservationManager)
```

---

## 2. Kết quả chạy kiểm thử & Độ phủ thực tế đã xác minh

> Toàn bộ code nghiệp vụ (`src/main/` và `frontend/src/`) **không bị sửa đổi** khi viết test và làm báo cáo.

| Tầng kiểm thử | Lệnh chạy thực tế | Kết quả đã xác minh | Ghi chú |
| :--- | :--- | :--- | :--- |
| **Backend (Unit + Integration + API + Concurrency)** | `mvn clean test` (JDK 21) | **230/230 PASS** (`0 Failures, 0 Errors, 0 Skipped`) | 54 file test (Unit 132 + Integration 51 + API 45 + Concurrency 2), phân tích 134 classes |
| **Độ phủ JaCoCo Backend** | `target/site/jacoco/index.html` & `jacoco.csv` | **Instructions: 93.56%** (`24,729/26,432`)<br>**Lines: 94.32%** (`5,233/5,548`)<br>**Branches: 90.42%** (`1,605/1,775`) | **Cả 3 chỉ số đều vượt ngưỡng `> 90%`** (`127/134` class được phủ) |
| **Frontend Unit Test (Vitest)** | `cd frontend; npm test` | **14/14 files \| 107/107 tests PASS** | Phủ 100% file trong `frontend/src/utils/` (5 files) & `frontend/src/services/` (9 files) |
| **Automation UI / E2E (Playwright)** | `cd frontend; npm run test:e2e:report` | **30/30 tests PASS** (`1.7m`) | Tự khởi động Vite port `4173`, dùng `mockApi.js` nên không cần bật Backend |
| **Allure HTML Report** | `cd frontend; npm run allure:open` | **Đã sinh thành công** tại `frontend/allure-report/` | Hiển thị đầy đủ 30 kịch bản + các bước `allure.step` |
| **Tổng cộng toàn hệ thống (Automated)** | Maven + Vitest + Playwright | **367/367 tests PASS trên 74 file** (`0 Failed, 0 Skipped`) | Kèm **155** request Postman (`Api/postman/`) + **750** mẫu tải JMeter |
| **Performance (JMeter)** | Theo `Performance/README.md` (`30` luồng x `5` vòng) | Đã chạy trước đó: **750 requests**, **0.00% lỗi**, **349.32 req/s**, p95 = `70.45ms` | Lưu ý: `mvn clean` xóa `target/`; cần chạy lại JMeter trước buổi demo nếu muốn mở HTML mới tại `target/jmeter/html-report/index.html` |

---

## 3. Bộ 7 Báo cáo QA trong `src/test/.../Report/`

| STT | Tên file | Nội dung & Số liệu mới nhất |
| :-: | :--- | :--- |
| 1 | `01_General_TestCase_Report.xlsx` | **202 Test Case** BDD trên 9 phân hệ (`194 Đạt`, `0 Không đạt`, `8 Chưa thực thi`; Bug tracking: `7 Mở`, `8 Đã đóng`) + sheet `Tổng quan` + sheet chi tiết **`10_BaoCao_Loi_Chi_Tiet`** (`15` Bug chuẩn Jira, gồm `BUG-008` mới phát hiện ở `paymentStatusPoller.js`). |
| 2 | `02_TestCase_Viewpoint.xlsx` | **1,071 dòng Viewpoint** tách theo từng màn hình `SR_001`–`SR_020` (`Hiển thị` / `Data` / `Input format` / `Validate` / `Action`). |
| 3 | `03_TestCase_Screen.xlsx` | **1,129 Test Case** cấp control cho 20 màn hình đối soát khớp 100% JSX thật (`220 Đạt` tự động, `909 Chưa chạy`; `482 Giao diện`, `334 Chức năng`, `313 Validate`). |
| 4 | `04_TestCase_API.xlsx` | **268 API Test Case** cho 11 nhóm REST/GraphQL (`239 Tự động Đạt`, `29 Thủ công Chưa chạy`). |
| 5 | `05_Frontend_Unit_Test_Report.docx` | Checklist UT Frontend (`14 files / 107 Vitest PASS` + `30/30 Playwright E2E PASS`). |
| 6 | `06_Backend_Unit_Test_Report.docx` | Checklist UT Backend (`230/230 Maven PASS`, JaCoCo `93.56% Inst / 94.32% Line / 90.42% Branch`). |
| 7 | `07_Frontend_Code_Review_Report.docx` | Checklist Review Code Frontend (đối chiếu ESLint). |

---

## 4. Deploy & CI/CD đã có sẵn trong Project

1. **Docker Backend (`Dockerfile`)**:
   - Multi-stage build: stage 1 dùng `maven:3.9.6-eclipse-temurin-21` chạy `mvn clean package -DskipTests`; stage 2 dùng `eclipse-temurin:21-jre`, cài thêm `libgl1` và `libglib2.0-0` phục vụ thư viện OpenCV, mở cổng **`8081`**.
2. **GitHub Actions CI/CD (`.github/workflows/deploy.yml`)**:
   - Kích hoạt khi `push` hoặc `pull_request` vào nhánh `master`.
   - Các bước tự động trên `ubuntu-latest`:
     1. Setup JDK 21 (`temurin`, cache maven) -> chạy `mvn -B clean verify` (chạy toàn bộ test Backend; nếu fail sẽ chặn bước deploy).
     2. Setup Node 20 -> chạy `npm ci --prefix frontend`, `npm run build --prefix frontend`, `npm test --prefix frontend` (chạy Vitest FE).
     3. Chỉ khi push trực tiếp trên `master` và CI pass mới gọi `curl -X POST "${{ secrets.RENDER_DEPLOY_HOOK_URL }}"` để deploy Backend lên **Render**.
3. **Database & Hosting thực tế**:
   - **Backend**: Deploy trên **Render** (profile `supabase` trong `README.md`, kết nối JDBC qua Session pooler tới **PostgreSQL trên Supabase** schema `restaurant`).
   - **Frontend**: Deploy trên **Vercel** (tự động build preview & production check trong Pull Request trên GitHub).

---

## 5. Đối chiếu toàn bộ Yêu cầu của Thầy — Đã giải quyết hay Chưa?

### A. Danh sách 9 hạng mục nộp báo cáo / code test
| Yêu cầu của thầy | Trạng thái | Minh chứng trong repo |
| :--- | :---: | :--- |
| 1. General TestCase Report | **Đã xong** | `Report/01_General_TestCase_Report.xlsx` (202 TC + `10_BaoCao_Loi_Chi_Tiet` 15 Bug) |
| 2. TestCase Viewpoint | **Đã xong** | `Report/02_TestCase_Viewpoint.xlsx` (1,071 viewpoints) |
| 3. TestCase Screen | **Đã xong** | `Report/03_TestCase_Screen.xlsx` (1,129 TC) |
| 4. TestCase API (+ Postman) | **Đã xong** | `Report/04_TestCase_API.xlsx` (268 TC) + `Api/postman/*.json` (**155 requests**, port `8081`) |
| 5. Frontend Unit Test Report | **Đã xong** | `Report/05_Frontend_Unit_Test_Report.docx` + `frontend/test/` (`14/14` files, `107/107` PASS) |
| 6. Backend Unit Test Report | **Đã xong** | `Report/06_Backend_Unit_Test_Report.docx` (`230/230` PASS, >90% coverage) |
| 7. Frontend Code Review Report | **Đã xong** | `Report/07_Frontend_Code_Review_Report.docx` |
| 8. Automation Test Scripts | **Đã xong** | `frontend/test/e2e/*.spec.js` (30 Playwright tests) + `src/test/` (54 Java test files) |
| 9. Allure Automation Test Report | **Đã xong** | `frontend/allure-report/` (`npm run test:e2e:report`) |

### B. Các yêu cầu chấm điểm, GitHub, Bug & Hạ tầng mở rộng
| Yêu cầu mở rộng thầy hỏi khi vấn đáp | Trạng thái | Chi tiết thực tế / Việc bạn cần lưu ý thêm |
| :--- | :---: | :--- |
| Đủ **5 tầng kiểm thử** (Unit, Integration, API, UI/E2E, Performance) chạy tại chỗ | **Đã xong** | Đủ cả 5 tầng: Vitest + JUnit/Mockito + `@SpringBootTest` Integration + MockMvc/Postman + Playwright/Allure + Concurrency/JMeter. |
| **Coverage > 90%** (kể cả Branch Coverage) | **Đã xong** | JaCoCo đạt **93.56% Instructions**, **94.32% Lines**, **90.42% Branches** (`1,605/1,775`). Còn `170` nhánh chưa phủ chủ yếu nằm ở catch lỗi IO hiếm gặp / nhánh phụ trợ trong các class cấu hình/exception ngoài luồng chính. |
| **GitHub CI/CD xanh mới được merge + PR + Owner duyệt** | **Đã xong quy trình PR & CI** | Workflow `.github/workflows/deploy.yml` chạy CI cả BE + FE. PR #6, #8, #9 đã chạy tick xanh và merge; bạn cần đẩy nốt nhánh `feat/test/dung-e2e-28` lên PR. **Lưu ý:** Rule *chỉ Owner mới bấm merge được* nằm trong **GitHub Settings -> Branches -> Branch protection rules** (Owner tài khoản repo bật trên web GitHub). |
| **Quản lý Bug trên Jira + mỗi bug có PR riêng vào dev** | **Cần làm thêm trên Jira** | Sheet `10_BaoCao_Loi_Chi_Tiet` trong `01_General_TestCase_Report.xlsx` đã chuẩn hóa đủ 15 Bug (`BUG-001..008`, `BUG-C01..C06b`) với Severity/Priority, Steps tái hiện, Actual/Expected & dòng code. Bạn chỉ việc copy lên Jira để tạo ticket & đính link vào slide. |
| **Deploy trên EC2 / Performance chạy trên VPS** | **Dùng Render/Vercel/Supabase; EC2/VPS chưa cài** | Hiện hệ thống deploy bằng **Render (Docker) + Vercel + Supabase**, chưa có hạ tầng **AWS EC2**. Kịch bản JMeter (`SelfOrderingLoadTest.jmx`) đã hỗ trợ truyền `-Jhost=<VPS_IP> -Jport=<PORT>` để bắn tải vào VPS/server thật nếu nhóm thuê VPS để demo. |
| **Slide trình bày & Báo cáo PDF 6 mục** (Giới thiệu, RTM, Black/White-box, 5 loại test, Kết quả, Kết luận) | **Cần bạn đóng gói Slide/PDF** | Toàn bộ số liệu, bảng Pass/Fail, Coverage > 90%, bug list, JMeter & Allure đã có đầy đủ trong bộ 7 file Report và tài liệu này để copy sang Slide / xuất PDF nộp. |

---

## 6. Hướng dẫn Chạy Tất cả Test hoặc Chạy Test Bất kỳ (Demo Vấn đáp)

> **Lưu ý môi trường Backend trên máy Windows của bạn:** Project sử dụng Lombok `1.18.30`, nên luôn trỏ `JAVA_HOME` về **JDK 21** trước khi chạy Maven tại thư mục gốc dự án (`SelfOrderingRestaurant/`):
> ```powershell
> $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
> ```

---

### 6.1. Chạy TẤT CẢ Test (Full Test Suite)

1. **Chạy toàn bộ Backend (`230/230` tests: Unit + Integration + API + Performance Concurrency) & xuất JaCoCo HTML:**
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
   mvn clean test
   ```
   - Mở báo cáo độ phủ sau khi chạy xong: `target\site\jacoco\index.html` (`93.56% Inst`, `94.32% Line`, `90.42% Branch`).

2. **Chạy toàn bộ Frontend Unit Test (`14` files / `107` tests Vitest):**
   ```powershell
   cd frontend
   npm test
   ```
   - Chạy kèm báo cáo độ phủ Frontend (`coverage/`):
     ```powershell
     npm run test:coverage
     ```

3. **Chạy toàn bộ Automation UI / E2E (`30/30` kịch bản Playwright) & xuất Allure Report:**
   ```powershell
   cd frontend
   npm run test:e2e:report
   npm run allure:open
   ```
   - Hoặc chạy hiển thị cửa sổ trình duyệt tự bấm từng bước trước mặt thầy:
     ```powershell
     cd frontend
     npx playwright test --headed
     ```

4. **Chạy một mạch toàn bộ Backend + Frontend Unit + E2E tại chỗ (1 chuỗi lệnh):**
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
   mvn test
   cd frontend
   npm test
   npm run test:e2e:report
   ```

---

### 6.2. Chạy Test BẤT KỲ (Khi thầy chỉ định 1 tầng, 1 file hoặc 1 hàm test cụ thể)

#### A. Backend (Java / Maven — đứng tại thư mục gốc)

- **Chạy riêng 1 file Test Class bất kỳ:**
  ```powershell
  mvn test -Dtest=OrderServiceUnitTest
  ```
  *(Ví dụ khác: `-Dtest=PaymentServiceUnitTest`, `-Dtest=AuthApiTest`, `-Dtest=OrderCancelIntegrationTest`, `-Dtest=ConcurrencyAndLoadTest`)*

- **Chạy đúng 1 hàm (test case) duy nhất trong 1 class:**
  ```powershell
  mvn test -Dtest="OrderServiceUnitTest#createOrder_walkInNoShiftOccupiedMergeAndReservationBranches"
  ```
  *(Trong PowerShell nên bọc tên `Class#method` trong dấu ngoặc kép `"..."` để tránh lỗi ký tự `#`)*

- **Chạy riêng từng tầng theo thư mục package:**
  - Chỉ **Unit Test (tầng `Unit/` + `Service/`)**:
    ```powershell
    mvn test -Dtest="com.example.SelfOrderingRestaurant.Unit.*,com.example.SelfOrderingRestaurant.Service.*"
    ```
  - Chỉ **Integration Test (tầng `Integration/`)**:
    ```powershell
    mvn test -Dtest="com.example.SelfOrderingRestaurant.Integration.*"
    ```
  - Chỉ **API Test (tầng `Api/` + `Controller/`)**:
    ```powershell
    mvn test -Dtest="com.example.SelfOrderingRestaurant.Api.*,com.example.SelfOrderingRestaurant.Controller.*"
    ```
  - Chỉ **Performance Concurrency (tầng `Performance/`)**:
    ```powershell
    mvn test -Dtest=ConcurrencyAndLoadTest
    ```

- **Chạy Performance JMeter tải HTTP (xuất HTML Dashboard):**
  *(Cần bật sẵn Backend trên port `8081` trước khi bắn JMeter)*
  ```powershell
  D:\jmeter\apache-jmeter-5.6.3\apache-jmeter-5.6.3\bin\jmeter.bat -n `
    -t src\test\java\com\example\SelfOrderingRestaurant\Performance\SelfOrderingLoadTest.jmx `
    "-Jhost=127.0.0.1" "-Jport=8081" "-Jthreads=30" "-Jloops=5" `
    -l target\jmeter\results.jtl -e -o target\jmeter\html-report
  ```

#### B. Frontend Unit Test (Vitest — đứng trong `frontend/`)

- **Chạy riêng 1 file test bất kỳ:**
  ```powershell
  npx vitest run test/unit/voiceOrder.test.js
  ```
  *(Ví dụ khác: `test/unit/inventory.test.js`, `test/services/paymentService.test.js`, `test/services/authService.test.js`)*

- **Chạy đúng 1 test case theo tên (`-t`):**
  ```powershell
  npx vitest run -t "nhận nhiều món kèm số lượng bằng chữ"
  ```

#### C. Automation UI / E2E (Playwright — đứng trong `frontend/`)

- **Chạy riêng 1 file `.spec.js` (kèm `--headed` để xem trực tiếp trên Chrome):**
  ```powershell
  npx playwright test test/e2e/customer-order-payment.spec.js --headed
  ```
  *(Các file khác: `customer-entry.spec.js`, `customer-reservation-evaluate.spec.js`, `staff-auth-operations.spec.js`, `admin-operations.spec.js`, `admin-extended-operations.spec.js`)*

- **Chạy đúng 1 kịch bản theo từ khóa (`-g`):**
  ```powershell
  npx playwright test -g "SR_007" --headed
  ```

- **Mở giao diện Playwright UI Mode (bấm chọn chạy từng test, xem timeline & DOM snapshot trực quan):**
  ```powershell
  npx playwright test --ui
  ```
