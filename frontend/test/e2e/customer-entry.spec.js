import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep } from "./support/mockApi";

test.describe("Khách hàng - Cổng vào & Trang chủ bàn ăn (SR_001, SR_002)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
  });

  test("SR_001: Cổng vào chỉ cho phép quét QR, không hiển thị chọn nhanh hoặc nhập tay số bàn (BUG-005)", async ({ page }) => {
    await allure.feature("SR_001 - Captive Portal");
    await allure.severity("critical");

    await runStep("Mở trang Captive Portal", async () => {
      await page.goto("/captive-portal");
      await expect(page.getByRole("heading", { name: "Bon Appétit" })).toBeVisible();
    });

    await runStep("Mở hộp thoại Quét mã QR và xác nhận không còn nút chọn nhanh hay ô nhập số bàn", async () => {
      await page.getByRole("button", { name: /Quét mã QR ngay!/i }).click();
      await expect(page.getByRole("heading", { name: "Vào bàn gọi món" })).toBeVisible();
      await expect(page.getByRole("button", { name: /Quét trực tiếp qua Camera/i })).toBeVisible();
      await expect(page.getByRole("button", { name: "Bàn 5", exact: true })).toHaveCount(0);
      await expect(page.getByPlaceholder("VD: 1, 2, 10...")).toHaveCount(0);
    });
  });

  test("SR_001: Điều hướng trực tiếp từ QR bàn ăn (/table/5) và chuyển trang Đăng nhập", async ({ page }) => {
    await allure.feature("SR_001 - Captive Portal");
    await page.goto("/table/5");
    await expect(page).toHaveURL(/\/table\/5$/);
    await expect(page.getByText("Bàn số")).toBeVisible();

    await page.goto("/captive-portal");
    await page.getByRole("button", { name: "Đăng nhập" }).click();
    await expect(page).toHaveURL(/\/login$/);
  });

  test("SR_002: Trang chủ bàn 5 gọi nhân viên, kiểm tra chưa có đơn và responsive mobile", async ({ page }) => {
    await allure.feature("SR_002 - Customer Home");
    await allure.severity("critical");

    let calledNotificationBody = null;
    await page.route(/\/api\/notifications$/, async (route) => {
      calledNotificationBody = route.request().postDataJSON();
      await route.fulfill({
        status: 201,
        contentType: "application/json",
        body: JSON.stringify({ notificationId: 101 }),
      });
    });

    await runStep("Mở /table/5 và kiểm tra món đặc biệt", async () => {
      await page.setViewportSize({ width: 375, height: 812 });
      await page.goto("/table/5");
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await expect(page.getByText("Trà đào cam sả")).toBeVisible();
      const hasOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth
      );
      expect(hasOverflow).toBe(false);
    });

    await runStep("Bấm Gọi nhân viên và xác nhận request + toast", async () => {
      await page.getByRole("button", { name: /Gọi nhân viên/i }).click();
      await expect(page.getByText(/Đã báo nhân viên/i)).toBeVisible();
      expect(calledNotificationBody?.tableNumber).toBe(5);
      expect(calledNotificationBody?.type).toBe("CALL_STAFF");
    });

    await runStep("Bấm Thanh toán khi chưa có đơn -> hiện dialog hướng dẫn xem thực đơn", async () => {
      await page.getByRole("button", { name: /^Thanh toán$/i }).click();
      await expect(page.getByText("Bạn chưa có đơn nào")).toBeVisible();
      await page.getByRole("button", { name: "Xem thực đơn", exact: true }).click();
      await expect(page).toHaveURL(/\/menu_cus\?tableNumber=5/);
    });
  });
});
