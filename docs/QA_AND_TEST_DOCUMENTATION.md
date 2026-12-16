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
    │   ├── StaffPasswordServiceTest.java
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
    ├── Integration/                                  # Integration Test (@SpringBootTest + H2 + @Transactional, 10 files / 57 tests)
    │   ├── AttendanceApprovalIntegrationTest.java
    │   ├── AuthJwtFlowIntegrationTest.java
    │   ├── CustomerPointsAndHistoryIntegrationTest.java
    │   ├── OrderCancelIntegrationTest.java
    │   ├── OrderHistoryApiIntegrationTest.java
    │   ├── PaymentConfirmIntegrationTest.java
    │   ├── ReservationApiIntegrationTest.java
    │   ├── ReservationOrderFlowIntegrationTest.java
    │   ├── StaffShiftScheduleIntegrationTest.java
    │   └── VNPayPaymentUrlIntegrationTest.java
    ├── Api/                                          # API Test (REST & GraphQL với MockMvc, 15 files) + Postman (158 requests)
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
    │   ├── StaffAccountAndNewWorkflowsTest.java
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
    ├── unit/                                         # Unit Test tiện ích FE (Vitest + jsdom, 6 files)
    │   ├── apiError.test.js
    │   ├── config.test.js
    │   ├── inventory.test.js
    │   ├── qrTableParser.test.js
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
    └── e2e/                                          # Automation UI / E2E Test (Playwright + Allure, 11 specs / 44 kịch bản)
        ├── support/mockApi.js                        # Giả lập REST/GraphQL/WebSocket giúp E2E chạy độc lập Backend
        ├── customer-entry.spec.js                    # 3 tests (SR_001, SR_002)
        ├── customer-order-payment.spec.js            # 6 tests (SR_003 - SR_007 + Cart Edge + VNPay)
        ├── customer-reservation-evaluate.spec.js     # 3 tests (SR_008 + Negative + SR_009)
        ├── menu-order-history.spec.js                # 4 tests (Trạng thái bán AVAILABLE/UNAVAILABLE & OrderHistory dùng chung)
        ├── staff-auth-operations.spec.js             # 5 tests (SR_010 - SR_015 + KitchenDishBoard + OrderHistory)
        ├── table-cash-checkout.spec.js               # 4 tests (Thanh toán tiền mặt theo bàn Staff & Admin - CAT-95)
        ├── table-configuration.spec.js               # 1 test  (Sắp bàn, sửa sức chứa, xóa bàn có xác nhận & ngày dd/mm/yyyy)
        ├── staff-management-regression.spec.js       # 2 tests (Thêm NV multipart, sửa hồ sơ, chấm công/lương & OTP mật khẩu)
        ├── stats-feedback.spec.js                    # 3 tests (Thống kê lương/giờ làm tháng & Đánh giá thử lại khi lỗi)
        ├── admin-operations.spec.js                  # 3 tests (SR_016 - SR_020 + RBAC Guard)
        └── admin-extended-operations.spec.js         # 10 tests (CRUD modal, KitchenDishBoard, OrderHistory, ManualOrderModal, ReservationManager)
```

---

## 2. Kết quả chạy kiểm thử & Độ phủ thực tế đã xác minh

> Toàn bộ code nghiệp vụ (`src/main/` và `frontend/src/`) **không bị sửa đổi** khi viết test và làm báo cáo.

| Tầng kiểm thử | Lệnh chạy thực tế | Kết quả đã xác minh | Ghi chú |
| :--- | :--- | :--- | :--- |
| **Backend (Unit + Integration + API + Concurrency)** | `mvn clean test` (JDK 21) | **245/245 PASS** (`0 Failures, 0 Errors, 0 Skipped`) | 57 file test (Unit 135 + Integration 58 + API 50 + Concurrency 2), phân tích 142 classes |
| **Độ phủ JaCoCo Backend** | `target/site/jacoco/index.html` & `jacoco.csv` | **Instructions: 93.70%** (`25,582/27,303`)<br>**Lines: 94.46%** (`5,376/5,691`)<br>**Branches: 90.49%** (`1,751/1,935`)<br>**Methods: 90.33%** (`813/900`) | **Cả 4 chỉ số đều vượt ngưỡng `> 90%`** (`StaffAccountController` 100%, `StaffPasswordService` 100%, `OrderService` Branch 96.0%, `PaymentService` Branch 93.8%) |
| **Frontend Unit Test (Vitest)** | `cd frontend; npm test` | **15/15 files \| 112/112 tests PASS** | Phủ 100% file trong `frontend/src/utils/` (6 files, gồm `qrTableParser.js`) & `frontend/src/services/` (9 files) |
| **Automation UI / E2E (Playwright)** | `cd frontend; npm run test:e2e:report` | **44/44 tests PASS** (`11` spec files, `2.0m`) | Tự khởi động Vite port `4173`, phủ đủ `KitchenDishBoard`, `shared/TableManagement`, `shared/OrderHistory`, thanh toán tiền mặt & OTP nhân sự |
| **Allure HTML Report** | `cd frontend; npm run allure:open` | **Đã sinh thành công** tại `frontend/allure-report/` | Hiển thị đầy đủ 44 kịch bản + các bước `allure.step` |
| **Kiểm tra tĩnh Frontend (ESLint)** | `cd frontend; npx eslint src` | **59 vấn đề** (`37 errors, 22 warnings`) | Đã giảm **71%** so với 204 ban đầu (CAT-84 / BUG-002 đang xử lý); các màn hình mới refactor sạch lỗi |
| **Tổng cộng toàn hệ thống (Automated)** | Maven + Vitest + Playwright | **401/401 tests PASS trên 83 file** (`0 Failed, 0 Skipped`) | Kèm **158** request Postman (`Api/postman/`) + **750** mẫu tải JMeter |
| **Performance (JMeter)** | Theo `Performance/README.md` (`30` luồng x `5` vòng) | Đã chạy trước đó: **750 requests**, **0.00% lỗi**, **349.32 req/s**, p95 = `70.45ms` | Lưu ý: `mvn clean` xóa `target/`; cần chạy lại JMeter trước buổi demo nếu muốn mở HTML mới tại `target/jmeter/html-report/index.html` |

---

## 3. Bộ 7 Báo cáo QA trong `src/test/.../Report/` & Vai trò của từng báo cáo

### 3.1. Bảng tổng hợp số liệu mới nhất (2026-12-15)
| STT | Tên file | Vai trò cốt lõi | Nội dung & Số liệu mới nhất |
| :-: | :--- | :--- | :--- |
| 1 | `01_General_TestCase_Report.xlsx` | **Báo cáo tổng hợp toàn dự án (5 tầng kiểm thử + Bug Report đồng bộ Jira)** | **200 Test Case** BDD đầy đủ trên 9 phân hệ (`192 Đạt`, `0 Không đạt`, `8 Chưa thực thi`; đạt `96.0%`) + sheet `Tổng quan` + sheet **`10_BaoCao_Loi_Chi_Tiet`** (**18 Bug** đồng bộ Jira `CAT-83..CAT-95`: `7 Đang mở`, `2 Đang xử lý`, `9 Đã đóng`). |
| 2 | `02_TestCase_Viewpoint.xlsx` | **Khung phân tích điểm kiểm thử UI (đầy đủ góc nhìn, không phình thừa)** | **851 dòng Viewpoint** cho 20 màn hình `SR_001`–`SR_020` (`Hiển thị` / `Data` / `Input format` / `Validate` / `Action`), bám sát 100% control và nghiệp vụ mới (`BarcodeDetector` QR, `KitchenDishBoard`, `shared/TableManagement`, `shared/OrderHistory`, `MenuManagement` 07h–23h, `StaffManagement` OTP). |
| 3 | `03_TestCase_Screen.xlsx` | **Kịch bản kiểm thử chi tiết từng màn hình & control giao diện** | **871 Test Case** chi tiết cấp control cho 20 màn hình (`268 Đạt / Tự động`, `603 Chưa chạy / Thủ công`; `350 Giao diện`, `284 Chức năng`, `237 Kiểm tra dữ liệu`). |
| 4 | `04_TestCase_API.xlsx` | **Kịch bản kiểm thử tầng API (REST & GraphQL: Input, Status, Response, DB)** | **268 API Test Case** cho 11 nhóm REST/GraphQL (`240 Tự động Đạt` = `89.6%`, `28 Thủ công Chưa chạy`; bao phủ đủ `POST /payment/tables/{n}/cash`, `DELETE /admin/tables/{n}`, `StaffAccountController` OTP/attendance & nghiệp vụ món `07:00–23:00`). |
| 5 | `05_Frontend_Unit_Test_Report.docx` | **Checklist nghiệm thu chất lượng Unit Test & E2E tầng Frontend** | Checklist UT Frontend (`41` dòng kiểm tra; đối chiếu `15 files / 112 Vitest PASS` + `44/44 Playwright E2E PASS`). |
| 6 | `06_Backend_Unit_Test_Report.docx` | **Checklist nghiệm thu chất lượng Unit Test & Độ phủ tầng Backend** | Checklist UT Backend (`26` dòng kiểm tra; đối chiếu `245/245 Maven PASS`, JaCoCo `93.70% Inst / 94.46% Line / 90.49% Branch / 90.33% Method`). |
| 7 | `07_Frontend_Code_Review_Report.docx` | **Checklist đánh giá chất lượng mã nguồn tĩnh (Static Code Review) Frontend** | Checklist Review Code Frontend (`24` dòng kiểm tra; ESLint giảm còn `59` vấn đề và mục `#13` trùng lặp code đã chuyển **`Có ✔`** sau khi hợp nhất Staff/Admin). |

### 3.2. Giải thích chi tiết vai trò & mối liên hệ giữa 7 báo cáo (Để trình bày khi vấn đáp)

Bộ 7 báo cáo tuân theo quy trình kiểm thử phần mềm chuẩn công nghiệp, **mỗi file phục vụ một giai đoạn/tầng khác nhau, bổ trợ chứ không trùng lặp**:

```text
[Phân tích UI]  02_TestCase_Viewpoint.xlsx  ──►  [Chi tiết từng màn] 03_TestCase_Screen.xlsx
                                                       │
[Tầng Backend]  04_TestCase_API.xlsx ──────────────────┼──► [Tổng hợp 5 tầng + Bug Jira] 01_General_TestCase_Report.xlsx
                                                       │
[Nghiệm thu UT & Code] 05_FE_UT.docx + 06_BE_UT.docx + 07_FE_Code_Review.docx
```

1. **`01_General_TestCase_Report.xlsx` (Báo cáo Kiểm thử Tổng quát & Quản lý Bug):**
   - **Vai trò:** Là *bức tranh toàn cảnh (Master Report)* gom kết quả của **đủ cả 5 tầng kiểm thử** (Unit, Integration, API, UI/E2E, Performance) chia theo 9 User Story / phân hệ nghiệp vụ (`01_XacThuc_BaoMat` → `09_HieuNang_Performance`) theo cấu trúc BDD (*Given / When / Then*).
   - **Điểm nổi bật:** Có sheet `Tổng quan` tự động thống kê tỷ lệ `Đạt / Không đạt / Chưa thực thi` + số lượng Bug `Mở / Đã đóng`, và sheet **`10_BaoCao_Loi_Chi_Tiet`** trình bày chuẩn Jira (Mã Bug, Mức độ nghiêm trọng, Ưu tiên, Các bước tái hiện, Kết quả thực tế/mong đợi, Vị trí dòng code).
   - **Khi nào mở demo:** Mở đầu tiên khi thầy hỏi *"Tổng quan hệ thống test được bao nhiêu case, tỷ lệ pass bao nhiêu, tìm được những bug nào?"*.

2. **`02_TestCase_Viewpoint.xlsx` (Bảng Quan điểm Kiểm thử — Test Viewpoint):**
   - **Vai trò:** Là bước **thiết kế tư duy kiểm thử hộp đen (Black-box Design)** cho 20 màn hình (`SR_001`–`SR_020`) trước khi viết kịch bản chi tiết. File chia từng màn hình theo phân cấp `Mục lớn → Mục trung (tên control: Textbox, Button, Selectbox, Modal...) → Mục nhỏ (Hiển thị / Data / Input format / Validate / Action)`.
   - **Tại sao cần:** Giúp kiểm chứng tính **đầy đủ (Completeness)** — đảm bảo không bỏ sót trường nhập liệu, nút bấm hay trường hợp biên (rỗng, sai định dạng, vượt `maxlength`, danh sách trống) trên bất kỳ màn hình nào.

3. **`03_TestCase_Screen.xlsx` (Kịch bản Kiểm thử Màn hình chi tiết):**
   - **Vai trò:** Chuyển hóa từng dòng trong `02_TestCase_Viewpoint.xlsx` thành **Test Case thực thi cụ thể** có đầy đủ `Pre-Conditions`, `Steps`, `Expected Result`, `Loại (UI / Function / Validate)`, `Trạng thái trên Chrome (Đạt / Chưa chạy)` và `Cách chạy (Tự động / Thủ công)`.
   - **Mối liên hệ:** Những case gắn **`Tự động / Đạt`** (`268` cases) được ánh xạ trực tiếp từ **44 kịch bản Playwright E2E** trên 11 spec trong `frontend/test/e2e/`; các case còn lại là kịch bản kiểm thử thủ công chi tiết trên trình duyệt (định dạng, biên, empty state, chuỗi dài 255 ký tự, double-click...).

4. **`04_TestCase_API.xlsx` (Kịch bản Kiểm thử API — REST & GraphQL):**
   - **Vai trò:** Kiểm thử độc lập tầng giao tiếp Backend (không phụ thuộc giao diện React) cho **11 nhóm API** (`API001_XacThuc` → `API011_QuanTri`), đặc tả rõ `HTTP Method / Endpoint`, `Query Params`, `Request Body`, `Expected Status Code (200/201/204/400/401/403/404/409/500/501)`, `Expected Response Body` và `Thay đổi DB kỳ vọng`.
   - **Mối liên hệ:** Tương ứng với **17 file Java API/Controller Test (`MockMvc`)** và bộ **Postman Collection 158 requests** trong `src/test/.../Api/postman/`.

5. **`05_Frontend_Unit_Test_Report.docx` (Báo cáo Checklist Unit Test Frontend):**
   - **Vai trò:** Bảng tự rà soát chất lượng theo chuẩn QA (`Có / Không / N/A`) cho toàn bộ Unit Test và UI Test phía Frontend (`frontend/test/`): kiểm tra tính độc lập của test, cách mock API/timer/DOM (`Vitest + jsdom`), độ phủ `100%` file trong `utils/` và `services/` (`15 files / 112 tests PASS`) và tự động hóa `44/44` kịch bản Playwright + Allure.

6. **`06_Backend_Unit_Test_Report.docx` (Báo cáo Checklist Unit Test Backend):**
   - **Vai trò:** Bảng nghiệm thu chất lượng Unit Test Backend (`JUnit 5 + Mockito + JaCoCo`): xác nhận môi trường build (JDK 21), tách biệt dữ liệu H2 với DB thật, kiểm tra biên/ngoại lệ/luồng nhánh (`245/245 PASS`) và xác nhận **cả 4 chỉ số JaCoCo vượt ngưỡng `> 90%`** (`93.70% Inst`, `94.46% Line`, `90.49% Branch`, `90.33% Method`).

7. **`07_Frontend_Code_Review_Report.docx` (Báo cáo Checklist Review Code Frontend):**
   - **Vai trò:** Đánh giá chất lượng mã nguồn **tĩnh (Static Analysis & Code Convention)** của `frontend/src/` — kiểm tra quy tắc đặt tên, cấu trúc component React, vòng đời Hooks (`useEffect` dependencies), biến thừa chưa dùng (`no-unused-vars`), tái sử dụng code (đã hợp nhất `shared/TableManagement`, `shared/OrderHistory`, `KitchenDishBoard`) và bảo mật phía client, đối chiếu trung thực với `npx eslint src` (`59` vấn đề — `CAT-84 / BUG-002`).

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
| 1. General TestCase Report | **Đã xong** | `Report/01_General_TestCase_Report.xlsx` (200 TC + `10_BaoCao_Loi_Chi_Tiet` 18 Bug đồng bộ Jira `CAT`) |
| 2. TestCase Viewpoint | **Đã xong** | `Report/02_TestCase_Viewpoint.xlsx` (851 viewpoints đầy đủ góc nhìn theo nghiệp vụ mới) |
| 3. TestCase Screen | **Đã xong** | `Report/03_TestCase_Screen.xlsx` (871 TC chi tiết cấp control, 268 Tự động Đạt) |
| 4. TestCase API (+ Postman) | **Đã xong** | `Report/04_TestCase_API.xlsx` (268 TC) + `Api/postman/*.json` (**158 requests**, port `8081`) |
| 5. Frontend Unit Test Report | **Đã xong** | `Report/05_Frontend_Unit_Test_Report.docx` + `frontend/test/` (`15/15` files, `112/112` PASS) |
| 6. Backend Unit Test Report | **Đã xong** | `Report/06_Backend_Unit_Test_Report.docx` (`245/245` PASS, >90% cả 4 chỉ số JaCoCo) |
| 7. Frontend Code Review Report | **Đã xong** | `Report/07_Frontend_Code_Review_Report.docx` (ESLint giảm còn 59; đã xử lý trùng lặp code) |
| 8. Automation Test Scripts | **Đã xong** | `frontend/test/e2e/*.spec.js` (44 Playwright tests / 11 specs) + `src/test/` (57 Java test files) |
| 9. Allure Automation Test Report | **Đã xong** | `frontend/allure-report/` (`npm run test:e2e:report`) |

### B. Các yêu cầu chấm điểm, GitHub, Bug & Hạ tầng mở rộng
| Yêu cầu mở rộng thầy hỏi khi vấn đáp | Trạng thái | Chi tiết thực tế / Việc bạn cần lưu ý thêm |
| :--- | :---: | :--- |
| Đủ **5 tầng kiểm thử** (Unit, Integration, API, UI/E2E, Performance) chạy tại chỗ | **Đã xong** | Đủ cả 5 tầng: Vitest + JUnit/Mockito + `@SpringBootTest` Integration + MockMvc/Postman + Playwright/Allure + Concurrency/JMeter. |
| **Coverage > 90%** (kể cả Branch Coverage) | **Đã xong** | JaCoCo đạt **93.70% Instructions**, **94.46% Lines**, **90.49% Branches** (`1,751/1,935`), **90.33% Methods** trên `142` classes. |
| **GitHub CI/CD xanh mới được merge + PR + Owner duyệt** | **Đã xong quy trình PR & CI** | Workflow `.github/workflows/deploy.yml` chạy CI cả BE + FE. Các PR `#6`–`#16` đều đi qua PR + CI xanh vào `master`. |
| **Quản lý Bug trên Jira + mỗi bug có PR riêng vào dev** | **Đã đồng bộ Jira `CAT`** | Toàn bộ Bug & Story đã tạo và theo dõi trên Jira dự án `CAT` (`CAT-80..CAT-97`), đồng bộ 1:1 với sheet `10_BaoCao_Loi_Chi_Tiet` (18 Bug: `7 Đang mở`, `2 Đang xử lý`, `9 Đã đóng`). |
| **Deploy trên EC2 / Performance chạy trên VPS** | **Dùng Render/Vercel/Supabase; EC2/VPS chưa cài** | Hiện hệ thống deploy bằng **Render (Docker) + Vercel + Supabase**, chưa có hạ tầng **AWS EC2**. Kịch bản JMeter (`SelfOrderingLoadTest.jmx`) đã hỗ trợ truyền `-Jhost=<VPS_IP> -Jport=<PORT>` để bắn tải vào VPS/server thật nếu nhóm thuê VPS để demo. |
| **Slide trình bày & Báo cáo PDF 6 mục** (Giới thiệu, RTM, Black/White-box, 5 loại test, Kết quả, Kết luận) | **Cần bạn đóng gói Slide/PDF** | Toàn bộ số liệu, bảng Pass/Fail, Coverage > 90%, bug list, JMeter & Allure đã có đầy đủ trong bộ 7 file Report và tài liệu này để copy sang Slide / xuất PDF nộp. |

---

## 6. Hướng dẫn Chạy Toàn Dự án trong Terminal của VS Code (Test Manual & Demo)

> **Thao tác mở Terminal trong VS Code:** Nhấn **``Ctrl + ` ``** *(hoặc menu `Terminal → New Terminal`)*. Terminal mặc định của VS Code trên Windows là **PowerShell** và mở sẵn tại thư mục gốc `SelfOrderingRestaurant\`. Khi cần chạy song song nhiều dịch vụ (Backend + Frontend + FaceRecognition), bấm biểu tượng **`+`** ở góc trên bên phải khung Terminal để mở thêm tab terminal mới. Để dừng bất kỳ server nào đang chạy, nhấn **`Ctrl + C`** trong tab terminal đó.

---

### 6.1. Cách 1 (Nhanh nhất): Chạy Frontend Local, nối thẳng Backend Render/Supabase
Phù hợp để test manual giao diện ngay với **dữ liệu thật đã có sẵn** (bàn, món ăn, tài khoản trên Supabase) mà không cần bật Backend ở máy:

1. Kiểm tra file `frontend/.env.local` có dòng:
   ```env
   VITE_API_BASE_URL=https://selforderingrestaurant-635x.onrender.com
   ```
2. Mở **1 tab Terminal VS Code** tại thư mục gốc và chạy:
   ```powershell
   cd frontend
   npm run dev
   ```
3. Mở trình duyệt tại **`http://localhost:5173`**.
   *(Lưu ý: Nếu server Render free tier đang ở trạng thái ngủ, request đầu tiên có thể đợi khoảng 30–60 giây để khởi động lại).*

---

### 6.2. Cách 2 (Full Local): Chạy cả Backend H2 (`8081`) + Frontend (`5173`) + FaceRecognition (`5000`)
Phù hợp khi bạn muốn **test phá dữ liệu thoải mái trên máy**, xem log Backend trực tiếp, hoặc chạy **Postman (`158` requests) / JMeter** vào `http://localhost:8081`:

#### Terminal 1 — Chạy Backend Spring Boot (cổng `8081`, DB H2 in-memory)
Đứng tại thư mục gốc `SelfOrderingRestaurant\`:
```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
$env:BOOTSTRAP_ADMIN_USERNAME = 'admin'
$env:BOOTSTRAP_ADMIN_PASSWORD = 'Admin12345'
$env:BOOTSTRAP_ADMIN_EMAIL = 'admin@restaurant.com'
mvn spring-boot:run
```
- Khi thấy log `Started SelfOrderingRestaurantApplication` là Backend đã chạy tại **`http://localhost:8081`**.
- **H2 Database Console** (soi bảng dữ liệu trực tiếp): mở **`http://localhost:8081/h2-console`** (`JDBC URL`: `jdbc:h2:mem:testdb`, `User Name`: `sa`, `Password`: để trống).
- Tài khoản Admin đầu tiên tự khởi tạo qua `AdminBootstrap`: **`admin`** / **`Admin12345`** *(H2 mới tinh chưa có món/bàn sẵn — đăng nhập Admin để tạo dữ liệu mẫu hoặc chạy Postman)*.

#### Terminal 2 — Đổi cấu hình về Local & chạy Frontend Vite (cổng `5173`)
1. Sửa file `frontend/.env.local` thành:
   ```env
   VITE_API_BASE_URL=http://localhost:8081
   ```
2. Bấm **`+`** mở Terminal 2 trong VS Code và chạy:
   ```powershell
   cd frontend
   npm run dev
   ```
3. Mở trình duyệt tại **`http://localhost:5173`**. *(Sau khi test local xong, nhớ đổi `frontend/.env.local` lại URL Render nếu muốn nối về server thật).*

#### Terminal 3 *(Tùy chọn)* — Chạy Python FaceRecognition (cổng `5000`)
Chỉ cần bật nếu muốn test **chấm công quét khuôn mặt thật** ở local (nếu không bật vẫn test được **Chấm công thủ công** bình thường):
```powershell
cd FaceRecognition
python face_recognition.py
```

---

### 6.3. Danh sách URL nhanh để bấm Test Manual theo vai trò
| Vai trò | Đường dẫn (URL) | Chức năng kiểm tra |
| :--- | :--- | :--- |
| **Khách hàng** | `http://localhost:5173/` (`/captive-portal`) | Chọn bàn nhanh / nhập số bàn (`SR_001`) |
| **Khách hàng** | `http://localhost:5173/table/1` | Trang chủ bàn 1, gọi nhân viên, món đặc biệt (`SR_002`) |
| **Khách hàng** | `http://localhost:5173/menu_cus`, `/order_cus`, `/payment_cus` | Thực đơn, giọng nói, giỏ hàng, thanh toán Tiền mặt/VNPay (`SR_003`–`SR_007`) |
| **Khách hàng** | `http://localhost:5173/reservation`, `/evaluate_cus` | Đặt bàn trước, đánh giá 1–5 sao (`SR_008`–`SR_009`) |
| **Nhân viên** | `http://localhost:5173/login`, `/attendance` | Đăng nhập & chấm công khuôn mặt/thủ công (`SR_010`–`SR_011`) |
| **Nhân viên** | `http://localhost:5173/table-management_staff`, `/dish-management_staff`, `/notification-management`, `/staff-information_staff` | Sơ đồ bàn NV, Bếp, Thông báo, Hồ sơ & đăng ký ca (`SR_012`–`SR_015`) |
| **Quản trị (Admin)** | `http://localhost:5173/table-management_admin`, `/menu-management_admin`, `/inventory-management_admin`, `/shift-schedule_admin`, `/revenue-management_admin`, `/user-management_admin`, `/staff-management_admin`, `/evaluate_admin`, `/create-table/1` | Toàn bộ phân hệ quản trị, đặt món thủ công, duyệt lịch hẹn, QR, xuất PDF/Excel (`SR_016`–`SR_020`) |

> **Lưu ý nghiệp vụ khi test local:** Trước khi khách đặt món hoặc gọi nhân viên, cần có ít nhất 1 tài khoản `STAFF` đã **chấm công vào ca (`CHECK_IN`)**; nếu chưa có ai trực ca, Backend sẽ trả mã `409 NO_STAFF_ON_SHIFT` (đúng thiết kế).

---

## 7. Hướng dẫn Chạy Tất cả Test hoặc Chạy Test Bất kỳ trong Terminal VS Code (Demo Vấn đáp)

> **Lưu ý vị trí thư mục & môi trường trong Terminal VS Code:**
> - Các lệnh **Maven / Java / JMeter** chạy tại thư mục gốc **`SelfOrderingRestaurant\`** (luôn đặt `$env:JAVA_HOME` về JDK 21 trước trong mỗi tab terminal mới).
> - Các lệnh **Vitest / Playwright / Allure / ESLint** chạy trong thư mục **`SelfOrderingRestaurant\frontend\`** (dùng `cd frontend` để vào, và `cd ..` để quay lại thư mục gốc).
> ```powershell
> $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
> ```

---

### 7.1. Chạy TẤT CẢ Test (Full Test Suite)

1. **Chạy toàn bộ Backend (`245/245` tests: Unit + Integration + API + Performance Concurrency) & xuất JaCoCo HTML** *(tại thư mục gốc)*:
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
   mvn clean test
   ```
   - Mở báo cáo độ phủ ngay từ Terminal VS Code sau khi chạy xong:
     ```powershell
     start target\site\jacoco\index.html
     ```
     *(Kết quả: `93.70% Instructions`, `94.46% Lines`, `90.49% Branches`, `90.33% Methods`).*

2. **Chạy toàn bộ Frontend Unit Test (`15` files / `112` tests Vitest)** *(trong `frontend\`)*:
   ```powershell
   cd frontend
   npm test
   ```
   - Chạy kèm báo cáo độ phủ Frontend (`frontend\coverage\index.html`):
     ```powershell
     npm run test:coverage
     ```

3. **Chạy toàn bộ Automation UI / E2E (`44/44` kịch bản Playwright trên `11` spec) & mở Allure Report** *(trong `frontend\` — tự bật Vite port `4173`, không cần bật Backend)*:
   ```powershell
   cd frontend
   npm run test:e2e:report
   npm run allure:open
   ```
   - Hoặc chạy hiển thị cửa sổ trình duyệt Chrome tự thao tác từng bước trước mặt thầy:
     ```powershell
     cd frontend
     npx playwright test --headed
     ```

4. **Chạy kiểm tra mã nguồn tĩnh Frontend (ESLint — đối chiếu `07_Frontend_Code_Review_Report.docx`):**
   ```powershell
   cd frontend
   npm run lint
   ```

5. **Chạy một mạch toàn bộ `401/401` Test tự động (Backend + Frontend Unit + Playwright E2E + Allure) từ thư mục gốc:**
   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
   mvn test; if ($LASTEXITCODE -eq 0) { Push-Location frontend; npm test; if ($LASTEXITCODE -eq 0) { npm run test:e2e:report }; Pop-Location }
   ```
   *(Dùng `Push-Location` / `Pop-Location` để sau khi chạy xong terminal tự quay lại thư mục gốc `SelfOrderingRestaurant\`).*

---

### 7.2. Chạy Test BẤT KỲ (Khi thầy chỉ định 1 tầng, 1 file hoặc 1 hàm test cụ thể)

#### A. Backend (Java / Maven — đứng tại thư mục gốc `SelfOrderingRestaurant\`)

- **Chạy riêng 1 file Test Class bất kỳ:**
  ```powershell
  mvn test -Dtest=OrderServiceUnitTest
  ```
  *(Ví dụ khác: `-Dtest=PaymentServiceUnitTest`, `-Dtest=AuthApiTest`, `-Dtest=AuthJwtFlowIntegrationTest`, `-Dtest=AttendanceApprovalIntegrationTest`, `-Dtest=OrderCancelIntegrationTest`, `-Dtest=ConcurrencyAndLoadTest`)*

- **Chạy đúng 1 hàm (test case) duy nhất trong 1 class:**
  ```powershell
  mvn test -Dtest="OrderServiceUnitTest#createOrder_walkInNoShiftOccupiedMergeAndReservationBranches"
  ```
  *(Trong PowerShell phải bọc `Class#method` trong dấu ngoặc kép `"..."` để tránh lỗi ký tự `#`)*

- **Chạy riêng từng tầng kiểm thử theo thư mục package:**
  - **Chỉ Backend Unit Test (đủ cả 6 package `Unit`, `Service`, `Config`, `Security`, `WebSocket`, `Exception` — `135` tests):**
    ```powershell
    mvn test -Dtest="com.example.SelfOrderingRestaurant.Unit.*,com.example.SelfOrderingRestaurant.Service.*,com.example.SelfOrderingRestaurant.Config.*,com.example.SelfOrderingRestaurant.Security.*,com.example.SelfOrderingRestaurant.WebSocket.*,com.example.SelfOrderingRestaurant.Exception.*"
    ```
  - **Chỉ Integration Test (tầng `Integration/` — `57` tests, cộng thêm `SelfOrderingRestaurantApplicationTests` là `58` tests):**
    ```powershell
    mvn test -Dtest="com.example.SelfOrderingRestaurant.Integration.*,SelfOrderingRestaurantApplicationTests"
    ```
  - **Chỉ API Test Java MockMvc (tầng `Api/` + `Controller/` — `50` tests):**
    ```powershell
    mvn test -Dtest="com.example.SelfOrderingRestaurant.Api.*,com.example.SelfOrderingRestaurant.Controller.*"
    ```
  - **Chỉ Performance Concurrency (tầng `Performance/` — `2` tests):**
    ```powershell
    mvn test -Dtest=ConcurrencyAndLoadTest
    ```

- **Chạy Performance JMeter tải HTTP (`750` requests & xuất HTML Dashboard):**
  *(Cần bật sẵn Backend ở Terminal 1 trên port `8081` theo Mục 6.2 trước khi chạy JMeter)*
  ```powershell
  D:\jmeter\apache-jmeter-5.6.3\apache-jmeter-5.6.3\bin\jmeter.bat -n `
    -t src\test\java\com\example\SelfOrderingRestaurant\Performance\SelfOrderingLoadTest.jmx `
    "-Jhost=127.0.0.1" "-Jport=8081" "-Jthreads=30" "-Jloops=5" `
    -l target\jmeter\results.jtl -e -o target\jmeter\html-report
  start target\jmeter\html-report\index.html
  ```

- **Chạy Bộ API Postman (`158` requests):**
  - **Trên app Postman (khuyên dùng khi demo):** Import 2 file trong `src/test/java/com/example/SelfOrderingRestaurant/Api/postman/` (`SelfOrderingRestaurant.postman_collection.json` + `SelfOrderingRestaurant_Local.postman_environment.json`), chọn environment **SelfOrderingRestaurant - Local**, bật Backend ở `8081` (hoặc đổi `baseUrl` sang Render) rồi bấm **Run collection** (hoặc chạy riêng từng thư mục/request bất kỳ).
  - **Hoặc chạy thẳng bằng dòng lệnh Newman trong Terminal VS Code** *(nếu máy đã cài `newman`)*:
    ```powershell
    npx newman run src\test\java\com\example\SelfOrderingRestaurant\Api\postman\SelfOrderingRestaurant.postman_collection.json `
      -e src\test\java\com\example\SelfOrderingRestaurant\Api\postman\SelfOrderingRestaurant_Local.postman_environment.json
    ```

#### B. Frontend Unit Test (Vitest — đứng trong `frontend\`)

- **Chạy riêng 1 file test bất kỳ:**
  ```powershell
  npx vitest run test/unit/voiceOrder.test.js
  ```
  *(Ví dụ khác: `test/unit/inventory.test.js`, `test/services/api.test.js`, `test/services/paymentStatusPoller.test.js`, `test/services/paymentService.test.js`, `test/services/authService.test.js`)*

- **Chạy riêng toàn bộ 1 thư mục (`unit/` hoặc `services/`):**
  ```powershell
  npx vitest run test/unit/
  npx vitest run test/services/
  ```

- **Chạy đúng 1 test case theo tên (`-t`):**
  ```powershell
  npx vitest run -t "nhận nhiều món kèm số lượng bằng chữ"
  ```

#### C. Automation UI / E2E (Playwright — đứng trong `frontend\`)

- **Chạy riêng 1 file `.spec.js` (kèm `--headed` để xem trực tiếp trên Chrome):**
  ```powershell
  npx playwright test test/e2e/customer-order-payment.spec.js --headed
  ```
  *(Các file khác: `customer-entry.spec.js`, `customer-reservation-evaluate.spec.js`, `staff-auth-operations.spec.js`, `admin-operations.spec.js`, `admin-extended-operations.spec.js`)*

- **Chạy đúng 1 kịch bản theo từ khóa (`-g`):**
  ```powershell
  npx playwright test -g "SR_007" --headed
  ```
  *(Ví dụ khác: `-g "ManualOrderModal"`, `-g "ReservationManager"`, `-g "SR_008"`)*

- **Mở giao diện Playwright UI Mode (bấm chọn chạy từng test, xem timeline & DOM snapshot trực quan):**
  ```powershell
  npx playwright test --ui
  ```
