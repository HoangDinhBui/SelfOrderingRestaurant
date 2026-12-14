import { expect, test } from "@playwright/test";
import { installApiMocks, seedAuthSession } from "./support/mockApi";

test("Thống kê nhân viên đọc đúng mã, lương và giờ làm theo tháng", async ({ page }) => {
  await seedAuthSession(page, "ADMIN");
  await installApiMocks(page, async ({ path, url, json }) => {
    if (path !== "/api/admin/staff/sorted-by-salary") return false;
    expect(Number(url.searchParams.get("month"))).toBeGreaterThanOrEqual(1);
    await json([{
      staff_id: 12,
      fullname: "Nhân viên kiểm thử",
      salary: 3000000,
      totalWorkingHours: 100,
    }]);
    return true;
  });
  await page.goto("/revenue-management_admin");
  await page.getByRole("button", { name: "Nhân viên", exact: true }).click();
  const row = page.getByRole("row").filter({ hasText: "Nhân viên kiểm thử" });
  await expect(row.getByRole("cell", { name: "12", exact: true })).toBeVisible();
  await expect(row).toContainText("3.000.000");
  await expect(row).toContainText("100 giờ");
  await page.getByLabel("Tháng thống kê").fill("2025-02");
  await expect(page.getByLabel("Tháng thống kê")).toHaveValue("2025-02");
});

for (const role of ["ADMIN", "STAFF"]) {
  test(`${role} tải đánh giá và thử lại khi API lỗi`, async ({ page }) => {
    let failed = false;
    await seedAuthSession(page, role);
    await installApiMocks(page, async ({ path, method, json, req }) => {
      if (path !== "/api/feedback" || method !== "GET") return false;
      expect(req.headers().authorization).toMatch(/^Bearer /);
      if (failed) return false;
      failed = true;
      await json({ message: "Lỗi kiểm thử" }, 500);
      return true;
    });
    await page.goto("/evaluate_admin");
    await expect(page.getByRole("alert")).toContainText("Không tải được đánh giá");
    await page.getByRole("button", { name: "Thử lại" }).click();
    await expect(page.getByRole("heading", { name: "Trần Minh" })).toBeVisible();
    if (role === "ADMIN") {
      await page.getByRole("button", { name: "Đánh dấu đã đọc" }).click();
      await expect(page.getByRole("button", { name: "Đã đọc" })).toBeVisible();
    }
  });
}
