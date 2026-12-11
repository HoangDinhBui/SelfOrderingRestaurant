import * as allure from "allure-js-commons";

export const SAMPLE_DISHES = [
  {
    dishId: 1,
    dishName: "Phở bò đặc biệt",
    price: 65000,
    status: "AVAILABLE",
    categoryId: 1,
    categoryName: "Món chính",
    description: "Phở bò tái chín nước dùng ninh xương 12 giờ",
    imageUrl: "/img/TodaySpeacial1.jpg",
  },
  {
    dishId: 2,
    dishName: "Trà đào cam sả",
    price: 35000,
    status: "AVAILABLE",
    categoryId: 2,
    categoryName: "Đồ uống",
    description: "Trà đào tươi mát hương sả",
    imageUrl: "/img/TodaySpeacial1.jpg",
  },
  {
    dishId: 3,
    dishName: "Bò bít tết (hết hàng)",
    price: 185000,
    status: "UNAVAILABLE",
    categoryId: 1,
    categoryName: "Món chính",
    description: "Thịt bò nhập khẩu",
    imageUrl: "/img/TodaySpeacial1.jpg",
  },
];

export const SAMPLE_CATEGORIES = [
  { categoryId: 1, categoryName: "Món chính", status: "ACTIVE" },
  { categoryId: 2, categoryName: "Đồ uống", status: "ACTIVE" },
];

export const SAMPLE_TABLES = [
  { table_id: 1, tableId: 1, tableNumber: 1, capacity: 4, status: "AVAILABLE" },
  { table_id: 2, tableId: 2, tableNumber: 2, capacity: 2, status: "OCCUPIED" },
  { table_id: 5, tableId: 5, tableNumber: 5, capacity: 6, status: "AVAILABLE" },
];

export const SAMPLE_INVENTORY = [
  { ingredientId: 10, ingredientName: "Thịt bò", remainingQuantity: 20, unit: "kg" },
  { ingredientId: 20, ingredientName: "Thăn bò Úc", remainingQuantity: 1, unit: "kg" },
];

export const SAMPLE_DISH_INGREDIENTS = [
  { dishId: 1, ingredientId: 10, quantity: 1 },
  { dishId: 3, ingredientId: 20, quantity: 5 },
];

export async function seedAuthSession(page, role = "STAFF") {
  const payload = Buffer.from(JSON.stringify({ userId: 10, sub: role.toLowerCase(), role })).toString("base64url");
  const fakeJwt = `eyJhbGciOiJIUzI1NiJ9.${payload}.sig`;
  await page.addInitScript(
    ({ token, roleValue }) => {
      localStorage.setItem("accessToken", token);
      localStorage.setItem("refreshToken", "refresh-e2e");
      localStorage.setItem("username", roleValue === "ADMIN" ? "admin" : "staff1");
      localStorage.setItem("userType", roleValue);
      localStorage.setItem("staffId", roleValue === "ADMIN" ? "1" : "2");
      localStorage.setItem("fullname", roleValue === "ADMIN" ? "Quản Trị Viên" : "Nguyễn Văn An");
      localStorage.setItem("userId", "10");
    },
    { token: fakeJwt, roleValue: role }
  );
}

export async function runStep(name, body) {
  return allure.step(name, body);
}

export async function installApiMocks(page, customHandler) {
  if (process.env.E2E_LIVE === "1") return;

  await page.routeWebSocket(/\/ws\//, (ws) => {
    ws.onMessage(() => {});
  });

  await page.route(/https?:\/\/[^/]+\/(api|graphql)(\/|\?|$)/, async (route) => {
    const req = route.request();
    const url = new URL(req.url());
    const path = url.pathname;
    const method = req.method();
    const bodyText = req.postData() || "";

    const json = (data, status = 200) =>
      route.fulfill({
        status,
        contentType: "application/json",
        body: JSON.stringify(data),
      });

    if (customHandler) {
      const handled = await customHandler({ route, req, url, path, method, bodyText, json });
      if (handled === true) return;
    }

    if (path.startsWith("/graphql")) {
      if (bodyText.includes("validateTableNumber")) {
        return json({ data: { validateTableNumber: { isValid: true, correctTableNumber: null, error: null } } });
      }
      if (bodyText.includes("createOrder")) {
        return json({ data: { createOrder: "501" } });
      }
      if (bodyText.includes("GetOrders") || bodyText.includes("orders {")) {
        return json({
          data: {
            orders: [
              {
                orderId: "501",
                tableNumber: 5,
                status: "PENDING",
                paymentStatus: "UNPAID",
                totalAmount: 130000,
                items: [
                  { dishId: "1", dishName: "Phở bò đặc biệt", quantity: 2, notes: "Ít cay", price: 65000, status: "PENDING" },
                ],
              },
              {
                orderId: "599",
                tableNumber: 2,
                status: "SCHEDULED",
                paymentStatus: "UNPAID",
                totalAmount: 65000,
                items: [
                  { dishId: "1", dishName: "Món đặt lịch hẹn", quantity: 1, notes: "", price: 65000, status: "PENDING" },
                ],
              },
            ],
          },
        });
      }
      if (bodyText.includes("updateOrderItemStatus")) {
        return json({
          data: {
            updateOrderItemStatus: {
              orderId: "501",
              tableNumber: 5,
              status: "PROCESSING",
              paymentStatus: "UNPAID",
              totalAmount: 130000,
              items: [
                { dishId: "1", dishName: "Phở bò đặc biệt", quantity: 2, notes: "Ít cay", price: 65000, status: "PROCESSING" },
              ],
            },
          },
        });
      }
      if (bodyText.includes("addDishToOrderCart")) {
        return json({ data: { addDishToOrderCart: { items: [], totalAmount: 0 } } });
      }
      if (bodyText.includes("getDishesByCategory") || bodyText.includes("dishes")) {
        return json({ data: { dishes: SAMPLE_DISHES } });
      }
      if (bodyText.includes("getCart")) {
        return json({ data: { getCart: { items: [] } } });
      }
      return json({ data: {} });
    }

    if (path === "/api/dishes" && method === "GET") return json(SAMPLE_DISHES);
    if (path.match(/^\/api\/dishes\/\d+$/) && method === "GET") {
      const id = Number(path.split("/").pop());
      return json(SAMPLE_DISHES.find((d) => d.dishId === id) || SAMPLE_DISHES[0]);
    }
    if (path === "/api/categories" && method === "GET") return json(SAMPLE_CATEGORIES);
    if (path === "/api/inventory/available" && method === "GET") return json(SAMPLE_INVENTORY);
    if (path === "/api/dish_ingredients" && method === "GET") return json(SAMPLE_DISH_INGREDIENTS);
    if (path === "/api/cart" && method === "GET") return json({ items: [], totalAmount: 0 });
    if (path.startsWith("/api/cart/") && method === "GET") return json({ items: [], totalAmount: 0 });
    if (path === "/api/notifications" && method === "POST") {
      return json({ notificationId: 901, status: "SENT", message: "Notification created" }, 201);
    }
    if (path.startsWith("/api/payment/payment/status/") && method === "GET") {
      const orderId = Number(path.split("/").pop()) || 501;
      return json({
        orderId,
        tableId: 5,
        orderDate: "2026-12-10T10:00:00",
        paymentStatus: "UNPAID",
        transactionStatus: null,
        totalAmount: 130000,
        items: [{ dishName: "Phở bò đặc biệt", price: 65000, quantity: 2, notes: "Ít cay" }],
      });
    }
    if (path === "/api/payment/vnpay" && method === "POST") {
      const origin = url.searchParams.get("origin") || "http://127.0.0.1:4173";
      return json({
        paymentUrl: `${origin}/payment_cus?orderId=501&vnp_ResponseCode=00&vnp_TransactionStatus=00&vnp_TxnRef=TXN501`,
      });
    }
    if (path === "/api/payment/vnpay_payment" && method === "GET") {
      return json({ transactionStatus: "SUCCESS", responseCode: "00", message: "Thanh toán VNPay thành công" });
    }
    if (path === "/api/payment/process" && method === "POST") {
      return json({ success: true, paymentStatus: "UNPAID", transactionStatus: "PENDING" });
    }
    if (path === "/api/payment/confirm" && method === "POST") {
      return json({ success: true, paymentStatus: "PAID", paymentMethod: "CASH" });
    }
    if (path.startsWith("/api/payment/reset/") && method === "POST") {
      return json({ success: true });
    }
    if (path === "/api/reservations/tables" && method === "GET") return json(SAMPLE_TABLES);
    if (path === "/api/reservations" && method === "POST") {
      const payload = JSON.parse(bodyText || "{}");
      return json({
        orderId: 301,
        tableNumber: payload.tableId || 5,
        guestCount: payload.guestCount || 2,
        reservationTime: payload.reservationTime || "2026-12-11T18:00:00",
        contactPhone: payload.contactPhone || "0912345678",
        status: "SCHEDULED",
      }, 201);
    }
    if (path === "/api/reservations" && method === "GET") return json([]);
    if (path === "/api/feedback" && method === "POST") return json({ feedbackId: 88 }, 201);
    if (path === "/api/auth/login" && method === "POST") {
      const creds = JSON.parse(bodyText || "{}");
      const loginName = creds.login || creds.username || "staff1";
      const role = loginName === "admin" ? "ADMIN" : "STAFF";
      const jwtPayload = Buffer.from(JSON.stringify({ userId: 10, sub: loginName })).toString("base64url");
      return json({
        accessToken: `eyJhbGciOiJIUzI1NiJ9.${jwtPayload}.sig`,
        refreshToken: "refresh-e2e",
        username: loginName,
        userType: role,
        staffId: role === "ADMIN" ? 1 : 2,
        fullname: role === "ADMIN" ? "Quản Trị Viên" : "Nguyễn Văn An",
      });
    }
    if (path === "/api/attendance/today" && method === "GET") return json({ status: "NONE" });
    if (path === "/api/attendance/pending" && method === "GET") return json([]);
    if (path === "/api/salary/monthly" && method === "GET") return json([]);
    if (path === "/api/attendance/manual" && method === "POST") {
      return json({ status: "PENDING_MANUAL", message: "Đã ghi nhận chấm công thủ công" });
    }
    if (path === "/api/notifications/shift/current" && method === "GET") {
      return json([
        {
          notificationId: 701,
          tableNumber: 5,
          type: "CALL_STAFF",
          content: "Khách bàn 5 yêu cầu hỗ trợ",
          isRead: false,
          createAt: new Date().toISOString(),
        },
      ]);
    }
    if (path.startsWith("/api/notifications/table/") && method === "GET") return json([]);
    if (path.match(/^\/api\/notifications\/\d+\/read$/) && method === "PUT") {
      return json({ success: true });
    }
    if (path.startsWith("/api/staff/by-username/") && method === "GET") {
      return json({
        staff_id: 2,
        fullname: "Nguyễn Văn An",
        hireDate: "2024-02-01",
        workShift: "Full-time",
        position: "Service staff",
        phone: "0901234567",
        email: "an@bonappetit.vn",
        salary: 7500000,
      });
    }
    if (path === "/api/staff/shifts/available" && method === "GET") {
      return json([{ shiftId: 1, name: "Ca sáng", startTime: "07:00:00", endTime: "14:00:00" }]);
    }
    if (path === "/api/staff/shifts/my-schedule" && method === "GET") return json({});
    if (path === "/api/staff/tables" && method === "GET") return json(SAMPLE_TABLES);
    if (path === "/api/admin/tables" && method === "GET") return json(SAMPLE_TABLES);
    if (path === "/api/admin/inventory" && method === "GET") {
      return json([{ id: 1, ingredientId: 10, ingredientName: "Thịt bò", supplierName: "Thực phẩm Việt", remainingQuantity: 20, unit: "kg", minQuantity: 5, lastUpdated: "2026-12-10T09:00:00" }]);
    }
    if (path === "/api/admin/suppliers" && method === "GET") {
      return json([{ supplierId: 1, name: "Thực phẩm Việt", phone: "0909111222" }]);
    }
    if (path === "/api/admin/ingredient" && method === "GET") {
      return json([{ ingredientId: 10, name: "Thịt bò", unit: "kg" }]);
    }
    if (path === "/api/admin/shifts" && method === "GET") {
      return json([{ shiftId: 1, name: "Ca sáng", startTime: "07:00:00", endTime: "14:00:00" }]);
    }
    if (path === "/api/admin/staff" && method === "GET") {
      return json([{ staff_id: 2, staffId: 2, fullname: "Nguyễn Văn An", position: "Service staff", workShift: "Full-time", salary: 7500000, status: "ACTIVE" }]);
    }
    if (path === "/api/admin/staff/sorted-by-salary" && method === "GET") {
      return json([{ staff_id: 2, staffId: 2, fullname: "Nguyễn Văn An", salary: 7500000, totalHours: 160 }]);
    }
    if (path === "/api/admin/staff-shifts" && method === "GET") return json([]);
    if (path === "/api/admin/staff-shifts/assign" && method === "POST") return json({ success: true });
    if (path === "/api/admin/users" && method === "POST") {
      const body = JSON.parse(bodyText || "{}");
      return json({ userId: 2, username: body.username || "staff2", role: body.role || "STAFF", userStatus: "ACTIVE" }, 201);
    }
    if (path === "/api/admin/inventory" && method === "POST") {
      return json({ id: 2, ingredientId: 10, ingredientName: "Thịt bò", remainingQuantity: 25.5, unit: "kg" }, 201);
    }
    if (path === "/api/admin/dishes" && method === "POST") {
      return json({ dishId: 4, name: "Bún bò Huế", price: 70000, categoryId: 1 }, 201);
    }
    if (path === "/api/qr/upload" && method === "POST") return json({ success: true, message: "Saved QR" });
    if (path.match(/^\/api\/feedback\/\d+\/mark-as-read$/) && method === "PUT") return json({ success: true });
    if (path === "/api/admin/revenue/daily" && method === "GET") {
      return json([{ revenueId: 1, date: "2026-12-10", totalRevenue: 1500000 }]);
    }
    if (path === "/api/admin/revenue/monthly" && method === "GET") {
      return json({ dailyRevenues: [{ revenueId: 1, date: "2026-12-10", totalRevenue: 1500000 }] });
    }
    if (path === "/api/admin/revenue/yearly" && method === "GET") {
      return json({ monthlyRevenues: { Th12: 1500000 } });
    }
    if (path === "/api/admin/users" && method === "GET") {
      return json([{ userId: 1, username: "admin", email: "admin@bonappetit.vn", userType: "ADMIN", status: "ACTIVE" }]);
    }
    if (path === "/api/feedback" && method === "GET") {
      return json([{ id: 1, feedbackId: 1, customerName: "Trần Minh", rating: 5, comment: "Ngon", date: "10/12/2026", time: "10:00", checked: false, isRead: false, createdAt: "2026-12-10T10:00:00" }]);
    }
    if (path.startsWith("/api/orders") && method === "GET") return json([]);

    return json({ message: "Mocked response", path, method });
  });
}
