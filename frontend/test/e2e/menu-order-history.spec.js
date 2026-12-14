import { expect, test } from "@playwright/test";
import { installApiMocks, SAMPLE_DISHES, seedAuthSession } from "./support/mockApi";

test("Khách thấy món đang bán kể cả khi thiếu nguyên liệu", async ({ page }) => {
  const inventoryCalls = [];
  await installApiMocks(page, async ({ path, method, json }) => {
    if (path === "/api/dishes" && method === "GET") {
      await json(SAMPLE_DISHES.map((dish) => dish.dishId === 3 ? { ...dish, status: "AVAILABLE" } : dish));
      return true;
    }
    if (path === "/api/dish_ingredients" || path === "/api/inventory/available") inventoryCalls.push(path);
    return false;
  });
  await page.goto("/menu_cus?tableNumber=5");
  await expect(page.getByText("Bò bít tết (hết hàng)")).toBeVisible();
  const cards = page.getByRole("article");
  const firstCard = await cards.nth(0).boundingBox();
  const secondCard = await cards.nth(1).boundingBox();
  expect(secondCard.x).toBeGreaterThan(firstCard.x);
  expect(inventoryCalls).toEqual([]);
});

test("Admin chọn trạng thái món khi thêm và sửa", async ({ page }) => {
  const submissions = [];
  await seedAuthSession(page, "ADMIN");
  await installApiMocks(page, async ({ path, method, bodyText, json }) => {
    if (method === "POST" && path.startsWith("/api/admin/dishes")) {
      submissions.push({ path, status: bodyText.match(/name="status"\r\n\r\n(\w+)/)?.[1] });
      await json({ message: "Đã lưu món ăn." });
      return true;
    }
    return false;
  });
  await page.goto("/menu-management_admin");
  await page.getByRole("button", { name: "Thêm món", exact: true }).click();
  let dialog = page.getByRole("dialog");
  await expect(dialog.getByLabel("Trạng thái")).toHaveValue("AVAILABLE");
  await dialog.getByLabel("Tên món").fill("Món kiểm thử");
  await dialog.getByLabel("Giá bán (đồng)").fill("35000");
  await dialog.getByLabel("Mô tả").fill("Mô tả món kiểm thử");
  await dialog.getByLabel("Ảnh món", { exact: true }).setInputFiles({
    name: "mon.png", mimeType: "image/png", buffer: Buffer.from("test"),
  });
  await dialog.getByLabel("Trạng thái").selectOption("UNAVAILABLE");
  await dialog.getByRole("button", { name: "Lưu món" }).click();
  await expect(dialog).toBeHidden();

  await page.getByRole("button", { name: "Sửa món Bò bít tết (hết hàng)", exact: true }).click();
  dialog = page.getByRole("dialog");
  await expect(dialog.getByLabel("Trạng thái")).toHaveValue("UNAVAILABLE");
  await dialog.getByLabel("Trạng thái").selectOption("AVAILABLE");
  await dialog.getByRole("button", { name: "Lưu món" }).click();
  await expect(dialog).toBeHidden();
  expect(submissions).toEqual([
    { path: "/api/admin/dishes", status: "UNAVAILABLE" },
    { path: "/api/admin/dishes/3", status: "AVAILABLE" },
  ]);
});

for (const [role, path] of [["STAFF", "/order-history"], ["ADMIN", "/order-history_admin"]]) {
  test(`${role} thấy menu lúc tải và lọc lịch sử theo bàn và ngày thực`, async ({ page }) => {
    let finish;
    const downloads = [];
    const requestGate = new Promise((resolve) => { finish = resolve; });
    await seedAuthSession(page, role);
    await installApiMocks(page, async ({ path: apiPath, bodyText, json, route }) => {
      if (apiPath === "/api/receipts/generate/502") {
        downloads.push(apiPath);
        await route.fulfill({ contentType: "application/pdf", body: "%PDF-1.4" });
        return true;
      }
      if (apiPath !== "/graphql" || !bodyText.includes("OrderHistory")) return false;
      await requestGate;
      await json({ data: { orders: [
        { orderId: "501", tableNumber: 5, orderDate: "2026-12-12T21:41:00", status: "COMPLETED", paymentStatus: "PAID", totalAmount: 50000, items: [] },
        { orderId: "502", tableNumber: 6, orderDate: "2026-12-13T08:22:00", status: "COMPLETED", paymentStatus: "PAID", totalAmount: 60000, items: [] },
        { orderId: "503", tableNumber: 5, orderDate: "2026-12-12T23:00:00", status: "PENDING", paymentStatus: "UNPAID", totalAmount: 70000, items: [] },
      ] } });
      return true;
    });
    await page.goto(path);
    try {
      await expect(page.getByRole("navigation").first()).toBeVisible();
      await expect(page.getByRole("status")).toContainText("Đang tải đơn hàng");
      expect((await page.getByRole("main").boundingBox()).width).toBeGreaterThan(1200);
    } finally {
      finish();
    }
    await expect(page.getByText("12/12/2026 · 21:41")).toBeVisible();
    await expect(page.getByText("#503", { exact: true })).toHaveCount(role === "ADMIN" ? 1 : 0);
    await page.getByRole("searchbox", { name: "Số bàn" }).fill("05");
    await expect(page.getByText("#502", { exact: true })).toHaveCount(0);
    await page.getByLabel("Ngày đặt").fill("2026-12-13");
    await expect(page.getByText("Không tìm thấy đơn hàng.")).toBeVisible();
    await page.getByRole("button", { name: "Xóa bộ lọc" }).click();
    await page.getByLabel("Ngày đặt").fill("2026-12-13");
    await expect(page.getByText("#501", { exact: true })).toHaveCount(0);
    const row = page.getByRole("row").filter({ hasText: "#502" });
    const download = page.waitForEvent("download");
    await row.getByRole("button", { name: "Tải hóa đơn" }).click();
    expect((await download).suggestedFilename()).toBe("hoa-don-502.pdf");
    expect(downloads).toHaveLength(1);
    await row.getByRole("button", { name: "Xem phiếu" }).click();
    const slip = page.getByRole("dialog", { name: "Phiếu đơn #502" });
    await expect(slip).toBeVisible();
    await expect(page.getByRole("button", { name: "Xác nhận thanh toán" })).toHaveCount(0);
    await expect(slip.getByRole("button", { name: "Tải hóa đơn" })).toBeVisible();
  });
}
