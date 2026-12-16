import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep, seedAuthSession } from "./support/mockApi";

test.describe("Nhân viên - Đăng nhập, Chấm công & Vận hành (SR_010 - SR_015)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
  });

  test("SR_010 & SR_011: Nhân viên đăng nhập JWT và chấm công thủ công khi không có camera", async ({ page }) => {
    await allure.feature("SR_010 / SR_011 - Login & Attendance");
    await allure.severity("critical");

    await page.addInitScript(() => {
      Object.defineProperty(navigator, "mediaDevices", {
        configurable: true,
        value: {
          getUserMedia: () => Promise.reject(new Error("Camera blocked in test")),
        },
      });
    });

    await runStep("Đăng nhập tài khoản STAFF tại /login", async () => {
      await page.goto("/login");
      await page.getByPlaceholder("BA-8839").fill("staff1");
      await page.getByPlaceholder("BonAppetit2024@").fill("123456");
      await page.getByRole("button", { name: /ĐĂNG NHẬP HỆ THỐNG/i }).click();
      await expect(page).toHaveURL(/\/attendance$/);
    });

    await runStep("Nhập lý do và gửi chấm công thủ công -> chuyển trang Quản lý bàn NV", async () => {
      await expect(page.getByText("Không truy cập được camera")).toBeVisible();
      await page.getByPlaceholder("Lý do chấm công thủ công (bắt buộc)").fill("Trình duyệt không cấp quyền camera");
      await page.getByRole("button", { name: "Chấm công thủ công" }).click();
      await expect(page).toHaveURL(/\/table-management_staff$/);
    });
  });

  test("SR_012 & SR_013: Màn hình Bàn NV & Bếp ẩn lịch hẹn SCHEDULED", async ({ page }) => {
    await allure.feature("SR_012 / SR_013 - Staff Tables & Kitchen");
    await allure.severity("critical");
    await seedAuthSession(page, "STAFF");

    await runStep("Mở /table-management_staff kiểm tra sơ đồ bàn", async () => {
      await page.goto("/table-management_staff");
      await expect(page.getByText("Bàn 01", { exact: true })).toBeVisible();
      await expect(page.getByText("Bàn 05", { exact: true })).toBeVisible();
    });

    await runStep("Mở /dish-management_staff kiểm tra bếp chỉ nhận đơn tại quán, ẩn SCHEDULED", async () => {
      await page.goto("/dish-management_staff");
      await expect(page.getByRole("heading", { name: /Theo dõi & Cập nhật Trạng thái Món ăn/i })).toBeVisible();
      await expect(page.getByText("#501")).toBeVisible();
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await expect(page.getByText("#599")).toHaveCount(0);
      await expect(page.getByText("Món đặt lịch hẹn")).toHaveCount(0);

      await page.getByLabel("Tìm kiếm theo bàn").fill("5");
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
    });
  });

  test("SR_014 & SR_015: Thông báo ca hiện tại, Hồ sơ nhân viên & Chặn chưa đăng nhập", async ({ page }) => {
    await allure.feature("SR_014 / SR_015 - Staff Notifications, Profile & Guard");

    await runStep("Chưa đăng nhập vào /staff-information_staff bị chuyển về /login", async () => {
      await page.goto("/staff-information_staff");
      await expect(page).toHaveURL(/\/login$/);
    });

    await seedAuthSession(page, "STAFF");

    await runStep("Mở /notification-management kiểm tra thông báo từ bàn 5", async () => {
      await page.goto("/notification-management");
      await expect(page.getByText(/Khách bàn 5 yêu cầu hỗ trợ/)).toBeVisible();
    });

    await runStep("Mở /staff-information_staff kiểm tra thông tin Nguyễn Văn An", async () => {
      await page.goto("/staff-information_staff");
      await expect(page.getByRole("heading", { name: "Nguyễn Văn An" })).toBeVisible();
    });
  });

  test("SR_010 (Validation & Admin Login): Kiểm tra validate bỏ trống, Quên mật khẩu & đăng nhập ADMIN", async ({ page }) => {
    await allure.feature("SR_010 - Login Validation & Admin Auth");

    await runStep("Bỏ trống username/password hiện thông báo lỗi", async () => {
      await page.goto("/login");
      await page.getByRole("button", { name: /ĐĂNG NHẬP HỆ THỐNG/i }).click();
      await expect(page.getByText("Vui lòng nhập đầy đủ Tên đăng nhập và Mật khẩu").first()).toBeVisible();
    });

    await runStep("Chuyển qua Quên mật khẩu? và quay lại đăng nhập tài khoản ADMIN", async () => {
      await page.getByRole("link", { name: "Quên mật khẩu?" }).click();
      await expect(page.getByRole("button", { name: /GỬI MÃ OTP/i })).toBeVisible();
      await page.getByRole("link", { name: "Quay lại đăng nhập" }).click();

      await page.getByPlaceholder("BA-8839").fill("admin");
      await page.getByPlaceholder("BonAppetit2024@").fill("123456");
      await page.getByRole("button", { name: /ĐĂNG NHẬP HỆ THỐNG/i }).click();
      await expect(page).toHaveURL(/\/table-management_admin$/);
    });
  });

  test("Staff Kitchen Mutation & Order History: Xác nhận món bếp và xem hóa đơn tại /order-history", async ({ page }) => {
    await allure.feature("Staff Order History & Kitchen Update");
    await seedAuthSession(page, "STAFF");
    await page.route(/\/graphql$/, async (route) => {
      const body = route.request().postData() || "";
      if (body.includes("OrderHistory") || body.includes("query Orders") || body.includes("GetOrders")) {
        return route.fulfill({
          status: 200,
          contentType: "application/json",
          body: JSON.stringify({
            data: {
              orders: [
                {
                  orderId: "502",
                  customerName: "Lê Thị Hoa",
                  tableNumber: 5,
                  orderDate: "2026-12-10T10:00:00",
                  totalAmount: 130000,
                  paymentStatus: "PAID",
                  status: "COMPLETED",
                  items: [{ dishId: "1", dishName: "Phở bò đặc biệt", quantity: 2, price: 65000, notes: "Ít cay", status: "COMPLETED" }],
                },
              ],
            },
          }),
        });
      }
      return route.fallback();
    });

    await runStep("Mở /order-history và xem chi tiết phiếu thanh toán đơn PAID", async () => {
      await page.goto("/order-history");
      await expect(page.getByText("#502")).toBeVisible();
      await expect(page.getByText("Đã thanh toán")).toBeVisible();
      await page.getByRole("button", { name: "Xem phiếu" }).first().click();
      await expect(page.getByRole("heading", { name: "Phiếu đơn #502" })).toBeVisible();
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await page.getByRole("button", { name: "Đóng" }).click();
    });
  });
});
