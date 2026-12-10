import { describe, expect, it } from "vitest";
import {
  formatReservationTime,
  formatVnd,
  isAwaitingReservation,
  isOffTable,
  normalizeDish,
  RESERVATION_STATUS_LABEL,
  RESERVATION_WAITING,
  toLocalDateString,
} from "../../src/utils/reservation";

describe("reservation utils", () => {
  it("xác định đúng trạng thái chờ nhận khách và không thuộc bàn", () => {
    expect(RESERVATION_WAITING).toEqual(["SCHEDULED", "CONFIRMED"]);

    expect(isAwaitingReservation({ status: "SCHEDULED" })).toBe(true);
    expect(isAwaitingReservation({ status: "confirmed" })).toBe(true);
    expect(isAwaitingReservation({ status: "PENDING" })).toBe(false);
    expect(isAwaitingReservation(null)).toBe(false);

    expect(isOffTable({ status: "CANCELLED" })).toBe(true);
    expect(isOffTable({ status: "SCHEDULED" })).toBe(true);
    expect(isOffTable({ status: "PROCESSING" })).toBe(false);
  });

  it("chứa đủ nhãn hiển thị trạng thái tiếng Việt", () => {
    expect(RESERVATION_STATUS_LABEL.SCHEDULED).toBe("Chờ duyệt");
    expect(RESERVATION_STATUS_LABEL.CONFIRMED).toBe("Đã xác nhận");
    expect(RESERVATION_STATUS_LABEL.PENDING).toBe("Đã nhận khách");
    expect(RESERVATION_STATUS_LABEL.CANCELLED).toBe("Đã hủy");
  });

  it("định dạng giờ đặt bàn và xử lý đầu vào rỗng/không hợp lệ", () => {
    expect(formatReservationTime("")).toBe("");
    expect(formatReservationTime("invalid-date")).toBe("invalid-date");
    expect(formatReservationTime("2026-12-02T19:05:00")).toBe("19:05 · T4 02/12");
  });

  it("chuyển Date thành chuỗi yyyy-MM-dd theo giờ địa phương", () => {
    const d = new Date(2026, 0, 5, 23, 55, 0);
    expect(toLocalDateString(d)).toBe("2026-01-05");
  });

  it("chuẩn hóa thông tin món ăn từ API", () => {
    expect(
      normalizeDish({
        dishId: 10,
        dishName: "Phở bò",
        price: "55000",
        categoryName: "Món chính",
        description: "Nước dùng đậm đà",
        imageUrl: "/pho.jpg",
        status: "available",
      })
    ).toEqual({
      dishId: 10,
      name: "Phở bò",
      price: 55000,
      categoryName: "Món chính",
      description: "Nước dùng đậm đà",
      imageUrl: "/pho.jpg",
      available: true,
    });

    expect(normalizeDish({ dishId: 11, name: "Trà đào", status: "UNAVAILABLE" })).toEqual({
      dishId: 11,
      name: "Trà đào",
      price: 0,
      categoryName: "Khác",
      description: "",
      imageUrl: "",
      available: false,
    });
  });

  it("định dạng tiền tệ VND", () => {
    expect(formatVnd(50000)).toMatch(/50[.,]000đ/);
    expect(formatVnd(undefined)).toBe("0đ");
  });
});
