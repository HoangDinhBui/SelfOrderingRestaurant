import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";
import {
  authAPI,
  publicAPI,
  login,
  googleLogin,
  logout,
  forgotPassword,
  refreshToken,
  getStaff,
  getDishById,
  createDish,
  updateDish,
  deleteDish,
  getCustomers,
  getCustomerById,
  createCustomer,
  updateCustomer,
  deleteCustomer,
  getTables,
  getTableDishes,
  updateTableStatus,
  getOrders,
  getOrderById,
  createOrder,
  updateOrderStatus,
  initiateVNPayPayment,
  getPaymentStatus,
  getCurrentUser,
  isAuthenticated,
  hasRole,
} from "../../src/services/api";

describe("services/api.js", () => {
  beforeEach(() => {
    localStorage.clear();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("authAPI request interceptor gắn Bearer token cho private route và bỏ qua cho /api/auth/", () => {
    localStorage.setItem("accessToken", "jwt-token-123");
    const reqHandler = authAPI.interceptors.request.handlers[0].fulfilled;

    const privCfg = reqHandler({ url: "/api/admin/staff", headers: {} });
    expect(privCfg.headers.Authorization).toBe("Bearer jwt-token-123");
    expect(privCfg.headers["Content-Type"]).toBe("application/json");

    const pubCfg = reqHandler({ url: "/api/auth/login", headers: {} });
    expect(pubCfg.headers.Authorization).toBeUndefined();

    const fd = new FormData();
    const formCfg = reqHandler({ url: "/api/admin/dishes", headers: { "Content-Type": "application/json" }, data: fd });
    expect(formCfg.headers["Content-Type"]).toBeUndefined();
  });

  it("publicAPI request interceptor xóa Content-Type khi gửi FormData và giữ JSON mặc định", () => {
    const reqHandler = publicAPI.interceptors.request.handlers[0].fulfilled;
    const jsonCfg = reqHandler({ url: "/api/orders", headers: {}, data: { a: 1 } });
    expect(jsonCfg.headers["Content-Type"]).toBe("application/json");

    const fdCfg = reqHandler({ url: "/api/upload", headers: { "Content-Type": "application/json" }, data: new FormData() });
    expect(fdCfg.headers["Content-Type"]).toBeUndefined();
  });

  it("login, googleLogin, forgotPassword và refreshToken gọi đúng endpoint publicAPI", async () => {
    const postSpy = vi.spyOn(publicAPI, "post").mockResolvedValue({ data: { accessToken: "t1" } });

    expect(await login("admin", "123456")).toEqual({ accessToken: "t1" });
    expect(postSpy).toHaveBeenCalledWith("/api/auth/login", { login: "admin", password: "123456" });

    expect(await googleLogin("gid-1")).toEqual({ accessToken: "t1" });
    expect(postSpy).toHaveBeenCalledWith("/api/auth/staff/google-login", { idToken: "gid-1" });

    await forgotPassword({ username: "staff1", email: "s@test.vn" });
    expect(postSpy).toHaveBeenCalledWith("/api/auth/forgot-password", { username: "staff1", email: "s@test.vn" });

    expect(await refreshToken("ref-1")).toEqual({ accessToken: "t1" });
    expect(postSpy).toHaveBeenCalledWith("/api/auth/refresh-token", { refreshToken: "ref-1" });
  });

  it("logout luôn dọn sạch localStorage cả khi thành công lẫn khi lỗi", async () => {
    localStorage.setItem("accessToken", "a1");
    localStorage.setItem("refreshToken", "r1");
    localStorage.setItem("username", "admin");
    localStorage.setItem("userType", "ADMIN");

    vi.spyOn(authAPI, "post").mockResolvedValueOnce({ data: { ok: true } });
    expect(await logout()).toEqual({ ok: true });
    expect(localStorage.getItem("accessToken")).toBeNull();
    expect(localStorage.getItem("userType")).toBeNull();

    localStorage.setItem("accessToken", "a2");
    vi.spyOn(authAPI, "post").mockRejectedValueOnce(new Error("offline"));
    await expect(logout()).rejects.toThrow("offline");
    expect(localStorage.getItem("accessToken")).toBeNull();
  });

  it("các hàm nhân viên & món ăn gọi đúng endpoint authAPI", async () => {
    vi.spyOn(authAPI, "get").mockResolvedValue({ data: [{ id: 1 }] });
    vi.spyOn(authAPI, "post").mockResolvedValue({ data: { id: 2 } });
    vi.spyOn(authAPI, "put").mockResolvedValue({ data: { id: 2, updated: true } });
    vi.spyOn(authAPI, "delete").mockResolvedValue({ data: { deleted: true } });

    expect(await getStaff()).toEqual([{ id: 1 }]);
    expect(await getDishById(5)).toEqual([{ id: 1 }]);
    expect(await createDish({ name: "Phở" })).toEqual({ id: 2 });
    expect(await updateDish(2, { name: "Phở bò" })).toEqual({ id: 2, updated: true });
    expect(await deleteDish(2)).toEqual({ deleted: true });
  });

  it("các hàm khách hàng, bàn ăn và đơn hàng gọi đúng endpoint REST", async () => {
    vi.spyOn(publicAPI, "get").mockResolvedValue({ data: [{ id: 10 }] });
    vi.spyOn(publicAPI, "post").mockResolvedValue({ data: { id: 11 } });
    vi.spyOn(authAPI, "get").mockResolvedValue({ data: [{ tableNumber: 1 }] });
    vi.spyOn(authAPI, "put").mockResolvedValue({ data: { ok: true } });
    vi.spyOn(authAPI, "delete").mockResolvedValue({ data: { ok: true } });

    expect(await getCustomers()).toEqual([{ id: 10 }]);
    expect(await getCustomerById(10)).toEqual([{ id: 10 }]);
    expect(await createCustomer({ fullname: "An" })).toEqual({ id: 11 });
    expect(await updateCustomer(10, { fullname: "Bình" })).toEqual({ ok: true });
    expect(await deleteCustomer(10)).toEqual({ ok: true });

    expect(await getTables()).toEqual([{ tableNumber: 1 }]);
    expect(await getTableDishes(1)).toEqual([{ tableNumber: 1 }]);
    expect(await updateTableStatus(1, "OCCUPIED")).toEqual({ ok: true });

    expect(await getOrders()).toEqual([{ id: 10 }]);
    expect(await getOrderById(10)).toEqual([{ id: 10 }]);
    expect(await createOrder({ tableId: 1 })).toEqual({ id: 11 });
    expect(await updateOrderStatus(10, "COMPLETED")).toEqual({ ok: true });
  });

  it("initiateVNPayPayment ánh xạ lỗi 400 và 503 sang thông báo tiếng Việt", async () => {
    vi.spyOn(publicAPI, "post")
      .mockResolvedValueOnce({ data: { paymentUrl: "https://vnpay" } })
      .mockRejectedValueOnce({ response: { status: 400, data: "bad" } })
      .mockRejectedValueOnce({ response: { status: 503, data: "down" } });

    expect(await initiateVNPayPayment({ orderId: 1 })).toEqual({ paymentUrl: "https://vnpay" });
    await expect(initiateVNPayPayment({})).rejects.toThrow("Yêu cầu thanh toán không hợp lệ");
    await expect(initiateVNPayPayment({})).rejects.toThrow("Cổng thanh toán không khả dụng");
  });

  it("getPaymentStatus ánh xạ lỗi 404 và 400 sang thông báo tiếng Việt", async () => {
    vi.spyOn(publicAPI, "get")
      .mockResolvedValueOnce({ data: { paymentStatus: "PAID" } })
      .mockRejectedValueOnce({ response: { status: 404 } })
      .mockRejectedValueOnce({ response: { status: 400 } });

    expect(await getPaymentStatus(1)).toEqual({ paymentStatus: "PAID" });
    await expect(getPaymentStatus(99)).rejects.toThrow("Không tìm thấy thanh toán cho mã đơn hàng này");
    await expect(getPaymentStatus(-1)).rejects.toThrow("Yêu cầu trạng thái thanh toán không hợp lệ");
  });

  it("getCurrentUser, isAuthenticated và hasRole đọc chính xác localStorage", () => {
    expect(isAuthenticated()).toBe(false);
    expect(hasRole("ADMIN")).toBe(false);

    localStorage.setItem("accessToken", "tok");
    localStorage.setItem("username", "admin1");
    localStorage.setItem("userType", "ADMIN");

    expect(isAuthenticated()).toBe(true);
    expect(getCurrentUser()).toEqual({ username: "admin1", userType: "ADMIN" });
    expect(hasRole("ADMIN")).toBe(true);
    expect(hasRole("STAFF")).toBe(false);
  });
});
