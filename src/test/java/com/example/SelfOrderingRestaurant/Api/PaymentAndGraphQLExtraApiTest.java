package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.PaymentController;
import com.example.SelfOrderingRestaurant.Dto.Request.PaymentRequestDTO.ProcessPaymentRequestDTO;
import com.example.SelfOrderingRestaurant.Entity.DinningTable;
import com.example.SelfOrderingRestaurant.Entity.Order;
import com.example.SelfOrderingRestaurant.Entity.Payment;
import com.example.SelfOrderingRestaurant.Enum.PaymentMethod;
import com.example.SelfOrderingRestaurant.Enum.PaymentStatus;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.GraphQL.Controller.OrderGraphQLController;
import com.example.SelfOrderingRestaurant.GraphQL.Input.OrderInput;
import com.example.SelfOrderingRestaurant.GraphQL.Input.OrderItemInput;
import com.example.SelfOrderingRestaurant.GraphQL.Input.UpdateItemNotesInput;
import com.example.SelfOrderingRestaurant.GraphQL.Input.UpdateOrderStatusInput;
import com.example.SelfOrderingRestaurant.Repository.DinningTableRepository;
import com.example.SelfOrderingRestaurant.Repository.OrderRepository;
import com.example.SelfOrderingRestaurant.Repository.PaymentRepository;
import com.example.SelfOrderingRestaurant.Service.OrderService;
import com.example.SelfOrderingRestaurant.Service.PaymentService;
import com.example.SelfOrderingRestaurant.Service.WebSocketService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaymentAndGraphQLExtraApiTest {

    private PaymentService paymentService;
    private PaymentRepository paymentRepository;
    private OrderRepository orderRepository;
    private DinningTableRepository tableRepository;
    private WebSocketService webSocketService;
    private PaymentController paymentController;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        paymentService = mock(PaymentService.class);
        paymentRepository = mock(PaymentRepository.class);
        orderRepository = mock(OrderRepository.class);
        tableRepository = mock(DinningTableRepository.class);
        webSocketService = mock(WebSocketService.class);
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        paymentController = new PaymentController(
                paymentService, paymentRepository, orderRepository, tableRepository, webSocketService, mapper);
        mvc = MockMvcBuilders.standaloneSetup(paymentController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void paymentProcessResetAndQueryErrorBranches_areCovered() throws Exception {
        DinningTable table = new DinningTable();
        table.setTableNumber(5);
        table.setTableStatus(TableStatus.OCCUPIED);

        Order order = new Order();
        order.setOrderId(20);
        order.setTables(table);
        order.setTotalAmount(BigDecimal.valueOf(10000));
        order.setDiscount(BigDecimal.valueOf(20000));
        order.setPaymentStatus(PaymentStatus.UNPAID);

        when(orderRepository.findById(20)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderAndStatusIn(eq(order), any())).thenReturn(List.of());

        // Points discount + payable clamped to 0 for ONLINE throws -> 500
        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":20,\"paymentMethod\":\"ONLINE\",\"pointsToUse\":100}"))
                .andExpect(status().isInternalServerError());
        verify(paymentService).applyPointsDiscount(20, 100);

        // Reuse valid unexpired payment + unknown method falls back to CASH + table remains OCCUPIED
        order.setDiscount(BigDecimal.ZERO);
        Payment activePending = new Payment();
        activePending.setTransactionId("TX-ACTIVE");
        activePending.setStatus(PaymentStatus.UNPAID);
        activePending.setAmount(BigDecimal.valueOf(10000));
        activePending.setPaymentDate(LocalDateTime.now().minusMinutes(2));

        Payment expired = new Payment();
        expired.setTransactionId("TX-OLD");
        expired.setStatus(PaymentStatus.PENDING);
        expired.setPaymentDate(LocalDateTime.now().minusMinutes(20));

        when(paymentRepository.findByOrderAndStatusIn(eq(order), any())).thenReturn(List.of(expired, activePending));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("staff", null, List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(5, PaymentStatus.UNPAID)).thenReturn(true);

        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":20,\"paymentMethod\":\"CRYPTO\",\"confirmPayment\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value("TX-ACTIVE"));
        assertThat(expired.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(table.getTableStatus()).isEqualTo(TableStatus.OCCUPIED);

        // Reset: not found (404), null table, and multi-cancel warning
        when(orderRepository.findById(99)).thenReturn(Optional.empty());
        mvc.perform(post("/api/payment/reset/99")).andExpect(status().isNotFound());

        Order noTable = new Order();
        noTable.setOrderId(21);
        noTable.setPaymentStatus(PaymentStatus.UNPAID);
        when(orderRepository.findById(21)).thenReturn(Optional.of(noTable));
        when(paymentRepository.findByOrderAndStatusIn(eq(noTable), any())).thenReturn(List.of(expired, activePending));
        mvc.perform(post("/api/payment/reset/21"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledPayments").value(2));

        // Apply points 400 validation & catch + status/cash/getById error handlers
        mvc.perform(post("/api/payment/apply-points").contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":20,\"pointsToUse\":0}"))
                .andExpect(status().isBadRequest());
        doThrow(new RuntimeException("not enough")).when(paymentService).applyPointsDiscount(20, 50);
        mvc.perform(post("/api/payment/apply-points").contentType(MediaType.APPLICATION_JSON).content("{\"orderId\":20,\"pointsToUse\":50}"))
                .andExpect(status().isBadRequest());

        when(paymentService.getOrderPaymentDetails(88)).thenThrow(new RuntimeException("boom"));
        mvc.perform(get("/api/payment/payment/status/88")).andExpect(status().isInternalServerError());
        doThrow(new IllegalArgumentException("missing")).when(paymentService).processCashPayment(88);
        mvc.perform(post("/api/payment/payment/cash/88")).andExpect(status().isNotFound());
        doThrow(new RuntimeException("boom")).when(paymentService).processCashPayment(89);
        mvc.perform(post("/api/payment/payment/cash/89")).andExpect(status().isInternalServerError());
        when(paymentService.getPaymentById(88)).thenThrow(new IllegalArgumentException("missing"));
        mvc.perform(get("/api/payment/payment/88")).andExpect(status().isNotFound());
        when(paymentService.getPaymentById(89)).thenThrow(new RuntimeException("boom"));
        mvc.perform(get("/api/payment/payment/89")).andExpect(status().isInternalServerError());
    }

    @Test
    void confirmPaymentDirectAndHttp_coverExpiredPendingAndUnpaidPaths() {
        Order order = new Order();
        order.setOrderId(30);
        order.setTotalAmount(BigDecimal.TEN);
        when(orderRepository.findById(30)).thenReturn(Optional.of(order));
        when(paymentRepository.findTopByOrderAndStatusInOrderByPaymentDateDesc(eq(order), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> paymentController.confirmPayment(30)).isInstanceOf(IllegalArgumentException.class);

        Payment expiredPending = new Payment();
        expiredPending.setOrder(order);
        expiredPending.setTransactionId("EXP1");
        expiredPending.setStatus(PaymentStatus.PENDING);
        expiredPending.setPaymentDate(LocalDateTime.now().minusMinutes(20));
        when(paymentRepository.findTopByOrderAndStatusInOrderByPaymentDateDesc(eq(order), any())).thenReturn(Optional.of(expiredPending));
        assertThatThrownBy(() -> paymentController.confirmPayment(30)).hasMessageContaining("expired");
        assertThat(expiredPending.getStatus()).isEqualTo(PaymentStatus.CANCELLED);

        Payment activePending = new Payment();
        activePending.setOrder(order);
        activePending.setTransactionId("ACT1");
        activePending.setStatus(PaymentStatus.PENDING);
        activePending.setPaymentDate(LocalDateTime.now().minusMinutes(2));
        when(paymentRepository.findTopByOrderAndStatusInOrderByPaymentDateDesc(eq(order), any())).thenReturn(Optional.of(activePending));
        assertThatThrownBy(() -> paymentController.confirmPayment(30)).isInstanceOf(IllegalStateException.class);

        Payment unpaid = new Payment();
        unpaid.setOrder(order);
        unpaid.setTransactionId("UNP1");
        unpaid.setStatus(PaymentStatus.UNPAID);
        unpaid.setPaymentMethod(PaymentMethod.CASH);
        unpaid.setAmount(BigDecimal.TEN);
        unpaid.setPaymentDate(LocalDateTime.now());
        when(paymentRepository.findTopByOrderAndStatusInOrderByPaymentDateDesc(eq(order), any())).thenReturn(Optional.of(unpaid));
        paymentController.confirmPayment(30);
        assertThat(unpaid.getStatus()).isEqualTo(PaymentStatus.PAID);
        verify(paymentService).markOrderPaid(order, BigDecimal.TEN);

        // HTTP confirm branches
        when(paymentRepository.findTopByOrder_OrderIdAndStatusInOrderByPaymentDateDesc(eq(30), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> paymentController.confirmPayment(Map.of("orderId", 30))).isInstanceOf(IllegalArgumentException.class);

        activePending.setStatus(PaymentStatus.PENDING);
        when(paymentRepository.findTopByOrder_OrderIdAndStatusInOrderByPaymentDateDesc(eq(30), any())).thenReturn(Optional.of(activePending));
        assertThatThrownBy(() -> paymentController.confirmPayment(Map.of("orderId", 30))).hasMessageContaining("still PENDING");

        expiredPending.setStatus(PaymentStatus.PENDING);
        when(paymentRepository.findTopByOrder_OrderIdAndStatusInOrderByPaymentDateDesc(eq(30), any())).thenReturn(Optional.of(expiredPending));
        assertThatThrownBy(() -> paymentController.confirmPayment(Map.of("orderId", 30))).hasMessageContaining("expired");
    }

    @Test
    void orderGraphQLController_coversAllExceptionWrappersAndLocalDateParse() {
        OrderService orderService = mock(OrderService.class);
        OrderGraphQLController gql = new OrderGraphQLController(orderService, paymentService);

        OrderInput input = new OrderInput();
        input.setTableId(1);
        input.setReservationTime("2026-12-25T18:30:00");
        input.setItems(List.of(new OrderItemInput()));
        input.getItems().get(0).setDishId(1);
        input.getItems().get(0).setQuantity(1);
        when(orderService.createOrder(any())).thenReturn(55);
        assertThat(gql.createOrder(input)).isEqualTo(55);

        input.setReservationTime("bad-date");
        assertThat(gql.createOrder(input)).isEqualTo(55);

        when(orderService.getCurrentOrderCart()).thenThrow(new RuntimeException("e"));
        when(paymentService.getOrderPaymentDetails(1)).thenThrow(new RuntimeException("e"));
        when(paymentService.checkPaymentNotificationStatus(1)).thenThrow(new RuntimeException("e"));
        doThrow(new RuntimeException("e")).when(orderService).updateOrderStatus(anyInt(), any());
        when(orderService.addDishToOrderCart(any())).thenThrow(new RuntimeException("e"));
        when(orderService.removeItemFromCart(anyInt())).thenThrow(new RuntimeException("e"));
        when(orderService.updateItemQuantity(anyInt(), anyInt())).thenThrow(new RuntimeException("e"));
        when(orderService.updateItemNotes(anyInt(), any())).thenThrow(new RuntimeException("e"));
        when(orderService.removeOrderItem(anyInt(), anyInt())).thenThrow(new RuntimeException("e"));
        when(orderService.updateOrderItemStatus(anyInt(), anyInt(), any())).thenThrow(new RuntimeException("e"));

        assertThatThrownBy(gql::orderCart).hasMessageContaining("Failed to fetch order cart");
        assertThatThrownBy(() -> gql.orderPaymentDetails("1")).hasMessageContaining("Failed to retrieve payment details");
        assertThatThrownBy(() -> gql.paymentNotificationStatus("1")).hasMessageContaining("Failed to check payment notification status");

        UpdateOrderStatusInput st = new UpdateOrderStatusInput(); st.setStatus("PENDING");
        assertThatThrownBy(() -> gql.updateOrderStatus("1", st)).hasMessageContaining("Failed to update order status");
        assertThatThrownBy(() -> gql.addDishToOrderCart(input.getItems().get(0))).hasMessageContaining("Failed to add dish");
        assertThatThrownBy(() -> gql.removeItemFromCart("1")).hasMessageContaining("Failed to remove item from cart");
        assertThatThrownBy(() -> gql.updateItemQuantity("1", 2)).hasMessageContaining("Failed to update item quantity");

        UpdateItemNotesInput ni = new UpdateItemNotesInput(); ni.setNotes("x");
        assertThatThrownBy(() -> gql.updateItemNotes("1", ni)).hasMessageContaining("Failed to update notes");
        assertThatThrownBy(() -> gql.removeOrderItem("1", "2")).hasMessageContaining("Failed to remove item");
        assertThatThrownBy(() -> gql.updateOrderItemStatus("1", "2", "PROCESSING")).hasMessageContaining("Failed to update order item status");
    }
}
