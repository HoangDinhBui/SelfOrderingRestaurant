# Cấu trúc thư mục kiểm thử (`src/test/`) — SelfOrderingRestaurant

- `java/com/example/SelfOrderingRestaurant/`:
  - `SelfOrderingRestaurantApplicationTests.java` — Smoke test khởi động Spring Boot context
  - `Config/`, `Controller/`, `Service/`, `WebSocket/` — Unit & Controller MockMvc tests Java
  - `Integration/` — 7 file Integration tests (`*IntegrationTest.java`) chạy với H2
  - `Unit/` — Thư mục bổ sung cho Unit Test
  - `Api/` — Kiểm thử API (REST / GraphQL)
  - `E2E/` — Kiểm thử giao diện End-to-End (UI)
  - `Performance/` — Kiểm thử hiệu năng & chịu tải
  - `Security/` — Kiểm thử bảo mật & phân quyền
  - `Fixtures/` — Dữ liệu mẫu dùng chung
  - `Helpers/` — Hàm tiện ích dùng chung
  - `Report/` — Báo cáo Test Case (`Test_Report_SelfOrderingRestaurant.xlsx`)
- `resources/` — Tài nguyên cấu hình cho môi trường test Maven
