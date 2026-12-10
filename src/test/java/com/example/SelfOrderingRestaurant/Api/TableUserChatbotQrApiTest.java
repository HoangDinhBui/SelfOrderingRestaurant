package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.ChatbotController;
import com.example.SelfOrderingRestaurant.Controller.DinningTableController;
import com.example.SelfOrderingRestaurant.Controller.QrController;
import com.example.SelfOrderingRestaurant.Controller.UserController;
import com.example.SelfOrderingRestaurant.Dto.Response.ChatbotResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.DinningTableResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.UserResponseDTO.UserResponseDTO;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Service.ChatbotService;
import com.example.SelfOrderingRestaurant.Service.DinningTableService;
import com.example.SelfOrderingRestaurant.Service.Imp.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TableUserChatbotQrApiTest {

    @TempDir
    Path tempDir;

    private DinningTableService tableService;
    private IUserService userService;
    private ChatbotService chatbotService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        tableService = mock(DinningTableService.class);
        userService = mock(IUserService.class);
        chatbotService = mock(ChatbotService.class);

        QrController qrController = new QrController();
        ReflectionTestUtils.setField(qrController, "uploadDir", tempDir.toString());

        mvc = MockMvcBuilders.standaloneSetup(
                        new DinningTableController(tableService),
                        new UserController(userService),
                        new ChatbotController(chatbotService),
                        qrController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void staffTablesAndAdminUsers_coverAllRoutes() throws Exception {
        DinningTableResponseDTO t = new DinningTableResponseDTO(1, 4, "AVAILABLE");
        when(tableService.getAllTables()).thenReturn(List.of(t));
        when(tableService.getTableById(1)).thenReturn(t);

        mvc.perform(get("/api/staff/tables")).andExpect(status().isOk()).andExpect(jsonPath("$[0].table_id").value(1));
        mvc.perform(get("/api/staff/tables/1")).andExpect(status().isOk()).andExpect(jsonPath("$.capacity").value(4));
        mvc.perform(put("/api/staff/tables/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"OCCUPIED\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/staff/tables/swap").param("tableNumberA", "1").param("tableNumberB", "2"))
                .andExpect(status().isOk());
        verify(tableService).swapTables(1, 2);

        UserResponseDTO uDto = new UserResponseDTO(
                3, "staff2", "s2@test.com", "0903", UserType.STAFF, UserStatus.ACTIVE, null, null);
        when(userService.getAllUsers()).thenReturn(List.of(uDto));
        when(userService.getUserById(3)).thenReturn(uDto);
        when(userService.createUser(any())).thenReturn(uDto);
        when(userService.updateUser(eq(3), any())).thenReturn(uDto);

        mvc.perform(get("/api/admin/users")).andExpect(status().isOk()).andExpect(jsonPath("$[0].username").value("staff2"));
        mvc.perform(get("/api/admin/users/3")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff2\",\"email\":\"s2@test.com\",\"password\":\"12345678\"}"))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/admin/users/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"0909\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/users/3")).andExpect(status().isNoContent());
        verify(userService).deleteUser(3);
    }

    @Test
    void chatbotAndQrUpload_workCleanly() throws Exception {
        when(chatbotService.askChatbot(any())).thenReturn(new ChatbotResponseDTO("Quán có Phở bò ạ!"));

        mvc.perform(post("/api/chatbot/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Có món gì?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("Quán có Phở bò ạ!"));

        MockMultipartFile qrFile = new MockMultipartFile("file", "qr.png", "image/png", new byte[]{1, 2, 3});
        mvc.perform(multipart("/api/qr/upload").file(qrFile).param("tableNumber", "7"))
                .andExpect(status().isOk());

        assertThat(Files.exists(tempDir.resolve("QR").resolve("table_7_qr.png"))).isTrue();
    }
}
