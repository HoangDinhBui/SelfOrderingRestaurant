package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.PaymentController;
import com.example.SelfOrderingRestaurant.Controller.ReceiptController;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.OrderPaymentDetailsDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.PaymentResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.DinningTable;
import com.example.SelfOrderingRestaurant.Entity.Order;
import com.example.SelfOrderingRestaurant.Entity.Payment;
import com.example.SelfOrderingRestaurant.Enum.PaymentMethod;
import com.example.SelfOrderingRestaurant.Enum.PaymentStatus;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.DinningTableRepository;
import com.example.SelfOrderingRestaurant.Repository.OrderRepository;
import com.example.SelfOrderingRestaurant.Repository.PaymentRepository;
import com.example.SelfOrderingRestaurant.Service.PaymentService;
import com.example.SelfOrderingRestaurant.Service.ReceiptService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaymentAndReceiptApiTest {

    private PaymentService paymentService;
    private PaymentRepository paymentRepository;
    private OrderRepository orderRepository;
    private DinningTableRepository tableRepository;
    private WebSocketService webSocketService;
    private ReceiptService receiptService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        paymentService = mock(PaymentService.class);
        paymentRepository = mock(PaymentRepository.class);
        orderRepository = mock(OrderRepository.class);
        tableRepository = mock(DinningTableRepository.class);
        webSocketService = mock(WebSocketService.class);
        receiptService = mock(ReceiptService.class);

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        PaymentController paymentController = new PaymentController(
                paymentService, paymentRepository, orderRepository, tableRepository, webSocketService, mapper);
        ReceiptController receiptController = new ReceiptController(receiptService);

        mvc = MockMvcBuilders.standaloneSetup(paymentController, receiptController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void vnpayCreateAndReturn_coverSuccessFailAndTamperedHash() throws Exception {
        when(paymentService.createVNPayOrder(eq(80000), eq("Payment for Order: 5"), any()))
                .thenReturn("https://sandbox.vnpayment.vn/pay?id=1");

        mvc.perform(post("/api/payment/vnpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":5,\"total\":80000,\"orderInfo\":\"Don 5\",\"returnUrl\":\"http://localhost/ret\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentUrl").value("https://sandbox.vnpayment.vn/pay?id=1"));

        when(paymentService.createVNPayOrder(anyInt(), anyString(), any()))
                .thenThrow(new IllegalStateException("VNPay missing"));
        mvc.perform(post("/api/payment/vnpay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":5,\"total\":80000,\"orderInfo\":\"Order: 5\"}"))
                .andExpect(status().isInternalServerError());

        // VNPay return status=1 releases OCCUPIED table fallback
        DinningTable table = new DinningTable(); table.setTableNumber(3); table.setTableStatus(TableStatus.OCCUPIED);
        Order order = new Order(); order.setOrderId(5); order.setTables(table);
        Payment pay = new Payment(); pay.setOrder(order); pay.setTransactionId("TX99");

        when(paymentService.orderReturn(any())).thenReturn(Map.of(
                "status", 1, "transactionStatus", "SUCCESS", "responseCode", "00"));
        when(paymentRepository.findByTransactionId("TX99")).thenReturn(pay);

        mvc.perform(get("/api/payment/vnpay_payment?vnp_TxnRef=TX99&vnp_ResponseCode=00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionStatus").value("SUCCESS"));
        assertThat(table.getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        when(paymentService.orderReturn(any())).thenReturn(Map.of(
                "status", 0, "transactionStatus", "FAILED", "responseCode", "24"));
        mvc.perform(get("/api/payment/vnpay_payment?vnp_ResponseCode=24"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Giao dịch thất bại!"));

        when(paymentService.orderReturn(any())).thenReturn(Map.of(
                "status", -1, "transactionStatus", "FAILED"));
        mvc.perform(get("/api/payment/vnpay_payment?vnp_SecureHash=bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Sai chữ ký hoặc giao dịch bị thay đổi!"));
    }

    @Test
    void processApplyPointsResetConfirmAndQueries_coverRbacAndStatuses() throws Exception {
        // Null orderId -> 400
        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isBadRequest());

        DinningTable t = new DinningTable(); t.setTableNumber(2); t.setTableStatus(TableStatus.OCCUPIED);
        Order order = new Order(); order.setOrderId(10); order.setTables(t);
        order.setTotalAmount(BigDecimal.valueOf(100000)); order.setPaymentStatus(PaymentStatus.UNPAID);
        when(orderRepository.findById(10)).thenReturn(Optional.of(order));
        when(paymentRepository.findByOrderAndStatusIn(eq(order), any())).thenReturn(List.of());

        // Guest passing confirmPayment=true cannot mark payment PAID
        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10,\"paymentMethod\":\"CASH\",\"confirmPayment\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("UNPAID"));

        // STAFF confirms CASH payment -> PAID + table freed + WebSocket pushed
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("staff1", null, List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(2, PaymentStatus.UNPAID)).thenReturn(false);

        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10,\"paymentMethod\":\"CASH\",\"confirmPayment\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
        verify(paymentService).markOrderPaid(eq(order), any());

        // Paid order -> 409 Conflict
        order.setPaymentStatus(PaymentStatus.PAID);
        mvc.perform(post("/api/payment/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10,\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isConflict());

        // Reset paid order: forbidden for non-staff, allowed for staff
        SecurityContextHolder.clearContext();
        mvc.perform(post("/api/payment/reset/10"))
                .andExpect(status().isForbidden());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("staff1", null, List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));
        Payment oldPending = new Payment(); oldPending.setTransactionId("P1"); oldPending.setStatus(PaymentStatus.PENDING);
        when(paymentRepository.findByOrderAndStatusIn(eq(order), any())).thenReturn(List.of(oldPending));
        mvc.perform(post("/api/payment/reset/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cancelledPayments").value(1));
        assertThat(order.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);

        // Apply points + confirm + auxiliary queries
        order.setDiscount(BigDecimal.valueOf(5000));
        mvc.perform(post("/api/payment/apply-points")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10,\"pointsToUse\":5000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payableAmount").value(95000));

        Payment unpaidPay = new Payment(); unpaidPay.setOrder(order); unpaidPay.setStatus(PaymentStatus.UNPAID);
        unpaidPay.setAmount(BigDecimal.valueOf(95000)); unpaidPay.setTransactionId("TX10");
        unpaidPay.setPaymentMethod(PaymentMethod.CASH); unpaidPay.setPaymentDate(LocalDateTime.now());
        when(paymentRepository.findTopByOrder_OrderIdAndStatusInOrderByPaymentDateDesc(eq(10), any()))
                .thenReturn(Optional.of(unpaidPay));
        mvc.perform(post("/api/payment/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").value("TX10"));

        OrderPaymentDetailsDTO details = new OrderPaymentDetailsDTO(); details.setOrderId(10);
        when(paymentService.getOrderPaymentDetails(10)).thenReturn(details);
        mvc.perform(get("/api/payment/payment/status/10")).andExpect(status().isOk());

        when(paymentService.getOrderPaymentDetails(99)).thenThrow(new IllegalArgumentException("missing"));
        mvc.perform(get("/api/payment/payment/status/99")).andExpect(status().isNotFound());

        mvc.perform(post("/api/payment/payment/cash/10")).andExpect(status().isOk());

        PaymentResponseDTO byId = new PaymentResponseDTO(); byId.setPaymentId(1);
        when(paymentService.getPaymentById(1)).thenReturn(byId);
        mvc.perform(get("/api/payment/payment/1")).andExpect(status().isOk());
    }

    @Test
    void receiptEndpoints_returnPdfNotFoundAnd501TableStub() throws Exception {
        when(receiptService.generateReceiptPdf(10)).thenReturn("%PDF-1.4".getBytes());

        mvc.perform(get("/api/receipts/generate/10"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("receipt-order-10.pdf")));

        when(receiptService.generateReceiptPdf(999)).thenThrow(new ResourceNotFoundException("Not found"));
        mvc.perform(get("/api/receipts/generate/999"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/receipts/generate/table/1"))
                .andExpect(status().isNotImplemented());
    }
}
