import { afterEach, describe, expect, it } from "vitest";
import { authHeaders, BACKEND_URL, BACKEND_WS_URL } from "../../src/config";

describe("config", () => {
  afterEach(() => {
    localStorage.clear();
  });

  it("tạo BACKEND_WS_URL khớp giao thức của BACKEND_URL", () => {
    expect(BACKEND_URL.endsWith("/")).toBe(false);
    expect(BACKEND_WS_URL.startsWith("ws")).toBe(true);
  });

  it("authHeaders trả Authorization Bearer khi có token và rỗng khi chưa đăng nhập", () => {
    expect(authHeaders()).toEqual({});
    localStorage.setItem("accessToken", "jwt-token-123");
    expect(authHeaders()).toEqual({ Authorization: "Bearer jwt-token-123" });
  });
});
