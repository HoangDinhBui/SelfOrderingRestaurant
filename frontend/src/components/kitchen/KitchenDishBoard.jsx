import React, { useMemo, useState } from "react";
import { useQuery, useMutation, gql } from "@apollo/client";
import { toast } from "react-toastify";
import MenuBar from "../layout/MenuBar";
import { isAwaitingReservation } from "../../utils/reservation";

const GET_KITCHEN_ORDERS = gql`
  query GetKitchenOrders {
    orders {
      orderId
      tableNumber
      status
      paymentStatus
      totalAmount
      items {
        dishId
        dishName
        quantity
        notes
        price
        status
      }
    }
  }
`;

const UPDATE_ORDER_ITEM_STATUS = gql`
  mutation UpdateOrderItemStatus(
    $orderId: ID!
    $dishId: ID!
    $status: String!
  ) {
    updateOrderItemStatus(orderId: $orderId, dishId: $dishId, status: $status) {
      orderId
      tableNumber
      status
      paymentStatus
      totalAmount
      items {
        dishId
        dishName
        quantity
        notes
        price
        status
      }
    }
  }
`;

const normalizeDishStatus = (rawStatus) => {
  const s = (rawStatus || "PENDING").toString().toUpperCase().trim();
  if (["COMPLETED", "DONE", "SERVED", "HOAN_THANH", "HOÀN THÀNH"].includes(s)) {
    return "COMPLETED";
  }
  if (["PROCESSING", "COOKING", "PREPARING", "IN_PROGRESS", "DANG_LAM", "ĐANG LÀM"].includes(s)) {
    return "PROCESSING";
  }
  if (["CANCELLED", "CANCELED", "HUY", "ĐÃ HỦY"].includes(s)) {
    return "CANCELLED";
  }
  return "PENDING";
};

const STATUS_TABS = [
  { key: "ALL", label: "Tất cả" },
  { key: "PENDING", label: "Chưa làm" },
  { key: "PROCESSING", label: "Đang làm" },
  { key: "COMPLETED", label: "Đã xong" },
];

const STATUS_META = {
  PENDING: {
    label: "Chưa làm",
    badgeClass: "bg-[#FFEDD5] text-[#C2410C] border border-[#FDBA74]",
    dotClass: "bg-[#EA580C]",
    nextStatus: "PROCESSING",
    nextLabel: "Bắt đầu làm",
    nextBtnClass:
      "bg-[#EA580C] hover:bg-[#C2410C] text-white shadow-xs",
  },
  PROCESSING: {
    label: "Đang làm",
    badgeClass: "bg-[#FEF3C7] text-[#B45309] border border-[#FCD34D]",
    dotClass: "bg-[#F59E0B] animate-pulse",
    nextStatus: "COMPLETED",
    nextLabel: "Hoàn thành",
    nextBtnClass:
      "bg-[#059669] hover:bg-[#047857] text-white shadow-xs",
  },
  COMPLETED: {
    label: "Đã xong",
    badgeClass: "bg-[#D1FAE5] text-[#047857] border border-[#6EE7B7]",
    dotClass: "bg-[#10B981]",
    nextStatus: null,
    nextLabel: null,
    nextBtnClass: "",
  },
};

const KitchenDishBoard = ({ title = "Quản lý món ăn" }) => {
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [tableSearch, setTableSearch] = useState("");
  const [updatingKey, setUpdatingKey] = useState(null);
  const [itemToCancel, setItemToCancel] = useState(null);

  const { loading, error, data, refetch } = useQuery(GET_KITCHEN_ORDERS, {
    fetchPolicy: "cache-and-network",
    pollInterval: 15000,
    onError: (err) => {
      toast.error(`Không tải được danh sách món: ${err.message}`);
    },
  });

  const [updateOrderItemStatus] = useMutation(UPDATE_ORDER_ITEM_STATUS, {
    update(cache, { data: mutationData }) {
      const updatedOrder = mutationData?.updateOrderItemStatus;
      if (!updatedOrder) return;
      try {
        const existing = cache.readQuery({ query: GET_KITCHEN_ORDERS });
        if (!existing?.orders) return;
        cache.writeQuery({
          query: GET_KITCHEN_ORDERS,
          data: {
            orders: existing.orders.map((ord) =>
              Number(ord.orderId) === Number(updatedOrder.orderId)
                ? updatedOrder
                : ord
            ),
          },
        });
      } catch {
        // Cache may be empty on first load; refetch below syncs state
      }
    },
    onError: (err) => {
      toast.error(`Không cập nhật được trạng thái món: ${err.message}`);
    },
  });

  // Flatten all kitchen dishes sorted strictly by orderId ascending (FIFO)
  const allKitchenItems = useMemo(() => {
    const orders = (data?.orders || [])
      .filter((order) => !isAwaitingReservation(order))
      .slice()
      .sort((a, b) => Number(a.orderId) - Number(b.orderId));

    return orders.flatMap((order) =>
      (order.items || [])
        .map((item, idx) => ({
          key: `${order.orderId}-${item.dishId}-${idx}`,
          orderId: Number(order.orderId),
          dishId: Number(item.dishId),
          tableNumber: order.tableNumber,
          dishName: item.dishName,
          quantity: Number(item.quantity) || 1,
          notes: item.notes || "",
          status: normalizeDishStatus(item.status),
          paymentStatus: order.paymentStatus,
        }))
        .filter((item) => item.status !== "CANCELLED")
    );
  }, [data]);

  // Filter by table search first so status tab counts reflect current table query
  const tableFilteredItems = useMemo(() => {
    const query = tableSearch.trim().toLowerCase().replace(/^bàn\s*/i, "");
    if (!query) return allKitchenItems;
    return allKitchenItems.filter((item) => {
      const tableStr = String(item.tableNumber ?? "").toLowerCase();
      return tableStr.includes(query);
    });
  }, [allKitchenItems, tableSearch]);

  const counts = useMemo(() => {
    const summary = { ALL: 0, PENDING: 0, PROCESSING: 0, COMPLETED: 0 };
    for (const item of tableFilteredItems) {
      summary.ALL += 1;
      if (summary[item.status] !== undefined) {
        summary[item.status] += 1;
      }
    }
    return summary;
  }, [tableFilteredItems]);

  const visibleItems = useMemo(() => {
    if (statusFilter === "ALL") return tableFilteredItems;
    return tableFilteredItems.filter((item) => item.status === statusFilter);
  }, [tableFilteredItems, statusFilter]);

  const handleTransitionStatus = async (item, nextStatus) => {
    if (!nextStatus) return;
    const lockKey = `${item.orderId}-${item.dishId}`;
    if (updatingKey === lockKey) return;

    setUpdatingKey(lockKey);
    try {
      await updateOrderItemStatus({
        variables: {
          orderId: String(item.orderId),
          dishId: String(item.dishId),
          status: nextStatus,
        },
      });
      const labelMap = {
        PROCESSING: "Đang làm",
        COMPLETED: "Đã xong",
        CANCELLED: "Đã hủy",
      };
      toast.success(
        `Đơn #${item.orderId} — "${item.dishName}" → ${labelMap[nextStatus] || nextStatus}`
      );
      await refetch();
    } catch {
      // Error toast already handled in mutation onError
    } finally {
      setUpdatingKey(null);
    }
  };

  const confirmCancelItem = async () => {
    if (!itemToCancel) return;
    const target = itemToCancel;
    setItemToCancel(null);
    await handleTransitionStatus(target, "CANCELLED");
  };

  return (
    <div className="min-h-screen w-full bg-[#FAF7F2] flex flex-col">
      <MenuBar
        title={title}
        icon="https://img.icons8.com/?size=50&id=6483&format=png"
      />

      <main className="flex-1 p-4 sm:p-6 max-w-7xl w-full mx-auto">
        <div className="bg-white rounded-2xl border border-[#F0E2CC] shadow-sm p-4 sm:p-6">
          {/* Header + Refresh */}
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 pb-4 border-b border-[#F5E8D0]">
            <div>
              <h2 className="text-xl font-bold text-[#3A2E22]">
                Theo dõi &amp; Cập nhật Trạng thái Món ăn
              </h2>
              <p className="text-xs text-[#7D6B55] mt-0.5">
                Hiển thị theo thứ tự đơn hàng (đơn đặt trước lên trước). Bấm nút để chuyển món sang trạng thái phục vụ tiếp theo.
              </p>
            </div>
            <button
              type="button"
              onClick={() => refetch()}
              disabled={loading}
              className="self-start sm:self-auto px-3.5 py-2 rounded-xl border border-[#E5D3B3] bg-[#FFFDF8] hover:bg-[#FAF2E4] text-xs font-semibold text-[#4A3B2C] transition cursor-pointer disabled:opacity-50"
            >
              {loading ? "Đang tải..." : "↻ Làm mới"}
            </button>
          </div>

          {/* Filter Tabs & Table Search */}
          <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-3 py-4">
            {/* Status Filter Pills */}
            <div className="flex flex-wrap items-center gap-2" role="tablist" aria-label="Bộ lọc trạng thái món">
              {STATUS_TABS.map((tab) => {
                const active = statusFilter === tab.key;
                return (
                  <button
                    key={tab.key}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    onClick={() => setStatusFilter(tab.key)}
                    className={`px-3.5 py-2 rounded-xl text-xs font-bold transition flex items-center gap-2 cursor-pointer border ${
                      active
                        ? "bg-[#C2410C] text-white border-[#C2410C] shadow-xs"
                        : "bg-[#FAF7F2] text-[#4A3B2C] border-[#EBD4B0] hover:bg-[#F5EBD9]"
                    }`}
                  >
                    <span>{tab.label}</span>
                    <span
                      className={`px-1.5 py-0.5 rounded-full text-[11px] font-extrabold ${
                        active
                          ? "bg-white/20 text-white"
                          : "bg-white text-[#7D6B55]"
                      }`}
                    >
                      {counts[tab.key] ?? 0}
                    </span>
                  </button>
                );
              })}
            </div>

            {/* Table Search Input */}
            <div className="relative w-full md:w-64">
              <input
                type="text"
                value={tableSearch}
                onChange={(e) => setTableSearch(e.target.value)}
                placeholder="Tìm theo số bàn (VD: 1, 5)..."
                aria-label="Tìm kiếm theo bàn"
                className="w-full pl-3.5 pr-8 py-2 rounded-xl border border-[#E5D3B3] bg-[#FFFDF8] text-sm text-[#3A2E22] placeholder-[#A89885] focus:outline-none focus:border-[#C2410C]"
              />
              {tableSearch && (
                <button
                  type="button"
                  onClick={() => setTableSearch("")}
                  aria-label="Xóa tìm kiếm bàn"
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 text-xs text-[#8A775E] hover:text-[#3A2E22] cursor-pointer"
                >
                  ✕
                </button>
              )}
            </div>
          </div>

          {/* Error State */}
          {error && (
            <div className="mb-4 p-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm flex items-center justify-between">
              <span>Không thể tải dữ liệu đơn hàng: {error.message}</span>
              <button
                type="button"
                onClick={() => refetch()}
                className="px-3 py-1 rounded-lg bg-red-600 text-white text-xs font-semibold hover:bg-red-700 cursor-pointer"
              >
                Thử lại
              </button>
            </div>
          )}

          {/* Table List */}
          {loading && allKitchenItems.length === 0 ? (
            <div className="py-12 text-center text-sm text-[#7D6B55]">
              Đang tải danh sách món ăn...
            </div>
          ) : visibleItems.length === 0 ? (
            <div className="py-12 text-center rounded-xl border border-dashed border-[#EBD4B0] bg-[#FFFDF8]">
              <p className="text-sm font-medium text-[#7D6B55]">
                Không có món ăn nào khớp với bộ lọc hiện tại.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto rounded-xl border border-[#F2DFC2]">
              <table className="w-full text-left border-collapse text-sm">
                <thead className="bg-[#FAF4EA] text-[#6E5A47] uppercase text-[11px] font-bold border-b border-[#EBD4B0]">
                  <tr>
                    <th className="py-3 px-4 whitespace-nowrap">Đơn hàng</th>
                    <th className="py-3 px-4 whitespace-nowrap">Bàn</th>
                    <th className="py-3 px-4">Tên món</th>
                    <th className="py-3 px-4 text-center whitespace-nowrap">SL</th>
                    <th className="py-3 px-4">Ghi chú</th>
                    <th className="py-3 px-4 whitespace-nowrap">Trạng thái</th>
                    <th className="py-3 px-4 text-right whitespace-nowrap">
                      Chuyển trạng thái
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[#F5E8D0] bg-white">
                  {visibleItems.map((item) => {
                    const meta = STATUS_META[item.status] || STATUS_META.PENDING;
                    const lockKey = `${item.orderId}-${item.dishId}`;
                    const isBusy = updatingKey === lockKey;

                    return (
                      <tr
                        key={item.key}
                        className="hover:bg-[#FFFDF8] transition-colors"
                      >
                        <td className="py-3 px-4 font-bold text-[#3A2E22] whitespace-nowrap">
                          #{item.orderId}
                        </td>
                        <td className="py-3 px-4 whitespace-nowrap">
                          <span className="px-2.5 py-1 rounded-lg bg-[#FAF4EA] border border-[#EBD4B0] text-xs font-bold text-[#4A3B2C]">
                            Bàn {item.tableNumber}
                          </span>
                        </td>
                        <td className="py-3 px-4 font-semibold text-[#3A2E22]">
                          {item.dishName}
                        </td>
                        <td className="py-3 px-4 text-center font-bold text-[#3A2E22] whitespace-nowrap">
                          × {item.quantity}
                        </td>
                        <td className="py-3 px-4 text-xs text-[#6E6050] max-w-[220px]">
                          {item.notes ? (
                            <span className="italic">{item.notes}</span>
                          ) : (
                            <span className="text-[#B8A996]">—</span>
                          )}
                        </td>
                        <td className="py-3 px-4 whitespace-nowrap">
                          <span
                            className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-bold ${meta.badgeClass}`}
                          >
                            <span className={`w-1.5 h-1.5 rounded-full ${meta.dotClass}`} />
                            {meta.label}
                          </span>
                        </td>
                        <td className="py-3 px-4 text-right whitespace-nowrap">
                          <div className="inline-flex items-center justify-end gap-2">
                            {meta.nextStatus ? (
                              <button
                                type="button"
                                disabled={isBusy}
                                onClick={() =>
                                  handleTransitionStatus(item, meta.nextStatus)
                                }
                                className={`px-3 py-1.5 rounded-lg text-xs font-bold transition cursor-pointer disabled:opacity-50 ${meta.nextBtnClass}`}
                              >
                                {isBusy ? "Đang cập nhật..." : meta.nextLabel}
                              </button>
                            ) : (
                              <span className="text-xs font-semibold text-[#047857]">
                                ✓ Đã phục vụ
                              </span>
                            )}

                            {item.status === "PENDING" && (
                              <button
                                type="button"
                                disabled={isBusy}
                                onClick={() => setItemToCancel(item)}
                                className="px-2.5 py-1.5 rounded-lg text-xs font-bold bg-[#FEF2F2] hover:bg-[#DC2626] text-[#DC2626] hover:text-white border border-[#FECACA] transition cursor-pointer disabled:opacity-50"
                              >
                                Hủy
                              </button>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </main>

      {/* Cancel Confirmation Modal */}
      {itemToCancel && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-xs p-4">
          <div className="bg-white rounded-2xl border border-[#F0E2CC] shadow-2xl max-w-sm w-full p-6">
            <h3 className="text-base font-bold text-[#3A2E22]">
              Xác nhận hủy món?
            </h3>
            <p className="text-xs text-[#6E6050] mt-2 leading-relaxed">
              Bạn chắc chắn muốn hủy món{" "}
              <strong className="text-[#3A2E22]">{itemToCancel.dishName}</strong>{" "}
              (Đơn #{itemToCancel.orderId} — Bàn {itemToCancel.tableNumber})?
            </p>
            <div className="flex justify-end gap-2 mt-5">
              <button
                type="button"
                onClick={() => setItemToCancel(null)}
                className="px-4 py-2 rounded-xl border border-[#E5D3B3] text-xs font-semibold text-[#4A3B2C] hover:bg-[#FAF7F2] cursor-pointer"
              >
                Đóng
              </button>
              <button
                type="button"
                onClick={confirmCancelItem}
                className="px-4 py-2 rounded-xl bg-[#DC2626] hover:bg-[#B91C1C] text-white text-xs font-bold cursor-pointer"
              >
                Xác nhận hủy
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default KitchenDishBoard;
