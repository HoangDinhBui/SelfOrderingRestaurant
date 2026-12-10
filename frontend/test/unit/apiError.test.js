import { describe, expect, it, vi } from "vitest";
import {
  getApiErrorMessage,
  isNoStaffOnShift,
  NO_STAFF_ON_SHIFT,
  showNoStaffNotice,
} from "../../src/utils/apiError";

describe("apiError", () => {
  describe("getApiErrorMessage", () => {
    it("lấy message từ response.data và bỏ tiền tố tiếng Anh", () => {
      const err = {
        response: {
          data: { message: "Failed to create notification: Không có nhân viên trong ca" },
        },
      };
      expect(getApiErrorMessage(err, "Lỗi mặc định")).toBe("Không có nhân viên trong ca");
    });

    it("lấy field error nếu không có message và bỏ tiền tố Error:", () => {
      const err = { response: { data: { error: "Error: Thiếu số bàn" } } };
      expect(getApiErrorMessage(err, "Fallback")).toBe("Thiếu số bàn");
    });

    it("hỗ trợ body trực tiếp hoặc Error instance", () => {
      expect(getApiErrorMessage({ message: "Trùng khung giờ" }, "Fallback")).toBe("Trùng khung giờ");
      expect(getApiErrorMessage(new Error("Mất kết nối"), "Fallback")).toBe("Mất kết nối");
    });

    it("trả về fallback khi không tìm được thông báo", () => {
      expect(getApiErrorMessage(null, "Có lỗi xảy ra")).toBe("Có lỗi xảy ra");
      expect(getApiErrorMessage({}, "Có lỗi xảy ra")).toBe("Có lỗi xảy ra");
    });
  });

  describe("isNoStaffOnShift", () => {
    it("nhận diện qua mã NO_STAFF_ON_SHIFT ở response.data hoặc root", () => {
      expect(isNoStaffOnShift({ response: { data: { code: NO_STAFF_ON_SHIFT } } })).toBe(true);
      expect(isNoStaffOnShift({ code: NO_STAFF_ON_SHIFT })).toBe(true);
    });

    it("fallback nhận diện theo nội dung tiếng Việt khi thiếu code", () => {
      expect(isNoStaffOnShift(new Error("Hiện không có nhân viên trong ca làm việc"))).toBe(true);
      expect(isNoStaffOnShift(new Error("Lỗi xác thực"))).toBe(false);
    });
  });

  describe("showNoStaffNotice", () => {
    it("phát CustomEvent app:no-staff-on-shift lên window", () => {
      const handler = vi.fn();
      window.addEventListener("app:no-staff-on-shift", handler);
      showNoStaffNotice("Đặt món");
      window.removeEventListener("app:no-staff-on-shift", handler);

      expect(handler).toHaveBeenCalledTimes(1);
      expect(handler.mock.calls[0][0].detail).toEqual({ action: "Đặt món" });
    });
  });
});
