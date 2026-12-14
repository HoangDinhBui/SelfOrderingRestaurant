import { useEffect, useState } from "react";
import { FiEdit2, FiPlus, FiSearch, FiTrash2 } from "react-icons/fi";
import MenuBar from "../../../components/layout/MenuBar";
import { authAPI } from "../../../axiosConfig";
import { formatVnd } from "../../../utils/reservation";

const statusLabels = { AVAILABLE: "Đang bán", UNAVAILABLE: "Ngừng bán" };
const emptyDish = { name: "", price: "", categoryId: "", description: "", status: "AVAILABLE", image: null };
const fieldStyle = "mt-1 min-h-11 w-full rounded-lg border border-[#cdbda9] bg-white px-3 py-2";
const primaryButton = "inline-flex min-h-11 items-center justify-center gap-2 rounded-lg bg-[#963b1c] px-4 font-semibold text-white hover:bg-[#762d14] disabled:opacity-60";

export default function MenuManagementAdmin() {
  const [dishes, setDishes] = useState([]);
  const [categories, setCategories] = useState([]);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [editor, setEditor] = useState(null);
  const [toDelete, setToDelete] = useState(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [actionError, setActionError] = useState("");
  const [notice, setNotice] = useState("");

  async function loadMenu() {
    setLoading(true);
    setLoadError("");
    try {
      const [dishResult, categoryResult] = await Promise.all([
        authAPI.get("/api/dishes"), authAPI.get("/api/categories"),
      ]);
      setDishes(dishResult.data);
      setCategories(categoryResult.data.map((category) => ({
        id: category.id ?? category.categoryId,
        name: category.name ?? category.categoryName,
      })));
    } catch {
      setLoadError("Không tải được thực đơn hoặc danh mục. Vui lòng thử lại.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { void loadMenu(); }, []);

  const visibleDishes = dishes.filter((dish) =>
    dish.dishName.toLocaleLowerCase("vi").includes(search.trim().toLocaleLowerCase("vi")) &&
    (!statusFilter || dish.status === statusFilter)
  );

  function openEditor(dish) {
    setActionError("");
    setNotice("");
    setEditor(dish ? {
      ...emptyDish,
      id: dish.dishId,
      name: dish.dishName,
      price: dish.price,
      categoryId: dish.categoryId ?? categories.find((category) => category.name === dish.categoryName)?.id ?? "",
      description: dish.description || "",
      status: dish.status,
    } : { ...emptyDish, categoryId: categories[0]?.id ?? "" });
  }

  async function saveDish(event) {
    event.preventDefault();
    if (saving) return;
    if (!editor.name.trim() || !editor.description.trim()) {
      setActionError("Vui lòng nhập tên và mô tả món.");
      return;
    }
    if (!editor.id && !editor.image) {
      setActionError("Vui lòng chọn ảnh cho món mới.");
      return;
    }
    const formData = new FormData();
    for (const key of ["name", "price", "categoryId", "description", "status"]) {
      formData.append(key, String(editor[key]).trim());
    }
    if (editor.image) formData.append("image", editor.image);
    setSaving(true);
    setActionError("");
    try {
      const path = editor.id ? `/api/admin/dishes/${editor.id}` : "/api/admin/dishes";
      const response = await authAPI.post(path, formData);
      setNotice(response.data?.message || "Đã lưu món ăn.");
      setEditor(null);
      await loadMenu();
    } catch {
      setActionError("Không lưu được món. Vui lòng kiểm tra tên, giá, danh mục và ảnh rồi thử lại.");
    } finally {
      setSaving(false);
    }
  }

  async function deleteDish() {
    if (saving) return;
    setSaving(true);
    setActionError("");
    try {
      await authAPI.delete(`/api/dishes/${toDelete.dishId}`);
      setNotice("Đã xóa món ăn.");
      setToDelete(null);
      await loadMenu();
    } catch {
      setActionError("Không xóa được món ăn. Vui lòng thử lại.");
    } finally {
      setSaving(false);
    }
  }

  function updateField(key, value) {
    setEditor((previous) => ({ ...previous, [key]: value }));
  }

  return (
    <>
      <MenuBar title="Quản lý thực đơn" />
      <main className="w-full px-4 py-8 sm:px-8 lg:px-12">
        <header className="mb-5 flex flex-wrap items-center justify-between gap-4">
          <h1 className="text-3xl font-bold text-[#39281e]">Thực đơn</h1>
          <button type="button" disabled={loading || Boolean(loadError)} className={primaryButton}
            onClick={() => openEditor(null)}><FiPlus aria-hidden="true" /> Thêm món</button>
        </header>
        {notice && <p role="status" className="mb-4 rounded-lg bg-emerald-100 px-4 py-3 text-emerald-900">{notice}</p>}
        {loadError && <p role="alert" className="mb-4 text-red-800">{loadError} <button type="button" className="underline" onClick={loadMenu}>Thử lại</button></p>}
        <div className="mb-5 flex flex-wrap items-end gap-3 rounded-2xl border border-[#ead8c3] bg-[#fffbf5] p-4">
          <label className="min-w-0 grow text-sm font-semibold sm:max-w-sm">
            <span className="flex items-center gap-2"><FiSearch aria-hidden="true" /> Tìm món</span>
            <input type="search" value={search} onChange={(e) => setSearch(e.target.value)}
              className={fieldStyle} placeholder="Tìm theo tên món" />
          </label>
          <label className="text-sm font-semibold">Trạng thái
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className={fieldStyle}>
              <option value="">Tất cả</option>
              {Object.entries(statusLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </label>
        </div>
        {loading && <p role="status">Đang tải thực đơn…</p>}
        {!loading && !loadError && visibleDishes.length === 0 && <p>Không tìm thấy món phù hợp.</p>}
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4">
          {visibleDishes.map((dish) => (
            <article key={dish.dishId} className="flex flex-col overflow-hidden rounded-2xl border border-[#ead8c3] bg-white shadow-sm">
              <img src={dish.imageUrl || "/img/placeholder.jpg"} alt="" loading="lazy" className="h-40 w-full bg-[#f7eee2] object-cover" />
              <div className="flex grow flex-col gap-2 p-4">
                <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
                  <span className="font-semibold text-[#705644]">{dish.categoryName}</span>
                  <span className={`rounded-full px-2.5 py-1 font-semibold ${dish.status === "AVAILABLE" ? "bg-emerald-100 text-emerald-900" : "bg-[#f6ede3] text-[#684833]"}`}>
                    {statusLabels[dish.status] || "Chưa rõ"}
                  </span>
                </div>
                <h2 className="text-lg font-bold">{dish.dishName}</h2>
                {dish.description && <p className="text-sm text-[#705644]">{dish.description}</p>}
                <div className="mt-auto flex items-center justify-between gap-2 pt-2">
                  <span className="font-bold text-[#963b1c]">{formatVnd(dish.price)}</span>
                  <div className="flex gap-1">
                    <button type="button" onClick={() => openEditor(dish)} aria-label={`Sửa món ${dish.dishName}`} className="grid size-11 place-items-center rounded-lg border hover:bg-[#fffbf5]"><FiEdit2 aria-hidden="true" /></button>
                    <button type="button" aria-label={`Xóa món ${dish.dishName}`} className="grid size-11 place-items-center rounded-lg border text-red-800 hover:bg-red-50"
                      onClick={() => { setToDelete(dish); setActionError(""); setNotice(""); }}><FiTrash2 aria-hidden="true" /></button>
                  </div>
                </div>
              </div>
            </article>
          ))}
        </div>
      </main>
      {editor && (
        <div className="fixed inset-0 z-50 grid place-items-center bg-black/40 p-4">
          <form onSubmit={saveDish} role="dialog" aria-modal="true" aria-labelledby="dish-form-title"
            className="grid max-h-[90vh] w-full max-w-lg gap-3 overflow-auto rounded-2xl bg-white p-5 shadow-xl sm:p-7">
            <h2 id="dish-form-title" className="text-xl font-bold">{editor.id ? "Sửa món" : "Thêm món"}</h2>
            <label className="text-sm font-semibold">Tên món
              <input required maxLength={100} value={editor.name} onChange={(e) => updateField("name", e.target.value)} className={fieldStyle} />
            </label>
            <div className="grid grid-cols-2 gap-3">
              <label className="text-sm font-semibold">Giá bán (đồng)
                <input required type="number" min="1" step="1" value={editor.price} onChange={(e) => updateField("price", e.target.value)} className={fieldStyle} />
              </label>
              <label className="text-sm font-semibold">Danh mục
                <select required value={editor.categoryId} onChange={(e) => updateField("categoryId", e.target.value)} className={fieldStyle}>
                  <option value="">Chọn danh mục</option>
                  {categories.map((category) => <option value={category.id} key={category.id}>{category.name}</option>)}
                </select>
              </label>
            </div>
            <label className="text-sm font-semibold">Trạng thái
              <select required value={editor.status} onChange={(e) => updateField("status", e.target.value)} className={fieldStyle}>
                {Object.entries(statusLabels).map(([value, label]) => <option value={value} key={value}>{label}</option>)}
              </select>
            </label>
            <label className="text-sm font-semibold">Mô tả
              <textarea required rows={3} value={editor.description} onChange={(e) => updateField("description", e.target.value)} className={fieldStyle} />
            </label>
            <label className="text-sm font-semibold">Ảnh món
              <span className="relative mt-1 flex min-h-11 items-center gap-3 rounded-lg border border-[#cdbda9] px-3 focus-within:outline focus-within:outline-[#963b1c]">
                <input type="file" aria-label="Ảnh món" accept="image/*" onChange={(e) => updateField("image", e.target.files[0] ?? null)} className="sr-only" />
                <span className="font-semibold text-[#963b1c]">Chọn ảnh</span>
                <span className="truncate font-normal text-[#705644]">{editor.image?.name || (editor.id ? "Giữ ảnh hiện tại" : "Chưa chọn ảnh")}</span>
              </span>
            </label>
            {actionError && <p role="alert" className="text-red-800">{actionError}</p>}
            <div className="flex justify-end gap-2">
              <button type="button" disabled={saving} onClick={() => setEditor(null)} className="min-h-11 rounded-lg border px-4">Hủy</button>
              <button type="submit" disabled={saving} className={primaryButton}>{saving ? "Đang lưu…" : "Lưu món"}</button>
            </div>
          </form>
        </div>
      )}
      {toDelete && (
        <div className="fixed inset-0 z-50 grid place-items-center bg-black/40 p-4">
          <section role="dialog" aria-modal="true" aria-labelledby="dish-delete-title" className="w-full max-w-sm rounded-2xl bg-white p-5 shadow-xl">
            <h2 id="dish-delete-title" className="text-xl font-bold">Xóa món</h2>
            <p className="my-3">Bạn muốn xóa món {toDelete.dishName}?</p>
            {actionError && <p role="alert" className="text-red-800">{actionError}</p>}
            <div className="mt-4 flex justify-end gap-2">
              <button type="button" disabled={saving} onClick={() => setToDelete(null)} className="min-h-11 rounded-lg border px-4">Hủy</button>
              <button type="button" disabled={saving} className={primaryButton} onClick={deleteDish}>{saving ? "Đang xóa…" : "Xóa món"}</button>
            </div>
          </section>
        </div>
      )}
    </>
  );
}
