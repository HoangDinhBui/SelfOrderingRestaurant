import React, { useEffect, useMemo, useState } from "react";
import { formatVnd, toLocalDateString } from "../../utils/reservation";

const inputClass =
  "w-full rounded-lg border border-line bg-white px-3 py-2.5 text-sm text-ink outline-none focus:border-brand focus:ring-2 focus:ring-brand/20";
const labelClass = "mb-1.5 block text-xs font-medium text-ink-muted";

const MAX_DAYS_AHEAD = 30;

// 10:00 → 21:00, mỗi 30 phút
const TIME_SLOTS = Array.from({ length: 23 }, (_, i) => {
  const minutes = 10 * 60 + i * 30;
  return `${String(Math.floor(minutes / 60)).padStart(2, "0")}:${String(minutes % 60).padStart(2, "0")}`;
});

const formatDay = (isoDate) => isoDate.split("-").reverse().join("/");

function parseDay(value) {
  if (!/^\d{2}\/\d{2}\/\d{4}$/.test(value)) return "";
  const isoDate = value.split("/").reverse().join("-");
  const date = new Date(`${isoDate}T00:00:00`);
  return !Number.isNaN(date.getTime()) && toLocalDateString(date) === isoDate ? isoDate : "";
}

const slotIsPast = (dateStr, slot) => new Date(`${dateStr}T${slot}:00`) <= new Date();

/**
 * Form đặt bàn dùng chung cho khách (trang Đặt bàn trước) và nhân viên (Đặt bàn thủ công).
 * tables: [{ tableNumber, capacity }], dishes: kết quả normalizeDish().
 * onSubmit nhận body đúng dạng ReservationRequestDTO của backend.
 */
export default function ReservationForm({
  tables = [],
  dishes = [],
  submitting = false,
  error = "",
  submitLabel = "Xác nhận đặt bàn",
  localizedDate = false,
  onSubmit,
}) {
  const today = toLocalDateString(new Date());
  const lastDay = useMemo(() => {
    const d = new Date();
    d.setDate(d.getDate() + MAX_DAYS_AHEAD);
    return toLocalDateString(d);
  }, []);

  const [customerName, setCustomerName] = useState("");
  const [phone, setPhone] = useState("");
  const [dateInput, setDateInput] = useState(localizedDate ? formatDay(today) : today);
  const date = localizedDate ? parseDay(dateInput) : dateInput;
  const validDate = date >= today && date <= lastDay;
  const [time, setTime] = useState("");
  const [guestCount, setGuestCount] = useState(2);
  const [tableId, setTableId] = useState("");
  const [notes, setNotes] = useState("");
  const [quantities, setQuantities] = useState({});
  const [category, setCategory] = useState("Tất cả");
  const [localError, setLocalError] = useState("");

  const availableSlots = validDate ? TIME_SLOTS.filter((slot) => !slotIsPast(date, slot)) : [];
  const fittingTables = tables.filter((t) => (t.capacity || 0) >= guestCount);

  // Bỏ chọn giờ/bàn khi không còn hợp lệ (đổi ngày, tăng số khách)
  useEffect(() => {
    if (time && (!validDate || slotIsPast(date, time))) setTime("");
  }, [date, time, validDate]);
  useEffect(() => {
    if (tableId && !fittingTables.some((t) => String(t.tableNumber) === String(tableId))) {
      setTableId("");
    }
  }, [fittingTables, tableId]);

  const availableDishes = dishes.filter((d) => d.available);
  const categories = ["Tất cả", ...new Set(availableDishes.map((d) => d.categoryName))];
  const shownDishes =
    category === "Tất cả" ? availableDishes : availableDishes.filter((d) => d.categoryName === category);
  const selectedDishes = availableDishes.filter((d) => quantities[d.dishId] > 0);
  const total = selectedDishes.reduce((sum, d) => sum + d.price * quantities[d.dishId], 0);

  const changeQuantity = (dishId, delta) =>
    setQuantities((prev) => {
      const next = Math.max(0, (prev[dishId] || 0) + delta);
      const copy = { ...prev };
      if (next === 0) delete copy[dishId];
      else copy[dishId] = next;
      return copy;
    });

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;
    if (!customerName.trim()) return setLocalError("Vui lòng nhập tên khách.");
    if (phone.replace(/\D/g, "").length < 9) return setLocalError("Vui lòng nhập số điện thoại hợp lệ.");
    if (!validDate) return setLocalError(`Vui lòng chọn ngày hợp lệ từ ${formatDay(today)} đến ${formatDay(lastDay)}.`);
    if (!time || slotIsPast(date, time)) return setLocalError("Vui lòng chọn giờ đến.");
    if (!tableId) return setLocalError("Vui lòng chọn bàn.");
    setLocalError("");

    await onSubmit({
      customerName: customerName.trim(),
      contactPhone: phone.trim(),
      guestCount,
      tableId: Number(tableId),
      reservationTime: `${date}T${time}:00`,
      notes: notes.trim(),
      items: selectedDishes.map((d) => ({ dishId: d.dishId, quantity: quantities[d.dishId], notes: "" })),
    });
  };

  const shownError = localError || error;

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
        <label>
          <span className={labelClass}>Tên khách hàng *</span>
          <input
            value={customerName}
            onChange={(e) => setCustomerName(e.target.value)}
            className={inputClass}
            placeholder="Nhập tên khách"
            autoComplete="name"
          />
        </label>
        <label>
          <span className={labelClass}>Số điện thoại *</span>
          <input
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            className={inputClass}
            placeholder="09xx xxx xxx"
            inputMode="tel"
            autoComplete="tel"
          />
        </label>
        <label>
          <span className={labelClass}>Ngày dùng bữa</span>
          {localizedDate ? (
            <input
              type="text"
              placeholder="dd/mm/yyyy"
              maxLength={10}
              value={dateInput}
              onChange={(e) => setDateInput(e.target.value)}
              className={inputClass}
            />
          ) : (
            <input
              type="date"
              min={today}
              max={lastDay}
              value={dateInput}
              onChange={(e) => setDateInput(e.target.value || today)}
              className={inputClass}
            />
          )}
        </label>
        <div>
          <span className={labelClass}>Số khách</span>
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setGuestCount((n) => Math.max(1, n - 1))}
              className="h-10 w-10 rounded-lg bg-brand-soft text-lg font-bold text-ink"
              aria-label="Bớt một khách"
            >
              −
            </button>
            <span className="w-8 text-center text-base font-semibold">{guestCount}</span>
            <button
              type="button"
              onClick={() => setGuestCount((n) => Math.min(30, n + 1))}
              className="h-10 w-10 rounded-lg bg-brand-soft text-lg font-bold text-ink"
              aria-label="Thêm một khách"
            >
              ＋
            </button>
          </div>
        </div>
      </div>

      <div>
        <span className={labelClass}>Giờ đến *</span>
        {availableSlots.length === 0 ? (
          <p className="text-sm text-ink-muted">Hôm nay đã hết khung giờ, vui lòng chọn ngày khác.</p>
        ) : (
          <div className="grid grid-cols-4 gap-2 sm:grid-cols-6">
            {availableSlots.map((slot) => (
              <button
                type="button"
                key={slot}
                onClick={() => setTime(slot)}
                className={`rounded-lg min-h-[40px] text-sm font-semibold transition ${
                  time === slot ? "bg-brand text-white" : "bg-brand-soft text-ink hover:bg-brand/15"
                }`}
              >
                {slot}
              </button>
            ))}
          </div>
        )}
      </div>

      <label className="block">
        <span className={labelClass}>Bàn *</span>
        <select aria-label="Bàn đặt trước" value={tableId} onChange={(e) => setTableId(e.target.value)} className={inputClass}>
          <option value="">
            {fittingTables.length ? "-- Chọn bàn --" : `Không có bàn đủ ${guestCount} chỗ`}
          </option>
          {fittingTables.map((t) => (
            <option key={t.tableNumber} value={t.tableNumber}>
              Bàn {t.tableNumber} ({t.capacity} chỗ)
            </option>
          ))}
        </select>
      </label>

      {availableDishes.length > 0 && (
        <div className="border-t border-slate-100 pt-3">
          <div className="mb-2 flex items-center justify-between">
            <span className="text-sm font-semibold text-ink">Món đặt trước (không bắt buộc)</span>
            {selectedDishes.length > 0 && (
              <span className="text-sm font-semibold text-brand">{formatVnd(total)}</span>
            )}
          </div>
          <div className="mb-2 flex gap-1.5 overflow-x-auto pb-1">
            {categories.map((c) => (
              <button
                type="button"
                key={c}
                onClick={() => setCategory(c)}
                className={`whitespace-nowrap rounded-full px-3 py-1 text-xs font-medium ${
                  category === c ? "bg-brand text-white" : "bg-brand-soft text-ink"
                }`}
              >
                {c}
              </button>
            ))}
          </div>
          <div className="max-h-64 space-y-1.5 overflow-y-auto">
            {shownDishes.map((d) => (
              <div key={d.dishId} className="flex items-center justify-between gap-2 rounded-lg bg-white px-3 py-2">
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium text-ink">{d.name}</p>
                  <p className="text-xs text-ink-muted">{formatVnd(d.price)}</p>
                </div>
                <div className="flex items-center gap-2">
                  {quantities[d.dishId] > 0 && (
                    <>
                      <button
                        type="button"
                        onClick={() => changeQuantity(d.dishId, -1)}
                        className="h-8 w-8 rounded bg-white text-ink-muted"
                        aria-label={`Bớt ${d.name}`}
                      >
                        −
                      </button>
                      <span className="w-5 text-center text-sm font-semibold">{quantities[d.dishId]}</span>
                    </>
                  )}
                  <button
                    type="button"
                    onClick={() => changeQuantity(d.dishId, 1)}
                    className="h-8 w-8 rounded bg-white text-ink-muted"
                    aria-label={`Thêm ${d.name}`}
                  >
                    ＋
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      <label className="block">
        <span className={labelClass}>Ghi chú</span>
        <textarea
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          rows={2}
          className={inputClass}
          placeholder="Ví dụ: có người lớn tuổi, cần ghế trẻ em..."
        />
      </label>

      {shownError && (
        <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700" role="alert">
          {shownError}
        </p>
      )}

      <button
        type="submit"
        disabled={submitting}
        className="w-full rounded-lg bg-brand py-3 text-base font-semibold text-white disabled:opacity-60"
      >
        {submitting ? "Đang gửi..." : submitLabel}
      </button>
    </form>
  );
}
