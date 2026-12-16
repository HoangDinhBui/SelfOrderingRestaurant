package com.example.SelfOrderingRestaurant.Integration;

import com.example.SelfOrderingRestaurant.Dto.Request.NotificationRequestDTO.NotificationRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.DinningTable;
import com.example.SelfOrderingRestaurant.Entity.Shift;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.StaffShift;
import com.example.SelfOrderingRestaurant.Enum.NotificationType;
import com.example.SelfOrderingRestaurant.Enum.StaffShiftStatus;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Exception.NoStaffOnShiftException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.DinningTableRepository;
import com.example.SelfOrderingRestaurant.Repository.NotificationRepository;
import com.example.SelfOrderingRestaurant.Repository.ShiftRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffShiftRepository;
import com.example.SelfOrderingRestaurant.Service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration test (Spring Boot + H2) cho luồng thông báo khách -> nhân viên.
 * Nguyên tắc chính: một yêu cầu của khách chỉ tạo đúng MỘT thông báo,
 * bất kể có bao nhiêu nhân viên đang trong ca.
 * Mỗi test chạy trong transaction và được rollback sau khi xong.
 */
@SpringBootTest
@Transactional
public class NotificationIntegrationTest {

    /** Số bàn dùng riêng cho test, tránh trùng dữ liệu có sẵn. */
    private static final int TABLE_NO = 987;

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ShiftRepository shiftRepository;
    @Autowired private StaffRepository staffRepository;
    @Autowired private StaffShiftRepository staffShiftRepository;
    @Autowired private DinningTableRepository tableRepository;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;

    /** Ca làm kéo dài 00:00-23:59:59 để test không phụ thuộc giờ chạy. */
    private Shift allDay;

    /** Dọn thông báo và ca làm, tạo sẵn 1 bàn và 1 ca cả ngày. */
    @BeforeEach
    void setup() {
        notificationRepository.deleteAll();
        staffShiftRepository.deleteAll();

        DinningTable table = new DinningTable();
        table.setTableNumber(TABLE_NO);
        table.setCapacity(4);
        tableRepository.save(table);

        allDay = new Shift();
        allDay.setName("Test cả ngày");
        allDay.setStartTime(LocalTime.MIN);
        allDay.setEndTime(LocalTime.of(23, 59, 59));
        allDay = shiftRepository.save(allDay);
    }

    /** Tạo nhân viên và phân công vào ca cả ngày hôm nay (trạng thái ASSIGNED). */
    private void putOnShift(String name) {
        Staff staff = new Staff();
        staff.setFullname(name);
        staff.setPosition("Waiter");
        staff.setStatus(UserStatus.ACTIVE);
        staff = staffRepository.save(staff);

        StaffShift ss = new StaffShift();
        ss.setStaff(staff);
        ss.setShift(allDay);
        ss.setDate(LocalDate.now());
        ss.setStatus(StaffShiftStatus.ASSIGNED);
        staffShiftRepository.save(ss);
    }

    /** Tạo yêu cầu thông báo từ bàn test với loại cho trước. */
    private NotificationRequestDTO request(NotificationType type) {
        NotificationRequestDTO dto = new NotificationRequestDTO();
        dto.setTableNumber(TABLE_NO);
        dto.setType(type);
        dto.setAdditionalMessage("Cần thêm nước");
        return dto;
    }

    /**
     * Lỗi spam: trước đây mỗi nhân viên trong ca nhận một bản ghi riêng.
     * Cho 3 nhân viên trong ca, khách gửi 1 yêu cầu -> kỳ vọng đúng 1 bản ghi trong DB
     * và danh sách thông báo của ca cũng chỉ có 1 phần tử.
     */
    @Test
    void oneRequestWithThreeStaffOnShiftCreatesOneNotification() {
        putOnShift("A");
        putOnShift("B");
        putOnShift("C");

        notificationService.createNotification(request(NotificationType.CALL_STAFF));

        assertEquals(1, notificationRepository.count());
        assertEquals(1, notificationService.getCurrentShiftNotifications().size());
    }

    /**
     * Thông báo phải mang đủ thông tin để hiển thị: số bàn, thời gian tạo, loại, chưa đọc.
     * Kiểm tra thêm JSON gửi qua WebSocket có createAt dạng yyyy-MM-dd HH:mm:ss
     * (trước đây toJson() trả về "{}" vì ObjectMapper thiếu module java.time).
     */
    @Test
    void notificationCarriesTableNumberDateAndUnreadState() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.CALL_STAFF));

        NotificationResponseDTO dto = notificationService.getCurrentShiftNotifications().get(0);
        assertEquals(TABLE_NO, dto.getTableNumber());
        assertNotNull(dto.getCreateAt());
        assertFalse(dto.getIsRead());
        assertEquals(NotificationType.CALL_STAFF, dto.getType());
        assertTrue(dto.toJson().matches(".*\"createAt\":\"\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\".*"), dto.toJson());
    }

    /**
     * Yêu cầu thanh toán: loại PAYMENT_REQUEST và tiêu đề nêu rõ số bàn.
     */
    @Test
    void paymentRequestMentionsOrderAndTable() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.PAYMENT_REQUEST));

        NotificationResponseDTO dto = notificationService.getCurrentShiftNotifications().get(0);
        assertEquals(NotificationType.PAYMENT_REQUEST, dto.getType());
        assertTrue(dto.getTitle().contains("Table " + TABLE_NO));
    }

    /**
     * Loại OTHER (nhánh default của switch): nội dung lấy nguyên từ additionalMessage của khách.
     */
    @Test
    void otherTypeUsesAdditionalMessage() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.OTHER));
        assertEquals("Cần thêm nước", notificationService.getCurrentShiftNotifications().get(0).getContent());
    }

    /**
     * Loại NEW_ORDER: tiêu đề bắt đầu bằng "New Order".
     */
    @Test
    void newOrderNotificationIsCreated() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.NEW_ORDER));
        assertTrue(notificationService.getCurrentShiftNotifications().get(0).getTitle().startsWith("New Order"));
    }

    /**
     * Không có nhân viên nào trong ca: ném NoStaffOnShiftException (controller trả 409)
     * và không được lưu bản ghi nào.
     */
    @Test
    void noStaffOnShiftIsRejectedAndNothingIsSaved() {
        assertThrows(NoStaffOnShiftException.class,
                () -> notificationService.createNotification(request(NotificationType.CALL_STAFF)));
        assertEquals(0, notificationRepository.count());
    }

    /**
     * Thiếu số bàn: ném ValidationException (controller trả 400).
     */
    @Test
    void missingTableNumberIsRejected() {
        putOnShift("A");
        NotificationRequestDTO dto = request(NotificationType.CALL_STAFF);
        dto.setTableNumber(null);
        assertThrows(ValidationException.class, () -> notificationService.createNotification(dto));
    }

    /**
     * Số bàn không tồn tại trong DB: ném ResourceNotFoundException.
     */
    @Test
    void unknownTableIsRejected() {
        putOnShift("A");
        NotificationRequestDTO dto = request(NotificationType.CALL_STAFF);
        dto.setTableNumber(123456);
        assertThrows(ResourceNotFoundException.class, () -> notificationService.createNotification(dto));
    }

    /**
     * Vòng đời một thông báo: tạo -> đánh dấu đã đọc -> xoá.
     * Sau khi xoá, đọc hoặc xoá lại cùng id phải báo ResourceNotFoundException.
     * em.flush()/clear() cần thiết vì markAsRead dùng bulk UPDATE, không cập nhật entity đang cache.
     */
    @Test
    void markAsReadThenDelete() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.CALL_STAFF));
        Integer id = notificationService.getCurrentShiftNotifications().get(0).getNotificationId();

        notificationService.markNotificationAsRead(id);
        em.flush();
        em.clear(); // bulk UPDATE bypasses the persistence context
        assertTrue(notificationRepository.findById(id).orElseThrow().getIsRead());

        notificationService.deleteNotification(id);
        assertTrue(notificationService.getCurrentShiftNotifications().isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> notificationService.deleteNotification(id));
        assertThrows(ResourceNotFoundException.class, () -> notificationService.markNotificationAsRead(id));
    }

    /**
     * Danh sách: thông báo mới nhất nằm trên cùng, và lọc được theo số bàn.
     */
    @Test
    void listIsNewestFirstAndFilterableByTable() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.CALL_STAFF));
        notificationService.createNotification(request(NotificationType.PAYMENT_REQUEST));

        List<NotificationResponseDTO> all = notificationService.getCurrentShiftNotifications();
        assertEquals(2, all.size());
        assertFalse(all.get(0).getCreateAt().isBefore(all.get(1).getCreateAt()));
        assertEquals(2, notificationService.getNotificationsByTableId(TABLE_NO).size());
    }
}
