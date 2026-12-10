import { beforeEach, describe, expect, it, vi } from "vitest";

const { mockClient, requestHandlers } = vi.hoisted(() => {
  const handlers = [];
  const client = {
    get: vi.fn(),
    post: vi.fn(),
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

import { confirmPayment, getPaymentStatus } from "../../src/services/paymentAPI";

describe("paymentAPI", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  it("interceptor gắn token nếu localStorage có accessToken", () => {
    const { fulfilled } = requestHandlers[0];
    localStorage.setItem("accessToken", "pay-jwt");
    expect(fulfilled({ headers: {} }).headers.Authorization).toBe("Bearer pay-jwt");

    localStorage.clear();
    expect(fulfilled({ headers: {} }).headers.Authorization).toBeUndefined();
  });

  it("confirmPayment gọi API khi có orderId và xử lý đủ nhánh lỗi", async () => {
    vi.spyOn(console, "log").mockImplementation(() => {});
    vi.spyOn(console, "error").mockImplementation(() => {});

    await expect(confirmPayment(null)).resolves.toEqual({
      success: false,
      message: "Mã đơn hàng không hợp lệ",
    });
    expect(mockClient.post).not.toHaveBeenCalled();

    mockClient.post.mockResolvedValueOnce({ data: { status: "PAID" } });
    await expect(confirmPayment(42)).resolves.toEqual({ status: "PAID" });
    expect(mockClient.post).toHaveBeenCalledWith("/api/payment/confirm", { orderId: 42 });

    mockClient.post.mockRejectedValueOnce({ response: { data: { message: "Đã thanh toán" } } });
    await expect(confirmPayment(42)).resolves.toEqual({ message: "Đã thanh toán" });

    mockClient.post.mockRejectedValueOnce({ request: {} });
    await expect(confirmPayment(42)).resolves.toEqual({
      success: false,
      message: "Máy chủ không phản hồi",
    });
  });

  it("getPaymentStatus kiểm tra orderId và trả trạng thái hoặc thông báo lỗi", async () => {
    vi.spyOn(console, "error").mockImplementation(() => {});

    await expect(getPaymentStatus(0)).resolves.toEqual({
      success: false,
      message: "Mã đơn hàng không hợp lệ",
    });

    mockClient.get.mockResolvedValueOnce({ data: { paymentStatus: "UNPAID" } });
    await expect(getPaymentStatus(15)).resolves.toEqual({ paymentStatus: "UNPAID" });
    expect(mockClient.get).toHaveBeenCalledWith("/api/payment/payment/status/15");
  });
});
