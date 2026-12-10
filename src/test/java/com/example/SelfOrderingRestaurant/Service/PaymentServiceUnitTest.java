package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Config.VNPayConfig;
import com.example.SelfOrderingRestaurant.Dto.Request.PaymentRequestDTO.ProcessPaymentRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.OrderPaymentDetailsDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.PaymentResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.NotificationType;
import com.example.SelfOrderingRestaurant.Enum.PaymentMethod;
import com.example.SelfOrderingRestaurant.Enum.PaymentStatus;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceUnitTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private DinningTableRepository tableRepository;
    @Mock private WebSocketService webSocketService;
    @Mock private CustomerRepository customerRepository;
    @Mock private RevenueService revenueService;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(orderRepository, orderItemRepository, paymentRepository,
                notificationRepository, tableRepository, webSocketService, customerRepository, revenueService);
        VNPayConfig.vnp_TmnCode = "TESTCODE1";
        VNPayConfig.vnp_HashSecret = "test-secret-key-0123456789abcdef";
        VNPayConfig.vnp_PayUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        VNPayConfig.vnp_Returnurl = "https://localhost:5173/payment-return";
    }

    @AfterEach
    void resetVnPayConfig() {
        VNPayConfig.vnp_TmnCode = "";
        VNPayConfig.vnp_HashSecret = "";
    }

    private Order sampleOrder(int id, int points) {
        User u = new User(); u.setUserId(99);
        Customer c = new Customer(); c.setCustomerId(5); c.setFullname("An"); c.setPoints(points); c.setUser(u);
        DinningTable t = new DinningTable(); t.setTableNumber(3); t.setTableStatus(TableStatus.OCCUPIED);
        Order o = new Order();
        o.setOrderId(id);
        o.setCustomer(c);
        o.setTables(t);
        o.setTotalAmount(BigDecimal.valueOf(250000));
        o.setPaymentStatus(PaymentStatus.UNPAID);
        o.setOrderDate(new Date());
        return o;
    }

    @Test
    void processPayment_validatesAndProcessesCashCardAndOnline() {
        ProcessPaymentRequestDTO bad = new ProcessPaymentRequestDTO();
        assertThatThrownBy(() -> paymentService.processPayment(bad)).isInstanceOf(IllegalArgumentException.class);
        bad.setOrderId(1);
        assertThatThrownBy(() -> paymentService.processPayment(bad)).isInstanceOf(IllegalArgumentException.class);
        bad.setAmount(BigDecimal.TEN);
        assertThatThrownBy(() -> paymentService.processPayment(bad)).isInstanceOf(IllegalArgumentException.class);
        bad.setPaymentMethod("BITCOIN");
        assertThatThrownBy(() -> paymentService.processPayment(bad)).isInstanceOf(IllegalArgumentException.class);

        bad.setPaymentMethod("CASH");
        when(orderRepository.findById(1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> paymentService.processPayment(bad)).isInstanceOf(EntityNotFoundException.class);

        Order paidOrder = sampleOrder(1, 5000);
        paidOrder.setPaymentStatus(PaymentStatus.PAID);
        when(orderRepository.findById(1)).thenReturn(Optional.of(paidOrder));
        assertThatThrownBy(() -> paymentService.processPayment(bad)).isInstanceOf(IllegalStateException.class);

        // Cash payment with points deduction + points earning + table release
        Order unpaid = sampleOrder(10, 5000);
        ProcessPaymentRequestDTO cashReq = new ProcessPaymentRequestDTO();
        cashReq.setOrderId(10);
        cashReq.setAmount(BigDecimal.valueOf(250000));
        cashReq.setPaymentMethod("CASH");
        cashReq.setPointsToUse(1000);

        when(orderRepository.findById(10)).thenReturn(Optional.of(unpaid));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(3, PaymentStatus.UNPAID)).thenReturn(false);

        PaymentResponseDTO cashRes = paymentService.processPayment(cashReq);
        assertThat(cashRes.getStatus()).isEqualTo("PAID");
        assertThat(unpaid.getTables().getTableStatus()).isEqualTo(TableStatus.AVAILABLE);
        verify(revenueService).recordPaidOrder(eq(unpaid), eq(BigDecimal.valueOf(249000)));
        // 5000 - 1000 + (249000/100000)*1000 = 6000 points
        assertThat(unpaid.getCustomer().getPoints()).isEqualTo(6000);

        // Not enough points throws
        Order smallPts = sampleOrder(11, 100);
        when(orderRepository.findById(11)).thenReturn(Optional.of(smallPts));
        assertThatThrownBy(() -> paymentService.applyPointsDiscount(11, 500)).isInstanceOf(IllegalArgumentException.class);

        // Online payment creates VNPay URL
        Order onlineOrder = sampleOrder(12, 0);
        ProcessPaymentRequestDTO onlineReq = new ProcessPaymentRequestDTO();
        onlineReq.setOrderId(12); onlineReq.setAmount(BigDecimal.valueOf(100000)); onlineReq.setPaymentMethod("ONLINE");
        when(orderRepository.findById(12)).thenReturn(Optional.of(onlineOrder));
        when(paymentRepository.findByOrderAndStatus(onlineOrder, PaymentStatus.PENDING)).thenReturn(List.of());

        PaymentResponseDTO onlineRes = paymentService.processPayment(onlineReq);
        assertThat(onlineRes.getStatus()).isEqualTo("PENDING");
        assertThat(onlineRes.getPaymentUrl()).contains("vnp_TmnCode=TESTCODE1");

        // Card payment path + VNPay online failure wrapping
        Order cardOrder = sampleOrder(13, 0);
        ProcessPaymentRequestDTO cardReq = new ProcessPaymentRequestDTO();
        cardReq.setOrderId(13); cardReq.setAmount(BigDecimal.valueOf(80000)); cardReq.setPaymentMethod("CARD");
        when(orderRepository.findById(13)).thenReturn(Optional.of(cardOrder));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(3, PaymentStatus.UNPAID)).thenReturn(true);
        PaymentResponseDTO cardRes = paymentService.processPayment(cardReq);
        assertThat(cardRes.getStatus()).isEqualTo("PAID");
        assertThat(cardOrder.getTables().getTableStatus()).isEqualTo(TableStatus.OCCUPIED);
        assertThat(new PaymentService.PaymentProcessingException("err").getMessage()).isEqualTo("err");

        // Existing cash payment update branch
        Payment existingCash = new Payment();
        when(paymentRepository.findByOrder_OrderId(10)).thenReturn(existingCash);
        unpaid.setPaymentStatus(PaymentStatus.UNPAID);
        when(orderRepository.findById(10)).thenReturn(Optional.of(unpaid));
        paymentService.processCashPayment(10);
        assertThat(existingCash.getPaymentMethod()).isEqualTo(PaymentMethod.CASH);
    }

    @Test
    void createVNPayOrderAndOrderReturn_coverExpirySignatureAndFailure() throws Exception {
        Order o = sampleOrder(20, 0);
        o.setTotalAmount(BigDecimal.valueOf(120000));

        // Active pending payment < 15m blocks duplicate creation
        Payment freshPending = new Payment();
        freshPending.setTransactionId("TX1");
        freshPending.setPaymentDate(LocalDateTime.now().minusMinutes(2));
        when(orderRepository.findById(20)).thenReturn(Optional.of(o));
        when(paymentRepository.findByOrderAndStatus(o, PaymentStatus.PENDING)).thenReturn(List.of(freshPending));
        assertThatThrownBy(() -> paymentService.createVNPayOrder(120000, "Payment for Order: 20", null))
                .isInstanceOf(IllegalStateException.class);

        // Expired pending payment > 15m gets cancelled and replaced
        Payment expiredPending = new Payment();
        expiredPending.setTransactionId("TX_OLD");
        expiredPending.setPaymentDate(LocalDateTime.now().minusMinutes(20));
        when(paymentRepository.findByOrderAndStatus(o, PaymentStatus.PENDING)).thenReturn(List.of(expiredPending));

        String url = paymentService.createVNPayOrder(120000, "Payment for Order: 20", "https://custom/ret");
        assertThat(expiredPending.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        assertThat(url).contains("custom%2Fret");

        // orderReturn: invalid signature fails safely
        Map<String, String> tampered = new HashMap<>();
        tampered.put("vnp_TxnRef", "12345678");
        tampered.put("vnp_Amount", "12000000");
        tampered.put("vnp_ResponseCode", "00");
        tampered.put("vnp_SecureHash", "deadbeef");
        assertThat(paymentService.orderReturn(tampered).get("status")).isEqualTo(-1);

        // Valid signed callback -> marks PAID and releases table
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", "12000000");
        params.put("vnp_ResponseCode", "00");
        params.put("vnp_TxnRef", "99887766");
        String hashData = "vnp_Amount=12000000&vnp_ResponseCode=00&vnp_TxnRef=99887766";
        String validHash = VNPayConfig.hmacSHA512(VNPayConfig.vnp_HashSecret, hashData);
        params.put("vnp_SecureHash", validHash);

        Payment pending = new Payment();
        pending.setTransactionId("99887766");
        pending.setAmount(BigDecimal.valueOf(120000));
        pending.setOrder(o);
        pending.setStatus(PaymentStatus.PENDING);
        when(paymentRepository.findByTransactionId("99887766")).thenReturn(pending);
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(3, PaymentStatus.UNPAID)).thenReturn(false);

        Map<String, Object> okResult = paymentService.orderReturn(params);
        assertThat(okResult.get("status")).isEqualTo(1);
        assertThat(o.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(paymentService.markOrderPaid(o, BigDecimal.valueOf(120000))).isFalse();

        // Missing config error & plainOrderInfo sanitization check
        String decoded = URLDecoder.decode(
                paymentService.createVNPayOrder(50000, "Thanh toán: Phở!", null), StandardCharsets.UTF_8);
        assertThat(decoded).contains("Thanh toan Pho");

        VNPayConfig.vnp_HashSecret = "";
        assertThatThrownBy(() -> paymentService.createVNPayOrder(1000, "test", null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void queryAndCashRequestHelpers_workAsExpected() {
        Order o = sampleOrder(30, 0);
        Dish d = new Dish(); d.setDishId(1); d.setName("Cơm tấm"); d.setPrice(BigDecimal.valueOf(45000));
        OrderItem oi = new OrderItem(); oi.setDish(d); oi.setQuantity(2); oi.setNotes("Ít mỡ");

        Payment pay = new Payment();
        pay.setPaymentId(50); pay.setOrder(o); pay.setAmount(BigDecimal.valueOf(90000));
        pay.setPaymentMethod(PaymentMethod.CASH); pay.setStatus(PaymentStatus.UNPAID);
        pay.setPaymentDate(LocalDateTime.now()); pay.setTransactionId("T50");

        when(orderRepository.findById(30)).thenReturn(Optional.of(o));
        when(orderItemRepository.findByOrder(o)).thenReturn(List.of(oi));
        when(paymentRepository.findTopByOrderAndStatusNotOrderByPaymentDateDesc(o, PaymentStatus.CANCELLED))
                .thenReturn(Optional.of(pay));

        OrderPaymentDetailsDTO details = paymentService.getOrderPaymentDetails(30);
        assertThat(details.getTableId()).isEqualTo(3);
        assertThat(details.getTransactionStatus()).isEqualTo("UNPAID");

        when(paymentRepository.findByOrder_OrderId(30)).thenReturn(null);
        paymentService.processCashPayment(30);
        verify(paymentRepository).save(any(Payment.class));

        when(paymentRepository.findById(50)).thenReturn(Optional.of(pay));
        assertThat(paymentService.getPaymentById(50).getOrderId()).isEqualTo(30);

        when(notificationRepository.existsByTypeAndContentContaining(NotificationType.PAYMENT_REQUEST, "order #30"))
                .thenReturn(true);
        assertThat(paymentService.checkPaymentNotificationStatus(30).isPaymentNotificationReceived()).isTrue();
    }
}
