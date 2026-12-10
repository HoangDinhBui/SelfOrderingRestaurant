import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const { mockClient, requestHandlers } = vi.hoisted(() => {
  const handlers = [];
  const client = {
    get: vi.fn(),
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

import paymentService, {
  confirmPayment,
  getPaymentStatus,
  processCashPayment,
  processPayment,
} from "../../src/services/PaymentService";

describe("PaymentService", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    globalThis.fetch = vi.fn();
    vi.spyOn(console, "error").mockImplementation(() => {});
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("interceptor gắn Authorization Bearer khi có accessToken", () => {
    const { fulfilled } = requestHandlers[0];
    localStorage.setItem("accessToken", "abc");
    expect(fulfilled({ headers: {} }).headers.Authorization).toBe("Bearer abc");
  });

  it("generateReceipt kiểm tra dữ liệu bàn và tải PDF blob theo orderId đầu tiên", async () => {
    await expect(paymentService.generateReceipt(null)).rejects.toThrow("Dữ liệu bàn không hợp lệ");
    await expect(paymentService.generateReceipt({ id: 5, dishes: [] })).rejects.toThrow("Bàn này chưa có đơn nào");

    const pdfBlob = new Blob(["%PDF"]);
    mockClient.get.mockResolvedValueOnce({ data: pdfBlob });

    const res = await paymentService.generateReceipt({
      id: 5,
      dishes: [{ orderId: 101 }, { orderId: 101 }, { orderId: 102 }],
    });

    expect(res).toBe(pdfBlob);
    expect(mockClient.get).toHaveBeenCalledWith("/api/receipts/generate/101", { responseType: "blob" });
  });

  it("downloadReceipt tạo thẻ a, bấm tải xuống và dọn khỏi DOM", () => {
    window.URL.createObjectURL = vi.fn(() => "blob:receipt");
    const clickSpy = vi.fn();
    const removeSpy = vi.fn();
    const setAttrSpy = vi.fn();
    const fakeLink = { href: "", setAttribute: setAttrSpy, click: clickSpy, remove: removeSpy };
    vi.spyOn(document, "createElement").mockReturnValue(fakeLink);
    vi.spyOn(document.body, "appendChild").mockImplementation(() => {});

    paymentService.downloadReceipt(new Blob(["pdf"]), "5");

    expect(setAttrSpy).toHaveBeenCalledWith("download", "table-5-receipt.pdf");
    expect(clickSpy).toHaveBeenCalledTimes(1);
    expect(removeSpy).toHaveBeenCalledTimes(1);
  });

  it("confirmPayment và processPayment gọi fetch POST và xử lý khi !response.ok", async () => {
    localStorage.setItem("accessToken", "staff-tok");
    globalThis.fetch.mockResolvedValueOnce({
      ok: true,
      json: vi.fn().mockResolvedValue({ success: true }),
    });
    await expect(confirmPayment(12)).resolves.toEqual({ success: true });

    globalThis.fetch.mockResolvedValueOnce({
      ok: false,
      json: vi.fn().mockResolvedValue({ message: "Không tìm thấy đơn" }),
    });
    await expect(confirmPayment(12)).rejects.toThrow("Không tìm thấy đơn");

    globalThis.fetch.mockResolvedValueOnce({
      ok: true,
      json: vi.fn().mockResolvedValue({ paymentUrl: "https://vnpay" }),
    });
    await expect(processPayment({ orderId: 12, paymentMethod: "VNPAY" })).resolves.toEqual({
      paymentUrl: "https://vnpay",
    });

    globalThis.fetch.mockResolvedValueOnce({
      ok: false,
      json: vi.fn().mockResolvedValue({}),
    });
    await expect(processPayment({ orderId: 12 })).rejects.toThrow("Không xử lý được thanh toán");
  });

  it("getPaymentStatus và processCashPayment trả JSON/text hoặc ném lỗi khi response fail", async () => {
    globalThis.fetch.mockResolvedValueOnce({
      ok: true,
      json: vi.fn().mockResolvedValue({ paymentStatus: "PAID" }),
    });
    await expect(getPaymentStatus(77)).resolves.toEqual({ paymentStatus: "PAID" });

    globalThis.fetch.mockResolvedValueOnce({
      ok: false,
      text: vi.fn().mockResolvedValue("Order not found"),
    });
    await expect(getPaymentStatus(77)).rejects.toThrow("Order not found");

    globalThis.fetch.mockResolvedValueOnce({
      ok: true,
      text: vi.fn().mockResolvedValue("Cash payment recorded"),
    });
    await expect(processCashPayment(77)).resolves.toBe("Cash payment recorded");

    globalThis.fetch.mockResolvedValueOnce({
      ok: false,
      text: vi.fn().mockResolvedValue(""),
    });
    await expect(processCashPayment(77)).rejects.toThrow("Không xử lý được thanh toán tiền mặt");
  });
});
