# Cấu trúc thư mục kiểm thử (`src/test/`) — SelfOrderingRestaurant

- `java/com/example/SelfOrderingRestaurant/`:
  - `SelfOrderingRestaurantApplicationTests.java` — Smoke test khởi động Spring Boot context
  - `Unit/` — Unit Test bổ sung chuyên phủ nhánh (Branch Coverage)
  - `Config/`, `Controller/`, `Exception/`, `Service/`, `WebSocket/` — Unit & Controller tests Java
  - `Integration/` — 7 file Integration tests (`*IntegrationTest.java`) chạy với H2
  - `Api/` — Kiểm thử API (REST / GraphQL) + bộ Postman (`postman/`)
  - `Performance/` — Kiểm thử hiệu năng & chịu tải (`ConcurrencyAndLoadTest.java`, `SelfOrderingLoadTest.jmx`)
  - `Security/` — Kiểm thử bảo mật & phân quyền (`SecurityUnitTest.java`)
  - `Report/` — Bộ 7 báo cáo kiểm thử (`01..04.xlsx`, `05..07.docx`)
