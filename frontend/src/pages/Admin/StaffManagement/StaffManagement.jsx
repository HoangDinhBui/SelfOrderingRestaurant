import { useEffect, useRef, useState } from "react";
import { FiCamera, FiClock, FiEdit2, FiPlus, FiSearch, FiTrash2 } from "react-icons/fi";
import MenuBar from "../../../components/layout/MenuBar";
import PendingAttendancePanel from "../../../components/attendance/PendingAttendancePanel";
import { authAPI } from "../../../axiosConfig";
import { formatVnd } from "../../../utils/reservation";

const STAFF_URL = "/api/admin/staff";
const positions = ["Phục vụ", "Bếp", "Thu ngân", "Lễ tân", "Quản lý ca", "Khác"];
const freshForm = { fullname: "", username: "", email: "", phone: "", position: "", salary: "", password: "", status: "ACTIVE" };
const inputStyle = "mt-1 min-h-11 w-full rounded-lg border border-[#cdbda9] bg-white px-3 py-2";
const primary = "inline-flex min-h-11 items-center justify-center gap-2 rounded-lg bg-[#963b1c] px-4 font-semibold text-white hover:bg-[#762d14] disabled:opacity-60";
const secondary = "inline-flex min-h-11 items-center justify-center gap-2 rounded-lg border border-[#decbb6] bg-white px-3 font-medium text-[#603d2a] disabled:opacity-60";
const absent = "Chưa cập nhật";
const salaryFormat = (value) => value == null ? absent : formatVnd(value);
const timestamp = (value) => {
  if (!value) return "Chưa ghi nhận";
  return new Date(value).toLocaleString("vi-VN", { dateStyle: "short", timeStyle: "short" });
};

function Dialog({ title, children, onClose, wide = false }) {
  const dialog = useRef(null);
  useEffect(() => {
    dialog.current?.showModal();
  }, []);
  return (
    <dialog ref={dialog} aria-label={title} onCancel={(event) => { event.preventDefault(); onClose(); }}
      className={`fixed inset-0 m-auto max-h-[90vh] w-[calc(100%-2rem)] overflow-auto rounded-2xl border border-[#ead8c3] bg-white p-5 shadow-xl backdrop:bg-black/40 sm:p-7 ${wide ? "max-w-4xl" : "max-w-2xl"}`}>
      <h2 className="mb-5 text-xl font-bold text-[#39281e]">{title}</h2>
      {children}
    </dialog>
  );
}

function StaffCamera({ onCapture, onClose }) {
  const [error, setError] = useState("");
  const [ready, setReady] = useState(false);
  const video = useRef(null);
  useEffect(() => {
    let active = true;
    let media;
    async function start() {
      try {
        media = await navigator.mediaDevices.getUserMedia({ video: true });
        if (active && video.current) video.current.srcObject = media;
        else media.getTracks().forEach((track) => track.stop());
      } catch {
        if (active) setError("Không mở được camera. Bạn có thể chọn ảnh từ máy.");
      }
    }
    void start();
    return () => {
      active = false;
      media?.getTracks().forEach((track) => track.stop());
    };
  }, []);

  function capture() {
    const feed = video.current;
    const canvas = document.createElement("canvas");
    canvas.width = feed.videoWidth;
    canvas.height = feed.videoHeight;
    canvas.getContext("2d").drawImage(feed, 0, 0);
    canvas.toBlob((blob) => { if (blob) onCapture(new File([blob], "anh-nhan-vien.jpg", { type: "image/jpeg" })); }, "image/jpeg");
  }

  return (
    <section className="grid gap-2">
      <video ref={video} autoPlay playsInline muted onPlaying={() => setReady(true)} className="max-h-64 rounded-lg bg-[#f7eee2]" />
      {error && <p role="alert" className="text-red-800">{error}</p>}
      <div className="flex gap-2">
        <button type="button" className={secondary} onClick={onClose}>Tắt camera</button>
        <button type="button" className={primary} disabled={!ready} onClick={capture}>Chụp ảnh</button>
      </div>
    </section>
  );
}

function StaffEditor({ staff, onClose, onSave }) {
  const editing = Boolean(staff);
  const [form, setForm] = useState(staff ? {
    ...freshForm,
    ...staff,
    email: staff.email ?? "",
    username: staff.username ?? "",
    fullname: staff.fullname ?? "",
    position: staff.position ?? "",
    salary: staff.salary ?? "",
  } : freshForm);
  const [image, setImage] = useState(null);
  const [camera, setCamera] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [code, setCode] = useState("");
  const [otpSent, setOtpSent] = useState(false);

  const setField = (field, value) => setForm((previous) => ({ ...previous, [field]: value }));
  async function run(action, fallback) {
    if (busy) return;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await action();
    } catch (err) {
      const message = err.response?.data?.message ?? err.response?.data;
      setError(err.response?.status === 400 && typeof message === "string" ? message : fallback);
    } finally {
      setBusy(false);
    }
  }

  function save(event) {
    event.preventDefault();
    const hourlySalary = Number(String(form.salary).replace(",", "."));
    if (!Number.isFinite(hourlySalary) || hourlySalary <= 0) {
      setError("Vui lòng nhập lương theo giờ lớn hơn 0.");
      return;
    }
    void run(async () => {
      const { fullname, username, email, position, status, password, phone } = form;
      const account = { fullname: fullname.trim(), username: username.trim(), email: email.trim(), position: position.trim(), salary: hourlySalary };
      if (editing) {
        await authAPI.put(`${STAFF_URL}/${staff.staff_id}`, { ...account, status });
      } else {
        const data = new FormData();
        Object.entries({ ...account, password, phone: phone.trim() }).forEach(([key, value]) => data.append(key, value));
        if (image) data.append("image", image);
        await authAPI.post(`${STAFF_URL}/register`, data);
      }
      onSave(editing ? "Đã lưu thông tin nhân viên." : "Đã thêm nhân viên.");
    }, editing ? "Không thể lưu thông tin nhân viên." : "Không thể thêm nhân viên. Kiểm tra dữ liệu và thử lại.");
  }

  function sendOtp() {
    void run(async () => {
      await authAPI.post(`${STAFF_URL}/${staff.staff_id}/password/otp`);
      setOtpSent(true);
      setCode("");
      setNotice(`Đã gửi mã OTP đến ${staff.email}.`);
    }, "Không gửi được mã OTP. Vui lòng thử lại.");
  }

  function changePassword(event) {
    event.preventDefault();
    void run(async () => {
      await authAPI.post(`${STAFF_URL}/${staff.staff_id}/password`, { code, newPassword: form.password });
      setOtpSent(false);
      setCode("");
      setField("password", "");
      setNotice("Đã đổi mật khẩu nhân viên.");
    }, "Không thể đổi mật khẩu. Vui lòng thử lại.");
  }

  return (
    <Dialog title={editing ? "Sửa nhân viên" : "Thêm nhân viên"} onClose={() => !busy && onClose()}>
      <form id="staff-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2">
        <label className="text-sm font-semibold sm:col-span-2">Họ và tên
          <input required maxLength={255} className={inputStyle} value={form.fullname} onChange={(e) => setField("fullname", e.target.value)} />
        </label>
        <label className="text-sm font-semibold">Tên đăng nhập
          <input autoComplete="off" required minLength={3} maxLength={50} className={inputStyle} value={form.username} onChange={(e) => setField("username", e.target.value)} />
        </label>
        {!editing && (
          <label className="text-sm font-semibold">Mật khẩu
              <input required type="password" autoComplete="new-password" minLength={8} maxLength={72} className={inputStyle} value={form.password} onChange={(e) => setField("password", e.target.value)} />
            </label>
        )}
        <label className="text-sm font-semibold">Địa chỉ thư điện tử
          <input required type="email" maxLength={255} className={inputStyle} value={form.email} onChange={(e) => setField("email", e.target.value)} />
        </label>
        <label className="text-sm font-semibold">Chức vụ
          <select required className={inputStyle} value={form.position} onChange={(e) => setField("position", e.target.value)}>
            <option value="">Chọn chức vụ</option>
            {form.position && !positions.includes(form.position) && <option>{form.position}</option>}
            {positions.map((position) => <option key={position}>{position}</option>)}
          </select>
        </label>
        <label className="text-sm font-semibold">Lương theo giờ (đồng)
          <input required type="text" inputMode="decimal" pattern="[0-9]+([.,][0-9]+)?" className={inputStyle} value={form.salary} onChange={(e) => setField("salary", e.target.value)} />
        </label>
        {editing ? (
          <label className="text-sm font-semibold">Trạng thái
            <select required className={inputStyle} value={form.status} onChange={(e) => setField("status", e.target.value)}>
              <option value="ACTIVE">Đang làm việc</option><option value="INACTIVE">Đã nghỉ</option>
            </select>
          </label>
        ) : (
          <>
            <label className="text-sm font-semibold">Số điện thoại
              <input type="tel" className={inputStyle} value={form.phone} onChange={(e) => setField("phone", e.target.value)} />
            </label>
            <div className="grid gap-2 sm:col-span-2">
              <label className="cursor-pointer rounded-lg border border-[#decbb6] px-3 py-3 text-sm font-medium focus-within:outline">
                <input type="file" accept="image/*" className="sr-only" onChange={(e) => setImage(e.target.files[0] ?? null)} />
                {image ? `Ảnh chấm công: ${image.name}` : "Chọn ảnh chấm công (không bắt buộc)"}
              </label>
              {!camera && <button type="button" className={`${secondary} justify-self-start`} onClick={() => setCamera(true)}>
                <FiCamera aria-hidden="true" /> Mở camera</button>}
              {camera && <StaffCamera onClose={() => setCamera(false)} onCapture={(photo) => { setImage(photo); setCamera(false); }} />}
            </div>
          </>
        )}
      </form>
      {editing && (
        <form onSubmit={changePassword} className="mt-5 grid gap-3 border-t border-[#ead8c3] pt-4">
          <h3 className="font-semibold">Đổi mật khẩu bằng mã OTP</h3>
          <p className="text-sm text-[#705644]">Mã được gửi đến địa chỉ đã lưu của nhân viên. Nếu vừa sửa email hoặc tên đăng nhập, hãy lưu trước.</p>
          <button type="button" className={`${secondary} justify-self-start`} disabled={busy || !staff.email || form.email !== staff.email || form.username !== staff.username} onClick={sendOtp}>{otpSent ? "Gửi lại mã OTP" : "Gửi mã OTP"}</button>
          {otpSent && (
            <div className="grid items-end gap-3 sm:grid-cols-[1fr_1fr_auto]">
              <label className="text-sm font-semibold">Mã OTP
                <input required inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} className={inputStyle} value={code} onChange={(e) => setCode(e.target.value)} />
              </label>
              <label className="text-sm font-semibold">Mật khẩu mới
                <input required type="password" autoComplete="new-password" minLength={8} maxLength={72} className={inputStyle} value={form.password} onChange={(e) => setField("password", e.target.value)} />
              </label>
              <button className={secondary} type="submit" disabled={busy || form.email !== staff.email || form.username !== staff.username}>Đổi mật khẩu</button>
            </div>
          )}
        </form>
      )}
      {error && <p role="alert" className="mt-4 text-sm text-red-800">{error}</p>}
      {notice && <p role="status" className="mt-4 text-sm font-semibold text-emerald-800">{notice}</p>}
      <div className="mt-5 flex justify-end gap-2">
        <button type="button" className={secondary} disabled={busy} onClick={onClose}>Hủy</button>
        <button type="submit" form="staff-form" className={primary} disabled={busy}>{busy ? "Đang xử lý…" : editing ? "Lưu thông tin" : "Thêm nhân viên"}</button>
      </div>
    </Dialog>
  );
}

function AttendanceDetails({ selected, staffList, onClose }) {
  const [records, setRecords] = useState(null);
  const [month, setMonth] = useState("");
  const [error, setError] = useState("");
  const [employeeId, setEmployeeId] = useState(() => selected?.staff_id ?? staffList[0]?.staff_id ?? "");
  const employee = staffList.find((item) => String(item.staff_id) === String(employeeId));
  const selectedId = employeeId;
  useEffect(() => {
    let cancelled = false;
    setRecords(null);
    setError("");
    const attendance = selectedId
      ? authAPI.get(`${STAFF_URL}/${selectedId}/attendance`).then(({ data }) => data).catch(() => null)
      : Promise.resolve([]);
    const salaries = authAPI.get("/api/salary/monthly").then(({ data }) => data).catch(() => null);
    Promise.all([attendance, salaries]).then(([timekeeping, pay]) => {
      if (cancelled) return;
      if (timekeeping === null || pay === null) setError("Một phần dữ liệu chấm công hoặc lương chưa tải được.");
      setRecords({ timekeeping: timekeeping ?? [], salaries: pay ?? [] });
    });
    return () => { cancelled = true; };
  }, [selectedId]);

  const salaryRows = (records?.salaries ?? []).filter((row) => {
    const id = row.staff?.staffId ?? row.staff?.staff_id ?? row.staffId ?? row.staff_id;
    return (!selectedId || Number(id) === Number(selectedId)) && (!month || row.monthYear?.startsWith(month));
  });
  const staffName = (row) => row.staffName || row.staff?.fullname || staffList.find((item) => Number(item.staff_id) === Number(row.staffId ?? row.staff_id))?.fullname || absent;
  return (
    <Dialog title={selected ? `Chấm công · ${selected.fullname}` : "Chấm công và lương nhân viên"} onClose={onClose} wide>
      {!selected && (
        <label className="mb-4 block text-sm font-semibold">Nhân viên
          <select className={inputStyle} value={employeeId} onChange={(event) => setEmployeeId(event.target.value)}>
            {!staffList.length && <option value="">Chưa có nhân viên</option>}
            {staffList.map((item) => <option value={item.staff_id} key={item.staff_id}>{item.fullname}</option>)}
          </select>
        </label>
      )}
      {employee && (
        <dl className="mb-4 grid grid-cols-2 gap-3 rounded-lg bg-[#fffbf5] p-4 text-sm sm:grid-cols-3">
          <div><dt>Mã nhân viên</dt><dd className="font-semibold">#{selectedId}</dd></div>
          <div><dt>Chức vụ</dt><dd className="font-semibold">{employee.position || absent}</dd></div>
          <div><dt>Ảnh chấm công</dt><dd className="font-semibold">{employee.hasFaceImage ? "Đã đăng ký" : "Chưa đăng ký"}</dd></div>
        </dl>
      )}
      {!records && <p role="status">Đang tải dữ liệu chấm công…</p>}
      {error && <p role="alert" className="text-red-800">{error}</p>}
      {records && employee && (
        <section>
          <h3 className="mb-2 font-semibold">Lịch sử chấm công</h3>
          {records.timekeeping.length ? (
            <ul className="max-h-52 divide-y divide-[#ead8c3] overflow-auto rounded-lg border border-[#ead8c3]">
              {records.timekeeping.map((item) => (
                <li key={item.attendanceId} className="grid gap-1 px-3 py-2 text-sm sm:grid-cols-3">
                  <span>Vào {timestamp(item.checkInTime)}</span><span>Ra {timestamp(item.checkOutTime)}</span>
                  <span>{item.manual ? ({ true: "Đã duyệt", false: "Đã từ chối" }[item.approved] ?? "Chờ duyệt") : item.workingHours != null ? `${item.workingHours} giờ` : "Đang làm việc"}</span>
                </li>
              ))}
            </ul>
          ) : <p className="text-sm text-[#705644]">Chưa có bản ghi chấm công.</p>}
        </section>
      )}
      {records && (
        <section className="mt-4">
          <div className="mb-2 flex flex-wrap items-end justify-between gap-3">
            <h3 className="font-semibold">Bảng lương theo tháng</h3>
            <label className="text-sm font-medium">Lọc theo tháng
              <input type="month" lang="vi" className={inputStyle} value={month} onChange={(e) => setMonth(e.target.value)} />
            </label>
          </div>
          {salaryRows.length ? (
            <div className="overflow-x-auto"><table className="w-full min-w-[30rem] text-left text-sm">
              <thead className="bg-[#fffbf5]"><tr>{["Nhân viên", "Tháng", "Giờ làm", "Lương giờ", "Tổng lương"].map((title) => <th key={title} scope="col" className="p-2">{title}</th>)}</tr></thead>
              <tbody>{salaryRows.map((row) => (
                <tr key={row.salaryId} className="border-t border-[#ead8c3]">
                  <td className="p-2">{staffName(row)}</td><td className="p-2">{row.monthYear ? row.monthYear.slice(0, 7).split("-").reverse().join("/") : absent}</td>
                  <td className="p-2">{row.totalWorkingHours ?? 0}</td><td className="p-2">{salaryFormat(row.hourlySalary)}</td>
                  <td className="p-2">{salaryFormat(row.totalSalary)}</td>
                </tr>
              ))}</tbody>
            </table></div>
          ) : <p className="text-sm text-[#705644]">Chưa có bảng lương cho thời gian đã chọn.</p>}
        </section>
      )}
      <div className="mt-5 flex justify-end"><button type="button" className={secondary} onClick={onClose}>Đóng</button></div>
    </Dialog>
  );
}

export default function StaffManagement() {
  const [staff, setStaff] = useState([]);
  const [search, setSearch] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [editor, setEditor] = useState(null);
  const [attendance, setAttendance] = useState(null);
  const [toDelete, setToDelete] = useState(null);
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState("");

  async function loadStaff() {
    setLoading(true);
    setError("");
    try {
      const { data } = await authAPI.get(STAFF_URL);
      setStaff(data.map((item) => ({ ...item, staff_id: item.staff_id ?? item.staffId })));
    } catch {
      setError("Không tải được danh sách nhân viên.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => { void loadStaff(); }, []);
  const needle = search.trim().toLocaleLowerCase("vi");
  const visible = staff.filter((item) => [item.fullname, item.username, item.email].some((value) => value?.toLocaleLowerCase("vi").includes(needle)));

  async function deleteStaff() {
    setDeleting(true);
    setDeleteError("");
    try {
      await authAPI.delete(`${STAFF_URL}/${toDelete.staff_id}`);
      setToDelete(null);
      setNotice("Đã ngừng hoạt động hồ sơ nhân viên.");
      await loadStaff();
    } catch {
      setDeleteError("Không thể xóa nhân viên. Vui lòng thử lại.");
    } finally {
      setDeleting(false);
    }
  }

  return (
    <>
      <MenuBar title="Quản lý nhân viên" />
      <main className="mx-auto w-full px-4 py-8 sm:px-8">
        <header className="mb-5 flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-3xl font-bold text-[#39281e]">Nhân viên</h1>
          <div className="flex flex-wrap gap-2">
            <button type="button" disabled={loading} className={secondary} onClick={() => setAttendance({})}><FiClock aria-hidden="true" /> Chấm công và lương</button>
            <button type="button" className={primary} onClick={() => setEditor({})}><FiPlus aria-hidden="true" /> Thêm nhân viên mới</button>
          </div>
        </header>
        <PendingAttendancePanel />
        {notice && <p role="status" className="mb-4 rounded-lg bg-emerald-100 p-3 text-emerald-900">{notice}</p>}
        {error && <p role="alert" className="mb-4 text-red-800">{error} <button type="button" className="underline" onClick={loadStaff}>Thử lại</button></p>}
        <label className="mb-4 block max-w-md font-semibold">
          <span className="flex items-center gap-2"><FiSearch aria-hidden="true" /> Tìm nhân viên</span>
          <input type="search" className={inputStyle} placeholder="Tìm theo tên..." value={search} onChange={(e) => setSearch(e.target.value)} />
        </label>
        {loading && <p role="status">Đang tải danh sách nhân viên…</p>}
        {!loading && !error && visible.length === 0 && <p>Không tìm thấy nhân viên.</p>}
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
          {visible.map((item) => (
            <article key={item.staff_id} className="flex flex-col gap-3 rounded-2xl border border-[#ead8c3] bg-white p-4 shadow-sm">
              <div>
                <h2 className="text-lg font-bold text-[#39281e]">{item.fullname || absent}</h2>
                <span className="text-sm text-[#705644]">#{item.staff_id} · {item.position || absent}</span>
              </div>
              <dl className="grid gap-1 text-sm">
                <div><dt className="inline font-semibold">Tên đăng nhập </dt><dd className="inline break-all">{item.username || absent}</dd></div>
                <div><dt className="inline font-semibold">Địa chỉ thư điện tử </dt><dd className="inline break-all">{item.email || absent}</dd></div>
                <div><dt className="inline font-semibold">Số điện thoại </dt><dd className="inline">{item.phone || absent}</dd></div>
                <div><dt className="inline font-semibold">Lương theo giờ </dt><dd className="inline">{salaryFormat(item.salary)}</dd></div>
              </dl>
              <div className="mt-auto flex gap-2 border-t border-[#ead8c3] pt-3">
                <button type="button" className={secondary} onClick={() => setAttendance({ selected: item })}><FiClock aria-hidden="true" /> Chấm công</button>
                <button type="button" className={secondary} onClick={() => setEditor({ staff: item })} aria-label={`Sửa ${item.fullname}`}><FiEdit2 aria-hidden="true" /></button>
                <button type="button" className={secondary} aria-label={`Xóa ${item.fullname}`} onClick={() => { setToDelete(item); setDeleteError(""); }}><FiTrash2 aria-hidden="true" /></button>
              </div>
            </article>
          ))}
        </div>
      </main>
      {editor && <StaffEditor staff={editor.staff} onClose={() => setEditor(null)} onSave={(message) => { setEditor(null); setNotice(message); void loadStaff(); }} />}
      {attendance && <AttendanceDetails selected={attendance.selected} staffList={staff} onClose={() => setAttendance(null)} />}
      {toDelete && (
        <Dialog title="Xóa nhân viên" onClose={() => !deleting && setToDelete(null)}>
          <p>Bạn muốn ngừng hoạt động hồ sơ của {toDelete.fullname}?</p>
          {deleteError && <p role="alert" className="mt-3 text-red-800">{deleteError}</p>}
          <div className="mt-5 flex justify-end gap-2">
            <button type="button" className={secondary} disabled={deleting} onClick={() => setToDelete(null)}>Hủy</button>
            <button type="button" className={primary} disabled={deleting} onClick={deleteStaff}>{deleting ? "Đang xóa…" : "Xóa nhân viên"}</button>
          </div>
        </Dialog>
      )}
    </>
  );
}
