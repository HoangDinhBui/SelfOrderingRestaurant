package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.AdminController;
import com.example.SelfOrderingRestaurant.Controller.PaymentController;
import com.example.SelfOrderingRestaurant.Controller.SalaryController;
import com.example.SelfOrderingRestaurant.Controller.StaffAccountController;
import com.example.SelfOrderingRestaurant.Dto.Request.StaffRequestDTO.UpdateStaffDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.ResetPasswordRequestDto;
import com.example.SelfOrderingRestaurant.Dto.Response.StaffResponseDTO.GetAllStaffResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.*;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.*;
import com.example.SelfOrderingRestaurant.Service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StaffAccountAndNewWorkflowsTest {

    @Test
    void staffAccountController_coversAttendanceOtpAndPasswordEndpoints() throws Exception {
        AttendanceRepository attendanceRepo = mock(AttendanceRepository.class);
        StaffPasswordService passwordService = mock(StaffPasswordService.class);

        Attendance rec1 = new Attendance();
        rec1.setAttendanceId(11);
        rec1.setCheckInTime(LocalDateTime.of(2026, 12, 14, 8, 0));
        rec1.setCheckOutTime(LocalDateTime.of(2026, 12, 14, 16, 0));
        rec1.setWorkingHours(8.0);
        rec1.setManual(true);
        rec1.setApproved(true);

        Attendance rec2 = new Attendance();
        rec2.setAttendanceId(12);
        rec2.setCheckInTime(LocalDateTime.of(2026, 12, 15, 8, 0));
        rec2.setManual(null);

        when(attendanceRepo.findByStaffIdOrderByCheckInTimeDesc(5)).thenReturn(List.of(rec1, rec2));
        when(passwordService.changePassword(5, "123456", "NewPass@2026")).thenReturn(true);
        when(passwordService.changePassword(5, "000000", "NewPass@2026")).thenReturn(false);

        MockMvc mvc = MockMvcBuilders.standaloneSetup(new StaffAccountController(attendanceRepo, passwordService))
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();

        mvc.perform(get("/api/admin/staff/5/attendance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].attendanceId").value(11))
                .andExpect(jsonPath("$[0].manual").value(true))
                .andExpect(jsonPath("$[1].manual").value(false));

        mvc.perform(post("/api/admin/staff/5/password/otp"))
                .andExpect(status().isNoContent());
        verify(passwordService).sendCode(5);

        mvc.perform(post("/api/admin/staff/5/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"123456\",\"newPassword\":\"NewPass@2026\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/admin/staff/5/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"000000\",\"newPassword\":\"NewPass@2026\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staffPasswordService_coversValidationAndErrorBranches() {
        StaffRepository staffRepo = mock(StaffRepository.class);
        EmailService emailService = mock(EmailService.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
        StaffPasswordService service = new StaffPasswordService(staffRepo, emailService, encoder);

        // Staff not found
        when(staffRepo.findWithLockByStaffId(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.sendCode(99)).isInstanceOf(ResourceNotFoundException.class);

        // Linked account null / non-STAFF
        Staff noUserStaff = new Staff();
        when(staffRepo.findWithLockByStaffId(1)).thenReturn(Optional.of(noUserStaff));
        assertThatThrownBy(() -> service.sendCode(1)).isInstanceOf(BadRequestException.class);

        Staff adminStaff = new Staff();
        User adminUser = new User();
        adminUser.setUserType(UserType.ADMIN);
        adminStaff.setUser(adminUser);
        when(staffRepo.findWithLockByStaffId(2)).thenReturn(Optional.of(adminStaff));
        assertThatThrownBy(() -> service.sendCode(2)).isInstanceOf(BadRequestException.class);

        // Null and blank email
        Staff nullEmailStaff = new Staff();
        User uNullEmail = new User();
        uNullEmail.setUserType(UserType.STAFF);
        uNullEmail.setEmail(null);
        nullEmailStaff.setUser(uNullEmail);
        when(staffRepo.findWithLockByStaffId(3)).thenReturn(Optional.of(nullEmailStaff));
        assertThatThrownBy(() -> service.sendCode(3)).isInstanceOf(BadRequestException.class);

        uNullEmail.setEmail("   ");
        assertThatThrownBy(() -> service.sendCode(3)).isInstanceOf(BadRequestException.class);

        // Cooldown expired -> resend succeeds; non-staff token also allows send
        uNullEmail.setEmail("nv@test.vn");
        uNullEmail.setResetPasswordToken("other-token");
        uNullEmail.setResetPasswordExpiry(LocalDateTime.now().plusMinutes(9));
        service.sendCode(3);
        verify(emailService, times(1)).sendStaffPasswordOtp(eq("nv@test.vn"), any());

        // Set expiry old enough so cooldown (>1 min passed) allows resending
        uNullEmail.setResetPasswordExpiry(LocalDateTime.now().plusMinutes(8));
        service.sendCode(3);
        verify(emailService, times(2)).sendStaffPasswordOtp(eq("nv@test.vn"), any());

        // Staff token with null expiry -> resend succeeds & changePassword returns false
        uNullEmail.setResetPasswordExpiry(null);
        assertThat(service.changePassword(3, "123456", "ValidPass123")).isFalse();
        service.sendCode(3);
        verify(emailService, times(3)).sendStaffPasswordOtp(eq("nv@test.vn"), any());

        // Password > 72 UTF-8 bytes
        String over72Bytes = "a".repeat(73);
        assertThatThrownBy(() -> service.changePassword(3, "123456", over72Bytes))
                .isInstanceOf(BadRequestException.class);

        // Token null or non-staff prefix -> changePassword false
        uNullEmail.setResetPasswordToken(null);
        assertThat(service.changePassword(3, "123456", "ValidPass123")).isFalse();
        uNullEmail.setResetPasswordToken("plain:123456");
        uNullEmail.setResetPasswordExpiry(LocalDateTime.now().plusMinutes(5));
        assertThat(service.changePassword(3, "123456", "ValidPass123")).isFalse();
    }

    @Test
    void staffService_coversAccountEditValidationAndMonthlySalaryBranches() {
        StaffRepository staffRepo = mock(StaffRepository.class);
        StaffShiftRepository staffShiftRepo = mock(StaffShiftRepository.class);
        ShiftRepository shiftRepo = mock(ShiftRepository.class);
        StaffMonthlySalaryRepository salaryRepo = mock(StaffMonthlySalaryRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        StaffService service = new StaffService(staffRepo, staffShiftRepo, shiftRepo, salaryRepo, userRepo);

        User u = new User();
        u.setUsername("nv01");
        u.setEmail("nv01@test.vn");
        u.setPhone("0909000111");
        u.setResetPasswordToken("staff:0:hash");
        u.setResetPasswordExpiry(LocalDateTime.now().plusMinutes(5));

        Staff staff = new Staff();
        staff.setStaffId(10);
        staff.setFullname("Nguyễn An");
        staff.setPosition("Phục vụ");
        staff.setSalary(BigDecimal.valueOf(30000));
        staff.setStatus(UserStatus.ACTIVE);
        staff.setFaceImagePath("faces/an.jpg");
        staff.setUser(u);

        when(staffRepo.findById(10)).thenReturn(Optional.of(staff));
        when(staffRepo.findWithLockByStaffId(10)).thenReturn(Optional.of(staff));

        // Blank fullname rejected
        UpdateStaffDTO badName = new UpdateStaffDTO("Phục vụ", BigDecimal.valueOf(35000), UserStatus.ACTIVE, "  ", null, null);
        assertThatThrownBy(() -> service.updateStaff(10, badName)).isInstanceOf(IllegalArgumentException.class);

        // Staff without linked user rejected when editing username/email
        Staff orphan = new Staff();
        orphan.setStaffId(11);
        orphan.setUser(null);
        when(staffRepo.findWithLockByStaffId(11)).thenReturn(Optional.of(orphan));
        UpdateStaffDTO editOrphan = new UpdateStaffDTO("Phục vụ", BigDecimal.valueOf(35000), UserStatus.ACTIVE, "Orphan", "orphan01", null);
        assertThatThrownBy(() -> service.updateStaff(11, editOrphan)).isInstanceOf(IllegalArgumentException.class);

        // Short username / empty email rejected
        UpdateStaffDTO shortUser = new UpdateStaffDTO("Phục vụ", BigDecimal.valueOf(35000), UserStatus.ACTIVE, "An", "ab", null);
        assertThatThrownBy(() -> service.updateStaff(10, shortUser)).isInstanceOf(IllegalArgumentException.class);

        UpdateStaffDTO emptyEmail = new UpdateStaffDTO("Phục vụ", BigDecimal.valueOf(35000), UserStatus.ACTIVE, "An", null, "  ");
        assertThatThrownBy(() -> service.updateStaff(10, emptyEmail)).isInstanceOf(IllegalArgumentException.class);

        // Duplicate username / duplicate email rejected
        when(userRepo.existsByUsername("taken")).thenReturn(true);
        UpdateStaffDTO dupUser = new UpdateStaffDTO("Phục vụ", BigDecimal.valueOf(35000), UserStatus.ACTIVE, "An", "taken", null);
        assertThatThrownBy(() -> service.updateStaff(10, dupUser)).isInstanceOf(IllegalArgumentException.class);

        when(userRepo.existsByEmail("taken@test.vn")).thenReturn(true);
        UpdateStaffDTO dupEmail = new UpdateStaffDTO("Phục vụ", BigDecimal.valueOf(35000), UserStatus.ACTIVE, "An", "nv01", "taken@test.vn");
        assertThatThrownBy(() -> service.updateStaff(10, dupEmail)).isInstanceOf(IllegalArgumentException.class);

        // Unchanged username & email preserves reset token
        UpdateStaffDTO unchanged = new UpdateStaffDTO("Thu ngân", BigDecimal.valueOf(40000), UserStatus.ACTIVE, "Nguyễn An Mới", "nv01", "nv01@test.vn");
        service.updateStaff(10, unchanged);
        assertThat(staff.getFullname()).isEqualTo("Nguyễn An Mới");
        assertThat(u.getResetPasswordToken()).isNotNull();

        // Changed email clears reset token
        when(userRepo.existsByUsername("nv01_new")).thenReturn(false);
        when(userRepo.existsByEmail("new@test.vn")).thenReturn(false);
        UpdateStaffDTO changed = new UpdateStaffDTO("Thu ngân", BigDecimal.valueOf(40000), UserStatus.ACTIVE, "Nguyễn An Mới", "nv01_new", "new@test.vn");
        service.updateStaff(10, changed);
        assertThat(u.getUsername()).isEqualTo("nv01_new");
        assertThat(u.getEmail()).isEqualTo("new@test.vn");
        assertThat(u.getResetPasswordToken()).isNull();
        assertThat(u.getResetPasswordExpiry()).isNull();

        // GetAllStaffResponseDTO.from with user & null user / blank face path
        GetAllStaffResponseDTO dtoWithFace = GetAllStaffResponseDTO.from(staff);
        assertThat(dtoWithFace.isHasFaceImage()).isTrue();
        orphan.setFaceImagePath("   ");
        GetAllStaffResponseDTO dtoNoUser = GetAllStaffResponseDTO.from(orphan);
        assertThat(dtoNoUser.getEmail()).isNull();
        assertThat(dtoNoUser.isHasFaceImage()).isFalse();

        // getAllStaffSortedBySalary: totalSalary, hourlySalary*hours, null monthly & null user/salary
        Staff sTotal = new Staff(); sTotal.setStaffId(1); sTotal.setFullname("S1"); sTotal.setUser(u); sTotal.setSalary(BigDecimal.valueOf(25000));
        Staff sHourly = new Staff(); sHourly.setStaffId(2); sHourly.setFullname("S2"); sHourly.setUser(null); sHourly.setSalary(null);
        Staff sFallback = new Staff(); sFallback.setStaffId(3); sFallback.setFullname("S3"); sFallback.setUser(u); sFallback.setSalary(BigDecimal.valueOf(100000));

        StaffMonthlySalary m1 = new StaffMonthlySalary();
        m1.setStaff(sTotal); m1.setTotalWorkingHours(100.0); m1.setTotalSalary(BigDecimal.valueOf(3000000));
        StaffMonthlySalary m2 = new StaffMonthlySalary();
        m2.setStaff(sHourly); m2.setTotalWorkingHours(50.0); m2.setHourlySalary(BigDecimal.valueOf(30000)); m2.setTotalSalary(null);
        StaffMonthlySalary m3 = new StaffMonthlySalary();
        m3.setStaff(sFallback); m3.setTotalWorkingHours(null); m3.setHourlySalary(null); m3.setTotalSalary(null);

        when(staffRepo.findAllByStatus(UserStatus.ACTIVE)).thenReturn(List.of(sTotal, sHourly, sFallback));
        when(salaryRepo.findByMonthYear(LocalDate.of(2026, 12, 1))).thenReturn(List.of(m1, m2, m3));

        List<GetAllStaffResponseDTO> sorted = service.getAllStaffSortedBySalary(LocalDate.of(2026, 12, 15));
        assertThat(sorted).hasSize(3);
        assertThat(sorted.get(0).getFullname()).isEqualTo("S1");
        assertThat(sorted.get(1).getSalary()).isEqualByComparingTo("1500000");
        assertThat(sorted.get(2).getTotalWorkingHours()).isZero();
    }

    @Test
    void paymentSettleTableCash_coversControllerAndServiceEdgeBranches() throws Exception {
        OrderRepository orderRepo = mock(OrderRepository.class);
        OrderItemRepository orderItemRepo = mock(OrderItemRepository.class);
        PaymentRepository paymentRepo = mock(PaymentRepository.class);
        NotificationRepository notifRepo = mock(NotificationRepository.class);
        DinningTableRepository tableRepo = mock(DinningTableRepository.class);
        WebSocketService wsService = mock(WebSocketService.class);
        CustomerRepository customerRepo = mock(CustomerRepository.class);
        RevenueService revenueService = mock(RevenueService.class);

        PaymentService paymentService = new PaymentService(
                orderRepo, orderItemRepo, paymentRepo, notifRepo,
                tableRepo, wsService, customerRepo, revenueService
        );

        // Table not found -> 404
        when(tableRepo.findByIdForUpdate(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> paymentService.settleTableCash(99, List.of(1)))
                .isInstanceOf(ResourceNotFoundException.class);

        // Stale or null orderIds -> 400
        DinningTable table = new DinningTable();
        table.setTableNumber(5);
        table.setTableStatus(TableStatus.OCCUPIED);
        when(tableRepo.findByIdForUpdate(5)).thenReturn(Optional.of(table));
        when(orderRepo.findServingUnpaidOrdersOnTable(5)).thenReturn(List.of());
        assertThatThrownBy(() -> paymentService.settleTableCash(5, List.of(1)))
                .isInstanceOf(BadRequestException.class);

        Order order = new Order();
        order.setOrderId(101);
        order.setTables(table);
        order.setTotalAmount(BigDecimal.valueOf(100000));
        order.setDiscount(BigDecimal.valueOf(20000));
        order.setPaymentStatus(PaymentStatus.UNPAID);
        order.setStatus(OrderStatus.PENDING);
        when(orderRepo.findServingUnpaidOrdersOnTable(5)).thenReturn(List.of(order));
        assertThatThrownBy(() -> paymentService.settleTableCash(5, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> paymentService.settleTableCash(5, List.of(999)))
                .isInstanceOf(BadRequestException.class);

        // Existing PENDING or PAID payment -> 400
        Payment existingPending = new Payment();
        existingPending.setStatus(PaymentStatus.PENDING);
        when(paymentRepo.findByOrder_OrderId(101)).thenReturn(existingPending);
        assertThatThrownBy(() -> paymentService.settleTableCash(5, List.of(101)))
                .isInstanceOf(BadRequestException.class);

        existingPending.setStatus(PaymentStatus.PAID);
        assertThatThrownBy(() -> paymentService.settleTableCash(5, List.of(101)))
                .isInstanceOf(BadRequestException.class);

        // Existing CANCELLED payment reused, discount deducted, table becomes AVAILABLE
        existingPending.setStatus(PaymentStatus.CANCELLED);
        when(orderRepo.existsByTablesTableNumberAndPaymentStatus(5, PaymentStatus.UNPAID)).thenReturn(false);
        List<Order> settled = paymentService.settleTableCash(5, List.of(101));
        assertThat(settled).containsExactly(order);
        assertThat(existingPending.getAmount()).isEqualByComparingTo("80000");
        assertThat(table.getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        // Null discount + another unpaid order still on table -> table stays OCCUPIED
        Order order2 = new Order();
        order2.setOrderId(102);
        order2.setTables(table);
        order2.setTotalAmount(BigDecimal.valueOf(50000));
        order2.setDiscount(null);
        order2.setPaymentStatus(PaymentStatus.UNPAID);
        order2.setStatus(OrderStatus.PENDING);

        when(orderRepo.findServingUnpaidOrdersOnTable(5)).thenReturn(List.of(order2));
        when(paymentRepo.findByOrder_OrderId(102)).thenReturn(null);
        when(orderRepo.existsByTablesTableNumberAndPaymentStatus(5, PaymentStatus.UNPAID)).thenReturn(true);
        paymentService.settleTableCash(5, List.of(102));
        assertThat(table.getTableStatus()).isEqualTo(TableStatus.OCCUPIED);

        // Controller endpoint POST /api/payment/tables/{tableNumber}/cash
        PaymentService mockPaySvc = mock(PaymentService.class);
        when(mockPaySvc.settleTableCash(5, List.of(101))).thenReturn(List.of(order));
        PaymentController payCtrl = new PaymentController(
                mockPaySvc, paymentRepo, orderRepo, tableRepo, wsService,
                new ObjectMapper().registerModule(new JavaTimeModule()));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(payCtrl)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
        mvc.perform(post("/api/payment/tables/5/cash")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[101]"))
                .andExpect(status().isNoContent());
    }

    @Test
    void adminDeleteTable_andAuthStaffOtpGuard_andFeedbackAndSalaryNulls() throws Exception {
        // AdminController deleteTable 404 & DataIntegrityViolationException 409
        DinningTableService tableSvc = mock(DinningTableService.class);
        doThrow(new ResourceNotFoundException("Not found")).when(tableSvc).deleteTable(77);
        doThrow(new DataIntegrityViolationException("FK")).when(tableSvc).deleteTable(78);

        AdminController adminCtrl = new AdminController(
                mock(StaffService.class), mock(AuthService.class), mock(ShiftService.class),
                mock(RevenueService.class), mock(StaffRepository.class), mock(StaffShiftService.class),
                mock(StaffShiftRepository.class), tableSvc);
        MockMvc adminMvc = MockMvcBuilders.standaloneSetup(adminCtrl)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
        adminMvc.perform(delete("/api/admin/tables/77")).andExpect(status().isNotFound());
        adminMvc.perform(delete("/api/admin/tables/78")).andExpect(status().isConflict());

        // AuthService.resetPassword rejects null OTP and staff: prefix
        AuthService authService = new AuthService(
                mock(UserRepository.class), mock(StaffRepository.class), mock(CustomerRepository.class),
                new BCryptPasswordEncoder(4), mock(JwtTokenService.class),
                mock(AuthenticationManager.class), mock(EmailService.class));
        ResetPasswordRequestDto nullOtp = new ResetPasswordRequestDto();
        nullOtp.setOtp(null);
        assertThatThrownBy(() -> authService.resetPassword(nullOtp)).isInstanceOf(IllegalArgumentException.class);
        ResetPasswordRequestDto staffOtp = new ResetPasswordRequestDto();
        staffOtp.setOtp("staff:0:hash");
        assertThatThrownBy(() -> authService.resetPassword(staffOtp)).isInstanceOf(IllegalArgumentException.class);

        // CustomerFeedbackService null rating, null customer & null feedbackDate
        CustomerFeedbackRepository fbRepo = mock(CustomerFeedbackRepository.class);
        CustomerFeedbackService fbService = new CustomerFeedbackService();
        ReflectionTestUtils.setField(fbService, "feedbackRepository", fbRepo);
        CustomerFeedback fb = new CustomerFeedback();
        fb.setFeedbackId(1);
        fb.setCustomer(null);
        fb.setOrder(null);
        fb.setRating(5);
        fb.setComment("Tốt");
        fb.setFeedbackDate(null);
        fb.setStatus(FeedbackStatus.NEW);
        when(fbRepo.findFeedbacksWithFilters(any(), any(), any(), any())).thenReturn(List.of(fb));
        var fbList = fbService.getAllFeedbacks(null, null, null);
        assertThat(fbList).hasSize(1);
        assertThat(fbList.get(0).getCustomerName()).isEqualTo("Khách hàng");

        // SalaryController with null staff
        StaffMonthlySalaryRepository salaryRepo = mock(StaffMonthlySalaryRepository.class);
        StaffMonthlySalary orphanSalary = new StaffMonthlySalary();
        orphanSalary.setSalaryId(1);
        orphanSalary.setStaff(null);
        when(salaryRepo.findAll()).thenReturn(List.of(orphanSalary));
        SalaryController salaryCtrl = new SalaryController();
        ReflectionTestUtils.setField(salaryCtrl, "repository", salaryRepo);
        var salaries = salaryCtrl.getAllMonthlySalaries();
        assertThat(salaries).hasSize(1);
        assertThat(salaries.get(0).staffId()).isNull();
        assertThat(salaries.get(0).staffName()).isNull();
    }
}
