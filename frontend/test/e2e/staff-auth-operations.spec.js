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
      await expect(page.getByText(/Bàn 1|Table 1/i).first()).toBeVisible();
      await expect(page.getByText(/Bàn 5|Table 5/i).first()).toBeVisible();
    });

    await runStep("Mở /dish-management_staff kiểm tra bếp chỉ nhận đơn tại quán, ẩn SCHEDULED", async () => {
      await page.goto("/dish-management_staff");
      await expect(page.getByRole("heading", { name: "Món chưa thanh toán" })).toBeVisible();
      const optionTexts = await page.locator("select option").allTextContents();
      expect(optionTexts.some((t) => t.includes("Order 501"))).toBe(true);
      expect(optionTexts.some((t) => t.includes("Order 599"))).toBe(false);

      await page.locator("select").selectOption("501");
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
});
