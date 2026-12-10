import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep, seedAuthSession } from "./support/mockApi";

test.describe("Quản trị & Phân quyền RBAC (SR_016 - SR_020)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
  });

  test("SR_016 & SR_017: Quản lý bàn và Thực đơn Admin", async ({ page }) => {
    await allure.feature("SR_016 / SR_017 - Admin Tables & Menu");
    await allure.severity("critical");
    await seedAuthSession(page, "ADMIN");

    await runStep("Mở /table-management_admin kiểm tra sơ đồ bàn quản trị", async () => {
      await page.goto("/table-management_admin");
      await expect(page.getByRole("button", { name: "Tất cả (3)" })).toBeVisible();
      await expect(page.getByText(/Bàn 05/).first()).toBeVisible();
    });

    await runStep("Mở /menu-management_admin kiểm tra danh sách món & danh mục", async () => {
      await page.goto("/menu-management_admin");
      await expect(page.getByRole("heading", { name: "Thực đơn" })).toBeVisible();
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await expect(page.getByText("Trà đào cam sả")).toBeVisible();
    });
  });

  test("SR_018 & SR_019: Quản lý Kho nguyên liệu & Lịch ca làm Admin", async ({ page }) => {
    await allure.feature("SR_018 / SR_019 - Admin Inventory & Shift Schedule");
    await allure.severity("critical");
    await seedAuthSession(page, "ADMIN");

    await runStep("Mở /inventory-management_admin kiểm tra tồn kho nguyên liệu", async () => {
      await page.goto("/inventory-management_admin");
      await expect(page.getByRole("button", { name: "Thêm nguyên liệu" })).toBeVisible();
      await expect(page.getByRole("heading", { name: "Thịt bò" })).toBeVisible();
    });

    await runStep("Mở /shift-schedule_admin kiểm tra lịch theo tuần và danh sách ca", async () => {
      await page.goto("/shift-schedule_admin");
      await expect(page.getByText(/Lịch theo tuần/i)).toBeVisible();
      await expect(page.getByText("Ca sáng").first()).toBeVisible();
    });
  });

  test("SR_020: Quản lý doanh thu, người dùng & chặn STAFF truy cập trang ADMIN", async ({ page }) => {
    await allure.feature("SR_020 - Admin Revenue, Users & RBAC Guard");
    await allure.severity("critical");

    await runStep("Tài khoản ADMIN mở được /revenue-management_admin và /user-management_admin", async () => {
      await seedAuthSession(page, "ADMIN");
      await page.goto("/revenue-management_admin");
      await expect(page.getByRole("heading", { name: "Thống kê" })).toBeVisible();
      await expect(page.getByRole("button", { name: "Xuất Excel" })).toBeVisible();
      await expect(page.getByText(/Không tải được dữ liệu doanh thu/i)).toHaveCount(0);

      await page.goto("/user-management_admin");
      await expect(page.getByRole("heading", { name: "Người dùng hệ thống" })).toBeVisible();
      await expect(page.getByRole("cell", { name: "admin", exact: true })).toBeVisible();
    });

    await runStep("Tài khoản STAFF truy cập /revenue-management_admin bị chuyển về trang Staff", async () => {
      await seedAuthSession(page, "STAFF");
      await page.goto("/revenue-management_admin");
      await expect(page).toHaveURL(/\/table-management_staff$/);
    });
  });
});
