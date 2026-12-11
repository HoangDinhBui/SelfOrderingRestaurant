package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.AdminController;
import com.example.SelfOrderingRestaurant.Controller.DishController;
import com.example.SelfOrderingRestaurant.Controller.NotificationController;
import com.example.SelfOrderingRestaurant.Dto.Request.CustomerRequestDTO.CreateFeedbackRequest;
import com.example.SelfOrderingRestaurant.Dto.Request.DishRequestDTO.DishRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.ReservationRequestDTO.ReservationRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.RevenueRequestDTO.RevenueExportDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Entity.Key.OrderItemKey;
import com.example.SelfOrderingRestaurant.Enum.*;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.TableNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.GraphQL.GraphQLExceptionResolver;
import com.example.SelfOrderingRestaurant.Repository.*;
import com.example.SelfOrderingRestaurant.Service.*;
import graphql.schema.DataFetchingEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ResidualBranchSweepTest {

    @Test
    void dishServiceAndDishController_pendingUpdatesAndUrlBranches_covered() throws Exception {
        DishRepository dishRepo = mock(DishRepository.class);
        CategoryRepository catRepo = mock(CategoryRepository.class);
        FileStorageService storage = mock(FileStorageService.class);
        CloudinaryService cloud = mock(CloudinaryService.class);
        PendingDishUpdateRepository pendingRepo = mock(PendingDishUpdateRepository.class);
        DishService ds = new DishService(dishRepo, catRepo, storage, cloud, pendingRepo);

        // deleteDish with local image, http image, empty image
        Dish localDish = new Dish(); localDish.setDishId(1); localDish.setImage("pho.jpg");
        Dish httpDish = new Dish(); httpDish.setDishId(2); httpDish.setImage("https://cdn/pho.jpg");
        Dish emptyDish = new Dish(); emptyDish.setDishId(3); emptyDish.setImage("");
        when(dishRepo.findById(1)).thenReturn(Optional.of(localDish));
        when(dishRepo.findById(2)).thenReturn(Optional.of(httpDish));
        when(dishRepo.findById(3)).thenReturn(Optional.of(emptyDish));
        ds.deleteDish(1);
        ds.deleteDish(2);
        ds.deleteDish(3);
        verify(storage, times(1)).deleteFile("pho.jpg");

        // applyPendingDishUpdates: empty list, then mixed missing dish / missing cat / invalid status / old local image fail
        when(pendingRepo.findByEffectiveDateTimeBefore(any())).thenReturn(List.of());
        ds.applyPendingDishUpdates();

        PendingDishUpdate uMissingDish = new PendingDishUpdate(); uMissingDish.setPendingId(1); uMissingDish.setDishId(99);
        PendingDishUpdate uMissingCat = new PendingDishUpdate(); uMissingCat.setPendingId(2); uMissingCat.setDishId(1); uMissingCat.setCategoryId(99);
        PendingDishUpdate uBadEnum = new PendingDishUpdate(); uBadEnum.setPendingId(3); uBadEnum.setDishId(1); uBadEnum.setCategoryId(1); uBadEnum.setStatus("BOGUS");
        PendingDishUpdate uOkLocalDelFail = new PendingDishUpdate(); uOkLocalDelFail.setPendingId(4); uOkLocalDelFail.setDishId(1); uOkLocalDelFail.setCategoryId(1); uOkLocalDelFail.setStatus("AVAILABLE"); uOkLocalDelFail.setName("Mới"); uOkLocalDelFail.setImage("new.jpg");

        Category cat = new Category(); cat.setCategoryId(1); cat.setName("Chính");
        when(pendingRepo.findByEffectiveDateTimeBefore(any())).thenReturn(List.of(uMissingDish, uMissingCat, uBadEnum, uOkLocalDelFail));
        when(dishRepo.findById(99)).thenReturn(Optional.empty());
        when(dishRepo.findById(1)).thenReturn(Optional.of(localDish));
        when(catRepo.findById(99)).thenReturn(Optional.empty());
        when(catRepo.findById(1)).thenReturn(Optional.of(cat));
        doThrow(new RuntimeException("fs")).when(storage).deleteFile("pho.jpg");
        ds.applyPendingDishUpdates();

        // DishController URL builder branches (blank, uploads/x, dishes/x, nested sub/x)
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme("http"); req.setServerName("localhost"); req.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        try {
            GetAllDishesRespHelperTest: {
                DishController dc = new DishController(ds, dishRepo, cloud);
                var d1 = new com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.GetAllDishesResponseDTO(1, "A", BigDecimal.TEN, DishStatus.AVAILABLE, "  ", "Cat", "Desc");
                var d2 = new com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.GetAllDishesResponseDTO(2, "B", BigDecimal.TEN, DishStatus.AVAILABLE, "/uploads/dishes/x.jpg", "Cat", "Desc");
                var d3 = new com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.GetAllDishesResponseDTO(3, "C", BigDecimal.TEN, DishStatus.AVAILABLE, "sub/y.jpg", "Cat", "Desc");
                when(dishRepo.findAll()).thenReturn(List.of());
                DishService dsSpy = spy(ds);
                doReturn(List.of(d1, d2, d3)).when(dsSpy).getAllDishes();
                DishController dc2 = new DishController(dsSpy, dishRepo, cloud);
                assertThat(dc2.getDishes().getBody()).hasSize(3);
            }
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void reservationFeedbackNotificationGraphqlAndAdmin_branches_covered() throws Exception {
        // 1. NotificationController direct null-guard branches
        NotificationController nc = new NotificationController(mock(NotificationService.class));
        assertThat(nc.getNotifications(null).getStatusCode().value()).isEqualTo(400);
        assertThat(nc.createNotification(null).getStatusCode().value()).isEqualTo(400);
        assertThat(nc.markAsRead(null).getStatusCode().value()).isEqualTo(400);
        assertThat(nc.deleteNotification(null).getStatusCode().value()).isEqualTo(400);
        assertThat(nc.deleteAllReadNotifications(null).getStatusCode().value()).isEqualTo(400);
        assertThat(nc.getNotificationsByTable(null).getStatusCode().value()).isEqualTo(400);

        // 2. GraphQLExceptionResolver extra branches
        GraphQLExceptionResolver gex = new GraphQLExceptionResolver();
        DataFetchingEnvironment dfe = mock(DataFetchingEnvironment.class);
        graphql.language.Field gf = mock(graphql.language.Field.class);
        graphql.execution.ExecutionStepInfo esi = mock(graphql.execution.ExecutionStepInfo.class);
        when(dfe.getField()).thenReturn(gf);
        when(dfe.getExecutionStepInfo()).thenReturn(esi);
        when(esi.getPath()).thenReturn(graphql.execution.ResultPath.rootPath());
        assertThat((Object) ReflectionTestUtils.invokeMethod(gex, "resolveToSingleError",
                new RuntimeException(new TableNotFoundException("no tbl")), dfe)).isNotNull();
        assertThat((Object) ReflectionTestUtils.invokeMethod(gex, "resolveToSingleError",
                new AccessDeniedException("denied"), dfe)).isNotNull();
        assertThat((Object) ReflectionTestUtils.invokeMethod(gex, "resolveToSingleError",
                new AuthenticationCredentialsNotFoundException("unauth"), dfe)).isNotNull();
        Throwable selfCycle = new RuntimeException("cycle");
        assertThat((Object) ReflectionTestUtils.invokeMethod(gex, "resolveToSingleError", selfCycle, dfe)).isNull();

        // 3. CustomerFeedbackService branches
        CustomerFeedbackRepository fRepo = mock(CustomerFeedbackRepository.class);
        CustomerRepository cRepo = mock(CustomerRepository.class);
        OrderRepository oRepo = mock(OrderRepository.class);
        CustomerFeedbackService cfs = new CustomerFeedbackService();
        ReflectionTestUtils.setField(cfs, "feedbackRepository", fRepo);
        ReflectionTestUtils.setField(cfs, "customerRepository", cRepo);
        ReflectionTestUtils.setField(cfs, "orderRepository", oRepo);

        CreateFeedbackRequest reqNoOrder = new CreateFeedbackRequest();
        reqNoOrder.setRating(5);
        assertThatThrownBy(() -> cfs.createFeedback(reqNoOrder)).isInstanceOf(BadRequestException.class);

        Customer cust = new Customer(); cust.setCustomerId(1); cust.setFullname("Lan");
        when(cRepo.findById(1)).thenReturn(Optional.of(cust));
        CreateFeedbackRequest reqTagsOnly = new CreateFeedbackRequest();
        reqTagsOnly.setCustomerId(1);
        reqTagsOnly.setRating(5);
        reqTagsOnly.setFeedback(null);
        reqTagsOnly.setSelectedTags(List.of("Ngon", "Nhanh"));
        when(fRepo.save(any(CustomerFeedback.class))).thenAnswer(i -> {
            CustomerFeedback cf = i.getArgument(0);
            cf.setFeedbackId(10);
            cf.setFeedbackDate(LocalDateTime.now());
            cf.setStatus(FeedbackStatus.RESOLVED);
            return cf;
        });
        var fbRes = cfs.createFeedback(reqTagsOnly);
        assertThat(fbRes.getComment()).contains("Tags: Ngon, Nhanh");
        assertThat(fbRes.getChecked()).isTrue();

        reqTagsOnly.setSelectedTags(List.of());
        reqTagsOnly.setFeedback("Tốt");
        cfs.createFeedback(reqTagsOnly);

        when(fRepo.findFeedbacksWithFilters(any(), any(), any(), any())).thenReturn(List.of());
        assertThat(cfs.getAllFeedbacks(null, "All", null)).isEmpty();
        assertThat(cfs.getAllFeedbacks("a", "5", "invalid_date")).isEmpty();
        assertThat(cfs.getAllFeedbacks("a", "5", "10/12/2026")).isEmpty();

        // 4. ReservationService list filter, phone error, and null relations
        OrderService osMock = mock(OrderService.class);
        DinningTableRepository dtRepo = mock(DinningTableRepository.class);
        OrderItemRepository oiRepo = mock(OrderItemRepository.class);
        Clock fixed = Clock.fixed(Instant.parse("2026-12-10T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        ReservationPolicy rp = new ReservationPolicy(oRepo, dtRepo, fixed);
        ReservationService rsvSvc = new ReservationService(
                osMock, rp, oRepo, oiRepo, dtRepo, cRepo, mock(com.example.SelfOrderingRestaurant.Security.SecurityUtils.class));

        Order o1 = new Order(); o1.setOrderId(1); o1.setStatus(OrderStatus.SCHEDULED);
        o1.setReservationTime(LocalDateTime.of(2026, 12, 11, 18, 0));
        Order o2 = new Order(); o2.setOrderId(2); o2.setStatus(OrderStatus.CONFIRMED);
        o2.setReservationTime(LocalDateTime.of(2026, 12, 12, 19, 0));
        when(oRepo.findByReservationTimeIsNotNullOrderByReservationTimeAsc()).thenReturn(List.of(o1, o2));
        when(oiRepo.findByOrder(any())).thenReturn(List.of());
        assertThat(rsvSvc.list(LocalDate.of(2026, 12, 11), OrderStatus.SCHEDULED)).hasSize(1);
        assertThat(rsvSvc.list(null, null)).hasSize(2);

        ReservationRequestDTO badPhone = new ReservationRequestDTO();
        badPhone.setCustomerName("A");
        badPhone.setContactPhone("0123456789012");
        assertThatThrownBy(() -> rsvSvc.createByCustomer(badPhone)).isInstanceOf(ValidationException.class);
        badPhone.setContactPhone(null);
        assertThatThrownBy(() -> rsvSvc.createByCustomer(badPhone)).isInstanceOf(ValidationException.class);

        // 5. AdminController residual branches
        AdminController ac = new AdminController(
                mock(StaffService.class), mock(AuthService.class), mock(ShiftService.class),
                mock(RevenueService.class), mock(StaffRepository.class), mock(StaffShiftService.class),
                mock(StaffShiftRepository.class), mock(DinningTableService.class));
        MockMvc adminMvc = MockMvcBuilders.standaloneSetup(ac).build();
        adminMvc.perform(get("/api/admin/staff").param("status", "INACTIVE")).andExpect(status().isOk());
        adminMvc.perform(get("/api/admin/revenue/daily")).andExpect(status().isOk());
        adminMvc.perform(get("/api/admin/revenue/daily").param("startDate", "2026-12-01")).andExpect(status().isOk());
        adminMvc.perform(get("/api/admin/revenue/monthly").param("year", "1990").param("month", "5")).andExpect(status().isBadRequest());
        adminMvc.perform(get("/api/admin/revenue/monthly").param("year", "2099").param("month", "5")).andExpect(status().isBadRequest());
        adminMvc.perform(get("/api/admin/staff/sorted-by-salary").param("year", "1990").param("month", "5")).andExpect(status().isBadRequest());
        adminMvc.perform(get("/api/admin/staff/sorted-by-salary").param("year", "2099").param("month", "5")).andExpect(status().isBadRequest());
        adminMvc.perform(get("/api/admin/staff/sorted-by-salary").param("year", "2026")).andExpect(status().isOk());

        RevenueExportDTO csvDto = new RevenueExportDTO();
        csvDto.setReportType("daily");
        csvDto.setExportFormat("csv");
        adminMvc.perform(post("/api/admin/revenue/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportType\":\"daily\",\"exportFormat\":\"csv\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void userChatbotInventoryAuthAndWebSocket_residualBranches_covered() throws Exception {
        // 1. UserService (createUser null status, updateUser null fields / unchanged email)
        UserRepository uRepo = mock(UserRepository.class);
        org.springframework.security.crypto.password.PasswordEncoder enc = mock(org.springframework.security.crypto.password.PasswordEncoder.class);
        UserService us = new UserService(uRepo, enc);
        when(uRepo.existsByUsername(any())).thenReturn(false);
        when(uRepo.existsByEmail(any())).thenReturn(false);
        when(enc.encode(any())).thenReturn("hashed");
        when(uRepo.save(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            u.setUserId(1);
            return u;
        });
        var cur = new com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.CreateUserRequestDTO(
                "u1", "pass1234", "u1@test.com", "0901", UserType.CUSTOMER, null);
        assertThat(us.createUser(cur).getUserStatus()).isEqualTo(UserStatus.ACTIVE);

        User exU = new User(); exU.setUserId(1); exU.setEmail("u1@test.com"); exU.setUserType(UserType.CUSTOMER); exU.setUserStatus(UserStatus.ACTIVE);
        when(uRepo.findById(1)).thenReturn(Optional.of(exU));
        var uur = new com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.UpdateUserRequestDTO(null, null, null, null);
        us.updateUser(1, uur);
        uur.setEmail("u1@test.com");
        us.updateUser(1, uur);

        // 2. InventoryService (create with existing supplier, null totalUsedQuantity & null supplier)
        InventoryRepository invRepo = mock(InventoryRepository.class);
        IngredientRepository ingRepo = mock(IngredientRepository.class);
        DishIngredientRepository diRepo = mock(DishIngredientRepository.class);
        SupplierRepository supRepo = mock(SupplierRepository.class);
        InventoryService is = new InventoryService(invRepo, ingRepo, diRepo, supRepo);

        Ingredient ingWithSup = new Ingredient(); ingWithSup.setIngredientId(1); ingWithSup.setName("Bò"); ingWithSup.setSupplier(new Supplier());
        when(ingRepo.findById(1)).thenReturn(Optional.of(ingWithSup));
        var ciReq = new com.example.SelfOrderingRestaurant.Dto.Request.InventoryRequestDTO.CreateInventoryRequestDTO();
        ciReq.setIngredientId(1); ciReq.setQuantity(10.0); ciReq.setUnit("kg");
        is.createInventory(ciReq);

        Ingredient ingNoSup = new Ingredient(); ingNoSup.setIngredientId(2); ingNoSup.setName("Muối"); ingNoSup.setSupplier(null);
        Inventory invNoSup = new Inventory(); invNoSup.setInventoryId(2); invNoSup.setIngredient(ingNoSup); invNoSup.setQuantity(10.0); invNoSup.setUnit("kg");
        when(invRepo.findByIngredientIngredientId(2)).thenReturn(Optional.of(invNoSup));
        when(invRepo.findAll()).thenReturn(List.of(invNoSup));
        when(diRepo.getTotalQuantityUsedByIngredientId(2)).thenReturn(null);
        assertThat(is.getRemainingInventoryByIngredientId(2).getSupplierName()).isEqualTo("N/A");
        assertThat(is.getAllRemainingInventories().get(0).getSupplierName()).isEqualTo("N/A");
        assertThat(is.getAvailableInventories().get(0).getSupplierName()).isEqualTo("N/A");

        // 3. ChatbotService (history null vs non-null, dish UNAVAILABLE & null desc, empty candidates / null body)
        DishRepository dRepo = mock(DishRepository.class);
        Dish dAvail = new Dish(); dAvail.setName("Phở"); dAvail.setPrice(BigDecimal.TEN); dAvail.setStatus(DishStatus.AVAILABLE); dAvail.setDescription(null);
        Dish dUnavail = new Dish(); dUnavail.setName("Hết"); dUnavail.setPrice(BigDecimal.TEN); dUnavail.setStatus(DishStatus.UNAVAILABLE);
        when(dRepo.findAll()).thenReturn(List.of(dAvail, dUnavail));

        ChatbotService cb = new ChatbotService(dRepo);
        ReflectionTestUtils.setField(cb, "apiKey", "dummy-key");
        org.springframework.web.client.RestTemplate rtMock = mock(org.springframework.web.client.RestTemplate.class);
        ReflectionTestUtils.setField(cb, "restTemplate", rtMock);

        when(rtMock.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(org.springframework.http.ResponseEntity.ok(Map.of("candidates", List.of())))
                .thenReturn(org.springframework.http.ResponseEntity.ok(Map.of()))
                .thenReturn(org.springframework.http.ResponseEntity.ok(null));
        var cReq = new com.example.SelfOrderingRestaurant.Dto.Request.ChatbotRequestDTO("Gợi ý",
                List.of(new com.example.SelfOrderingRestaurant.Dto.Request.ChatMessageDTO(true, "hi"),
                        new com.example.SelfOrderingRestaurant.Dto.Request.ChatMessageDTO(false, "hello")));
        assertThat(cb.askChatbot(cReq).getReply()).contains("vấn đề xử lý ngôn ngữ");
        cReq.setHistory(null);
        assertThat(cb.askChatbot(cReq).getReply()).contains("vấn đề xử lý ngôn ngữ");
        assertThat(cb.askChatbot(cReq).getReply()).contains("vấn đề xử lý ngôn ngữ");

        // 4. AuthService branches (forgotPassword null/blank, verifyRegisterOtp master OTP else-if, buildAuthResponse ADMIN missing staff, registerStaff image IO & ok, validateTokenPayload)
        StaffRepository stRepo = mock(StaffRepository.class);
        CustomerRepository cRepo = mock(CustomerRepository.class);
        JwtTokenService jwt = mock(JwtTokenService.class);
        org.springframework.security.authentication.AuthenticationManager am = mock(org.springframework.security.authentication.AuthenticationManager.class);
        EmailService mail = mock(EmailService.class);
        CloudinaryService cloud = mock(CloudinaryService.class);
        AuthService auth = new AuthService(uRepo, stRepo, cRepo, enc, jwt, am, mail);
        ReflectionTestUtils.setField(auth, "cloudinaryService", cloud);

        var fp = new com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.ForgotPasswordRequestDto();
        assertThatThrownBy(() -> auth.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);
        fp.setEmail("  ");
        assertThatThrownBy(() -> auth.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);
        fp.setEmail("a@b.com");
        assertThatThrownBy(() -> auth.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);
        fp.setUsername("  ");
        assertThatThrownBy(() -> auth.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);
        assertThat((Boolean) ReflectionTestUtils.invokeMethod(auth, "isValidEmail", (Object) null)).isFalse();

        // buildAuthResponse CUSTOMER empty & ADMIN empty
        User adminU = new User(); adminU.setUsername("adm"); adminU.setUserType(UserType.ADMIN); adminU.setEmail("a@t.com");
        when(stRepo.findByUser(adminU)).thenReturn(null);
        ReflectionTestUtils.invokeMethod(auth, "buildAuthResponse", adminU);
        User custU = new User(); custU.setUsername("c1"); custU.setUserType(UserType.CUSTOMER); custU.setEmail("c@t.com");
        when(cRepo.findByUser(custU)).thenReturn(Optional.empty());
        ReflectionTestUtils.invokeMethod(auth, "buildAuthResponse", custU);

        // registerStaff with image upload success vs IOException
        var regStaff = new com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.RegisterRequestDto();
        regStaff.setUsername("nv99"); regStaff.setEmail("nv99@t.com"); regStaff.setPassword("Pass12345");
        regStaff.setFullname("NV"); regStaff.setPosition("Waiter"); regStaff.setSalary(BigDecimal.TEN);
        org.springframework.mock.web.MockMultipartFile img = new org.springframework.mock.web.MockMultipartFile("i", "a.jpg", "image/jpeg", new byte[]{1});
        when(cloud.uploadImage(img)).thenReturn("https://cdn/nv.jpg");
        when(stRepo.save(any(Staff.class))).thenAnswer(i -> i.getArgument(0));
        auth.registerStaff(regStaff, img);
        when(cloud.uploadImage(img)).thenThrow(new java.io.IOException("io fail"));
        assertThatThrownBy(() -> auth.registerStaff(regStaff, img)).isInstanceOf(RuntimeException.class);

        // validateTokenPayload branches
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(auth, "validateTokenPayload", (Object) null)).isInstanceOf(RuntimeException.class);
        var pBadDom = new com.google.api.client.googleapis.auth.oauth2.GoogleIdToken.Payload();
        pBadDom.setEmail("user@yahoo.com");
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(auth, "validateTokenPayload", pBadDom)).isInstanceOf(RuntimeException.class);
        var pExp = new com.google.api.client.googleapis.auth.oauth2.GoogleIdToken.Payload();
        pExp.setEmail("user@gmail.com");
        pExp.setExpirationTimeSeconds(1000L);
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(auth, "validateTokenPayload", pExp)).isInstanceOf(RuntimeException.class);
        var pOk = new com.google.api.client.googleapis.auth.oauth2.GoogleIdToken.Payload();
        pOk.setEmail("user@gmail.com");
        pOk.setExpirationTimeSeconds(System.currentTimeMillis() / 1000 + 3600);
        ReflectionTestUtils.invokeMethod(auth, "validateTokenPayload", pOk);

        // 5. NotificationWebSocketHandler closed sessions branch when non-empty customerSessions & closed sessions
        var wsHandler = new com.example.SelfOrderingRestaurant.WebSocket.NotificationWebSocketHandler();
        ReflectionTestUtils.setField(wsHandler, "objectMapper", new com.fasterxml.jackson.databind.ObjectMapper());
        org.springframework.web.socket.WebSocketSession closedS = mock(org.springframework.web.socket.WebSocketSession.class);
        when(closedS.getId()).thenReturn("c-1");
        when(closedS.isOpen()).thenReturn(false);
        when(closedS.getUri()).thenReturn(java.net.URI.create("ws://localhost/ws?userType=CUSTOMER&tableNumber=7"));
        wsHandler.afterConnectionEstablished(closedS);

        org.springframework.web.socket.WebSocketSession sClosed = mock(org.springframework.web.socket.WebSocketSession.class);
        when(sClosed.getId()).thenReturn("s-closed");
        when(sClosed.isOpen()).thenReturn(false);
        when(sClosed.getUri()).thenReturn(java.net.URI.create("ws://localhost/ws?userType=STAFF&userId=10"));
        wsHandler.afterConnectionEstablished(sClosed);

        org.springframework.web.socket.WebSocketSession aClosed = mock(org.springframework.web.socket.WebSocketSession.class);
        when(aClosed.getId()).thenReturn("a-closed");
        when(aClosed.isOpen()).thenReturn(false);
        when(aClosed.getUri()).thenReturn(java.net.URI.create("ws://localhost/ws?userType=ADMIN&userId=1"));
        wsHandler.afterConnectionEstablished(aClosed);

        var noteDto = com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO.builder()
                .title("T").content("C").build();
        wsHandler.sendNotificationToUser(10, noteDto);
        wsHandler.sendNotificationToStaff(noteDto);
        wsHandler.sendNotificationToCustomer(7, noteDto);
        wsHandler.sendTableTransferNotification(new com.example.SelfOrderingRestaurant.Dto.Response.DinningTableResponseDTO.TableTransferNotificationDTO(1, 2));
        wsHandler.afterConnectionClosed(closedS, org.springframework.web.socket.CloseStatus.NORMAL);

        // 6. DishService, DinningTableService, AuthService & PaymentController final easy branches
        DishRepository dsRepo = mock(DishRepository.class);
        CategoryRepository catRepo = mock(CategoryRepository.class);
        DishService dishSvc = new DishService(dsRepo, catRepo, mock(FileStorageService.class), cloud, mock(PendingDishUpdateRepository.class));
        Authentication admAuth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "adm", "p", List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")));
        Dish nullImgDish = new Dish(); nullImgDish.setDishId(50); nullImgDish.setImage(null);
        when(dsRepo.findById(50)).thenReturn(Optional.of(nullImgDish));
        dishSvc.deleteDish(50);

        DishRequestDTO emptyNameReq = new DishRequestDTO();
        emptyNameReq.setName("");
        assertThatThrownBy(() -> dishSvc.createDish(emptyNameReq, admAuth)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> dishSvc.updateDish(50, emptyNameReq, admAuth)).isInstanceOf(ValidationException.class);

        emptyNameReq.setName("ValidDish"); emptyNameReq.setPrice(BigDecimal.TEN); emptyNameReq.setCategoryId(1); emptyNameReq.setStatus(DishStatus.AVAILABLE);
        emptyNameReq.setImage(new org.springframework.mock.web.MockMultipartFile("i", new byte[0]));
        Category cObj = new Category(); cObj.setCategoryId(1); cObj.setName("Chính");
        when(catRepo.findById(1)).thenReturn(Optional.of(cObj));
        dishSvc.createDish(emptyNameReq, admAuth);
        dishSvc.updateDish(50, emptyNameReq, admAuth);

        // DinningTableService branches
        DinningTableRepository dtRepo = mock(DinningTableRepository.class);
        OrderRepository oRepo = mock(OrderRepository.class);
        DinningTableService dtSvc = new DinningTableService(dtRepo, oRepo, mock(WebSocketService.class),
                Clock.fixed(Instant.parse("2026-12-10T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh")));
        var ctrOcc = new com.example.SelfOrderingRestaurant.Dto.Request.DinningTableRequestDTO.CreateTableRequestDTO();
        ctrOcc.setTableNumber(20); ctrOcc.setCapacity(2); ctrOcc.setTableStatus(TableStatus.OCCUPIED);
        when(dtRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        assertThat(dtSvc.createTable(ctrOcc).getStatus()).isEqualTo("OCCUPIED");

        DinningTable t20 = new DinningTable(); t20.setTableNumber(20); t20.setTableStatus(TableStatus.OCCUPIED);
        Order paidSingle = new Order(); paidSingle.setPaymentStatus(PaymentStatus.PAID); paidSingle.setStatus(OrderStatus.COMPLETED);
        Order nullResTime = new Order(); nullResTime.setStatus(OrderStatus.CONFIRMED); nullResTime.setReservationTime(null);
        when(dtRepo.findAll()).thenReturn(List.of(t20));
        when(oRepo.findByTableNumber(20)).thenReturn(List.of(paidSingle, nullResTime));
        assertThat(dtSvc.getAllTables().get(0).getStatus()).isEqualTo("OCCUPIED");
        when(oRepo.findByTableNumber(20)).thenReturn(List.of(paidSingle));
        assertThat(dtSvc.getAllTables().get(0).getStatus()).isEqualTo("AVAILABLE");

        // AuthService: empty image on registerStaff & validateTokenPayload with null exp & buildAuthResponse STAFF
        Staff sObj = new Staff(); sObj.setStaffId(1); sObj.setFullname("S");
        when(stRepo.findByUser(adminU)).thenReturn(sObj);
        adminU.setUserType(UserType.STAFF);
        ReflectionTestUtils.invokeMethod(auth, "buildAuthResponse", adminU);
        auth.registerStaff(regStaff, null);
        regStaff.setUsername("nv98"); regStaff.setEmail("nv98@t.com");
        auth.registerStaff(regStaff, new org.springframework.mock.web.MockMultipartFile("i", new byte[0]));
        var pNoExp = new com.google.api.client.googleapis.auth.oauth2.GoogleIdToken.Payload();
        pNoExp.setEmail("user@gmail.com");
        ReflectionTestUtils.invokeMethod(auth, "validateTokenPayload", pNoExp);

        // PaymentController ROLE_ADMIN + applyPoints null branches + query without '='
        PaymentService psMock = mock(PaymentService.class);
        when(psMock.orderReturn(any())).thenReturn(Map.of("status", 1, "transactionStatus", "00", "responseCode", "00"));
        com.example.SelfOrderingRestaurant.Controller.PaymentController pc = new com.example.SelfOrderingRestaurant.Controller.PaymentController(
                psMock, mock(PaymentRepository.class), oRepo, dtRepo, mock(WebSocketService.class), new com.fasterxml.jackson.databind.ObjectMapper());
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(admAuth);
        MockMvc pcMvc = MockMvcBuilders.standaloneSetup(pc).build();
        pcMvc.perform(get("/api/payment/vnpay_payment").with(r -> { r.setQueryString("noequals"); return r; }))
                .andExpect(status().isOk());
        pcMvc.perform(post("/api/payment/apply-points").contentType(MediaType.APPLICATION_JSON).content("{\"pointsToUse\":10}"))
                .andExpect(status().isBadRequest());
        pcMvc.perform(post("/api/payment/apply-points").contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":1,\"pointsToUse\":0}"))
                .andExpect(status().isBadRequest());
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
}
