# Báo cáo Kiểm thử Thủ công (Manual Test & Bug Report) — SelfOrderingRestaurant

> **Mục đích:** Tài liệu ghi nhận chi tiết các lỗi phát hiện trong quá trình **kiểm thử thủ công (Manual Testing)** trên giao diện thực tế để gửi nhóm Dev (tạo ticket Jira & sửa lỗi theo từng màn hình).
>
> - **Người kiểm thử:** Mỹ Dung
> - **Ngày bắt đầu:** 2026-12-12
> - **Môi trường test:** Frontend React + Vite (`http://localhost:5173`), trình duyệt Chrome / Edge
> - **Thư mục ảnh chụp màn hình:** `docs/manual_bug_screenshots/`

---

## Bảng tổng hợp lỗi Manual Test

| Mã lỗi (Jira) | Màn hình / Route | Tóm tắt lỗi | Mức độ | Ưu tiên | Trạng thái |
| :--- | :--- | :--- | :---: | :---: | :---: |
| **BUG-005 (`CAT-91`)** | `SR_001` (`/captive-portal`) | Bấm *"Quét mã QR ngay!"* cho phép **chọn nhanh bàn mẫu** (`Bàn 1, 2, 5, 8`) và **nhập số bàn bất kỳ** mà không cần quét QR (không được phép) | High | P1 | Đang mở |
| **BUG-006 (`CAT-92`)** | `SR_001` (`/captive-portal`) | Bấm *"Quét trực tiếp qua Camera"* không bật camera quét QR thật mà tự động giả lập `1.5s` rồi **nhảy thẳng vào `/table/1`** | High | P1 | **Đã đóng** (`41332ab`, `bae86f7`) |
| **BUG-007 (`CAT-93`)** | `SR_001` (`/captive-portal`) | Nhấn các nút *"Đăng ký"*, *"Google"*, *"Facebook"* và *"Đăng nhập"* không chuyển tới trang/chức năng tương ứng mà đều bị đẩy về `/login` nội bộ của Nhân sự | High | P1 | Đang mở |

---

## 1. Màn hình Captive Portal (`SR_001` — `/captive-portal`)

### MT-BUG-001: Modal quét QR cho phép chọn nhanh bàn mẫu và nhập số bàn bất kỳ (vi phạm nghiệp vụ)

- **Màn hình / URL:** Captive Portal — `/captive-portal`
- **Mức độ nghiêm trọng (Severity):** High (Cao)
- **Độ ưu tiên (Priority):** P1 - Cao
- **Trạng thái:** Đang mở (Open)
- **Vị trí mã nguồn:** `frontend/src/pages/Customer/CaptivePortal/CaptivePortal.jsx` (dòng `12–16`, `175–219`)

#### Lỗi gì?
Khi khách hàng nhấn nút **"Quét mã QR ngay!"**, hộp thoại *"Vào bàn gọi món"* lại hiển thị sẵn các nút **"Chọn nhanh số bàn mẫu" (`Bàn 1`, `Bàn 2`, `Bàn 5`, `Bàn 8`)** và ô **"Hoặc nhập số bàn bất kỳ"**. Người dùng không cần quét mã QR tại bàn (thậm chí không ngồi ở bàn đó) vẫn tự chọn hoặc gõ bất kỳ số bàn nào để truy cập vào màn hình gọi món `/table/{tableNumber}` — tiềm ẩn rủi ro đặt món nhầm / phá đơn của bàn khác.

#### Các bước tái hiện (Steps to Reproduce)
1. Mở trình duyệt và truy cập `http://localhost:5173/` (tự động chuyển về `/captive-portal`).
2. Nhấn vào nút màu cam **"Quét mã QR ngay!"**.
3. Quan sát hộp thoại *"Vào bàn gọi món"* vừa mở ra.
4. Nhấn bất kỳ nút chọn nhanh nào (ví dụ **Bàn 1**, **Bàn 5**) hoặc nhập một số bàn bất kỳ vào ô *"Hoặc nhập số bàn bất kỳ"* rồi bấm **"Vào →"**.

#### Kết quả thực tế (Actual Result)
- Hiển thị giao diện cho chọn nhanh `Bàn 1`, `Bàn 2`, `Bàn 5`, `Bàn 8` và ô nhập số bàn tự do.
- Bấm chọn bất kỳ bàn nào là lập tức lưu `localStorage.tableNumber` và chuyển thẳng vào `/table/{số_bàn}` để gọi món mà không hề quét mã QR hay xác thực vị trí bàn.

#### Kết quả mong đợi (Expected Result)
- **Không cho phép** khách tự chọn nhanh bàn mẫu hoặc nhập tay số bàn tùy ý trên bản chạy thực tế.
- Bấm **"Quét mã QR ngay!"** phải yêu cầu quét đúng mã QR đặt trên bàn (hoặc quét mã QR hợp lệ chứa token/URL bàn từ hệ thống) mới được phép truy cập vào đúng bàn tương ứng.

#### Ảnh chụp màn hình minh chứng
| Bước 1–2: Màn hình chính `/captive-portal` | Bước 3–4: Modal hiển thị chọn nhanh bàn & nhập số bàn bất kỳ |
| :---: | :---: |
| ![Màn hình Captive Portal](./manual_bug_screenshots/01_captive_portal_main.png) | ![Modal cho chọn nhanh số bàn mẫu và nhập bàn bất kỳ](./manual_bug_screenshots/02_captive_qr_modal_quick_table.png) |

#### Gợi ý hướng sửa cho Dev
- Gỡ bỏ khối *Chọn nhanh số bàn mẫu* và *Nhập số bàn bất kỳ* khỏi giao diện khách (`CaptivePortal.jsx#L175-L219`) — hoặc chỉ ẩn hoàn toàn ngoài môi trường dev (không hiển thị cho khách).

---

### BUG-006 (`CAT-92`): Nút "Quét trực tiếp qua Camera" không quét QR thật mà tự động chuyển thẳng sang bàn sau 1.5 giây *(Đã đóng)*

- **Màn hình / URL:** Captive Portal — `/captive-portal` (Modal *Vào bàn gọi món*)
- **Mức độ nghiêm trọng (Severity):** High (Cao)
- **Độ ưu tiên (Priority):** P1 - Cao
- **Trạng thái:** **Đã đóng (Done — Jira `CAT-92`)** — Đã sửa ở commit `41332ab` & `bae86f7` (dùng `getUserMedia` + `BarcodeDetector` + `qrTableParser.js` `5/5` Vitest pass, tự tắt camera khi đóng modal và xóa `latestOrderInfo` cũ khi đổi bàn).
- **Vị trí mã nguồn:** `frontend/src/pages/Customer/CaptivePortal/CaptivePortal.jsx` (dòng `18–25`, `221–235`)

#### Lỗi gì?
Khi nhấn nút **"Quét trực tiếp qua Camera"**, ứng dụng **không mở camera**, không xin quyền truy cập camera (`getUserMedia`) và không giải mã QR nào cả. Code hiện tại chỉ dùng `setTimeout(..., 1500)` giả lập rồi **tự động nhảy thẳng sang trang `/table/1`** ngay cả khi không hề quét được mã QR (hoặc thiết bị không có camera / không đưa mã QR vào).

#### Các bước tái hiện (Steps to Reproduce)
1. Truy cập `/captive-portal`.
2. Nhấn nút **"Quét mã QR ngay!"** để mở modal *"Vào bàn gọi món"*.
3. Nhấn nút **"Quét trực tiếp qua Camera"** ở cuối modal.
4. Không đưa bất kỳ mã QR nào trước camera, chờ khoảng 1.5 giây và quan sát.

#### Kết quả thực tế (Actual Result)
- Nút chỉ đổi dòng chữ sang *"Đang quét mã QR từ Camera..."*, **không hề hiển thị khung camera** hay hộp thoại xin quyền Camera của trình duyệt.
- Đúng 1.5 giây sau, trang tự động điều hướng thẳng sang **`/table/1`** (*Bàn số 1*) dù không quét được bất kỳ mã QR nào.

#### Kết quả mong đợi (Expected Result)
- Phải mở khung camera thật để người dùng đưa mã QR tại bàn vào quét (tích hợp thư viện đọc QR như `html5-qrcode` / `@zxing/browser`).
- **Nếu không quét được mã QR hợp lệ** (hoặc người dùng từ chối quyền camera / thiết bị không có camera) thì **không được chuyển sang trang bàn**, mà phải giữ ở modal và hiển thị thông báo lỗi rõ ràng.

#### Ảnh chụp màn hình minh chứng
| Sau khi bấm: Chỉ hiện text giả lập, không mở camera | Sau 1.5s: Tự động nhảy thẳng sang `/table/1` dù chưa quét mã |
| :---: | :---: |
| ![Trạng thái giả lập đang quét camera không hiện video](./manual_bug_screenshots/03_captive_camera_fake_scanning.png) | ![Tự động chuyển sang Bàn số 1 không cần quét QR](./manual_bug_screenshots/04_captive_auto_redirect_table1.png) |

#### Gợi ý hướng sửa cho Dev
- Thay hàm giả lập `handleStartScan` (`setTimeout`) tại `CaptivePortal.jsx#L18-L25` bằng luồng xin quyền `navigator.mediaDevices.getUserMedia` + giải mã QR thật; chỉ `navigate(...)` khi chuỗi QR đọc ra khớp định dạng bàn hợp lệ của nhà hàng.

---

### MT-BUG-003: Các nút "Đăng ký", "Google", "Facebook" và "Đăng nhập" trên Captive Portal không chuyển đến trang/chức năng tương ứng

- **Màn hình / URL:** Captive Portal — `/captive-portal` → điều hướng sai về `/login`
- **Mức độ nghiêm trọng (Severity):** High (Cao)
- **Độ ưu tiên (Priority):** P1 - Cao
- **Trạng thái:** Đang mở (Open)
- **Vị trí mã nguồn:**
  - `frontend/src/pages/Customer/CaptivePortal/CaptivePortal.jsx` (dòng `86–91`, `104–138`, `143–149`)
  - `frontend/src/pages/Staff/Login/Login.jsx` (dòng `100–117`, `131–137`)

#### Lỗi gì?
Trên màn hình `/captive-portal` (giao diện chào đón Khách hàng) hiển thị 4 tùy chọn tài khoản gồm: **"Đăng ký"**, **"Google"**, **"Facebook"** và **"Đăng nhập"**. Tuy nhiên:
1. Cả 4 nút đều đang gắn cùng 1 lệnh `navigate("/login")`.
2. Trang `/login` đích đến lại là **"HỆ THỐNG NỘI BỘ DÀNH CHO NHÂN SỰ — CHỈ DÀNH CHO NHÂN SỰ ĐƯỢC CẤP QUYỀN"** (`STAFF` / `ADMIN`), **không có form đăng ký Khách hàng**, **không có nút đăng nhập Google/Facebook** trên giao diện.
3. Trong `Login.jsx` (dòng `100–117`), `switch (response.userType)` chỉ hỗ trợ `ADMIN` và `STAFF`; nếu tài khoản `CUSTOMER` đăng nhập sẽ bị báo *"Loại tài khoản không xác định"*.
4. Hàm `handleGoogleLogin` trong `Login.jsx#L136` đang hardcode chuỗi giả `const tokenId = "google-oauth-token"` (và chưa được gắn vào nút UI nào); còn **Facebook Login** hoàn toàn chưa cài đặt ở cả Frontend lẫn Backend.

#### Các bước tái hiện (Steps to Reproduce)
1. Truy cập `http://localhost:5173/captive-portal`.
2. Lần lượt thực hiện:
   - **Trường hợp A:** Nhấn nút **"Đăng ký"**.
   - **Trường hợp B:** Quay lại `/captive-portal`, nhấn nút **"Google"**.
   - **Trường hợp C:** Quay lại `/captive-portal`, nhấn nút **"Facebook"**.
   - **Trường hợp D:** Quay lại `/captive-portal`, nhấn link **"Đăng nhập"** (dưới dòng *"Đã có tài khoản?"*).
3. Quan sát trang đích mở ra ở cả 4 trường hợp.

#### Kết quả thực tế (Actual Result)
- Cả 4 nút (**Đăng ký**, **Google**, **Facebook**, **Đăng nhập**) đều chuyển về **cùng 1 trang `/login` nội bộ dành riêng cho Nhân sự** (*"HỆ THỐNG NỘI BỘ DÀNH CHO NHÂN SỰ — CHỈ DÀNH CHO NHÂN SỰ ĐƯỢC CẤP QUYỀN"*).
- Không mở form đăng ký tài khoản khách hàng (dù Backend đã có sẵn API `POST /api/auth/customer/register` & `/verify-register-otp`).
- Không mở luồng xác thực Google OAuth hoặc Facebook OAuth.
- Khách hàng có tài khoản `CUSTOMER` không thể đăng nhập qua trang `/login` này.

#### Kết quả mong đợi (Expected Result)
- **Nút "Đăng ký":** Chuyển tới màn hình đăng ký Khách hàng (gọi `POST /api/auth/customer/register` và xác thực OTP `POST /api/auth/customer/verify-register-otp`).
- **Nút "Google" / "Facebook":** Kích hoạt luồng OAuth tương ứng thật (hoặc tạm ẩn các nút chưa phát triển khỏi giao diện để tránh gây lỗi trải nghiệm).
- **Link "Đăng nhập":** Hỗ trợ đăng nhập đúng luồng Khách hàng (`CUSTOMER` chuyển về trang khách/tích điểm) hoặc tách rõ khu vực *"Đăng nhập Khách hàng"* và *"Cổng Nhân viên / Quản trị"*.

#### Ảnh chụp màn hình minh chứng
| Trang Captive Portal hiển thị 4 nút Đăng ký / Google / Facebook / Đăng nhập | Kết quả khi nhấn bất kỳ nút nào: Đều bị đẩy vào trang `/login` nội bộ Nhân sự |
| :---: | :---: |
| ![4 nút xác thực trên Captive Portal](./manual_bug_screenshots/01_captive_portal_main.png) | ![Trang Login nội bộ dành riêng cho nhân sự](./manual_bug_screenshots/05_captive_redirect_staff_login.png) |

#### Gợi ý hướng sửa cho Dev
- **Phương án đầy đủ:** Tạo trang `/register` + `/customer-login` kết nối API `/api/auth/customer/register`, `/verify-register-otp`, xử lý `case "CUSTOMER"` trong điều hướng đăng nhập và tích hợp Google OAuth SDK thật (hoặc bỏ nút Facebook nếu Backend không hỗ trợ).
- **Phương án gọn (nếu khách chỉ dùng gọi món không cần tài khoản):** Ẩn 3 nút `Đăng ký`, `Google`, `Facebook` trên `CaptivePortal.jsx` và đổi nhãn link `Đăng nhập` thành *"Đăng nhập Nhân viên / Quản trị"* để phản ánh đúng chức năng hiện có.

---

*(Các màn hình tiếp theo như `SR_002` Trang chủ, `SR_003` Thực đơn, `SR_006` Giỏ hàng, `SR_007` Thanh toán, `SR_008` Đặt bàn, `SR_010`–`SR_020` Staff/Admin sẽ được bổ sung tiếp bên dưới sau khi bạn test manual từng màn.)*
