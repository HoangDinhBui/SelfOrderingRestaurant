import { describe, it, expect } from "vitest";
import { parseTableQrPayload } from "../../src/utils/qrTableParser";

describe("parseTableQrPayload (CAT-92 / BUG-006)", () => {
  it("parses full web table URLs", () => {
    expect(parseTableQrPayload("https://restaurant.app/table/5")).toBe("5");
    expect(parseTableQrPayload("http://localhost:5173/table/12/")).toBe("12");
  });

  it("parses query-string tableNumber URLs", () => {
    expect(parseTableQrPayload("https://restaurant.app/captive-portal?tableNumber=8")).toBe("8");
    expect(parseTableQrPayload("/menu_cus?tableNumber=3")).toBe("3");
  });

  it("parses Android selfordering deep links", () => {
    expect(parseTableQrPayload("selfordering://table?tableId=9&label=A9")).toBe("9");
    expect(parseTableQrPayload("selfordering://table?tableNumber=4")).toBe("4");
  });

  it("parses JSON payloads", () => {
    expect(parseTableQrPayload('{"tableId": 7}')).toBe("7");
    expect(parseTableQrPayload('{"tableNumber": "15"}')).toBe("15");
  });

  it("rejects invalid, empty, zero, negative, or unrelated payloads", () => {
    expect(parseTableQrPayload("")).toBeNull();
    expect(parseTableQrPayload(null)).toBeNull();
    expect(parseTableQrPayload("https://google.com")).toBeNull();
    expect(parseTableQrPayload("https://restaurant.app/table/0")).toBeNull();
    expect(parseTableQrPayload("https://restaurant.app/table/-2")).toBeNull();
    expect(parseTableQrPayload('{"tableId": "abc"}')).toBeNull();
    expect(parseTableQrPayload("random-text")).toBeNull();
  });
});
