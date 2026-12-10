import { beforeEach, describe, expect, it, vi } from "vitest";

const { authAPI } = vi.hoisted(() => ({
  authAPI: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}));

vi.mock("../../src/axiosConfig", () => ({
  authAPI,
  default: authAPI,
}));

import {
  getPendingAttendance,
  getTodayAttendance,
  manualAttendance,
  reviewAttendance,
  scanAttendance,
} from "../../src/services/attendanceAPI";

describe("attendanceAPI", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it("gửi FormData chứa ảnh và type khi scanAttendance", async () => {
    authAPI.post.mockResolvedValue({ data: { staffName: "Hoàng", type: "CHECK_IN" } });
    const blob = new Blob(["img"], { type: "image/jpeg" });

    const res = await scanAttendance("CHECK_IN", blob);

    expect(res).toEqual({ staffName: "Hoàng", type: "CHECK_IN" });
    expect(authAPI.post).toHaveBeenCalledTimes(1);
    const [url, formData] = authAPI.post.mock.calls[0];
    expect(url).toBe("/api/attendance/scan");
    expect(formData).toBeInstanceOf(FormData);
    expect(formData.get("type")).toBe("CHECK_IN");
    expect(formData.get("image")).toBeTruthy();
  });

  it("gọi manualAttendance, getTodayAttendance, getPendingAttendance và reviewAttendance", async () => {
    authAPI.post.mockResolvedValue({ data: { status: "PENDING" } });
    authAPI.get.mockResolvedValueOnce({ data: { status: "CHECKED_IN" } });
    authAPI.get.mockResolvedValueOnce({ data: [{ id: 7 }] });
    authAPI.patch.mockResolvedValue({});

    await expect(manualAttendance("CHECK_OUT", "Camera hỏng")).resolves.toEqual({ status: "PENDING" });
    expect(authAPI.post).toHaveBeenCalledWith("/api/attendance/manual", {
      type: "CHECK_OUT",
      reason: "Camera hỏng",
    });

    await expect(getTodayAttendance()).resolves.toEqual({ status: "CHECKED_IN" });
    expect(authAPI.get).toHaveBeenNthCalledWith(1, "/api/attendance/today");

    await expect(getPendingAttendance()).resolves.toEqual([{ id: 7 }]);
    expect(authAPI.get).toHaveBeenNthCalledWith(2, "/api/attendance/pending");

    await reviewAttendance(7, true);
    expect(authAPI.patch).toHaveBeenCalledWith("/api/attendance/7/approval", { approved: true });
  });
});
