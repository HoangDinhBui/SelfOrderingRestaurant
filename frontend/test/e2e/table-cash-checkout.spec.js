import { expect, test } from "@playwright/test";
import { installApiMocks, seedAuthSession } from "./support/mockApi";

for (const [role, entry] of [
  ["STAFF", "order details"],
  ["STAFF", "table card"],
  ["ADMIN", "table card"],
  ["ADMIN", "order details"],
]) {
  test(`${role} settles table cash from ${entry}`, async ({ page }) => {
    const requests = [];
    const transfers = [];
    await installApiMocks(page, async ({ path, method, route, req }) => {
      if (path === "/api/payment/tables/5/cash" && method === "POST") {
        requests.push(req.postDataJSON());
        await route.fulfill({ status: 204 });
        return true;
      }
      if (path === "/api/staff/tables/swap" && method === "POST") {
        transfers.push(Object.fromEntries(new URL(req.url()).searchParams));
        await route.fulfill({ status: 200, body: "OK" });
        return true;
      }
      return false;
    });
    await seedAuthSession(page, role);
    await page.goto(`/table-management_${role.toLowerCase()}`);

    const table = page.getByText("Bàn 05", { exact: true })
      .locator('xpath=ancestor::div[.//button[normalize-space()="Xem món"]][1]');
    const isAdmin = role === "ADMIN";
    await expect(page.getByRole("button", { name: "Thêm bàn", exact: true }))
      .toHaveCount(isAdmin ? 1 : 0);
    await expect(page.getByRole("button", { name: "Sửa bàn", exact: true }))
      .toHaveCount(isAdmin ? 1 : 0);
    await page.getByRole("button", { name: "Chuyển bàn", exact: true }).click();
    await expect(page.getByRole("heading", { name: "Chuyển bàn cho khách" })).toBeVisible();
    await page.getByRole("combobox").nth(0).selectOption("5");
    await page.getByRole("combobox").nth(1).selectOption("1");
    await page.getByRole("button", { name: "Tiếp tục", exact: true }).click();
    await page.getByRole("button", { name: "Xác nhận", exact: true }).click();
    await expect.poll(() => transfers).toEqual([{ tableNumberA: "5", tableNumberB: "1" }]);
    await page.getByRole("button", { name: "Đóng", exact: true }).click();
    if (entry === "order details") {
      await table.getByRole("button", { name: "Xem món", exact: true }).click();
      await page.getByRole("button", { name: "Thanh toán & In bill", exact: true }).click();
    } else {
      await table.getByRole("button", { name: "Thanh toán", exact: true }).click();
    }

    await page.getByRole("button", { name: "Xác nhận thanh toán", exact: true }).click();
    await expect.poll(() => requests).toEqual([["501"]]);
    await expect(page.getByRole("button", { name: "Xác nhận thanh toán", exact: true })).toBeHidden();
  });
}
