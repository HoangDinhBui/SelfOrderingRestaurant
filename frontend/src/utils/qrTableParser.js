/**
 * Parses and validates a scanned dining-table QR payload.
 *
 * Supported formats:
 * - Web URLs: https://domain/table/5, /table/5, /captive-portal?tableNumber=5, /menu_cus?tableNumber=5
 * - App deep links: selfordering://table?tableId=5 or selfordering://table?tableNumber=5
 * - JSON payloads: {"tableId": 5} or {"tableNumber": 5}
 *
 * @param {unknown} rawValue Raw string decoded from a QR code
 * @returns {string | null} Positive integer table number as string, or null if invalid
 */
export function parseTableQrPayload(rawValue) {
  if (typeof rawValue !== "string") return null;
  const trimmed = rawValue.trim();
  if (!trimmed) return null;

  const toValidTable = (candidate) => {
    if (candidate === null || candidate === undefined) return null;
    const str = String(candidate).trim();
    if (!/^\d+$/.test(str)) return null;
    const num = Number.parseInt(str, 10);
    return Number.isSafeInteger(num) && num > 0 ? String(num) : null;
  };

  // 1. JSON payload: {"tableId": 5} or {"tableNumber": 5}
  if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
    try {
      const parsed = JSON.parse(trimmed);
      return toValidTable(parsed?.tableNumber ?? parsed?.tableId);
    } catch {
      return null;
    }
  }

  // 2. Relative path: /table/5 or /captive-portal?tableNumber=5
  if (trimmed.startsWith("/")) {
    try {
      const url = new URL(trimmed, "https://selfordering.local");
      const queryTable = url.searchParams.get("tableNumber") ?? url.searchParams.get("tableId");
      if (queryTable !== null) return toValidTable(queryTable);
      const pathMatch = url.pathname.match(/^\/table\/(\d+)\/?$/i);
      if (pathMatch) return toValidTable(pathMatch[1]);
      return null;
    } catch {
      return null;
    }
  }

  // 3. Full URL or custom deep link (http://, https://, selfordering://)
  try {
    const url = new URL(trimmed);
    const protocol = url.protocol.toLowerCase();
    if (protocol !== "http:" && protocol !== "https:" && protocol !== "selfordering:") {
      return null;
    }
    const queryTable = url.searchParams.get("tableNumber") ?? url.searchParams.get("tableId");
    if (queryTable !== null) return toValidTable(queryTable);
    const pathMatch = url.pathname.match(/\/table\/(\d+)\/?$/i);
    if (pathMatch) return toValidTable(pathMatch[1]);
    return null;
  } catch {
    return null;
  }
}
