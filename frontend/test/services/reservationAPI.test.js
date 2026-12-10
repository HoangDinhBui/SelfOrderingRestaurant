import { beforeEach, describe, expect, it, vi } from "vitest";

const { authAPI, publicAPI } = vi.hoisted(() => ({
  authAPI: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
  },
  publicAPI: {
    get: vi.fn(),
  },
}));

vi.mock("../../src/axiosConfig", () => ({
  authAPI,
  publicAPI,
  default: authAPI,
}));

import {
  cancelReservation,
  changeReservationTable,
  checkInReservation,
  confirmReservation,
  createManualReservation,
  createReservation,
  errorMessage,
  getMenuDishes,
  getPublicTables,
  listReservations,
  rejectReservation,
} from "../../src/services/reservationAPI";

describe("reservationAPI", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("gọi đúng endpoint công khai cho đặt bàn, danh sách bàn và thực đơn", async () => {
    authAPI.post.mockResolvedValue({ data: { orderId: 12, status: "SCHEDULED" } });
    publicAPI.get.mockResolvedValueOnce({ data: [{ tableNumber: 1 }] });
    publicAPI.get.mockResolvedValueOnce({ data: [{ dishId: 5 }] });

    const created = await createReservation({ customerName: "Lan" });
    const tables = await getPublicTables();
    const dishes = await getMenuDishes();

    expect(authAPI.post).toHaveBeenCalledWith("/api/reservations", { customerName: "Lan" });
    expect(publicAPI.get).toHaveBeenNthCalledWith(1, "/api/reservations/tables");
    expect(publicAPI.get).toHaveBeenNthCalledWith(2, "/api/dishes");
    expect(created).toEqual({ orderId: 12, status: "SCHEDULED" });
    expect(tables).toEqual([{ tableNumber: 1 }]);
    expect(dishes).toEqual([{ dishId: 5 }]);
  });

  it("gọi các endpoint quản lý đặt bàn cho nhân viên/admin", async () => {
    authAPI.get.mockResolvedValue({ data: [{ orderId: 1 }] });
    authAPI.post.mockResolvedValue({ data: { orderId: 2, status: "CONFIRMED" } });
    authAPI.put.mockResolvedValue({ data: { ok: true } });

    await expect(listReservations({ date: "2026-12-02", status: "CONFIRMED" })).resolves.toEqual([{ orderId: 1 }]);
    expect(authAPI.get).toHaveBeenCalledWith("/api/reservations", {
      params: { date: "2026-12-02", status: "CONFIRMED" },
    });

    await listReservations();
    expect(authAPI.get).toHaveBeenLastCalledWith("/api/reservations", {
      params: { date: undefined, status: undefined },
    });

    await createManualReservation({ tableId: 3 });
    expect(authAPI.post).toHaveBeenCalledWith("/api/reservations/manual", { tableId: 3 });

    await confirmReservation(10);
    await rejectReservation(10);
    await checkInReservation(10);
    await cancelReservation(10);
    await changeReservationTable(10, 7);

    expect(authAPI.put).toHaveBeenNthCalledWith(1, "/api/reservations/10/confirm");
    expect(authAPI.put).toHaveBeenNthCalledWith(2, "/api/reservations/10/reject");
    expect(authAPI.put).toHaveBeenNthCalledWith(3, "/api/reservations/10/check-in");
    expect(authAPI.put).toHaveBeenNthCalledWith(4, "/api/reservations/10/cancel");
    expect(authAPI.put).toHaveBeenNthCalledWith(5, "/api/reservations/10/table", { tableId: 7 });
  });

  it("trích xuất thông báo lỗi từ response backend hoặc dùng fallback", () => {
    expect(errorMessage({ response: { data: { message: "Trùng khung giờ" } } })).toBe("Trùng khung giờ");
    expect(errorMessage({ response: { data: { error: "Bad Request" } } })).toBe("Bad Request");
    expect(errorMessage({}, "Lỗi tùy chọn")).toBe("Lỗi tùy chọn");
    expect(errorMessage(null)).toBe("Có lỗi xảy ra, vui lòng thử lại.");
  });
});
