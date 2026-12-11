import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep } from "./support/mockApi";

function tomorrowIso() {
  const d = new Date();
  d.setDate(d.getDate() + 1);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}

test.describe("Khách hàng - Đặt bàn trước & Đánh giá dịch vụ (SR_008, SR_009)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
  });

  test("SR_008: Đặt bàn trước hợp lệ với ngày mai, giờ 18:00 và Bàn 5", async ({ page }) => {
    await allure.feature("SR_008 - Reservation");
    await allure.severity("critical");

    await runStep("Mở trang Đặt bàn trước và điền thông tin khách", async () => {
      await page.goto("/reservation");
      await expect(page.getByRole("heading", { name: "Đặt bàn trước" })).toBeVisible();

      await page.getByPlaceholder("Nhập tên khách").fill("Trần Minh");
      await page.getByPlaceholder("09xx xxx xxx").fill("0912345678");
      await page.locator('input[type="date"]').fill(tomorrowIso());
      await page.getByRole("button", { name: "18:00", exact: true }).click();
      await page.locator("select").selectOption("5");
    });

    await runStep("Gửi yêu cầu đặt bàn và kiểm tra mã lịch hẹn #301", async () => {
      await page.getByRole("button", { name: "Xác nhận đặt bàn" }).click();
      await expect(page.getByText("Đã gửi yêu cầu đặt bàn!")).toBeVisible();
      await expect(page.getByText("#301")).toBeVisible();
      await expect(page.getByText(/Bàn 5 · 2 khách/)).toBeVisible();
    });
  });

  test("SR_009: Kiểm tra bắt buộc chọn sao và gửi đánh giá 5 sao thành công", async ({ page }) => {
    await allure.feature("SR_009 - Customer Evaluation");
    await allure.severity("normal");

    await runStep("Mở trang Đánh giá và kiểm tra báo lỗi khi chưa chọn sao", async () => {
      await page.goto("/evaluate_cus?orderId=502");
      await page.getByRole("button", { name: "Gửi đánh giá" }).click();
      await expect(page.getByRole("alert")).toContainText("Vui lòng chọn số sao đánh giá.");
    });

    await runStep("Chọn 5 sao, gắn tag tích cực, nhập góp ý và gửi đánh giá", async () => {
      await page.getByRole("radio", { name: "5 sao" }).click();
      await expect(page.getByText("Rất hài lòng")).toBeVisible();
      await page.getByRole("button", { name: "Món ăn ngon" }).click();
      await page.getByLabel(/Góp ý thêm/i).fill("Phục vụ nhanh, đồ ăn nóng hổi.");
      await page.getByRole("button", { name: "Gửi đánh giá" }).click();

      await expect(page.getByRole("heading", { name: "Chân thành cảm ơn quý khách!" })).toBeVisible();
    });
  });

  test("SR_008 (Negative): Validate thiếu tên khách & số điện thoại không hợp lệ khi đặt bàn", async ({ page }) => {
    await allure.feature("SR_008 - Reservation Validation");

    await runStep("Gửi form trống báo thiếu tên khách", async () => {
      await page.goto("/reservation");
      await page.getByRole("button", { name: "Xác nhận đặt bàn" }).click();
      await expect(page.getByText("Vui lòng nhập tên khách.")).toBeVisible();
    });

    await runStep("Nhập tên nhưng SĐT ngắn báo lỗi số điện thoại hợp lệ", async () => {
      await page.getByPlaceholder("Nhập tên khách").fill("Trần Minh");
      await page.getByPlaceholder("09xx xxx xxx").fill("0912");
      await page.getByRole("button", { name: "Xác nhận đặt bàn" }).click();
      await expect(page.getByText("Vui lòng nhập số điện thoại hợp lệ.")).toBeVisible();
    });
  });
});
