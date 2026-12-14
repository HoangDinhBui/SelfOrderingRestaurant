import { expect, test } from "@playwright/test";
import { installApiMocks, seedAuthSession } from "./support/mockApi";

test("Sắp bàn theo số, sửa sức chứa, xóa bàn trống và đặt lịch theo ngày Việt Nam", async ({ page }) => {
  let tables = [11, 5, 2].map((number) => ({ table_id: number, status: "AVAILABLE", capacity: 4 }));
  const updates = [];
  const deletions = [];
  let reservation;
  await seedAuthSession(page, "ADMIN");
  await installApiMocks(page, async ({ path, method, json, req, route }) => {
    if (path === "/api/admin/tables" && method === "GET") {
      await json(tables);
      return true;
    }
    if (path === "/api/admin/tables/2" && method === "PUT") {
      const body = req.postDataJSON();
      updates.push(body);
      tables = tables.map((table) => table.table_id === 2 ? { ...table, ...body } : table);
      await json(tables.find((table) => table.table_id === 2));
      return true;
    }
    if (path === "/api/admin/tables/11" && method === "DELETE") {
      deletions.push(11);
      tables = tables.filter((table) => table.table_id !== 11);
      await route.fulfill({ status: 204 });
      return true;
    }
    if (path === "/api/reservations/manual" && method === "POST") {
      reservation = req.postDataJSON();
      await json({ orderId: "600", ...reservation }, 201);
      return true;
    }
    return false;
  });

  await page.goto("/table-management_admin");
  await expect(page.getByText(/^Bàn (02|05|11)$/)).toHaveText(["Bàn 02", "Bàn 05", "Bàn 11"]);
  await page.getByRole("button", { name: "Đặt món thủ công", exact: true }).click();
  const tablePicker = page.getByLabel("Bàn phục vụ");
  await expect(tablePicker.locator("option").nth(1)).toHaveAttribute("value", "2");
  await expect(tablePicker.locator("option").nth(2)).toHaveAttribute("value", "5");
  await expect(tablePicker.locator("option").nth(3)).toHaveAttribute("value", "11");
  await page.getByRole("button", { name: "Đóng", exact: true }).click();

  await page.getByRole("button", { name: "Sửa bàn", exact: true }).click();
  const editor = page.getByRole("dialog", { name: "Chỉnh sửa danh sách bàn" });
  await expect(editor.getByRole("combobox")).toHaveCount(0);
  await editor.getByRole("spinbutton").first().fill("8");
  await editor.getByRole("button", { name: "Lưu thay đổi" }).click();
  await expect(editor).toBeHidden();
  expect(updates).toEqual([{ capacity: 8 }]);

  await page.getByRole("button", { name: "Sửa bàn", exact: true }).click();
  await editor.getByTitle("Xóa bàn").last().click();
  await editor.getByRole("alertdialog").getByRole("button", { name: "Xác nhận xóa" }).click();
  await expect(editor.getByRole("status")).toContainText("Đã xóa bàn 11");
  await expect(editor.getByText("Bàn 11", { exact: true })).toHaveCount(0);
  expect(deletions).toEqual([11]);
  await editor.getByRole("button", { name: "Hủy", exact: true }).click();

  await page.getByRole("button", { name: "Lịch hẹn" }).click();
  await page.getByRole("button", { name: /Đặt bàn thủ công/ }).click();
  const tomorrow = new Date();
  tomorrow.setDate(tomorrow.getDate() + 1);
  const day = String(tomorrow.getDate()).padStart(2, "0");
  const month = String(tomorrow.getMonth() + 1).padStart(2, "0");
  const year = tomorrow.getFullYear();
  const dateField = page.getByLabel("Ngày dùng bữa");
  await expect(dateField).toHaveValue(/^\d{2}\/\d{2}\/\d{4}$/);
  await dateField.fill(`${day}/${month}/${year}`);
  await page.getByLabel("Tên khách hàng").fill("Khách kiểm thử");
  await page.getByLabel("Số điện thoại").fill("0900000000");
  await page.getByRole("button", { name: "18:00", exact: true }).click();
  await page.getByRole("combobox", { name: "Bàn đặt trước" }).selectOption("2");
  await page.getByRole("button", { name: "Lưu lịch hẹn" }).click();
  await expect.poll(() => reservation?.reservationTime).toBe(`${year}-${month}-${day}T18:00:00`);
});
