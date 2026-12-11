package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.CaptivePortalController;
import com.example.SelfOrderingRestaurant.Controller.DishController;
import com.example.SelfOrderingRestaurant.Controller.PaymentController;
import com.example.SelfOrderingRestaurant.Dto.Request.DinningTableRequestDTO.CreateTableRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.DinningTableRequestDTO.UpdateTableRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.DishRequestDTO.DishRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.NotificationRequestDTO.NotificationRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.PaymentRequestDTO.ProcessPaymentRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.RevenueRequestDTO.RevenueExportDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Entity.Key.OrderItemKey;
import com.example.SelfOrderingRestaurant.Enum.*;
import com.example.SelfOrderingRestaurant.Exception.ForbiddenException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.*;
import com.example.SelfOrderingRestaurant.Service.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.IOException;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ServiceAndControllerBranchBoostTest {

    @AfterEach
    void clearSec() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void paymentController_extraProcessResetConfirmAndQueryBranches_covered() throws Exception {
        PaymentService paymentService = mock(PaymentService.class);
        PaymentRepository paymentRepository = mock(PaymentRepository.class);
        OrderRepository orderRepository = mock(OrderRepository.class);
        DinningTableRepository tableRepository = mock(DinningTableRepository.class);
        WebSocketService webSocketService = mock(WebSocketService.class);
        ObjectMapper failingMapper = spy(new ObjectMapper().registerModule(new JavaTimeModule()));
        doThrow(new JsonProcessingException("ser") {}).when(failingMapper).writeValueAsString(any());

        PaymentController pc = new PaymentController(
                paymentService, paymentRepository, orderRepository, tableRepository, webSocketService, failingMapper);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(pc).build();

        // handleVNPayReturn with empty query / key=noValue & payment null vs order null vs table null
        when(paymentService.orderReturn(any())).thenReturn(Map.of(
                "status", 1, "transactionStatus", "SUCCESS", "responseCode", "00"
        ));
        when(paymentRepository.findByTransactionId("T1")).thenReturn(null);
        mvc.perform(get("/api/payment/vnpay_payment").with(r -> { r.setQueryString("vnp_TxnRef=T1&flag="); return r; }))
                .andExpect(status().isOk());

        Payment pNoOrder = new Payment();
        pNoOrder.setTransactionId("T2");
        when(paymentRepository.findByTransactionId("T2")).thenReturn(pNoOrder);
        mvc.perform(get("/api/payment/vnpay_payment").with(r -> { r.setQueryString("vnp_TxnRef=T2"); return r; }))
                .andExpect(status().isOk());

        Order ordNoTable = new Order();
        ordNoTable.setOrderId(90);
        ordNoTable.setTotalAmount(BigDecimal.valueOf(5000));
        ordNoTable.setDiscount(BigDecimal.valueOf(10000));
        ordNoTable.setPaymentStatus(PaymentStatus.UNPAID);
        Payment pNoTable = new Payment();
        pNoTable.setOrder(ordNoTable);
        when(paymentRepository.findByTransactionId("T3")).thenReturn(pNoTable);
        mvc.perform(get("/api/payment/vnpay_payment").with(r -> { r.setQueryString("vnp_TxnRef=T3"); return r; }))
                .andExpect(status().isOk());

        // processPayment: pointsToUse > 0 + negative payable clamped to 0 + existing payment updated + STAFF confirm
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("staff1", "p", List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));
        when(orderRepository.findById(90)).thenReturn(Optional.of(ordNoTable));
        when(paymentRepository.findByOrderAndStatusIn(eq(ordNoTable), any())).thenReturn(List.of());
        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(
                                new ProcessPaymentRequestDTO(90, "CASH", BigDecimal.valueOf(5000), true, 100))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        // Existing valid payment branch with table having other UNPAID order
        DinningTable tbl = new DinningTable();
        tbl.setTableNumber(4);
        tbl.setTableStatus(TableStatus.OCCUPIED);
        ordNoTable.setTables(tbl);
        Payment existingPending = new Payment();
        existingPending.setTransactionId("TX_E");
        existingPending.setStatus(PaymentStatus.UNPAID);
        existingPending.setPaymentDate(LocalDateTime.now());
        when(paymentRepository.findByOrderAndStatusIn(eq(ordNoTable), any())).thenReturn(List.of(existingPending));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(4, PaymentStatus.UNPAID)).thenReturn(true);
        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(
                                new ProcessPaymentRequestDTO(90, "CASH", BigDecimal.valueOf(5000), true, 0))))
                .andExpect(status().isOk());

        // apply-points null params & order discount null
        mvc.perform(post("/api/payment/apply-points")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":90}"))
                .andExpect(status().isBadRequest());
        ordNoTable.setDiscount(BigDecimal.TEN);
        mvc.perform(post("/api/payment/apply-points")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":90,\"pointsToUse\":10}"))
                .andExpect(status().isOk());

        // reset: multiple cancelled payments + order already UNPAID + table null + hasUnpaidOrders false
        Payment p1 = new Payment();
        p1.setStatus(PaymentStatus.PENDING);
        Payment p2 = new Payment();
        p2.setStatus(PaymentStatus.UNPAID);
        when(paymentRepository.findByOrderAndStatusIn(eq(ordNoTable), any())).thenReturn(List.of(p1, p2));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(4, PaymentStatus.UNPAID)).thenReturn(false);
        mvc.perform(post("/api/payment/reset/90"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledPayments").value(2));

        ordNoTable.setTables(null);
        when(paymentRepository.findByOrderAndStatusIn(eq(ordNoTable), any())).thenReturn(List.of());
        mvc.perform(post("/api/payment/reset/90"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledPayments").value(0));

        // confirm: UNPAID with table having other UNPAID vs table null
        Payment unpaidPay = new Payment();
        unpaidPay.setOrder(ordNoTable);
        unpaidPay.setStatus(PaymentStatus.UNPAID);
        unpaidPay.setAmount(BigDecimal.TEN);
        when(paymentRepository.findTopByOrder_OrderIdAndStatusInOrderByPaymentDateDesc(eq(90), any()))
                .thenReturn(Optional.of(unpaidPay));
        mvc.perform(post("/api/payment/confirm").contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":90}"))
                .andExpect(status().isOk());

        ordNoTable.setTables(tbl);
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(4, PaymentStatus.UNPAID)).thenReturn(true);
        unpaidPay.setStatus(PaymentStatus.UNPAID);
        mvc.perform(post("/api/payment/confirm").contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":90}"))
                .andExpect(status().isOk());
    }

    @Test
    void captivePortalController_allIpSessionAuthAndNullTableBranches_covered() throws Exception {
        CaptivePortalController cpc = new CaptivePortalController();
        ReflectionTestUtils.setField(cpc, "restaurantCidr", "172.20.10.0/24");
        MockMvc mvc = MockMvcBuilders.standaloneSetup(cpc).build();

        // Bearer token with & without tableNumber
        mvc.perform(get("/api/captive/check-ip").header("Authorization", "Bearer abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tableNumber").value("1"));
        mvc.perform(get("/api/captive/check-ip").header("Authorization", "Bearer abc").param("tableNumber", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirect").value("/table/7"));

        // Non-bearer auth header + session connected without savedTableNumber
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("isConnected", true);
        mvc.perform(get("/api/captive/check-ip").header("Authorization", "Basic x").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirect").value("/table/1"));

        session.setAttribute("tableNumber", "9");
        mvc.perform(get("/api/captive/check-ip").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirect").value("/table/9"));

        // Blank X-Forwarded-For & IPv6 loopback remoteAddr + null tableNumber
        mvc.perform(get("/api/captive/check-ip")
                        .header("X-Forwarded-For", "")
                        .with(req -> {
                            req.setRemoteAddr("0:0:0:0:0:0:0:1");
                            return req;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redirect").value("/table/1"));

        // connect without & with tableNumber
        mvc.perform(post("/api/captive/connect"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tableNumber").value("1"));

        // Invalid CIDR catch branch
        ReflectionTestUtils.setField(cpc, "restaurantCidr", "BAD_CIDR");
        mvc.perform(get("/api/captive/check-ip").header("X-Forwarded-For", "192.168.1.5, 10.0.0.1"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void dishServiceAndDishController_validationImageAndMigrationBranches_covered() throws Exception {
        DishRepository dishRepo = mock(DishRepository.class);
        CategoryRepository catRepo = mock(CategoryRepository.class);
        FileStorageService storage = mock(FileStorageService.class);
        CloudinaryService cloud = mock(CloudinaryService.class);
        PendingDishUpdateRepository pendingRepo = mock(PendingDishUpdateRepository.class);
        DishService ds = new DishService(dishRepo, catRepo, storage, cloud, pendingRepo);

        Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                "admin", "p", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        Authentication staffAuth = new UsernamePasswordAuthenticationToken(
                "staff", "p", List.of(new SimpleGrantedAuthority("ROLE_STAFF")));

        assertThatThrownBy(() -> ds.createDish(new DishRequestDTO(), null)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> ds.createDish(new DishRequestDTO(), staffAuth)).isInstanceOf(ForbiddenException.class);

        // Create validation branches (empty name, >100 name, duplicate name, bad price, null/<=0 catId, null status)
        DishRequestDTO bad = new DishRequestDTO();
        assertThatThrownBy(() -> ds.createDish(bad, adminAuth)).isInstanceOf(ValidationException.class);
        bad.setName("A".repeat(101));
        bad.setPrice(BigDecimal.ZERO);
        bad.setCategoryId(0);
        assertThatThrownBy(() -> ds.createDish(bad, adminAuth)).isInstanceOf(ValidationException.class);

        bad.setName("DupDish");
        bad.setPrice(BigDecimal.TEN);
        bad.setCategoryId(1);
        bad.setStatus(DishStatus.AVAILABLE);
        when(dishRepo.existsByName("DupDish")).thenReturn(true);
        assertThatThrownBy(() -> ds.createDish(bad, adminAuth)).isInstanceOf(ValidationException.class);

        // Create with image upload success vs upload exception
        bad.setName("FreshDish");
        when(dishRepo.existsByName("FreshDish")).thenReturn(false);
        Category cat = new Category();
        cat.setCategoryId(1);
        cat.setName("Món chính");
        when(catRepo.findById(1)).thenReturn(Optional.of(cat));
        MockMultipartFile img = new MockMultipartFile("image", "a.jpg", "image/jpeg", new byte[]{1, 2});
        bad.setImage(img);
        when(cloud.uploadImage(img)).thenReturn("https://cdn/img.jpg");
        ds.createDish(bad, adminAuth);

        when(cloud.uploadImage(img)).thenThrow(new IOException("upload fail"));
        assertThatThrownBy(() -> ds.createDish(bad, adminAuth)).isInstanceOf(ValidationException.class);

        // updateDish validation & image failure
        Dish existing = new Dish();
        existing.setDishId(5);
        existing.setName("Old");
        existing.setCategory(cat);
        existing.setImage("old.jpg");
        when(dishRepo.findById(5)).thenReturn(Optional.of(existing));
        DishRequestDTO updBad = new DishRequestDTO();
        assertThatThrownBy(() -> ds.updateDish(5, updBad, adminAuth)).isInstanceOf(ValidationException.class);
        updBad.setName("B".repeat(101));
        updBad.setPrice(BigDecimal.ZERO);
        updBad.setCategoryId(-1);
        assertThatThrownBy(() -> ds.updateDish(5, updBad, adminAuth)).isInstanceOf(ValidationException.class);
        updBad.setName("DupOther");
        updBad.setPrice(BigDecimal.TEN);
        updBad.setCategoryId(1);
        updBad.setStatus(DishStatus.UNAVAILABLE);
        when(dishRepo.existsByName("DupOther")).thenReturn(true);
        assertThatThrownBy(() -> ds.updateDish(5, updBad, adminAuth)).isInstanceOf(ValidationException.class);

        updBad.setName("Old");
        updBad.setImage(img);
        assertThatThrownBy(() -> ds.updateDish(5, updBad, adminAuth)).isInstanceOf(ValidationException.class);

        // DishController branches (migrateImages with http, cloudinary, localhost/missing file, leading '/')
        DishController dc = new DishController(ds, dishRepo, cloud);
        Dish dCloud = new Dish(); dCloud.setImage("https://res.cloudinary.com/demo/a.jpg");
        Dish dNull = new Dish(); dNull.setImage(null);
        Dish dHttp = new Dish(); dHttp.setImage("https://example.com/a.jpg");
        Dish dLocal = new Dish(); dLocal.setName("Bún"); dLocal.setImage("/img/missing_999.jpg");
        when(dishRepo.findAll()).thenReturn(List.of(dCloud, dNull, dHttp, dLocal));

        MockMvc mvc = MockMvcBuilders.standaloneSetup(dc).build();
        mvc.perform(get("/api/admin/dishes/migrate-images")).andExpect(status().isOk());
        mvc.perform(get("/api/images/not_found_xyz.png")).andExpect(status().isNotFound());
    }

    @Test
    void dinningTableNotificationReceiptAndRevenueBranches_covered() throws Exception {
        // 1. DinningTableService
        DinningTableRepository dtRepo = mock(DinningTableRepository.class);
        OrderRepository oRepo = mock(OrderRepository.class);
        WebSocketService ws = mock(WebSocketService.class);
        Clock fixed = Clock.fixed(Instant.parse("2026-12-10T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        DinningTableService dts = new DinningTableService(dtRepo, oRepo, ws, fixed);

        CreateTableRequestDTO ctr = new CreateTableRequestDTO();
        ctr.setTableNumber(10);
        ctr.setCapacity(4);
        when(dtRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        assertThat(dts.createTable(ctr).getStatus()).isEqualTo("AVAILABLE");

        DinningTable tbl10 = new DinningTable();
        tbl10.setTableNumber(10);
        tbl10.setCapacity(4);
        tbl10.setTableStatus(null);
        when(dtRepo.findById(10)).thenReturn(Optional.of(tbl10));
        assertThat(dts.convertToResponseDTO(tbl10).getStatus()).isEqualTo("UNKNOWN");
        dts.updateTable(10, new UpdateTableRequestDTO());
        assertThatThrownBy(() -> dts.updateTableStatus(10, null)).isInstanceOf(IllegalArgumentException.class);

        Order unpaid = new Order(); unpaid.setOrderId(1); unpaid.setPaymentStatus(PaymentStatus.UNPAID); unpaid.setStatus(OrderStatus.PENDING); unpaid.setTables(tbl10);
        Order rsvTodayPast = new Order(); rsvTodayPast.setStatus(OrderStatus.CONFIRMED); rsvTodayPast.setReservationTime(LocalDateTime.now(fixed).minusHours(1));
        Order rsvNextDay = new Order(); rsvNextDay.setStatus(OrderStatus.CONFIRMED); rsvNextDay.setReservationTime(LocalDateTime.now(fixed).plusDays(1));
        when(dtRepo.findAll()).thenReturn(List.of(tbl10));
        when(oRepo.findByTableNumber(10)).thenReturn(List.of(unpaid, rsvTodayPast, rsvNextDay));
        assertThat(dts.getAllTables().get(0).getStatus()).isEqualTo("OCCUPIED");

        // swapTables errors & null-table-ref check
        assertThatThrownBy(() -> dts.swapTables(null, 2)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> dts.swapTables(10, 10)).isInstanceOf(ValidationException.class);
        DinningTable tbl11 = new DinningTable(); tbl11.setTableNumber(11); tbl11.setTableStatus(TableStatus.AVAILABLE);
        when(dtRepo.findById(11)).thenReturn(Optional.of(tbl11));
        Order badOrd = new Order(); badOrd.setOrderId(99); badOrd.setTables(null); badOrd.setStatus(OrderStatus.PENDING);
        when(oRepo.findByTableNumber(10)).thenReturn(List.of(badOrd));
        when(oRepo.findByTableNumber(11)).thenReturn(List.of());
        assertThatThrownBy(() -> dts.swapTables(10, 11)).isInstanceOf(IllegalStateException.class);
        when(oRepo.findByTableNumber(10)).thenReturn(List.of());
        assertThatThrownBy(() -> dts.swapTables(10, 11)).isInstanceOf(IllegalStateException.class);

        // 2. NotificationService branches
        NotificationRepository nRepo = mock(NotificationRepository.class);
        StaffShiftRepository ssrMock = mock(StaffShiftRepository.class);
        when(dtRepo.findById(10)).thenReturn(Optional.of(tbl10));
        when(oRepo.findById(888)).thenReturn(Optional.empty());
        Staff st = new Staff(); User su = new User(); su.setUserId(1); st.setUser(su);
        NotificationService nsClean = new NotificationService(nRepo, mock(UserRepository.class),
                ssrMock, oRepo, dtRepo, mock(CustomerRepository.class), ws, fixed);
        when(ssrMock.findStaffOnCurrentShift(any(), any())).thenReturn(List.of(st));

        NotificationRequestDTO nr1 = new NotificationRequestDTO(10, 5, 888, NotificationType.CALL_STAFF, null);
        nsClean.createNotification(nr1);
        NotificationRequestDTO nr2 = new NotificationRequestDTO(10, null, null, NotificationType.PAYMENT_REQUEST, null);
        nsClean.createNotification(nr2);

        Notification nMalformed = new Notification();
        nMalformed.setTitle(null);
        nMalformed.setContent(null);
        Notification nBadNums = new Notification();
        nBadNums.setTitle("Table abc");
        nBadNums.setContent("order #xyz");
        when(nRepo.findCurrentShiftNotifications()).thenReturn(List.of(nMalformed, nBadNums));
        assertThat(nsClean.getCurrentShiftNotifications()).hasSize(2);

        // 3. ReceiptService branches (null date/table/customer/unitPrice/notes/total/discount)
        OrderItemRepository oiRepo = mock(OrderItemRepository.class);
        ReceiptService rs = new ReceiptService(oRepo, oiRepo);
        Order recOrder = new Order();
        recOrder.setOrderId(300);
        recOrder.setOrderDate(null);
        recOrder.setTables(null);
        recOrder.setCustomer(null);
        recOrder.setTotalAmount(null);
        recOrder.setDiscount(BigDecimal.valueOf(5000));
        Dish d0 = new Dish(); d0.setName("Trà đá"); d0.setPrice(null);
        OrderItem recItem = new OrderItem(); recItem.setDish(d0); recItem.setUnitPrice(null); recItem.setQuantity(null); recItem.setNotes(null);
        when(oRepo.findById(300)).thenReturn(Optional.of(recOrder));
        when(oiRepo.findByOrder(recOrder)).thenReturn(List.of(recItem));
        assertThat(new String(rs.generateReceiptPdf(300))).startsWith("%PDF-");

        // 4. RevenueService branches (null amountPaid, categoryOf null/DRINK/FOOD/OTHER, avgOrder 0, daily export no summary, unsupported format)
        RevenueRepository revRepo = mock(RevenueRepository.class);
        RevenueService revSvc = new RevenueService(revRepo, oiRepo, fixed);
        Order revOrd = new Order(); revOrd.setOrderId(400);
        OrderItem drinkItem = new OrderItem();
        Dish drinkDish = new Dish(); Category cDrink = new Category(); cDrink.setName("Đồ uống"); drinkDish.setCategory(cDrink);
        drinkItem.setDish(drinkDish); drinkItem.setUnitPrice(BigDecimal.TEN); drinkItem.setQuantity(2);
        OrderItem noCatItem = new OrderItem(); noCatItem.setDish(new Dish());
        when(revRepo.findByDate(any())).thenReturn(Optional.empty());
        when(oiRepo.findByOrderOrderId(400)).thenReturn(List.of(drinkItem, noCatItem));
        revSvc.recordPaidOrder(revOrd, null);

        when(revRepo.findByDateBetweenOrderByDateDesc(any(), any())).thenReturn(List.of());
        assertThat(revSvc.getRevenueOverview().getAverageOrderValue()).isEqualByComparingTo(BigDecimal.ZERO);

        Revenue revRow = new Revenue();
        revRow.setDate(LocalDate.of(2026, 12, 10));
        revRow.setTotalRevenue(BigDecimal.TEN); revRow.setTotalOrders(1); revRow.setTotalCustomers(1);
        revRow.setFoodRevenue(BigDecimal.TEN); revRow.setDrinkRevenue(BigDecimal.ZERO); revRow.setOtherRevenue(BigDecimal.ZERO);
        revRow.setNotes(null);
        when(revRepo.findAllById(List.of(1L))).thenReturn(List.of(revRow));
        RevenueExportDTO exp = new RevenueExportDTO();
        exp.setRevenueIds(List.of(1L));
        exp.setReportType("daily");
        exp.setExportFormat("pdf");
        assertThat(new String(revSvc.exportRevenueReport(exp))).startsWith("%PDF-");

        exp.setExportFormat("csv");
        assertThatThrownBy(() -> revSvc.exportRevenueReport(exp)).isInstanceOf(IllegalArgumentException.class);
    }
}
