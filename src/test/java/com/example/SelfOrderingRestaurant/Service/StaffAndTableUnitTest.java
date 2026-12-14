package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.DinningTableRequestDTO.CreateTableRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.DinningTableRequestDTO.UpdateTableRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.StaffRequestDTO.UpdateStaffDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.DinningTableResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.OrderStatus;
import com.example.SelfOrderingRestaurant.Enum.PaymentStatus;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StaffAndTableUnitTest {

    @Mock private StaffRepository staffRepository;
    @Mock private StaffShiftRepository staffShiftRepository;
    @Mock private ShiftRepository shiftRepository;
    @Mock private StaffMonthlySalaryRepository salaryRepository;
    @Mock private UserRepository userRepository;
    @Mock private DinningTableRepository tableRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private WebSocketService webSocketService;

    @Test
    void staffService_coversAllCrudAssignAndSalarySorting() {
        StaffService service = new StaffService(staffRepository, staffShiftRepository, shiftRepository, salaryRepository,
                userRepository);

        User u1 = new User(); u1.setEmail("a@r.vn"); u1.setPhone("0901");
        Staff s1 = new Staff(); s1.setStaffId(1); s1.setFullname("An"); s1.setPosition("Phục vụ");
        s1.setStatus(UserStatus.ACTIVE); s1.setSalary(BigDecimal.valueOf(6000000)); s1.setTotalWorkingHours(120.0); s1.setUser(u1);

        User u2 = new User(); u2.setEmail("b@r.vn"); u2.setPhone("0902");
        Staff s2 = new Staff(); s2.setStaffId(2); s2.setFullname("Bình"); s2.setPosition("Bếp");
        s2.setStatus(UserStatus.ACTIVE); s2.setSalary(BigDecimal.valueOf(8000000)); s2.setTotalWorkingHours(140.0); s2.setUser(u2);

        when(staffRepository.findAllByStatus(UserStatus.ACTIVE)).thenReturn(List.of(s1, s2));
        assertThat(service.getAllStaff()).hasSize(2);

        when(staffRepository.findById(1)).thenReturn(Optional.of(s1));
        assertThat(service.getStaffById(1).getFullname()).isEqualTo("An");
        when(staffRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getStaffById(99)).isInstanceOf(ResourceNotFoundException.class);

        // assignStaffShift branches
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        assertThatThrownBy(() -> service.assignStaffShift(1, 1, LocalDate.now().minusDays(1)))
                .isInstanceOf(RuntimeException.class);

        Shift shift = new Shift(); shift.setShiftId(10);
        when(shiftRepository.findById(10)).thenReturn(Optional.of(shift));
        when(staffShiftRepository.existsByStaffAndShiftAndDate(s1, shift, tomorrow)).thenReturn(true);
        assertThatThrownBy(() -> service.assignStaffShift(1, 10, tomorrow)).isInstanceOf(RuntimeException.class);

        when(staffShiftRepository.existsByStaffAndShiftAndDate(s1, shift, tomorrow)).thenReturn(false);
        service.assignStaffShift(1, 10, tomorrow);
        verify(staffShiftRepository).save(any(StaffShift.class));

        // updateStaff validation + hireDate auto-fill
        UpdateStaffDTO bad = new UpdateStaffDTO();
        bad.setPosition(" ");
        assertThatThrownBy(() -> service.updateStaff(1, bad)).isInstanceOf(IllegalArgumentException.class);
        bad.setPosition("Thu ngân");
        bad.setSalary(BigDecimal.ZERO);
        assertThatThrownBy(() -> service.updateStaff(1, bad)).isInstanceOf(IllegalArgumentException.class);
        bad.setSalary(BigDecimal.valueOf(7000000));
        assertThatThrownBy(() -> service.updateStaff(1, bad)).isInstanceOf(IllegalArgumentException.class);
        when(staffRepository.findById(88)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateStaff(88, bad)).isInstanceOf(EntityNotFoundException.class);

        bad.setStatus(UserStatus.ACTIVE);
        service.updateStaff(1, bad);
        assertThat(s1.getHireDate()).isNotNull();

        u1.setUsername("an");
        u1.setPassword("unchanged");
        u1.setResetPasswordToken("old-code");
        u1.setResetPasswordExpiry(LocalDateTime.now().plusMinutes(5));
        when(staffRepository.findWithLockByStaffId(1)).thenReturn(Optional.of(s1));
        bad.setFullname("Nguyễn An");
        bad.setUsername("nguyenan");
        bad.setEmail("new@r.vn");
        service.updateStaff(1, bad);
        assertThat(s1.getFullname()).isEqualTo("Nguyễn An");
        assertThat(u1.getUsername()).isEqualTo("nguyenan");
        assertThat(u1.getEmail()).isEqualTo("new@r.vn");
        assertThat(u1.getResetPasswordToken()).isNull();
        assertThat(u1.getPassword()).isEqualTo("unchanged");

        // deleteStaff soft deletes and populates hireDate when null
        service.deleteStaff(1);
        assertThat(s1.getStatus()).isEqualTo(UserStatus.INACTIVE);
        when(staffRepository.findById(2)).thenReturn(Optional.of(s2));
        service.deleteStaff(2);
        assertThat(s2.getHireDate()).isNotNull();

        // getAllStaffSortedBySalary
        StaffMonthlySalary sms = new StaffMonthlySalary();
        sms.setStaff(s1);
        sms.setTotalSalary(BigDecimal.valueOf(9500000));
        sms.setTotalWorkingHours(150.0);
        StaffMonthlySalary incomplete = new StaffMonthlySalary();
        incomplete.setStaff(s2);
        incomplete.setTotalWorkingHours(100.0);
        incomplete.setHourlySalary(BigDecimal.valueOf(30000));
        when(salaryRepository.findByMonthYear(LocalDate.of(2026, 12, 1))).thenReturn(List.of(sms, incomplete));
        var sorted = service.getAllStaffSortedBySalary(LocalDate.of(2026, 12, 10));
        assertThat(sorted.get(0).getStaff_id()).isEqualTo(1);
        assertThat(sorted.get(0).getSalary()).isEqualByComparingTo("9500000");
        assertThat(sorted.get(0).getTotalWorkingHours()).isEqualTo(150);
        assertThat(sorted.get(1).getSalary()).isEqualByComparingTo("3000000");
        assertThat(sorted.get(1).getTotalWorkingHours()).isEqualTo(100);
    }

    @Test
    void dinningTableService_crudGetAllWithReservationsAndSwap() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-10T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        DinningTableService service = new DinningTableService(tableRepository, orderRepository, webSocketService, fixedClock);

        DinningTable t1 = new DinningTable(); t1.setTableNumber(1); t1.setCapacity(4); t1.setTableStatus(TableStatus.AVAILABLE);
        DinningTable t2 = new DinningTable(); t2.setTableNumber(2); t2.setCapacity(6); t2.setTableStatus(TableStatus.OCCUPIED);

        CreateTableRequestDTO createReq = new CreateTableRequestDTO();
        createReq.setTableNumber(1); createReq.setCapacity(4);
        when(tableRepository.existsById(1)).thenReturn(true);
        assertThatThrownBy(() -> service.createTable(createReq)).isInstanceOf(IllegalArgumentException.class);

        when(tableRepository.existsById(3)).thenReturn(false);
        createReq.setTableNumber(3); createReq.setLocation("Tầng 2"); createReq.setQrCode("qr3");
        when(tableRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.createTable(createReq).getStatus()).isEqualTo("AVAILABLE");

        when(tableRepository.findById(1)).thenReturn(Optional.of(t1));
        assertThat(service.getTableById(1).getCapacity()).isEqualTo(4);
        when(tableRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getTableById(99)).isInstanceOf(ResourceNotFoundException.class);

        UpdateTableRequestDTO upd = new UpdateTableRequestDTO();
        upd.setCapacity(8); upd.setTableStatus(TableStatus.RESERVED); upd.setLocation("VIP"); upd.setQrCode("qr1");
        assertThat(service.updateTable(1, upd).getCapacity()).isEqualTo(8);

        assertThatThrownBy(() -> service.updateTableStatus(1, null)).isInstanceOf(IllegalArgumentException.class);
        service.updateTableStatus(1, TableStatus.AVAILABLE);
        assertThat(t1.getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        // getAllTables computes status + nextReservationTime cleanly
        Order futureConf = new Order();
        futureConf.setStatus(OrderStatus.CONFIRMED);
        futureConf.setReservationTime(LocalDateTime.of(2026, 12, 10, 19, 30));

        Order paidSingle = new Order();
        paidSingle.setStatus(OrderStatus.COMPLETED);
        paidSingle.setPaymentStatus(PaymentStatus.PAID);

        Order unpaidActive = new Order();
        unpaidActive.setStatus(OrderStatus.PENDING);
        unpaidActive.setPaymentStatus(PaymentStatus.UNPAID);

        when(tableRepository.findAll()).thenReturn(List.of(t1, t2));
        when(orderRepository.findByTableNumber(1)).thenReturn(List.of(futureConf, paidSingle));
        when(orderRepository.findByTableNumber(2)).thenReturn(List.of(unpaidActive));

        List<DinningTableResponseDTO> tables = service.getAllTables();
        assertThat(tables.get(0).getStatus()).isEqualTo("AVAILABLE");
        assertThat(tables.get(0).getNextReservationTime()).isEqualTo("19:30");
        assertThat(tables.get(1).getStatus()).isEqualTo("OCCUPIED");

        // swapTables validation + success
        assertThatThrownBy(() -> service.swapTables(null, 2)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.swapTables(1, 1)).isInstanceOf(ValidationException.class);

        when(tableRepository.findById(2)).thenReturn(Optional.of(t2));
        when(orderRepository.findByTableNumber(1)).thenReturn(List.of());
        when(orderRepository.findByTableNumber(2)).thenReturn(List.of());
        assertThatThrownBy(() -> service.swapTables(1, 2)).isInstanceOf(IllegalStateException.class);

        unpaidActive.setTables(null);
        when(orderRepository.findByTableNumber(2)).thenReturn(List.of(unpaidActive));
        assertThatThrownBy(() -> service.swapTables(1, 2)).isInstanceOf(IllegalStateException.class);

        unpaidActive.setTables(t2);
        Order awaiting = new Order();
        awaiting.setStatus(OrderStatus.SCHEDULED);
        awaiting.setReservationTime(LocalDateTime.of(2026, 12, 11, 19, 0));
        when(orderRepository.findByTableNumber(1)).thenReturn(List.of(awaiting));
        when(orderRepository.findByTableNumber(2)).thenReturn(List.of(unpaidActive));

        service.swapTables(1, 2);
        assertThat(unpaidActive.getTables()).isEqualTo(t1);
        verify(webSocketService).sendTableTransferNotification(1, 2);
    }
}
