import { useState, useEffect, useCallback } from "react";
import { BACKEND_URL } from "../../config";

const ITEM_STATUS_META = {
  PENDING: {
    label: "Chờ bếp",
    icon: "fa-regular fa-clock",
    badgeClass: "bg-amber-50 text-amber-800 border-amber-200",
  },
  PROCESSING: {
    label: "Đang làm",
    icon: "fa-solid fa-fire-burner",
    badgeClass: "bg-blue-50 text-blue-700 border-blue-200",
  },
  COMPLETED: {
    label: "Đã xong",
    icon: "fa-solid fa-circle-check",
    badgeClass: "bg-emerald-50 text-emerald-700 border-emerald-200",
  },
  CANCELLED: {
    label: "Đã hủy",
    icon: "fa-solid fa-ban",
    badgeClass: "bg-red-50 text-red-600 border-red-200",
  },
};

const getItemStatusMeta = (status) => {
  const key = String(status || "PENDING").toUpperCase();
  return ITEM_STATUS_META[key] || ITEM_STATUS_META.PENDING;
};

const formatOrderTime = (orderDate) => {
  if (!orderDate) return "";
  const parsed = new Date(orderDate);
  if (Number.isNaN(parsed.getTime())) return "";
  return parsed.toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit" });
};

const hasUnfinishedDishes = (order) => {
  const items = Array.isArray(order?.items) ? order.items : [];
  return items.some((item) => {
    const st = String(item?.status || "PENDING").toUpperCase();
    return st === "PENDING" || st === "PROCESSING";
  });
};

const isOrderVisibleToCustomer = (order) => {
  if (!order) return false;
  const isUnpaid = String(order.paymentStatus || "UNPAID").toUpperCase() !== "PAID";
  return isUnpaid || hasUnfinishedDishes(order);
};

const fetchFallbackOrderByGraphQL = async (tableNumber) => {
  const raw =
    localStorage.getItem("latestOrderInfo") || sessionStorage.getItem("latestOrderInfo");
  if (!raw) return [];
  let parsed;
  try {
    parsed = JSON.parse(raw);
  } catch {
    return [];
  }
  const orderId = parsed?.orderId;
  if (!orderId) return [];

  const response = await fetch(`${BACKEND_URL}/graphql`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      query: `
        query GetOrder($orderId: ID!) {
          order(orderId: $orderId) {
            orderId
            customerName
            tableNumber
            status
            totalAmount
            paymentStatus
            orderDate
            items {
              dishId
              dishName
              quantity
              price
              notes
              status
            }
          }
        }
      `,
      variables: { orderId: String(orderId) },
    }),
  });
  if (!response.ok) return [];
  const json = await response.json();
  const order = json?.data?.order;
  if (!order) return [];
  if (String(order.tableNumber) !== String(tableNumber)) return [];
  if (!isOrderVisibleToCustomer(order)) return [];
  return [order];
};

export const fetchActiveTableOrders = async (tableNumber) => {
  if (!tableNumber) return [];
  const res = await fetch(
    `${BACKEND_URL}/api/orders/table/${encodeURIComponent(tableNumber)}/active`
  );
  if (res.ok) {
    const data = await res.json();
    return Array.isArray(data) ? data.filter(isOrderVisibleToCustomer) : [];
  }
  if (res.status === 401 || res.status === 403 || res.status === 404) {
    return fetchFallbackOrderByGraphQL(tableNumber);
  }
  throw new Error(`HTTP ${res.status}`);
};

const TableOrdersModal = ({ open, tableNumber, onClose, onGoToMenu, onGoToPayment, onOrdersLoaded }) => {
  const [orders, setOrders] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const loadTableOrders = useCallback(
    async ({ silent = false } = {}) => {
      if (!tableNumber) return;
      if (!silent) setLoading(true);
      setError(null);
      try {
        const list = await fetchActiveTableOrders(tableNumber);
        setOrders(list);
        onOrdersLoaded?.(list);
      } catch (err) {
        console.error("Failed to load table orders:", err);
        try {
          const fallbackOrders = await fetchFallbackOrderByGraphQL(tableNumber);
          setOrders(fallbackOrders);
          onOrdersLoaded?.(fallbackOrders);
        } catch {
          setError("Không tải được đơn hàng của bàn. Vui lòng thử lại.");
        }
      } finally {
        if (!silent) setLoading(false);
      }
    },
    [tableNumber, onOrdersLoaded]
  );

  useEffect(() => {
    if (!open) return undefined;
    loadTableOrders();
    const timer = setInterval(() => loadTableOrders({ silent: true }), 10000);
    return () => clearInterval(timer);
  }, [open, loadTableOrders]);

  if (!open) return null;

  const activeDishCount = orders.reduce((sum, order) => {
    const items = Array.isArray(order.items) ? order.items : [];
    return (
      sum +
      items.reduce(
        (acc, item) =>
          String(item.status || "").toUpperCase() === "CANCELLED"
            ? acc
            : acc + Number(item.quantity || 0),
        0
      )
    );
  }, 0);

  const totalAmount = orders.reduce((sum, order) => {
    const items = Array.isArray(order.items) ? order.items : [];
    const orderSubTotal = items.reduce((acc, item) => {
      if (String(item.status || "").toUpperCase() === "CANCELLED") return acc;
      return acc + Number(item.price || 0) * Number(item.quantity || 0);
    }, 0);
    return sum + (orderSubTotal > 0 ? orderSubTotal : Number(order.totalAmount || 0));
  }, 0);

  const unpaidOrders = orders.filter(
    (order) => String(order.paymentStatus || "UNPAID").toUpperCase() !== "PAID"
  );
  const primaryUnpaidOrderId =
    unpaidOrders.length > 0 ? unpaidOrders[unpaidOrders.length - 1].orderId : null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/50 p-0 sm:p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="table-orders-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-md max-h-[85vh] flex flex-col rounded-t-3xl sm:rounded-3xl bg-cream border border-line shadow-xl overflow-hidden page-enter"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between bg-card border-b border-line px-5 py-4">
          <div>
            <h2 id="table-orders-title" className="text-lg font-bold text-ink">
              Đơn hàng bàn {tableNumber}
            </h2>
            <p className="text-xs text-ink-muted">
              Theo dõi tình trạng chế biến từng món ăn
            </p>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => loadTableOrders()}
              disabled={loading}
              aria-label="Làm mới đơn hàng"
              className="w-9 h-9 flex items-center justify-center rounded-full border border-line bg-white text-ink-muted hover:text-brand hover:border-brand/40 transition disabled:opacity-50"
            >
              <i
                className={`fa-solid fa-rotate-right text-sm ${loading ? "animate-spin" : ""}`}
                aria-hidden="true"
              />
            </button>
            <button
              type="button"
              onClick={onClose}
              aria-label="Đóng"
              className="w-9 h-9 flex items-center justify-center rounded-full border border-line bg-white text-ink-muted hover:text-ink transition"
            >
              <i className="fa-solid fa-xmark text-base" aria-hidden="true" />
            </button>
          </div>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto px-4 py-4 space-y-3">
          {loading && orders.length === 0 ? (
            <div className="space-y-3">
              {[0, 1].map((idx) => (
                <div
                  key={idx}
                  className="rounded-2xl bg-card border border-line p-4 animate-pulse space-y-2"
                >
                  <div className="h-4 w-1/3 rounded bg-line/70" />
                  <div className="h-3 w-2/3 rounded bg-line/70" />
                  <div className="h-3 w-1/2 rounded bg-line/70" />
                </div>
              ))}
            </div>
          ) : error ? (
            <div className="rounded-2xl bg-red-50 border border-red-200 p-4 text-center">
              <p className="text-sm text-red-700">{error}</p>
              <button
                type="button"
                onClick={() => loadTableOrders()}
                className="mt-3 px-4 py-2 rounded-xl bg-brand text-white text-sm font-semibold hover:bg-brand-hover transition"
              >
                Thử lại
              </button>
            </div>
          ) : orders.length === 0 ? (
            <div className="rounded-2xl bg-card border border-line p-6 text-center">
              <div className="mx-auto mb-3 w-12 h-12 rounded-full bg-brand-soft flex items-center justify-center text-brand">
                <i className="fa-solid fa-receipt text-xl" aria-hidden="true" />
              </div>
              <p className="text-base font-semibold text-ink">
                Bàn {tableNumber} chưa có đơn hàng nào
              </p>
              <p className="mt-1 text-sm text-ink-muted">
                Hãy chọn món từ thực đơn để gửi xuống bếp nhé.
              </p>
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onGoToMenu?.();
                }}
                className="mt-4 w-full h-11 rounded-xl bg-brand text-white text-sm font-semibold hover:bg-brand-hover transition"
              >
                Xem thực đơn & gọi món
              </button>
            </div>
          ) : (
            <>
              {/* Summary Strip */}
              <div className="flex items-center justify-between rounded-2xl bg-brand-soft/70 border border-brand/20 px-4 py-3">
                <div>
                  <span className="text-xs text-ink-muted block">Tổng món đang phục vụ</span>
                  <span className="text-base font-bold text-ink">{activeDishCount} món</span>
                </div>
                <div className="text-right">
                  <span className="text-xs text-ink-muted block">Tạm tính</span>
                  <span className="text-base font-bold text-brand">
                    {totalAmount.toLocaleString("vi-VN")}đ
                  </span>
                </div>
              </div>

              {/* Order Cards */}
              {orders.map((order) => {
                const items = Array.isArray(order.items) ? order.items : [];
                const timeStr = formatOrderTime(order.orderDate);
                return (
                  <div
                    key={order.orderId}
                    className="rounded-2xl bg-card border border-line p-4 shadow-sm"
                  >
                    <div className="flex items-center justify-between gap-2 pb-2.5 mb-2.5 border-b border-line">
                      <div className="flex items-center gap-2 min-w-0">
                        <span className="text-sm font-bold text-ink">
                          Đơn #{order.orderId}
                        </span>
                        <span
                          className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                            String(order.paymentStatus || "").toUpperCase() === "PAID"
                              ? "bg-emerald-50 text-emerald-700"
                              : "bg-amber-50 text-amber-800"
                          }`}
                        >
                          {String(order.paymentStatus || "").toUpperCase() === "PAID"
                            ? "Đã thanh toán"
                            : "Chưa thanh toán"}
                        </span>
                      </div>
                      {timeStr && (
                        <span className="text-xs text-ink-muted shrink-0">
                          <i className="fa-regular fa-clock mr-1" aria-hidden="true" />
                          {timeStr}
                        </span>
                      )}
                    </div>

                    <ul className="divide-y divide-line/70">
                      {items.map((item, idx) => {
                        const statusMeta = getItemStatusMeta(item.status);
                        const isCancelled =
                          String(item.status || "").toUpperCase() === "CANCELLED";
                        const linePrice =
                          Number(item.price || 0) * Number(item.quantity || 0);
                        return (
                          <li
                            key={`${order.orderId}-${item.dishId}-${idx}`}
                            className="py-2.5 first:pt-0 last:pb-0 flex items-start justify-between gap-3"
                          >
                            <div className="min-w-0 flex-1">
                              <div className="flex items-baseline gap-1.5">
                                <span
                                  className={`text-sm font-semibold ${
                                    isCancelled ? "line-through text-ink-muted" : "text-ink"
                                  }`}
                                >
                                  {item.dishName || `Món #${item.dishId}`}
                                </span>
                                <span className="text-xs font-bold text-brand shrink-0">
                                  ×{item.quantity}
                                </span>
                              </div>
                              {item.notes && (
                                <p className="mt-0.5 text-xs text-ink-muted italic break-words">
                                  Ghi chú: {item.notes}
                                </p>
                              )}
                              {linePrice > 0 && (
                                <p className="mt-0.5 text-xs text-ink-muted">
                                  {linePrice.toLocaleString("vi-VN")}đ
                                </p>
                              )}
                            </div>

                            <span
                              className={`shrink-0 inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs font-semibold ${statusMeta.badgeClass}`}
                            >
                              <i className={statusMeta.icon} aria-hidden="true" />
                              {statusMeta.label}
                            </span>
                          </li>
                        );
                      })}
                    </ul>
                  </div>
                );
              })}
            </>
          )}
        </div>

        {/* Footer */}
        {orders.length > 0 && (
          <div
            className={`bg-card border-t border-line px-4 py-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] grid gap-2.5 ${
              primaryUnpaidOrderId ? "grid-cols-2" : "grid-cols-1"
            }`}
          >
            <button
              type="button"
              onClick={() => {
                onClose();
                onGoToMenu?.();
              }}
              className="h-11 rounded-xl border border-brand/30 bg-white text-sm font-semibold text-brand hover:bg-brand-soft transition"
            >
              Gọi thêm món
            </button>
            {primaryUnpaidOrderId && (
              <button
                type="button"
                onClick={() => {
                  onClose();
                  onGoToPayment?.(primaryUnpaidOrderId);
                }}
                className="h-11 rounded-xl bg-brand text-white text-sm font-semibold hover:bg-brand-hover transition"
              >
                Thanh toán
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  );
};

export default TableOrdersModal;
