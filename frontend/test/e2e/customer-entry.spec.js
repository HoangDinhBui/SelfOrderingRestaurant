import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep } from "./support/mockApi";

test.describe("Khách hàng - Cổng vào & Trang chủ bàn ăn (SR_001, SR_002)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
  });

  test("SR_001: Quét QR / chọn nhanh Bàn 5 và điều hướng sang /table/5", async ({ page }) => {
    await allure.feature("SR_001 - Captive Portal");
    await allure.severity("critical");

    await runStep("Mở trang Captive Portal", async () => {
      await page.goto("/captive-portal");
      await expect(page.getByRole("heading", { name: "Bon Appétit" })).toBeVisible();
    });

    await runStep("Mở hộp thoại Quét mã QR và chọn nhanh Bàn 5", async () => {
      await page.getByRole("button", { name: /Quét mã QR ngay!/i }).click();
      await expect(page.getByRole("heading", { name: "Vào bàn gọi món" })).toBeVisible();
      await page.getByRole("button", { name: "Bàn 5", exact: true }).click();
    });

    await runStep("Xác nhận chuyển tới /table/5 và lưu localStorage", async () => {
      await expect(page).toHaveURL(/\/table\/5$/);
      await expect(page.getByText("Bàn số")).toBeVisible();
      const storedTable = await page.evaluate(() => localStorage.getItem("tableNumber"));
      expect(storedTable).toBe("5");
    });
  });

  test("SR_001: Nhập số bàn thủ công và chuyển trang Đăng nhập", async ({ page }) => {
    await allure.feature("SR_001 - Captive Portal");
    await page.goto("/captive-portal");

    await page.getByRole("button", { name: /Quét mã QR ngay!/i }).click();
    await page.getByPlaceholder("VD: 1, 2, 10...").fill("12");
    await page.getByRole("button", { name: /^Vào$/ }).click();
    await expect(page).toHaveURL(/\/table\/12$/);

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
