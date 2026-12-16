import { beforeEach, describe, expect, it } from "vitest";
import { cartStorageKey, removeLegacyCart } from "../../src/utils/cartStorage";

// Giả lập localStorage vì vitest chạy ở môi trường node
beforeEach(() => {
  const store = {};
  globalThis.localStorage = {
    getItem: (k) => (k in store ? store[k] : null),
    setItem: (k, v) => { store[k] = String(v); },
    removeItem: (k) => { delete store[k]; },
  };
});

describe("cartStorageKey", () => {
  it("mỗi bàn có một khóa giỏ hàng riêng", () => {
    localStorage.setItem("tableNumber", "8");
    const table8 = cartStorageKey();
    localStorage.setItem("tableNumber", "2");
    expect(cartStorageKey()).not.toBe(table8);
  });

  it("giỏ của bàn 8 không xuất hiện ở bàn 2", () => {
    localStorage.setItem("tableNumber", "8");
    localStorage.setItem(cartStorageKey(), JSON.stringify({ items: [{ dishId: 1, quantity: 6 }] }));
    localStorage.setItem("tableNumber", "2");
    expect(localStorage.getItem(cartStorageKey())).toBeNull();
  });

  it("quay lại bàn 8 vẫn còn giỏ cũ", () => {
    localStorage.setItem("tableNumber", "8");
    localStorage.setItem(cartStorageKey(), "cart8");
    localStorage.setItem("tableNumber", "2");
    localStorage.setItem("tableNumber", "8");
    expect(localStorage.getItem(cartStorageKey())).toBe("cart8");
  });

  it("chưa có số bàn thì dùng bàn 1", () => {
    expect(cartStorageKey()).toBe("cartData:table1");
  });
});

describe("removeLegacyCart", () => {
  it("xóa khóa giỏ hàng chung kiểu cũ", () => {
    localStorage.setItem("cartData", "old");
    removeLegacyCart();
    expect(localStorage.getItem("cartData")).toBeNull();
  });
});
