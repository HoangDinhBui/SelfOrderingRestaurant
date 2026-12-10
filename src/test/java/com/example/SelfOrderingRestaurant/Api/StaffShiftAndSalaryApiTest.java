package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.SalaryController;
import com.example.SelfOrderingRestaurant.Controller.ShiftController;
import com.example.SelfOrderingRestaurant.Controller.StaffController;
import com.example.SelfOrderingRestaurant.Dto.Response.ShiftResponseDTO.ShiftResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.StaffResponseDTO.GetAllStaffResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.Shift;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.StaffMonthlySalary;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.UnauthorizedException;
import com.example.SelfOrderingRestaurant.Repository.StaffMonthlySalaryRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Service.ShiftService;
import com.example.SelfOrderingRestaurant.Service.StaffService;
import com.example.SelfOrderingRestaurant.Service.StaffShiftService;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StaffShiftAndSalaryApiTest {

    private StaffShiftService staffShiftService;
    private StaffService staffService;
    private StaffRepository staffRepository;
    private ShiftService shiftService;
    private StaffMonthlySalaryRepository salaryRepository;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        staffShiftService = mock(StaffShiftService.class);
        staffService = mock(StaffService.class);
        staffRepository = mock(StaffRepository.class);
        shiftService = mock(ShiftService.class);
        salaryRepository = mock(StaffMonthlySalaryRepository.class);

        SalaryController salaryController = new SalaryController();
        ReflectionTestUtils.setField(salaryController, "repository", salaryRepository);

        mvc = MockMvcBuilders.standaloneSetup(
                        new StaffController(staffShiftService, staffService, staffRepository),
                        new ShiftController(shiftService),
                        salaryController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void staffShiftRegistrationAndManagement_coverSuccessAndErrorStatuses() throws Exception {
        Staff s = new Staff(); s.setStaffId(2); s.setFullname("An");
        Shift sh = new Shift(); sh.setShiftId(1); sh.setName("Sáng");
        when(staffShiftService.getAvailableShifts()).thenReturn(List.of(sh));
        when(staffShiftService.getCurrentStaff()).thenReturn(s);
        when(staffShiftService.getStaffSchedule(s)).thenReturn(Map.of(LocalDate.of(2026, 12, 10), List.of()));
        when(staffShiftService.registerShift(eq(s), any())).thenReturn(Map.of("registeredShiftIds", List.of(10)));
        when(staffShiftService.getAvailableShiftsForWeek(any())).thenReturn(Map.of(LocalDate.of(2026, 12, 10), List.of()));

        mvc.perform(get("/api/staff/shifts/available")).andExpect(status().isOk());
        mvc.perform(get("/api/staff/shifts/my-schedule")).andExpect(status().isOk());
        mvc.perform(post("/api/staff/shifts/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shiftId\":1,\"date\":\"2026-12-15\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registeredShiftIds[0]").value(10));
        mvc.perform(delete("/api/staff/shifts/10")).andExpect(status().isOk());
        mvc.perform(get("/api/staff/shifts/available-week").param("weekStart", "2026-12-14"))
                .andExpect(status().isOk());

        when(staffShiftService.getStaffSchedule(s)).thenThrow(new UnauthorizedException("No auth"));
        mvc.perform(get("/api/staff/shifts/my-schedule")).andExpect(status().isUnauthorized());

        doThrow(new BadRequestException("Full")).when(staffShiftService).registerShift(eq(s), any());
        mvc.perform(post("/api/staff/shifts/register")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shiftId\":1}"))
                .andExpect(status().isBadRequest());

        doThrow(new ResourceNotFoundException("Missing")).when(staffShiftService).cancelShift(s, 99);
        mvc.perform(delete("/api/staff/shifts/99")).andExpect(status().isNotFound());

        GetAllStaffResponseDTO dto = new GetAllStaffResponseDTO(2, "An", "Phục vụ", UserStatus.ACTIVE, "Phục vụ", "a@b.c", "09", BigDecimal.TEN, 8.0);
        when(staffService.getAllStaff()).thenReturn(List.of(dto));
        when(staffService.getStaffById(2)).thenReturn(dto);
        when(staffRepository.findByUserUsername("an")).thenReturn(Optional.of(s));

        mvc.perform(get("/api/staff")).andExpect(status().isOk());
        mvc.perform(get("/api/staff/2")).andExpect(status().isOk());
        mvc.perform(get("/api/staff/by-username/an")).andExpect(status().isOk());
        mvc.perform(post("/api/staff/assign-shift")
                        .param("staffId", "2").param("shiftId", "1").param("date", "2026-12-15"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/staff/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"position\":\"Bếp\",\"salary\":7000000,\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/staff/2")).andExpect(status().isOk());

        doThrow(new EntityNotFoundException("no")).when(staffService).deleteStaff(99);
        mvc.perform(delete("/api/staff/99")).andExpect(status().isNotFound());
    }

    @Test
    void shiftAndSalaryEndpoints_coverCrudAndMonthlyList() throws Exception {
        ShiftResponseDTO s1 = new ShiftResponseDTO(); s1.setShiftId(1); s1.setName("Sáng");
        when(shiftService.getAllShifts()).thenReturn(List.of(s1));
        when(shiftService.getShiftById(1)).thenReturn(s1);
        when(shiftService.createShift(any())).thenReturn(s1);
        when(shiftService.updateShift(eq(1), any())).thenReturn(s1);

        mvc.perform(get("/api/shifts")).andExpect(status().isOk());
        mvc.perform(get("/api/shifts/1")).andExpect(status().isOk());
        mvc.perform(get("/api/shifts/99")).andExpect(status().isNotFound());
        mvc.perform(post("/api/shifts").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sáng\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/shifts/1").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Sáng\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/shifts/99").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"X\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/shifts/1")).andExpect(status().isOk());

        when(salaryRepository.findAll()).thenReturn(List.of(new StaffMonthlySalary()));
        mvc.perform(get("/api/salary/monthly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}
