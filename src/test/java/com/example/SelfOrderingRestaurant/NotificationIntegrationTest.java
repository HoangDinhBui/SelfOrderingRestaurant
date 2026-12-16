package com.example.SelfOrderingRestaurant;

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

/** A single customer request must produce exactly one notification, however many staff are on shift. */
@SpringBootTest
@Transactional
public class NotificationIntegrationTest {

    private static final int TABLE_NO = 987;

    @Autowired private NotificationService notificationService;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ShiftRepository shiftRepository;
    @Autowired private StaffRepository staffRepository;
    @Autowired private StaffShiftRepository staffShiftRepository;
    @Autowired private DinningTableRepository tableRepository;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;

    private Shift allDay;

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

    private NotificationRequestDTO request(NotificationType type) {
        NotificationRequestDTO dto = new NotificationRequestDTO();
        dto.setTableNumber(TABLE_NO);
        dto.setType(type);
        dto.setAdditionalMessage("Cần thêm nước");
        return dto;
    }

    @Test
    void oneRequestWithThreeStaffOnShiftCreatesOneNotification() {
        putOnShift("A");
        putOnShift("B");
        putOnShift("C");

        notificationService.createNotification(request(NotificationType.CALL_STAFF));

        assertEquals(1, notificationRepository.count());
        assertEquals(1, notificationService.getCurrentShiftNotifications().size());
    }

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

    @Test
    void paymentRequestMentionsOrderAndTable() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.PAYMENT_REQUEST));

        NotificationResponseDTO dto = notificationService.getCurrentShiftNotifications().get(0);
        assertEquals(NotificationType.PAYMENT_REQUEST, dto.getType());
        assertTrue(dto.getTitle().contains("Table " + TABLE_NO));
    }

    @Test
    void otherTypeUsesAdditionalMessage() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.OTHER));
        assertEquals("Cần thêm nước", notificationService.getCurrentShiftNotifications().get(0).getContent());
    }

    @Test
    void newOrderNotificationIsCreated() {
        putOnShift("A");
        notificationService.createNotification(request(NotificationType.NEW_ORDER));
        assertTrue(notificationService.getCurrentShiftNotifications().get(0).getTitle().startsWith("New Order"));
    }

    @Test
    void noStaffOnShiftIsRejectedAndNothingIsSaved() {
        assertThrows(NoStaffOnShiftException.class,
                () -> notificationService.createNotification(request(NotificationType.CALL_STAFF)));
        assertEquals(0, notificationRepository.count());
    }

    @Test
    void missingTableNumberIsRejected() {
        putOnShift("A");
        NotificationRequestDTO dto = request(NotificationType.CALL_STAFF);
        dto.setTableNumber(null);
        assertThrows(ValidationException.class, () -> notificationService.createNotification(dto));
    }

    @Test
    void unknownTableIsRejected() {
        putOnShift("A");
        NotificationRequestDTO dto = request(NotificationType.CALL_STAFF);
        dto.setTableNumber(123456);
        assertThrows(ResourceNotFoundException.class, () -> notificationService.createNotification(dto));
    }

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
