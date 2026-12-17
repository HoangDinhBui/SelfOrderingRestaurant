import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep } from "./support/mockApi";

test.describe("Khách hàng - Thực đơn, Giỏ hàng & Thanh toán (SR_003 - SR_007)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
  });

  test("SR_003: Thực đơn lọc danh mục, ẩn món ngừng bán và tìm kiếm", async ({ page }) => {
    await allure.feature("SR_003 - Menu & Search");
    await allure.severity("critical");

    await runStep("Mở thực đơn Bàn 5 và kiểm tra trạng thái bán", async () => {
      await page.goto("/menu_cus?tableNumber=5");
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await expect(page.getByText("Trà đào cam sả")).toBeVisible();
      await expect(page.getByText("Bò bít tết (hết hàng)")).toHaveCount(0);
    });

    await runStep("Lọc theo tab Đồ uống và tìm kiếm món", async () => {
      await page.getByRole("tab", { name: "Đồ uống" }).click();
      await expect(page.getByText("Trà đào cam sả")).toBeVisible();
      await expect(page.getByText("Phở bò đặc biệt")).toHaveCount(0);

      await page.getByRole("tab", { name: "Tất cả" }).click();
      await page.getByLabel("Tìm món").fill("Phở bò");
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await expect(page.getByText("Trà đào cam sả")).toHaveCount(0);
    });
  });

  test("SR_004 & SR_005: Xem chi tiết món, thêm vào giỏ và lưu ghi chú món", async ({ page }) => {
    await allure.feature("SR_004 / SR_005 - Dish Detail & Note");
    await allure.severity("normal");

    await runStep("Mở chi tiết Phở bò, tăng số lượng lên 2 và thêm vào giỏ", async () => {
      await page.goto("/menu_cus?tableNumber=5");
      await page.getByRole("button", { name: "Xem Phở bò đặc biệt" }).click();
      await expect(page).toHaveURL(/\/viewitem\/1$/);
      await expect(page.getByRole("heading", { level: 1, name: "Phở bò đặc biệt" })).toBeVisible();

      await page.getByRole("button", { name: "Tăng số lượng" }).click();
      await expect(page.getByRole("button", { name: /Thêm · 130\.000đ/ })).toBeVisible();
      await page.getByRole("button", { name: /Thêm · 130\.000đ/ }).click();
      await expect(page.getByRole("button", { name: "Đã thêm vào giỏ!" })).toBeVisible();
    });

    await runStep("Mở /note_cus/1, chọn gợi ý + Ít cay và lưu vào giỏ hàng", async () => {
      await page.goto("/note_cus/1");
      await expect(page.getByRole("heading", { name: "Ghi chú cho bếp" })).toBeVisible();
      await page.getByRole("button", { name: "+ Ít cay" }).click();
      await page.getByRole("button", { name: "Lưu ghi chú" }).click();

      const savedCart = await page.evaluate(() => JSON.parse(localStorage.getItem("cartData:table5") || "{}"));
      expect(savedCart.items?.[0]?.notes).toBe("Ít cay");
    });
  });

  test("SR_006: Giỏ hàng sửa ghi chú popup, tăng số lượng và gửi đơn GraphQL thành công", async ({ page }) => {
    await allure.feature("SR_006 - Order Cart & Submit");
    await allure.severity("critical");

    await page.addInitScript(() => {
      localStorage.setItem("tableNumber", "5");
      localStorage.setItem(
        "cartData:table5",
        JSON.stringify({
          items: [{ dishId: 1, dishName: "Phở bò đặc biệt", price: 65000, quantity: 1, notes: "" }],
          totalAmount: 65000,
        })
      );
    });

    await runStep("Kiểm tra giỏ hàng, cập nhật ghi chú popup và tăng số lượng", async () => {
      await page.goto("/order_cus");
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await page.getByRole("button", { name: "Tăng số lượng" }).click();
      await expect(page.getByText(/2 món · Tổng cộng/)).toBeVisible();
      await expect(page.getByText("130.000đ").first()).toBeVisible();

      await page.getByRole("button", { name: /^Ghi chú$/ }).click();
      await page.getByLabel("Ghi chú cho món").fill("Không hành");
      await page.getByRole("button", { name: "Lưu ghi chú" }).click();
      await expect(page.getByText("Không hành")).toBeVisible();
    });

    await runStep("Xác nhận đặt món và kiểm tra thông báo thành công", async () => {
      await page.getByRole("button", { name: "Đặt món" }).click();
      await expect(page.getByRole("heading", { name: "Xác nhận gọi món?" })).toBeVisible();
      await page.getByRole("button", { name: "Xác nhận" }).click();
      await expect(page.getByRole("heading", { name: "Đặt món thành công!" })).toBeVisible();

      const latestOrder = await page.evaluate(() => JSON.parse(localStorage.getItem("latestOrderInfo") || "{}"));
      expect(latestOrder.orderId).toBe("501");
    });
  });

  test("SR_007: Thanh toán tiền mặt & kiểm tra trạng thái đơn đã thanh toán", async ({ page }) => {
    await allure.feature("SR_007 - Customer Payment");
    await allure.severity("critical");

    await runStep("Mở hóa đơn #501 chưa thanh toán, chọn Tiền mặt và bấm Thanh toán", async () => {
      await page.goto("/payment_cus?orderId=501");
      await expect(page.getByRole("heading", { name: "Hóa đơn #501" })).toBeVisible();
      await expect(page.getByText("Chưa thanh toán")).toBeVisible();
      await expect(page.getByRole("button", { name: /Thanh toán 130\.000đ/ })).toBeVisible();

      await page.getByRole("radio", { name: "Tiền mặt" }).click();
      await page.getByRole("button", { name: /Thanh toán 130\.000đ/ }).click();
      await expect(page.getByRole("heading", { name: "Xác nhận thanh toán" })).toBeVisible();
    });

    await runStep("Kiểm tra giao diện khi đơn đã ở trạng thái PAID", async () => {
      await page.route(/\/api\/payment\/payment\/status\/502$/, async (route) => {
        await route.fulfill({
          status: 200,
          contentType: "application/json",
          body: JSON.stringify({
            orderId: 502,
            tableId: 5,
            paymentStatus: "PAID",
            paymentMethod: "VNPAY",
            paymentDate: "2026-12-10T10:30:00",
            totalAmount: 130000,
            items: [{ dishName: "Phở bò đặc biệt", price: 65000, quantity: 2 }],
          }),
        });
      });

      await page.goto("/payment_cus?orderId=502");
      await expect(page.getByRole("heading", { name: "Đơn đã được thanh toán" })).toBeVisible();
      await page.getByRole("button", { name: "Tiếp tục đánh giá" }).click();
      await expect(page).toHaveURL(/\/evaluate_cus\?orderId=502$/);
    });
  });

  test("SR_006 (Edge): Xóa món khỏi giỏ hàng và kiểm tra trạng thái giỏ hàng đang trống", async ({ page }) => {
    await allure.feature("SR_006 - Order Cart Empty & Delete");
    await page.addInitScript(() => {
      localStorage.setItem("tableNumber", "5");
      localStorage.setItem(
        "cartData:table5",
        JSON.stringify({
          items: [{ dishId: 1, dishName: "Phở bò đặc biệt", price: 65000, quantity: 2, notes: "" }],
          totalAmount: 130000,
        })
      );
    });

    await runStep("Mở giỏ hàng, xóa món và xác nhận giao diện Giỏ hàng đang trống", async () => {
      await page.goto("/order_cus");
      await page.getByRole("button", { name: "Giảm số lượng" }).click();
      await expect(page.getByText(/1 món · Tổng cộng/)).toBeVisible();

      await page.getByRole("button", { name: "Xóa Phở bò đặc biệt" }).click();
      await expect(page.getByText("Giỏ hàng đang trống")).toBeVisible();
      await page.getByRole("button", { name: "Xem thực đơn" }).click();
      await expect(page).toHaveURL(/\/menu_cus$/);
    });
  });

  test("SR_007 (VNPay): Chọn thanh toán VNPay tạo liên kết và xác minh callback thành công", async ({ page }) => {
    await allure.feature("SR_007 - VNPay Checkout & Callback");
    let createdVnpayBody = null;
    await page.route(/\/api\/payment\/vnpay$/, async (route) => {
      createdVnpayBody = route.request().postDataJSON();
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({
          paymentUrl: new URL(
            "/payment_cus?orderId=501&vnp_ResponseCode=00&vnp_TransactionStatus=00&vnp_TxnRef=TXN501",
            page.url(),
          ).href,
        }),
      });
    });

    await runStep("Chọn VNPay tại /payment_cus?orderId=501 và xác nhận callback vnpay_payment", async () => {
      await page.goto("/payment_cus?orderId=501");
      await page.getByRole("radio", { name: "VNPay" }).click();
      await page.getByRole("button", { name: /Thanh toán 130\.000đ/ }).click();
      await expect(page).toHaveURL(/\/payment_cus\?orderId=501$/);
      expect(createdVnpayBody?.orderId).toBe(501);
    });
  });
});
