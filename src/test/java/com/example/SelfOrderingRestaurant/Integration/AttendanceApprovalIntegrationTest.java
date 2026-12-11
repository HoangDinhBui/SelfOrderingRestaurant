package com.example.SelfOrderingRestaurant.Integration;

import com.example.SelfOrderingRestaurant.Entity.Attendance;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Repository.AttendanceRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AttendanceApprovalIntegrationTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime MORNING = LocalDateTime.of(2026, 12, 11, 8, 5);

    @MockitoBean
    private Clock clock;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private StaffRepository staffRepository;
    @Autowired private AttendanceRepository attendanceRepository;

    private Staff staff;

    @BeforeEach
    void setUp() {
        when(clock.getZone()).thenReturn(ZONE);
        when(clock.instant()).thenReturn(MORNING.atZone(ZONE).toInstant());

        User u = new User();
        u.setUsername("it_att_staff");
        u.setEmail("it_att_staff@test.local");
        u.setPassword("encoded");
        u.setUserType(UserType.STAFF);
        u.setUserStatus(UserStatus.ACTIVE);
        u.setPhone("0902000333");
        u = userRepository.save(u);

        Staff s = new Staff();
        s.setUser(u);
        s.setFullname("Nguyễn Văn Chấm Công");
        s.setPosition("Service staff");
        s.setSalary(new BigDecimal("7500000"));
        s.setHireDate(LocalDate.of(2025, 1, 1));
        s.setStatus(UserStatus.ACTIVE);
        s.setTotalWorkingHours(0.0);
        staff = staffRepository.save(s);
    }

    @Test
    @WithMockUser(username = "it_att_staff", roles = "STAFF")
    void manualCheckIn_persistsPendingManualRecord_andTodayShowsCheckedIn() throws Exception {
        MvcResult res = mvc.perform(post("/api/attendance/manual")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "type", "CHECK_IN",
                                "reason", "Camera bị ngược sáng ở quầy thu ngân"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("CHECK_IN"))
                .andExpect(jsonPath("$.manual").value(true))
                .andReturn();

        JsonNode body = objectMapper.readTree(res.getResponse().getContentAsString());
        Integer attendanceId = body.get("attendanceId").asInt();

        Attendance saved = attendanceRepository.findById(attendanceId).orElseThrow();
        assertThat(saved.getManual()).isTrue();
        assertThat(saved.getApproved()).isNull();
        assertThat(saved.getManualReason()).isEqualTo("Camera bị ngược sáng ở quầy thu ngân");

        mvc.perform(get("/api/attendance/today"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKED_IN"));
    }

    @Test
    @WithMockUser(username = "it_att_admin", roles = "ADMIN")
    void adminListsPending_andApprovesManualAttendance_thenDuplicateApprovalFails() throws Exception {
        Attendance pending = new Attendance();
        pending.setStaffId(staff.getStaffId());
        pending.setCheckInTime(MORNING);
        pending.setCheckOutTime(MORNING.plusHours(4));
        pending.setStatus(Attendance.AttendanceStatus.CHECK_OUT);
        pending.setManual(true);
        pending.setApproved(null);
        pending.setWorkingHours(4.0);
        pending.setManualReason("Mạng chập chờn không quét mặt được");
        pending = attendanceRepository.save(pending);

        mvc.perform(get("/api/attendance/pending"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.attendanceId == " + pending.getAttendanceId() + ")].staffName")
                        .value(org.hamcrest.Matchers.hasItem("Nguyễn Văn Chấm Công")));

        mvc.perform(patch("/api/attendance/" + pending.getAttendanceId() + "/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approved", true))))
                .andExpect(status().isNoContent());

        Attendance reviewed = attendanceRepository.findById(pending.getAttendanceId()).orElseThrow();
        assertThat(reviewed.getApproved()).isTrue();

        mvc.perform(patch("/api/attendance/" + pending.getAttendanceId() + "/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approved", false))))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(username = "it_att_admin", roles = "ADMIN")
    void adminRejectsManualAttendance_setsApprovedFalse_andKeepsStaffHoursZero() throws Exception {
        Attendance pending = new Attendance();
        pending.setStaffId(staff.getStaffId());
        pending.setCheckInTime(MORNING);
        pending.setCheckOutTime(MORNING.plusHours(5));
        pending.setStatus(Attendance.AttendanceStatus.CHECK_OUT);
        pending.setManual(true);
        pending.setApproved(null);
        pending.setWorkingHours(5.0);
        pending.setManualReason("Lý do không hợp lệ");
        pending = attendanceRepository.save(pending);

        mvc.perform(patch("/api/attendance/" + pending.getAttendanceId() + "/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approved", false))))
                .andExpect(status().isNoContent());

        Attendance reviewed = attendanceRepository.findById(pending.getAttendanceId()).orElseThrow();
        Staff reloadedStaff = staffRepository.findById(staff.getStaffId()).orElseThrow();
        assertThat(reviewed.getApproved()).isFalse();
        assertThat(reloadedStaff.getTotalWorkingHours()).isEqualTo(0.0);
    }

    @Test
    @WithMockUser(username = "it_att_staff", roles = "STAFF")
    void staffCannotAccessAdminPendingOrApprovalEndpoints() throws Exception {
        mvc.perform(get("/api/attendance/pending"))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/attendance/1/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approved", true))))
                .andExpect(status().isForbidden());
    }
}
