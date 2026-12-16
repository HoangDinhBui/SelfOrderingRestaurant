// The cart is stored per table. A single shared "cartData" key made every table opened in the
// same browser show the same cart (6 phở + 2 cam on table 8 also appeared on table 2).
export const CART_KEY_PREFIX = "cartData:table";

export const cartStorageKey = () =>
  `${CART_KEY_PREFIX}${localStorage.getItem("tableNumber") || "1"}`;

// Old builds used one global key; drop it so it cannot leak into whichever table opens next.
export const removeLegacyCart = () => localStorage.removeItem("cartData");
