import { beforeEach, describe, expect, it, vi } from "vitest";

const { api } = vi.hoisted(() => ({
  api: {
    post: vi.fn(),
  },
}));

vi.mock("../../src/axiosConfig", () => ({
  default: api,
  authAPI: api,
}));

import authService from "../../src/services/authService";

describe("authService", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
  });

  it("login thành công lưu token và thông tin người dùng vào localStorage", async () => {
    api.post.mockResolvedValue({
      data: {
        accessToken: "acc-1",
        refreshToken: "ref-1",
        username: "admin1",
        userType: "ADMIN",
      },
    });

    const data = await authService.login("admin1", "123456");

    expect(api.post).toHaveBeenCalledWith("/api/auth/login", { login: "admin1", password: "123456" });
    expect(data.accessToken).toBe("acc-1");
    expect(authService.getCurrentUser()).toEqual({ username: "admin1", userType: "ADMIN" });
    expect(authService.isAuthenticated()).toBe(true);
    expect(authService.hasRole("ADMIN")).toBe(true);
    expect(authService.hasRole("STAFF")).toBe(false);
  });

  it("login map lỗi 401, 400 và lỗi chung sang tiếng Việt", async () => {
    api.post.mockRejectedValueOnce({ response: { status: 401 } });
    await expect(authService.login("a", "b")).rejects.toThrow("Sai tên đăng nhập hoặc mật khẩu.");

    api.post.mockRejectedValueOnce({ response: { status: 400, data: { message: "Thiếu mật khẩu" } } });
    await expect(authService.login("a", "")).rejects.toThrow("Thiếu mật khẩu");

    api.post.mockRejectedValueOnce({ response: { status: 400 } });
    await expect(authService.login("a", "")).rejects.toThrow("Yêu cầu đăng nhập không hợp lệ.");

    api.post.mockRejectedValueOnce({ response: { status: 500 } });
    await expect(authService.login("a", "b")).rejects.toThrow("Đăng nhập thất bại. Vui lòng thử lại.");
  });

  it("googleLogin lưu phiên khi thành công và báo lỗi tiếng Việt khi thất bại", async () => {
    api.post.mockResolvedValueOnce({
      data: { accessToken: "g-acc", refreshToken: "g-ref", username: "staff1", userType: "STAFF" },
    });
    await authService.googleLogin("token-id");
    expect(api.post).toHaveBeenCalledWith("/auth/staff/google-login", { tokenId: "token-id" });
    expect(localStorage.getItem("accessToken")).toBe("g-acc");

    api.post.mockRejectedValueOnce({});
    await expect(authService.googleLogin("bad")).rejects.toThrow(
      "Không đăng nhập được bằng Google. Vui lòng thử lại."
    );
  });

  it("logout luôn dọn localStorage kể cả khi API lỗi", async () => {
    localStorage.setItem("accessToken", "acc");
    localStorage.setItem("refreshToken", "ref");
    localStorage.setItem("username", "staff1");
    localStorage.setItem("userType", "STAFF");

    api.post.mockResolvedValueOnce({});
    await expect(authService.logout()).resolves.toEqual({ success: true });
    expect(authService.isAuthenticated()).toBe(false);

    localStorage.setItem("accessToken", "acc");
    localStorage.setItem("refreshToken", "ref");
    api.post.mockRejectedValueOnce(new Error("network"));
    const failRes = await authService.logout();
    expect(failRes.success).toBe(false);
    expect(localStorage.getItem("accessToken")).toBeNull();
  });

  it("forgotPassword và refreshToken xử lý thành công lẫn thất bại", async () => {
    api.post.mockResolvedValueOnce({});
    await expect(authService.forgotPassword("staff1")).resolves.toMatchObject({ success: true });

    api.post.mockRejectedValueOnce({ response: { data: { message: "Email không tồn tại" } } });
    await expect(authService.forgotPassword("x")).rejects.toThrow("Email không tồn tại");

    api.post.mockResolvedValueOnce({ data: { accessToken: "acc-2", refreshToken: "ref-2" } });
    await authService.refreshToken("ref-1");
    expect(localStorage.getItem("accessToken")).toBe("acc-2");
    expect(localStorage.getItem("refreshToken")).toBe("ref-2");

    api.post.mockRejectedValueOnce({});
    await expect(authService.refreshToken("bad")).rejects.toThrow("Không làm mới được phiên đăng nhập.");
  });
});
