# Cấu trúc thư mục kiểm thử (`src/test/`) — SelfOrderingRestaurant

- `java/com/example/SelfOrderingRestaurant/`:
  - `Config/`, `Controller/`, `Service/`, `WebSocket/` — Unit & Controller MockMvc tests (đã có sẵn)
  - `*IntegrationTest.java`, `SelfOrderingRestaurantApplicationTests.java` — Integration tests với H2 (đã có sẵn)
  - `api/` — Kiểm thử API (REST / GraphQL)
  - `e2e/` — Kiểm thử giao diện End-to-End (UI)
  - `performance/` — Kiểm thử hiệu năng & chịu tải
  - `security/` — Kiểm thử bảo mật & phân quyền
  - `fixtures/` — Dữ liệu mẫu dùng chung
  - `helpers/` — Hàm tiện ích dùng chung
  - `report/` — Báo cáo Test Case (`Test_Report_SelfOrderingRestaurant.xlsx`)
- `resources/` — Tài nguyên cấu hình cho môi trường test Maven
