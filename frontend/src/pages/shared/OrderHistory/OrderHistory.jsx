import { useState } from "react";
import { gql, useQuery } from "@apollo/client";
import { FiCalendar, FiDownload, FiSearch } from "react-icons/fi";
import MenuBar from "../../../components/layout/MenuBar";
import { BACKEND_URL, authHeaders } from "../../../config";
import { formatVnd } from "../../../utils/reservation";

const GET_ORDERS = gql`
  query OrderHistory {
    orders {
      orderId
      customerName
      tableNumber
      orderDate
      totalAmount
      paymentStatus
      status
      items { dishName quantity price notes }
    }
  }
`;

const paymentLabels = {
  PAID: "Đã thanh toán",
  UNPAID: "Chưa thanh toán",
  PENDING: "Chờ thanh toán",
  CANCELLED: "Đã hủy",
};

function displayOrderDate(value) {
  if (!value) return "Chưa rõ ngày";
  const [date, time] = value.split("T");
  return [date.split("-").reverse().join("/"), time?.slice(0, 5)].filter(Boolean).join(" · ");
}

export default function OrderHistory({ paidOnly = false }) {
  const { data, loading, error, refetch } = useQuery(GET_ORDERS, { fetchPolicy: "cache-and-network" });
  const [tableSearch, setTableSearch] = useState("");
  const [dateFilter, setDateFilter] = useState("");
  const [selected, setSelected] = useState(null);
  const [downloadError, setDownloadError] = useState("");
  const [downloadingId, setDownloadingId] = useState(null);

  const tableNumber = tableSearch.trim().replace(/^bàn\s*/i, "");
  const orders = (data?.orders || []).filter((order) =>
    (!paidOnly || order.paymentStatus === "PAID") &&
    (!dateFilter || order.orderDate?.slice(0, 10) === dateFilter) &&
    (!tableNumber || Number(tableNumber) === order.tableNumber)
  ).sort((a, b) =>
    (b.orderDate || "").localeCompare(a.orderDate || "") || Number(b.orderId) - Number(a.orderId)
  );

  async function downloadReceipt(orderId) {
    setDownloadingId(orderId);
    setDownloadError("");
    try {
      const response = await fetch(`${BACKEND_URL}/api/receipts/generate/${orderId}`, {
        headers: authHeaders(),
      });
      if (!response.ok) throw new Error("Không tải được hóa đơn.");
      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement("a");
      link.href = url;
      link.download = `hoa-don-${orderId}.pdf`;
      link.click();
      URL.revokeObjectURL(url);
    } catch {
      setDownloadError("Không tải được hóa đơn. Vui lòng thử lại.");
    } finally {
      setDownloadingId(null);
    }
  }

  return (
    <>
      <MenuBar title="Lịch sử đơn hàng" />
      <main className="w-full px-4 py-8 sm:px-8 lg:px-12">
        <h1 className="mb-5 text-3xl font-bold text-[#39281e]">Lịch sử đơn hàng</h1>
        <section aria-label="Danh sách đơn hàng" className="overflow-hidden rounded-2xl border border-[#ead8c3] bg-white shadow-sm">
          <div className="flex flex-wrap items-end gap-3 border-b border-[#ead8c3] bg-[#fffbf5] p-4">
            <label className="grid gap-1 text-sm font-semibold">
              <span className="flex items-center gap-2"><FiSearch aria-hidden="true" /> Số bàn</span>
              <input type="search" value={tableSearch} onChange={(e) => setTableSearch(e.target.value)}
                placeholder="Ví dụ 5" className="min-h-11 rounded-lg border border-[#cdbda9] bg-white px-3" />
            </label>
            <label className="grid gap-1 text-sm font-semibold">
              <span className="flex items-center gap-2"><FiCalendar aria-hidden="true" /> Ngày đặt</span>
              <input type="date" lang="vi-VN" value={dateFilter} onChange={(e) => setDateFilter(e.target.value)}
                className="min-h-11 rounded-lg border border-[#cdbda9] bg-white px-3" />
            </label>
            {(tableSearch || dateFilter) && (
              <button type="button" className="min-h-11 px-3 font-semibold text-[#963b1c]"
                onClick={() => { setTableSearch(""); setDateFilter(""); }}>Xóa bộ lọc</button>
            )}
          </div>
          {loading && <p role="status" className="flex items-center gap-3 p-5">
            <span aria-hidden="true" className="h-5 w-5 rounded-full border-2 border-[#d5a587] border-t-transparent motion-safe:animate-spin" />
            Đang tải đơn hàng…
          </p>}
          {error && <div role="alert" className="p-5 text-red-800">
            Không tải được lịch sử đơn hàng.
            <button type="button" className="ml-3 underline" onClick={() => void refetch().catch(() => {})}>Thử lại</button>
          </div>}
          {!loading && !error && orders.length === 0 && <p className="p-6 text-[#705644]">Không tìm thấy đơn hàng.</p>}
          {orders.length > 0 && (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[38rem] text-left text-sm">
                <thead className="bg-[#fffbf5] text-[#705644]">
                  <tr>{["Mã đơn", "Bàn", "Ngày đặt", "Thanh toán", "Tổng tiền", "Thao tác"].map((label) => (
                    <th key={label} scope="col" className="px-4 py-3">{label}</th>
                  ))}</tr>
                </thead>
                <tbody className="divide-y divide-[#eee2d5]">
                  {orders.map((order) => (
                    <tr key={order.orderId} className="hover:bg-[#fffbf5]">
                      <th scope="row" className="px-4 py-3">#{order.orderId}</th>
                      <td className="px-4 py-3">Bàn {order.tableNumber}</td>
                      <td className="whitespace-nowrap px-4 py-3">{displayOrderDate(order.orderDate)}</td>
                      <td className="px-4 py-3"><span className={`whitespace-nowrap rounded-full px-2.5 py-1 font-medium ${order.paymentStatus === "PAID" ? "bg-emerald-100 text-emerald-900" : "bg-[#f6ede3] text-[#684833]"}`}>
                        {order.status === "CANCELLED" ? "Đã hủy" : paymentLabels[order.paymentStatus] || "Chưa rõ"}
                      </span></td>
                      <td className="whitespace-nowrap px-4 py-3 font-semibold">{formatVnd(order.totalAmount)}</td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap items-center gap-x-4">
                          <button type="button" className="min-h-11 whitespace-nowrap font-semibold text-[#963b1c] hover:underline"
                            onClick={() => { setSelected(order); setDownloadError(""); }}>Xem phiếu</button>
                          <button type="button" disabled={downloadingId !== null}
                            onClick={() => downloadReceipt(order.orderId)}
                            className="inline-flex min-h-11 items-center gap-2 whitespace-nowrap font-semibold text-[#963b1c] hover:underline disabled:opacity-60">
                            <FiDownload aria-hidden="true" /> {downloadingId === order.orderId ? "Đang tải…" : "Tải hóa đơn"}
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
        {downloadError && !selected && <p role="alert" className="mt-3 text-red-800">{downloadError}</p>}
      </main>
      {selected && (
        <div className="fixed inset-0 z-50 grid place-items-center bg-black/40 p-4">
          <section role="dialog" aria-modal="true" aria-labelledby="order-slip-title" className="max-h-[90vh] w-full max-w-2xl overflow-auto rounded-2xl bg-white p-5 shadow-xl sm:p-7">
            <h2 id="order-slip-title" className="text-xl font-bold">Phiếu đơn #{selected.orderId}</h2>
            <p className="mt-1 text-sm text-[#705644]">Bàn {selected.tableNumber} · {displayOrderDate(selected.orderDate)}</p>
            <ul className="my-4 divide-y divide-[#eee2d5] border-y border-[#eee2d5]">
              {selected.items.map((item, index) => (
                <li key={index} className="flex justify-between gap-4 py-3">
                  <div><span className="font-semibold">{item.dishName}</span> × {item.quantity}
                    {item.notes && <p className="text-sm text-[#705644]">{item.notes}</p>}
                    <p className="text-sm text-[#705644]">{formatVnd(item.price)} mỗi phần</p>
                  </div>
                  <span className="whitespace-nowrap">{formatVnd(item.price * item.quantity)}</span>
                </li>
              ))}
            </ul>
            <p className="text-right font-bold">Tổng tiền {formatVnd(selected.totalAmount)}</p>
            {downloadError && <p role="alert" className="mt-3 text-red-800">{downloadError}</p>}
            <div className="mt-5 flex flex-wrap justify-end gap-2">
              <button type="button" onClick={() => setSelected(null)} className="min-h-11 rounded-lg border px-4">Đóng</button>
              <button type="button" disabled={downloadingId !== null} onClick={() => downloadReceipt(selected.orderId)}
                className="flex min-h-11 items-center gap-2 rounded-lg bg-[#963b1c] px-4 font-semibold text-white disabled:opacity-60">
                <FiDownload aria-hidden="true" /> {downloadingId === selected.orderId ? "Đang tải hóa đơn…" : "Tải hóa đơn"}
              </button>
            </div>
          </section>
        </div>
      )}
    </>
  );
}
