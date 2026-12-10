package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.AttendanceController;
import com.example.SelfOrderingRestaurant.Controller.CategoryController;
import com.example.SelfOrderingRestaurant.Controller.NotificationController;
import com.example.SelfOrderingRestaurant.Dto.Response.AttendanceResponseDTO.AttendanceTodayDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.CategoryResponseDTO.CategoryResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.Attendance;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Repository.AttendanceRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Service.CategoryService;
import com.example.SelfOrderingRestaurant.Service.Imp.IAttendanceService;
import com.example.SelfOrderingRestaurant.Service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NotificationAttendanceCategoryApiTest {

    private NotificationService notificationService;
    private IAttendanceService attendanceService;
    private AttendanceRepository attendanceRepository;
    private StaffRepository staffRepository;
    private CategoryService categoryService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        notificationService = mock(NotificationService.class);
        attendanceService = mock(IAttendanceService.class);
        attendanceRepository = mock(AttendanceRepository.class);
        staffRepository = mock(StaffRepository.class);
        categoryService = mock(CategoryService.class);

        mvc = MockMvcBuilders.standaloneSetup(
                        new NotificationController(notificationService),
                        new AttendanceController(attendanceService, attendanceRepository, staffRepository),
                        new CategoryController(categoryService))
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void notificationEndpoints_coverAllRoutesAndErrorBranches() throws Exception {
        NotificationResponseDTO dto = new NotificationResponseDTO();
        dto.setNotificationId(1);
        dto.setContent("Cần hỗ trợ");
        when(notificationService.getNotificationsByUserId(1)).thenReturn(List.of(dto));
        when(notificationService.getCurrentShiftNotifications()).thenReturn(List.of(dto));
        when(notificationService.getNotificationsByTableId(5)).thenReturn(List.of(dto));

        mvc.perform(get("/api/notifications/1")).andExpect(status().isOk());
        mvc.perform(get("/api/notifications/shift/current")).andExpect(status().isOk());
        mvc.perform(get("/api/notifications/table/5")).andExpect(status().isOk());
        mvc.perform(post("/api/notifications").contentType(MediaType.APPLICATION_JSON).content("{\"tableNumber\":5}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/notifications/1/read")).andExpect(status().isOk());
        mvc.perform(delete("/api/notifications/1")).andExpect(status().isOk());
        mvc.perform(delete("/api/notifications/read/1")).andExpect(status().isOk());

        when(notificationService.getNotificationsByUserId(99)).thenThrow(new RuntimeException("db"));
        when(notificationService.getCurrentShiftNotifications()).thenThrow(new RuntimeException("db"));
        when(notificationService.getNotificationsByTableId(99)).thenThrow(new RuntimeException("db"));
        doThrow(new RuntimeException("db")).when(notificationService).markNotificationAsRead(99);
        doThrow(new RuntimeException("db")).when(notificationService).deleteNotification(99);
        doThrow(new RuntimeException("db")).when(notificationService).deleteAllReadNotifications(99);

        mvc.perform(get("/api/notifications/99")).andExpect(status().isInternalServerError());
        mvc.perform(get("/api/notifications/shift/current")).andExpect(status().isInternalServerError());
        mvc.perform(get("/api/notifications/table/99")).andExpect(status().isInternalServerError());
        mvc.perform(put("/api/notifications/99/read")).andExpect(status().isInternalServerError());
        mvc.perform(delete("/api/notifications/99")).andExpect(status().isInternalServerError());
        mvc.perform(delete("/api/notifications/read/99")).andExpect(status().isInternalServerError());
    }

    @Test
    void attendanceRemainingEndpoints_coverTodayPendingHistoryAndAddFace() throws Exception {
        TestingAuthenticationToken auth = new TestingAuthenticationToken("an", "pw");
        when(attendanceService.today("an")).thenReturn(new AttendanceTodayDTO("NONE", null, null));
        when(attendanceService.pending()).thenReturn(List.of());
        when(attendanceRepository.findAll()).thenReturn(List.of(new Attendance()));

        mvc.perform(get("/api/attendance/today").principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NONE"));
        mvc.perform(get("/api/attendance/pending")).andExpect(status().isOk());
        mvc.perform(get("/api/attendance/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        Staff staff = new Staff();
        staff.setStaffId(999);
        when(staffRepository.findById(999)).thenReturn(Optional.of(staff));
        when(staffRepository.findById(888)).thenReturn(Optional.empty());

        Path created = Paths.get("uploads/staff_faces/999.jpg");
        Path missing = Paths.get("uploads/staff_faces/888.jpg");
        try {
            MockMultipartFile img = new MockMultipartFile("image", "face.jpg", "image/jpeg", new byte[]{1, 2});
            mvc.perform(multipart("/api/attendance/add-face").file(img).param("staffId", "999"))
                    .andExpect(status().isOk());
            assertThat(staff.getFaceImagePath()).contains("999.jpg");

            mvc.perform(multipart("/api/attendance/add-face").file(img).param("staffId", "888"))
                    .andExpect(status().isNotFound());
        } finally {
            Files.deleteIfExists(created);
            Files.deleteIfExists(missing);
        }
    }

    @Test
    void categoryController_coversSuccessAndAllErrorHandlers() throws Exception {
        when(categoryService.getAllCategories()).thenReturn(List.of(new CategoryResponseDTO(1, "Món chính")));
        when(categoryService.getCategoryById(1)).thenReturn(new CategoryResponseDTO(1, "Món chính"));
        when(categoryService.deleteCategory(1)).thenReturn(true);
        when(categoryService.deleteCategory(99)).thenReturn(false);

        mvc.perform(get("/api/categories")).andExpect(status().isOk());
        mvc.perform(get("/api/categories/1")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Đồ uống\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/categories/1").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Tráng miệng\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/categories/1")).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/categories/99")).andExpect(status().isNotFound());

        when(categoryService.getAllCategories()).thenThrow(new RuntimeException("db"));
        when(categoryService.getCategoryById(99)).thenThrow(new IllegalArgumentException("missing"));
        when(categoryService.getCategoryById(500)).thenThrow(new RuntimeException("err"));
        doThrow(new IllegalArgumentException("dup")).when(categoryService).createCategory(any());
        doThrow(new IllegalArgumentException("bad")).when(categoryService).updateCategory(eq(99), any());
        doThrow(new RuntimeException("err")).when(categoryService).updateCategory(eq(500), any());
        when(categoryService.deleteCategory(500)).thenThrow(new RuntimeException("err"));

        mvc.perform(get("/api/categories")).andExpect(status().isInternalServerError());
        mvc.perform(get("/api/categories/99")).andExpect(status().isNotFound());
        mvc.perform(get("/api/categories/500")).andExpect(status().isInternalServerError());
        mvc.perform(post("/api/admin/categories").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Dup\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/categories/99").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Bad\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/categories/500").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Err\"}"))
                .andExpect(status().isInternalServerError());
        mvc.perform(delete("/api/admin/categories/500")).andExpect(status().isInternalServerError());
    }
}
