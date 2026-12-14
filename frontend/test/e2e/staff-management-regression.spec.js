import { test, expect } from "@playwright/test";
import { seedAuthSession, installApiMocks } from "./support/mockApi";

const staff = {
  staff_id: 8,
  fullname: "Nguyễn Văn An",
  username: "nguyenvanan",
  email: "an@example.test",
  phone: "0901234567",
  position: "Phục vụ",
  salary: 30000,
  status: "ACTIVE",
  hasFaceImage: true,
};

test("Admin quản lý hồ sơ, chấm công và đổi mật khẩu có mã OTP", async ({ page }) => {
  const patches = [];
  const resets = [];
  let sends = 0;
  await installApiMocks(page, async ({ path, method, req, json, route }) => {
    if (path === "/api/admin/staff" && method === "GET") await json([staff]);
    else if (path === "/api/admin/staff/8/attendance") {
      await json([{ attendanceId: 5, checkInTime: "2026-12-14T09:00:00", checkOutTime: "2026-12-14T12:00:00", workingHours: 3, manual: false }]);
    } else if (path === "/api/salary/monthly") {
      await json([{ salaryId: 2, staffId: 8, staffName: "Nguyễn Văn An", monthYear: "2026-12-01", totalWorkingHours: 3, hourlySalary: 35000, totalSalary: 105000 }]);
    } else if (path === "/api/admin/staff/8/password/otp") {
      sends += 1;
      await route.fulfill({ status: 204 });
    } else if (path === "/api/admin/staff/8/password") {
      resets.push(req.postDataJSON());
      await route.fulfill({ status: 204 });
    } else if (path === "/api/admin/staff/8" && method === "PUT") {
      patches.push(req.postDataJSON());
      await json({});
    } else return false;
    return true;
  });
  await seedAuthSession(page, "ADMIN");
  await page.goto("/staff-management_admin");
  await page.getByRole("button", { name: "Chấm công và lương", exact: true }).click();
  const overview = page.getByRole("dialog", { name: "Chấm công và lương nhân viên" });
  await expect(overview.getByRole("combobox", { name: "Nhân viên", exact: true })).toHaveValue("8");
  await expect(overview.getByText(/Vào.*09:00/)).toBeVisible();
  await expect(overview.getByRole("cell", { name: "105.000đ" })).toBeVisible();
  await overview.getByRole("button", { name: "Đóng", exact: true }).last().click();

  await expect(page.getByText("Nguyễn Văn An", { exact: true })).toBeVisible();
  await expect(page.getByText("nguyenvanan", { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Chấm công", exact: true }).click();
  const attendance = page.getByRole("dialog", { name: "Chấm công · Nguyễn Văn An" });
  await expect(attendance.getByText("Đã đăng ký")).toBeVisible();
  await expect(attendance.getByText("3 giờ")).toBeVisible();
  await attendance.getByRole("button", { name: "Đóng" }).click();

  await page.getByRole("button", { name: "Sửa Nguyễn Văn An" }).click();
  const editor = page.getByRole("dialog", { name: "Sửa nhân viên" });
  await expect(editor.getByLabel("Tên đăng nhập")).toHaveValue(staff.username);
  await expect(editor.getByLabel("Địa chỉ thư điện tử")).toHaveValue(staff.email);
  await editor.getByRole("button", { name: "Gửi mã OTP" }).click();
  await editor.getByLabel("Mã OTP").fill("824951");
  await editor.getByLabel("Mật khẩu mới").fill("MatKhauMoi!234");
  await editor.getByRole("button", { name: "Đổi mật khẩu" }).click();
  await expect(editor.getByText("Đã đổi mật khẩu nhân viên.")).toBeVisible();
  await editor.getByLabel("Họ và tên").fill("Nguyễn Văn An mới");
  await editor.getByRole("button", { name: "Lưu thông tin" }).click();
  await expect(editor).toBeHidden();
  expect(sends).toBe(1);
  expect(resets).toEqual([{ code: "824951", newPassword: "MatKhauMoi!234" }]);
  expect(patches).toEqual([{ fullname: "Nguyễn Văn An mới", username: staff.username, email: staff.email, position: staff.position, salary: staff.salary, status: staff.status }]);
});

test("Form thêm nhân viên gửi trường multipart trực tiếp", async ({ page }) => {
  let form;
  await installApiMocks(page, async ({ path, method, req, json }) => {
    if (path !== "/api/admin/staff/register" || method !== "POST") return false;
    form = Object.fromEntries([...req.postData().matchAll(/name="([^"]+)"\r\n\r\n([^\r\n]*)/g)].map((match) => [match[1], match[2]]));
    await json({ staffId: 10 });
    return true;
  });
  await seedAuthSession(page, "ADMIN");
  await page.goto("/staff-management_admin");
  await page.getByRole("button", { name: "Thêm nhân viên mới" }).click();
  const editor = page.getByRole("dialog", { name: "Thêm nhân viên" });
  await editor.getByLabel("Họ và tên").fill("Nhân viên thử");
  await editor.getByLabel("Tên đăng nhập").fill("nhanvienthu");
  await editor.getByLabel("Địa chỉ thư điện tử").fill("staff@example.test");
  await editor.getByLabel("Chức vụ").selectOption("Phục vụ");
  await editor.getByLabel("Lương theo giờ (đồng)").fill("35000");
  await editor.getByLabel("Mật khẩu").fill("MatKhauThu!123");
  await editor.getByRole("button", { name: "Thêm nhân viên" }).click();
  await expect(editor).toBeHidden();
  expect(form).toMatchObject({ fullname: "Nhân viên thử", username: "nhanvienthu", email: "staff@example.test", position: "Phục vụ", salary: "35000", password: "MatKhauThu!123" });
  expect(form).not.toHaveProperty("request");
});
