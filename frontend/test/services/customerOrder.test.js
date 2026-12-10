import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import axios from "axios";
import { submitCustomerOrder } from "../../src/services/customerOrder";

vi.mock("axios", () => ({
  default: {
    post: vi.fn(),
  },
}));

describe("customerOrder", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    sessionStorage.clear();
    globalThis.fetch = vi.fn();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("gửi GraphQL createOrder, lưu latestOrderInfo và bắn notification thành công", async () => {
    globalThis.fetch.mockResolvedValue({
      json: vi.fn().mockResolvedValue({ data: { createOrder: 88 } }),
    });
    axios.post.mockResolvedValue({ data: { ok: true } });

    const orderId = await submitCustomerOrder({
      tableId: 5,
      items: [{ dishId: 1, quantity: 2, notes: "Ít hành" }],
      totalAmount: 100000,
    });

    expect(orderId).toBe(88);
    expect(globalThis.fetch).toHaveBeenCalledTimes(1);
    const savedLocal = JSON.parse(localStorage.getItem("latestOrderInfo"));
    const savedSession = JSON.parse(sessionStorage.getItem("latestOrderInfo"));
    expect(savedLocal).toMatchObject({ orderId: 88, amount: 100000, isPaid: false });
    expect(savedSession).toMatchObject({ orderId: 88, amount: 100000 });
    expect(axios.post).toHaveBeenCalledWith(
      expect.stringMatching(/\/api\/notifications$/),
      expect.objectContaining({
        tableNumber: 5,
        orderId: 88,
        type: "NEW_ORDER",
      })
    );
  });

  it("ném lỗi kèm extensions.code khi GraphQL trả errors", async () => {
    globalThis.fetch.mockResolvedValue({
      json: vi.fn().mockResolvedValue({
        errors: [
          {
            message: "Hiện không có nhân viên trong ca",
            extensions: { code: "NO_STAFF_ON_SHIFT" },
          },
        ],
      }),
    });

    await expect(
      submitCustomerOrder({ tableId: 5, items: [{ dishId: 1, quantity: 1 }], totalAmount: 50000 })
    ).rejects.toMatchObject({
      message: "Hiện không có nhân viên trong ca",
      code: "NO_STAFF_ON_SHIFT",
    });
  });

  it("ném lỗi khi server không trả orderId", async () => {
    globalThis.fetch.mockResolvedValue({
      json: vi.fn().mockResolvedValue({ data: { createOrder: null } }),
    });

    await expect(
      submitCustomerOrder({ tableId: 5, items: [], totalAmount: 0 })
    ).rejects.toThrow("Không nhận được mã đơn từ máy chủ");
  });

  it("vẫn trả về orderId nếu bước gửi thông báo nhân viên bị lỗi", async () => {
    globalThis.fetch.mockResolvedValue({
      json: vi.fn().mockResolvedValue({ data: { createOrder: 99 } }),
    });
    axios.post.mockRejectedValue(new Error("Notification offline"));
    const spyErr = vi.spyOn(console, "error").mockImplementation(() => {});

    const orderId = await submitCustomerOrder({
      tableId: 2,
      items: [{ dishId: 3, quantity: 1 }],
      totalAmount: 30000,
    });

    expect(orderId).toBe(99);
    expect(spyErr).toHaveBeenCalled();
  });
});
