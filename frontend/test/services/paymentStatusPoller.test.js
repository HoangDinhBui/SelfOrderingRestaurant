import { describe, it, expect, vi, beforeEach, afterEach } from "vitest";

describe("services/paymentStatusPoller.js", () => {
  beforeEach(() => {
    vi.resetModules();
    vi.useFakeTimers();
    document.body.innerHTML = '<div id="payment-status"></div>';
    globalThis.alert = vi.fn();
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
    document.body.innerHTML = "";
  });

  it("gọi GET /api/payment/payment/status/189 và cập nhật #payment-status khi chuyển sang PAID", async () => {
    globalThis.fetch = vi
      .fn()
      .mockResolvedValueOnce({ ok: true, json: async () => ({ orderId: 189, paymentStatus: "UNPAID" }) })
      .mockResolvedValueOnce({ ok: true, json: async () => ({ orderId: 189, paymentStatus: "PAID" }) });

    await import("../../src/services/paymentStatusPoller.js");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      expect.stringContaining("/api/payment/payment/status/189"),
      expect.objectContaining({ method: "GET" })
    );
    expect(document.getElementById("payment-status").textContent).toBe("");

    await vi.advanceTimersByTimeAsync(5000);
    expect(globalThis.fetch).toHaveBeenCalledTimes(2);
    expect(document.getElementById("payment-status").textContent).toBe(
      "Order 189 Payment Status: PAID"
    );
  });

  it("dừng polling khi chạm ngưỡng maxAttempts (60 lần) và hiện alert quá thời gian", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({ orderId: 189, paymentStatus: "UNPAID" }),
    });

    await import("../../src/services/paymentStatusPoller.js");
    for (let i = 0; i < 61; i++) {
      await vi.advanceTimersByTimeAsync(5000);
    }

    expect(globalThis.alert).toHaveBeenCalledWith(
      "Kiểm tra thanh toán quá thời gian. Vui lòng thử lại sau."
    );
  });

  it("báo lỗi alert và dừng polling khi server trả mã HTTP 500 ở chu kỳ kiểm tra", async () => {
    globalThis.fetch = vi
      .fn()
      .mockResolvedValueOnce({ ok: true, json: async () => ({ orderId: 189, paymentStatus: "UNPAID" }) })
      .mockResolvedValueOnce({ ok: false, status: 500 });

    await import("../../src/services/paymentStatusPoller.js");
    await vi.advanceTimersByTimeAsync(5000);

    expect(globalThis.alert).toHaveBeenCalledWith(
      expect.stringContaining("HTTP error! status: 500")
    );
  });

  it("báo lỗi alert và dừng polling khi fetch gặp lỗi mạng", async () => {
    globalThis.fetch = vi
      .fn()
      .mockResolvedValueOnce({ ok: true, json: async () => ({ orderId: 189, paymentStatus: "UNPAID" }) })
      .mockRejectedValueOnce(new Error("Network down"));

    await import("../../src/services/paymentStatusPoller.js");
    await vi.advanceTimersByTimeAsync(5000);

    expect(globalThis.alert).toHaveBeenCalledWith(
      expect.stringContaining("Network down")
    );
  });
});
