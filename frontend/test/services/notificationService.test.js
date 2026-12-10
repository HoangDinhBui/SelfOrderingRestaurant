import { beforeEach, describe, expect, it, vi } from "vitest";

const { mockClient, requestHandlers } = vi.hoisted(() => {
  const handlers = [];
  const client = {
    get: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
    interceptors: {
      request: {
        use: vi.fn((fulfilled, rejected) => {
          handlers.push({ fulfilled, rejected });
        }),
      },
    },
  };
  return { mockClient: client, requestHandlers: handlers };
});

vi.mock("axios", () => ({
  default: {
    create: vi.fn(() => mockClient),
  },
}));

import {
  deleteNotification,
  getCurrentShiftNotifications,
  getNotificationsByTable,
  markNotificationAsRead,
} from "../../src/services/notificationService";

describe("notificationService", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  it("interceptor tự gắn Authorization Bearer nếu có token", () => {
    const { fulfilled } = requestHandlers[0];
    localStorage.setItem("accessToken", "staff-jwt");
    const withToken = fulfilled({ headers: {} });
    expect(withToken.headers.Authorization).toBe("Bearer staff-jwt");

    localStorage.clear();
    const withoutToken = fulfilled({ headers: {} });
    expect(withoutToken.headers.Authorization).toBeUndefined();
  });

  it("getCurrentShiftNotifications trả dữ liệu thành công và xử lý các dạng lỗi API", async () => {
    mockClient.get.mockResolvedValueOnce({ data: [{ id: 1 }] });
    await expect(getCurrentShiftNotifications()).resolves.toEqual([{ id: 1 }]);
    expect(mockClient.get).toHaveBeenCalledWith("/api/notifications/shift/current");

    vi.spyOn(console, "error").mockImplementation(() => {});
    mockClient.get.mockRejectedValueOnce({ response: { data: { error: "Unauthorized" } } });
    await expect(getCurrentShiftNotifications()).resolves.toEqual({ error: "Unauthorized" });

    mockClient.get.mockRejectedValueOnce({ request: {} });
    await expect(getCurrentShiftNotifications()).resolves.toEqual({ error: "Máy chủ không phản hồi" });

    mockClient.get.mockRejectedValueOnce(new Error("Boom"));
    await expect(getCurrentShiftNotifications()).resolves.toEqual({ error: "Boom" });
  });

  it("markNotificationAsRead kiểm tra ID hợp lệ (cho phép 0) và gọi PUT", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    await expect(markNotificationAsRead(null)).resolves.toEqual({ error: "Mã thông báo không hợp lệ" });
    expect(mockClient.put).not.toHaveBeenCalled();

    mockClient.put.mockResolvedValueOnce({ data: { read: true } });
    await expect(markNotificationAsRead(0)).resolves.toEqual({ read: true });
    expect(mockClient.put).toHaveBeenCalledWith("/api/notifications/0/read");
  });

  it("deleteNotification kiểm tra ID hợp lệ và gọi DELETE", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    await expect(deleteNotification(undefined)).resolves.toEqual({ error: "Mã thông báo không hợp lệ" });

    mockClient.delete.mockResolvedValueOnce({ data: { deleted: true } });
    await expect(deleteNotification(5)).resolves.toEqual({ deleted: true });
    expect(mockClient.delete).toHaveBeenCalledWith("/api/notifications/5");
  });

  it("getNotificationsByTable kiểm tra tableId và gọi GET", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});
    await expect(getNotificationsByTable("")).resolves.toEqual({ error: "Mã bàn không hợp lệ" });

    mockClient.get.mockResolvedValueOnce({ data: [{ id: 9 }] });
    await expect(getNotificationsByTable(3)).resolves.toEqual([{ id: 9 }]);
    expect(mockClient.get).toHaveBeenCalledWith("/api/notifications/table/3");
  });
});
