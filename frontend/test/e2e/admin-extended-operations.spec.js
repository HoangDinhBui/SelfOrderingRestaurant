import { test, expect } from "@playwright/test";
import * as allure from "allure-js-commons";
import { installApiMocks, runStep, seedAuthSession } from "./support/mockApi";

test.describe("Quản trị mở rộng - Bao phủ 100% route & thao tác CRUD (SR_016 - SR_020)", () => {
  test.beforeEach(async ({ page }) => {
    await installApiMocks(page);
    await seedAuthSession(page, "ADMIN");
  });

  test("SR_016 (Admin Tables): Lọc bàn Đang phục vụ và mở modal Thêm bàn mới", async ({ page }) => {
    await allure.feature("SR_016 - Admin Table Filter & Add Modal");

    await runStep("Lọc trạng thái Đang phục vụ tại /table-management_admin", async () => {
      await page.goto("/table-management_admin");
      await page.getByRole("button", { name: /Đang phục vụ \(1\)/ }).click();
      await expect(page.getByText(/Bàn 05/).first()).toBeVisible();
    });

    await runStep("Mở modal Thêm bàn mới và kiểm tra tiêu đề modal", async () => {
      await page.getByRole("button", { name: /Thêm bàn/i }).click();
      await expect(page.getByRole("heading", { name: "Thêm bàn mới" })).toBeVisible();
    });
  });

  test("SR_017 (Admin Menu): Tìm kiếm món ăn và mở modal Thêm món", async ({ page }) => {
    await allure.feature("SR_017 - Admin Menu Search & Add Modal");

    await runStep("Tìm kiếm món 'Phở bò' tại /menu-management_admin", async () => {
      await page.goto("/menu-management_admin");
      await page.getByRole("searchbox", { name: "Tìm món" }).fill("Phở bò");
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
    });

    await runStep("Mở modal Thêm món tại /menu-management_admin", async () => {
      await page.getByRole("button", { name: "Thêm món" }).click();
      await expect(page.getByRole("heading", { name: "Thêm món" })).toBeVisible();
      await page.getByRole("button", { name: "Hủy" }).click();
    });
  });

  test("SR_018 (Admin Inventory): Mở modal Thêm nguyên liệu vào kho và thêm thành công", async ({ page }) => {
    await allure.feature("SR_018 - Admin Inventory Add");
    let createdPayload = null;
    await page.route(/\/api\/admin\/inventory$/, async (route) => {
      if (route.request().method() === "POST") {
        createdPayload = route.request().postDataJSON();
        return route.fulfill({
          status: 201,
          contentType: "application/json",
          body: JSON.stringify({ id: 2, ingredientId: 10, ingredientName: "Thịt bò", remainingQuantity: 25.5, unit: "kg" }),
        });
      }
      return route.fallback();
    });

    await runStep("Mở modal Thêm nguyên liệu, điền thông tin và bấm Thêm", async () => {
      await page.goto("/inventory-management_admin");
      await page.getByRole("button", { name: "Thêm nguyên liệu" }).click();
      const modal = page.locator("div.fixed").filter({ hasText: "Thêm nguyên liệu vào kho" });
      await expect(modal.getByRole("heading", { name: "Thêm nguyên liệu vào kho" })).toBeVisible();

      await modal.locator("select").nth(0).selectOption("10");
      await modal.getByPlaceholder("Nhập số lượng (VD: 25.5)").fill("25.5");
      await modal.locator("select").nth(1).selectOption("kg");
      await modal.getByRole("button", { name: "Thêm", exact: true }).click();
      await expect(modal).toBeHidden();

      expect(createdPayload?.ingredientId).toBe(10);
      expect(createdPayload?.quantity).toBe(25.5);
    });
  });

  test("SR_019 (Admin Shift Schedule): Mở modal + Phân công nhân viên vào Ca sáng", async ({ page }) => {
    await allure.feature("SR_019 - Admin Shift Assignment");

    await runStep("Mở modal Phân công nhân viên và gán Nguyễn Văn An", async () => {
      await page.goto("/shift-schedule_admin");
      await page.getByRole("button", { name: "+ Phân công" }).first().click();
      await expect(page.getByRole("heading", { name: "Phân công nhân viên" })).toBeVisible();

      const modal = page.locator("div.fixed").filter({ hasText: "Phân công nhân viên" });
      await modal.locator("select").selectOption("2");
      await modal.getByRole("button", { name: "Assign" }).click();
      await expect(modal).toBeHidden();
    });
  });

  test("SR_020 (Admin Users): Tạo người dùng mới qua modal + Thêm người dùng", async ({ page }) => {
    await allure.feature("SR_020 - Admin User Create");
    let createdUser = null;
    await page.route(/\/api\/admin\/users$/, async (route) => {
      if (route.request().method() === "POST") {
        createdUser = route.request().postDataJSON();
        return route.fulfill({
          status: 201,
          contentType: "application/json",
          body: JSON.stringify({ userId: 2, ...createdUser, userStatus: "ACTIVE" }),
        });
      }
      return route.fallback();
    });

    await runStep("Mở modal Thêm người dùng mới, nhập thông tin và Lưu", async () => {
      await page.goto("/user-management_admin");
      await page.getByRole("button", { name: "+ Thêm người dùng" }).click();
      await expect(page.getByRole("heading", { name: "Thêm người dùng mới" })).toBeVisible();

      await page.getByPlaceholder("Tên đăng nhập").fill("staff2");
      await page.getByPlaceholder("Mật khẩu").fill("Pass@123");
      await page.getByRole("button", { name: "Lưu", exact: true }).click();

      expect(createdUser?.username).toBe("staff2");
    });
  });

  test("Admin Staff Management: Hiển thị nhân viên, tìm kiếm & mở form Thêm nhân viên", async ({ page }) => {
    await allure.feature("Admin Staff Management");

    await runStep("Mở /staff-management_admin kiểm tra danh sách và tìm kiếm", async () => {
      await page.goto("/staff-management_admin");
      await expect(page.getByText("Nguyễn Văn An").first()).toBeVisible();
      await page.getByPlaceholder("Tìm theo tên...").fill("Nguyễn");
    });

    await runStep("Mở form Thêm nhân viên mới", async () => {
      await page.getByRole("button", { name: "Thêm nhân viên mới" }).click();
      await expect(page.getByRole("heading", { name: "Thêm nhân viên" })).toBeVisible();
    });
  });

  test("Admin Kitchen & Order History: Nhận món bếp Admin và xem chi tiết hóa đơn", async ({ page }) => {
    await allure.feature("Admin Kitchen & Order History");

    await runStep("Mở /dish-management_admin nhận đơn không phải SCHEDULED sang PROCESSING", async () => {
      await page.goto("/dish-management_admin");
      await expect(page.getByRole("heading", { name: /Theo dõi & Cập nhật Trạng thái Món ăn/i })).toBeVisible();
      await expect(page.getByText("Phở bò đặc biệt")).toBeVisible();
      await expect(page.getByText("Món đặt lịch hẹn")).toHaveCount(0);
      await page.getByRole("button", { name: "Bắt đầu làm" }).first().click();
    });

    await runStep("Mở /order-history_admin xem chi tiết phiếu đơn hàng", async () => {
      await page.goto("/order-history_admin");
      await expect(page.getByRole("heading", { name: "Lịch sử đơn hàng" })).toBeVisible();
      await page.getByRole("button", { name: "Xem phiếu" }).first().click();
      await expect(page.getByRole("heading", { name: /Phiếu đơn #\d+/ })).toBeVisible();
      await page.getByRole("button", { name: "Đóng" }).click();
    });
  });

  test("Admin Evaluate, Profile & Create QR Table: Duyệt đánh giá, hồ sơ & lưu QR bàn 7", async ({ page }) => {
    await allure.feature("Admin Evaluate, Profile & Create QR");

    await runStep("Mở /evaluate_admin lọc theo tên và đánh dấu đã kiểm tra đánh giá", async () => {
      await page.goto("/evaluate_admin");
      await page.getByPlaceholder("Tìm theo tên khách hàng...").fill("Trần Minh");
      await expect(page.getByText("Trần Minh")).toBeVisible();
      await page.getByRole("button", { name: "Đánh dấu đã đọc", exact: true }).click();
      await expect(page.getByRole("button", { name: "Đã đọc", exact: true })).toBeVisible();
    });

    await runStep("Mở /admin-information_admin và bấm Xếp ca làm -> /shift-schedule_admin", async () => {
      await page.goto("/admin-information_admin");
      await expect(page.getByText("Trần Thị Mỹ Dung").first()).toBeVisible();
      await page.getByRole("button", { name: "Xếp ca làm" }).click();
      await expect(page).toHaveURL(/\/shift-schedule_admin$/);
    });

    await runStep("Mở /create-table/7 và tạo lưu mã QR cho Bàn 7", async () => {
      await page.route(/api\.qrserver\.com/, async (route) => {
        await route.fulfill({
          status: 200,
          contentType: "image/png",
          body: Buffer.from("89504e470d0a1a0a0000000d49484452", "hex"),
        });
      });
      page.once("dialog", (dialog) => dialog.accept());

      await page.goto("/create-table/7");
      await expect(page.getByRole("heading", { name: "Tạo Mã QR Cho Bàn" })).toBeVisible();
      await expect(page.getByRole("heading", { name: "Mã QR cho bàn 7" })).toBeVisible();
      await page.getByRole("button", { name: "Tạo và Lưu Mã QR" }).click();
    });
  });

  test("Admin ManualOrderModal: Đặt món thủ công tại quầy và gửi đơn xuống bếp (/api/orders)", async ({ page }) => {
    await allure.feature("SR_016 - ManualOrderModal");
    let orderPayload = null;
    await page.route(/\/api\/orders$/, async (route) => {
      if (route.request().method() === "POST") {
        orderPayload = route.request().postDataJSON();
        return route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(601) });
      }
      return route.fallback();
    });

    await runStep("Mở modal Đặt món thủ công trên /table-management_admin, chọn món và bàn", async () => {
      await page.goto("/table-management_admin");
      await page.getByRole("button", { name: /Đặt món thủ công/i }).click();
      await expect(page.getByRole("heading", { name: "Đặt món thủ công" })).toBeVisible();

      const modal = page.locator("div.fixed").filter({ hasText: "Đặt món thủ công" });
      await modal.getByRole("button", { name: "+ Thêm" }).first().click();
      await modal.locator("select").selectOption("1");
      await modal.getByPlaceholder("Ví dụ: ít cay, nấu mềm cho người lớn tuổi...").fill("Ít hành");
      await modal.getByRole("button", { name: "Đặt món & gửi bếp" }).click();

      await expect(page.getByText(/Đã tạo đơn #601 cho bàn 1/)).toBeVisible();
      expect(orderPayload?.tableId).toBe(1);
      expect(orderPayload?.items?.[0]?.quantity).toBe(1);
    });
  });

  test("Admin ReservationManager: Mở modal Quản lý lịch hẹn và duyệt Chấp nhận lịch SCHEDULED", async ({ page }) => {
    await allure.feature("SR_016 - ReservationManager Approval");
    let confirmed = false;
    await page.route(/\/api\/reservations(\?.*)?$/, async (route) => {
      if (route.request().method() === "GET") {
        const list = confirmed
          ? []
          : [
              {
                orderId: 305,
                customerName: "Phạm Minh Tuấn",
                contactPhone: "0912345678",
                tableNumber: 5,
                guestCount: 4,
                reservationTime: "2026-12-12T18:30:00",
                status: "SCHEDULED",
                items: [],
              },
            ];
        return route.fulfill({ status: 200, contentType: "application/json", body: JSON.stringify(list) });
      }
      return route.fallback();
    });
    await page.route(/\/api\/reservations\/305\/confirm$/, async (route) => {
      confirmed = true;
      return route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify({ orderId: 305, status: "CONFIRMED", tableNumber: 5 }),
      });
    });

    await runStep("Mở modal Lịch hẹn từ sơ đồ bàn Admin và bấm Chấp nhận lịch hẹn #305", async () => {
      await page.goto("/table-management_admin");
      await page.getByRole("button", { name: /Lịch hẹn/i }).click();
      await expect(page.getByRole("heading", { name: "Quản lý lịch hẹn" })).toBeVisible();
      await expect(page.getByText("Phạm Minh Tuấn")).toBeVisible();

      await page.getByRole("button", { name: "Chấp nhận" }).click();
      await expect(page.getByText(/Đã xác nhận lịch hẹn #305/)).toBeVisible();
      expect(confirmed).toBe(true);
    });
  });
});
