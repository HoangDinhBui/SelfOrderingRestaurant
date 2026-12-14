package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.AdminController;
import com.example.SelfOrderingRestaurant.Dto.Request.DinningTableRequestDTO.UpdateTableRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.DinningTableResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.RevenueResponseDTO.MonthlyRevenueDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.RevenueResponseDTO.OverviewRevenueDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.RevenueResponseDTO.YearlyRevenueDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.ShiftResponseDTO.ShiftResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.StaffResponseDTO.GetAllStaffResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.UserResponseDTO.AuthResponseDto;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffShiftRepository;
import com.example.SelfOrderingRestaurant.Service.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AdminApiTest {

    private StaffService staffService;
    private AuthService authService;
    private ShiftService shiftService;
    private RevenueService revenueService;
    private StaffRepository staffRepository;
    private StaffShiftService staffShiftService;
    private StaffShiftRepository staffShiftRepository;
    private DinningTableService dinningTableService;
    private AdminController controller;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        staffService = mock(StaffService.class);
        authService = mock(AuthService.class);
        shiftService = mock(ShiftService.class);
        revenueService = mock(RevenueService.class);
        staffRepository = mock(StaffRepository.class);
        staffShiftService = mock(StaffShiftService.class);
        staffShiftRepository = mock(StaffShiftRepository.class);
        dinningTableService = mock(DinningTableService.class);

        controller = new AdminController(staffService, authService, shiftService, revenueService,
                staffRepository, staffShiftService, staffShiftRepository, dinningTableService);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void tablesAndStaffAndShiftEndpoints_workCleanly() throws Exception {
        DinningTableResponseDTO tDto = new DinningTableResponseDTO(1, 4, "AVAILABLE");
        when(dinningTableService.getAllTables()).thenReturn(List.of(tDto));
        when(dinningTableService.createTable(any())).thenReturn(tDto);
        when(dinningTableService.updateTable(eq(1), any())).thenReturn(tDto);

        mvc.perform(get("/api/admin/tables")).andExpect(status().isOk()).andExpect(jsonPath("$[0].table_id").value(1));
        mvc.perform(post("/api/admin/tables")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableNumber\":1,\"capacity\":4,\"tableStatus\":\"AVAILABLE\"}"))
                .andExpect(status().isCreated());

        mvc.perform(put("/api/admin/tables/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"capacity\":6}"))
                .andExpect(status().isOk());
        UpdateTableRequestDTO capacityOnly = new UpdateTableRequestDTO();
        capacityOnly.setCapacity(6);
        verify(dinningTableService).updateTable(1, capacityOnly);

        mvc.perform(put("/api/admin/tables/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OCCUPIED\"}"))
                .andExpect(status().isOk());
        UpdateTableRequestDTO statusOnly = new UpdateTableRequestDTO();
        statusOnly.setTableStatus(TableStatus.OCCUPIED);
        verify(dinningTableService).updateTable(1, statusOnly);

        mvc.perform(delete("/api/admin/tables/1")).andExpect(status().isNoContent());
        verify(dinningTableService).deleteTable(1);
        doThrow(new IllegalStateException()).when(dinningTableService).deleteTable(2);
        mvc.perform(delete("/api/admin/tables/2")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Không thể xóa bàn đã có đơn hàng hoặc lịch hẹn."));

        // Staff register, get, update, delete, sorted-by-salary
        AuthResponseDto staffAuth = new AuthResponseDto(); staffAuth.setStaffId(9);
        when(authService.registerStaff(any(), any())).thenReturn(staffAuth);
        mvc.perform(multipart("/api/admin/staff/register")
                        .file(new MockMultipartFile("image", "f.jpg", "image/jpeg", new byte[]{1}))
                        .param("username", "nv1").param("email", "nv1@test.com")
                        .param("password", "12345678").param("fullname", "NV 1").param("position", "Phục vụ"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.staffId").value(9));

        User u = new User(); u.setEmail("nv1@test.com"); u.setPhone("0901");
        Staff s = new Staff(); s.setStaffId(9); s.setFullname("NV 1"); s.setPosition("Phục vụ");
        s.setStatus(UserStatus.ACTIVE); s.setSalary(BigDecimal.TEN); s.setUser(u);
        when(staffRepository.findAllByStatus(UserStatus.ACTIVE)).thenReturn(List.of(s));
        mvc.perform(get("/api/admin/staff")).andExpect(status().isOk()).andExpect(jsonPath("$[0].staff_id").value(9));

        GetAllStaffResponseDTO staffDto = new GetAllStaffResponseDTO(9, "NV 1", "Phục vụ", UserStatus.ACTIVE, "Phục vụ", "a@b.c", "09", BigDecimal.TEN, 10.0);
        when(staffService.getStaffById(9)).thenReturn(staffDto);
        mvc.perform(get("/api/admin/staff/9")).andExpect(status().isOk());

        mvc.perform(put("/api/admin/staff/9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\":\"Bếp\",\"salary\":8000000,\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        doThrow(new EntityNotFoundException("no")).when(staffService).deleteStaff(99);
        mvc.perform(delete("/api/admin/staff/9")).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/staff/99")).andExpect(status().isNotFound());

        when(staffService.getAllStaffSortedBySalary(any())).thenReturn(List.of(staffDto));
        mvc.perform(get("/api/admin/staff/sorted-by-salary").param("year", "2026").param("month", "12"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/staff/sorted-by-salary").param("year", "2026").param("month", "13"))
                .andExpect(status().isBadRequest());

        // Shifts + StaffShifts
        ShiftResponseDTO sh1 = new ShiftResponseDTO(); sh1.setShiftId(1); sh1.setName("Sáng");
        ShiftResponseDTO sh2 = new ShiftResponseDTO(); sh2.setShiftId(2); sh2.setName("Tối");
        when(shiftService.getAllShifts()).thenReturn(List.of(sh1, sh2));
        when(shiftService.getShiftById(1)).thenReturn(sh1);
        when(shiftService.createShift(any())).thenReturn(sh1);
        when(shiftService.updateShift(eq(1), any())).thenReturn(sh1);

        Shift sEntity = new Shift(); sEntity.setShiftId(1);
        StaffShift assigned = new StaffShift(); assigned.setShift(sEntity);
        when(staffShiftRepository.findByDate(LocalDate.of(2026, 12, 12))).thenReturn(List.of(assigned));

        mvc.perform(get("/api/admin/shifts")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/shifts/1")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/shifts/99")).andExpect(status().isNotFound());
        mvc.perform(post("/api/admin/shifts").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sáng\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/shifts/1").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sáng\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/shifts/1")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/shifts/empty").param("date", "2026-12-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].shiftId").value(2));

        mvc.perform(post("/api/admin/staff/shift/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"staffId\":9,\"shiftId\":1,\"date\":\"2026-12-12\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/staff-shifts").param("from", "2026-12-01").param("to", "2026-12-31"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/staff-shifts/5")).andExpect(status().isOk());
    }

    @Test
    void revenueEndpoints_returnOverviewDailyMonthlyYearlyAndExports() throws Exception {
        OverviewRevenueDTO overview = new OverviewRevenueDTO();
        overview.setTotalRevenue(BigDecimal.valueOf(500000));
        when(revenueService.getRevenueOverview()).thenReturn(overview);
        when(revenueService.getDailyRevenue(any(), any())).thenReturn(List.of());
        when(revenueService.getMonthlyRevenue(2026, 12))
                .thenReturn(new MonthlyRevenueDTO(2026, 12, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, 1, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, List.of()));
        when(revenueService.getYearlyRevenue(2026))
                .thenReturn(new YearlyRevenueDTO(2026, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, 1, new HashMap<>(), BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO));

        mvc.perform(get("/api/admin/revenue")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/revenue/daily").param("startDate", "2026-12-01").param("endDate", "2026-12-10"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/revenue/daily").param("startDate", "2026-12-20").param("endDate", "2026-12-10"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/revenue/monthly").param("year", "2026").param("month", "12"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/revenue/monthly").param("year", "2026").param("month", "99"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/revenue/yearly").param("year", "2026"))
                .andExpect(status().isOk());

        when(revenueService.exportRevenueReport(any())).thenReturn("%PDF".getBytes());
        mvc.perform(post("/api/admin/revenue/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportType\":\"monthly\",\"exportFormat\":\"pdf\"}"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        when(revenueService.exportRevenueReport(any())).thenReturn("PK".getBytes());
        mvc.perform(post("/api/admin/revenue/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportType\":\"yearly\",\"exportFormat\":\"excel\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(".xlsx")));
    }
}
