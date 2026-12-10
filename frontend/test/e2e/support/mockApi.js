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
  { tableId: 1, tableNumber: 1, capacity: 4, status: "AVAILABLE" },
  { tableId: 2, tableNumber: 2, capacity: 2, status: "OCCUPIED" },
  { tableId: 5, tableNumber: 5, capacity: 6, status: "AVAILABLE" },
];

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
    if (path === "/api/cart" && method === "GET") return json({ items: [], totalAmount: 0 });
    if (path.startsWith("/api/cart/") && method === "GET") return json({ items: [], totalAmount: 0 });
    if (path === "/api/notifications" && method === "POST") {
      return json({ notificationId: 901, status: "SENT", message: "Notification created" }, 201);
    }
    if (path === "/api/staff/tables" && method === "GET") return json(SAMPLE_TABLES);
    if (path.startsWith("/api/orders") && method === "GET") return json([]);

    return json({ message: "Mocked response", path, method });
  });
}
