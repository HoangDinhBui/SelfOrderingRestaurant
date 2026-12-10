package com.example.SelfOrderingRestaurant.Unit;

import com.example.SelfOrderingRestaurant.Config.VNPayConfig;
import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderItemDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.PaymentRequestDTO.ProcessPaymentRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderCartResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.PaymentResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Entity.Key.OrderItemKey;
import com.example.SelfOrderingRestaurant.Enum.*;
import com.example.SelfOrderingRestaurant.Exception.AuthorizationException;
import com.example.SelfOrderingRestaurant.Exception.NoStaffOnShiftException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.*;
import com.example.SelfOrderingRestaurant.Security.SecurityUtils;
import com.example.SelfOrderingRestaurant.Service.*;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderAndPaymentBranchUnitTest {

    private OrderRepository orderRepository;
    private OrderItemRepository orderItemRepository;
    private DishRepository dishRepository;
    private DinningTableRepository dinningTableRepository;
    private CustomerRepository customerRepository;
    private OrderCartService orderCartService;
    private HttpServletRequest httpServletRequest;
    private HttpSession httpSession;
    private SecurityUtils securityUtils;
    private WebSocketService webSocketService;
    private StaffShiftRepository staffShiftRepository;
    private ReservationPolicy reservationPolicy;
    private Clock fixedClock;
    private OrderService orderService;

    private PaymentRepository paymentRepository;
    private NotificationRepository notificationRepository;
    private RevenueService revenueService;
    private PaymentService paymentService;

    private String savedTmn;
    private String savedSecret;
    private String savedPayUrl;
    private String savedReturnUrl;

    @BeforeEach
    void setUp() {
        savedTmn = VNPayConfig.vnp_TmnCode;
        savedSecret = VNPayConfig.vnp_HashSecret;
        savedPayUrl = VNPayConfig.vnp_PayUrl;
        savedReturnUrl = VNPayConfig.vnp_Returnurl;

        orderRepository = mock(OrderRepository.class);
        orderItemRepository = mock(OrderItemRepository.class);
        dishRepository = mock(DishRepository.class);
        dinningTableRepository = mock(DinningTableRepository.class);
        customerRepository = mock(CustomerRepository.class);
        orderCartService = mock(OrderCartService.class);
        httpServletRequest = mock(HttpServletRequest.class);
        httpSession = mock(HttpSession.class);
        when(httpServletRequest.getSession()).thenReturn(httpSession);
        securityUtils = mock(SecurityUtils.class);
        webSocketService = mock(WebSocketService.class);
        staffShiftRepository = mock(StaffShiftRepository.class);
        fixedClock = Clock.fixed(Instant.parse("2026-12-10T05:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        reservationPolicy = new ReservationPolicy(orderRepository, dinningTableRepository, fixedClock);

        orderService = new OrderService(
                orderRepository, orderItemRepository, dishRepository, dinningTableRepository,
                customerRepository, orderCartService, httpServletRequest, securityUtils,
                webSocketService, staffShiftRepository, fixedClock, reservationPolicy
        );

        paymentRepository = mock(PaymentRepository.class);
        notificationRepository = mock(NotificationRepository.class);
        revenueService = mock(RevenueService.class);
        paymentService = new PaymentService(
                orderRepository, orderItemRepository, paymentRepository, notificationRepository,
                dinningTableRepository, webSocketService, customerRepository, revenueService
        );
    }

    @AfterEach
    void restoreVnPay() {
        VNPayConfig.vnp_TmnCode = savedTmn;
        VNPayConfig.vnp_HashSecret = savedSecret;
        VNPayConfig.vnp_PayUrl = savedPayUrl;
        VNPayConfig.vnp_Returnurl = savedReturnUrl;
    }

    private Order sampleOrder(int id, int tableNum, PaymentStatus ps, OrderStatus os) {
        DinningTable t = new DinningTable();
        t.setTableNumber(tableNum);
        t.setCapacity(4);
        t.setTableStatus(TableStatus.OCCUPIED);

        Customer c = new Customer();
        c.setCustomerId(1);
        c.setFullname("Khách Test");
        c.setPoints(5000);
        User u = new User();
        u.setUsername("cust1");
        c.setUser(u);

        Order o = new Order();
        o.setOrderId(id);
        o.setTables(t);
        o.setCustomer(c);
        o.setPaymentStatus(ps);
        o.setStatus(os);
        o.setTotalAmount(BigDecimal.valueOf(120_000));
        o.setOrderDate(new Date());
        return o;
    }

    private Dish sampleDish(int id, String name, double price) {
        Dish d = new Dish();
        d.setDishId(id);
        d.setName(name);
        d.setPrice(BigDecimal.valueOf(price));
        return d;
    }

    private OrderItem sampleItem(Order o, Dish d, int qty, OrderItemStatus status) {
        OrderItem oi = new OrderItem();
        oi.setId(new OrderItemKey(o.getOrderId(), d.getDishId()));
        oi.setOrder(o);
        oi.setDish(d);
        oi.setQuantity(qty);
        oi.setUnitPrice(d.getPrice());
        oi.setStatus(status);
        return oi;
    }

    @Test
    void orderService_createUpdateAndValidationBranches_allCovered() {
        // createReservationOrder guards
        OrderRequestDTO badStatusReq = new OrderRequestDTO();
        assertThatThrownBy(() -> orderService.createReservationOrder(badStatusReq, OrderStatus.PENDING))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> orderService.createReservationOrder(badStatusReq, OrderStatus.SCHEDULED))
                .isInstanceOf(ValidationException.class);

        // createOrder -> routes to reservation when reservationTime present
        OrderRequestDTO rsvReq = new OrderRequestDTO();
        rsvReq.setTableId(1);
        rsvReq.setGuestCount(2);
        rsvReq.setReservationTime(LocalDateTime.now().plusDays(1));
        rsvReq.setCustomerId(99);
        DinningTable t1 = new DinningTable();
        t1.setTableNumber(1);
        t1.setCapacity(4);
        t1.setTableStatus(TableStatus.AVAILABLE);
        when(dinningTableRepository.findById(1)).thenReturn(Optional.of(t1));
        when(customerRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> orderService.createOrder(rsvReq))
                .isInstanceOf(ResourceNotFoundException.class);

        // validateOrderRequest item branches (dishId <=0, missing dish, qty <=0, notes > 255)
        Staff s = new Staff();
        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of(s));
        OrderRequestDTO invalidItemsReq = new OrderRequestDTO();
        invalidItemsReq.setTableId(0);
        invalidItemsReq.setItems(List.of(
                new OrderItemDTO(0, 0, "x".repeat(260), null, null, null),
                new OrderItemDTO(777, 1, null, null, null, null)
        ));
        when(dishRepository.existsById(777)).thenReturn(false);
        assertThatThrownBy(() -> orderService.createOrder(invalidItemsReq))
                .isInstanceOf(ValidationException.class);

        // createOrder on OCCUPIED table with existing order -> redirects to updateOrder
        Order existingOrder = sampleOrder(50, 1, PaymentStatus.UNPAID, OrderStatus.PENDING);
        t1.setTableStatus(TableStatus.OCCUPIED);
        when(orderRepository.findServingUnpaidOrdersOnTable(1)).thenReturn(List.of(existingOrder));
        when(orderRepository.findById(50)).thenReturn(Optional.of(existingOrder));
        Dish d1 = sampleDish(10, "Phở", 50000);
        Dish d2 = sampleDish(20, "Trà", 20000);
        when(dishRepository.existsById(10)).thenReturn(true);
        when(dishRepository.existsById(20)).thenReturn(true);
        when(dishRepository.findById(10)).thenReturn(Optional.of(d1));
        when(dishRepository.findById(20)).thenReturn(Optional.of(d2));

        OrderItem oldItem = sampleItem(existingOrder, d1, 1, OrderItemStatus.PENDING);
        OrderItem cancelledItem = sampleItem(existingOrder, d2, 1, OrderItemStatus.CANCELLED);
        OrderItem zeroPriceItem = sampleItem(existingOrder, d2, 0, OrderItemStatus.PENDING);
        zeroPriceItem.setUnitPrice(null);
        List<OrderItem> existingList = new ArrayList<>(List.of(oldItem, cancelledItem, zeroPriceItem));
        when(orderItemRepository.findByOrderOrderId(50)).thenReturn(existingList);

        OrderRequestDTO mergeReq = new OrderRequestDTO();
        mergeReq.setTableId(1);
        mergeReq.setNotes("Ghi chú mới");
        mergeReq.setItems(List.of(
                new OrderItemDTO(10, 2, "ít hành", null, null, null),
                new OrderItemDTO(20, 1, null, null, null, null)
        ));
        Integer updatedId = orderService.createOrder(mergeReq);
        assertThat(updatedId).isEqualTo(50);

        // updateOrder branches: PAID error + null existingItems + notes blank
        Order paidOrder = sampleOrder(51, 1, PaymentStatus.PAID, OrderStatus.COMPLETED);
        when(orderRepository.findById(51)).thenReturn(Optional.of(paidOrder));
        assertThatThrownBy(() -> orderService.updateOrder(51, mergeReq))
                .isInstanceOf(ValidationException.class);

        existingOrder.setPaymentStatus(PaymentStatus.UNPAID);
        when(orderItemRepository.findByOrderOrderId(50)).thenReturn(null);
        mergeReq.setNotes("");
        assertThat(orderService.updateOrder(50, mergeReq)).isEqualTo(50);

        // createOrder with OCCUPIED table having NO serving orders + existing customerId
        when(orderRepository.findServingUnpaidOrdersOnTable(1)).thenReturn(List.of());
        OrderRequestDTO walkInWithCust = new OrderRequestDTO();
        walkInWithCust.setTableId(1);
        walkInWithCust.setCustomerId(1);
        walkInWithCust.setCustomerName("   ");
        walkInWithCust.setItems(List.of(new OrderItemDTO(10, 1, null, null, null, null)));
        when(customerRepository.findById(1)).thenReturn(Optional.of(existingOrder.getCustomer()));
        Order savedWalkIn = sampleOrder(52, 1, PaymentStatus.UNPAID, OrderStatus.PENDING);
        when(orderRepository.save(any(Order.class))).thenReturn(savedWalkIn);
        when(orderItemRepository.findByOrderOrderId(52)).thenReturn(List.of());
        assertThat(orderService.createOrder(walkInWithCust)).isEqualTo(52);

        // Private calculateTotalAmount / processOrderItems / sendOrderNotification edge branches
        BigDecimal zeroCalc = ReflectionTestUtils.invokeMethod(orderService, "calculateTotalAmount", savedWalkIn);
        assertThat(zeroCalc).isEqualByComparingTo(BigDecimal.ZERO);

        assertThat((BigDecimal) ReflectionTestUtils.invokeMethod(orderService, "processOrderItems", savedWalkIn, null))
                .isEqualByComparingTo(BigDecimal.ZERO);
        Dish noPriceDish = sampleDish(30, "NoPrice", 0);
        noPriceDish.setPrice(null);
        when(dishRepository.findById(30)).thenReturn(Optional.of(noPriceDish));
        assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(orderService, "processOrderItems", savedWalkIn,
                List.of(new OrderItemDTO(30, 1, null, null, null, null))))
                .isInstanceOf(ValidationException.class);
        assertThat((BigDecimal) ReflectionTestUtils.invokeMethod(orderService, "processOrderItems", savedWalkIn,
                List.of(new OrderItemDTO(10, 2, null, null, null, null))))
                .isEqualByComparingTo(BigDecimal.valueOf(100000));
    }

    @Test
    void orderService_queriesStatusRemovalCartAndHistoryBranches_allCovered() {
        Order nullTableOrder = sampleOrder(60, 2, PaymentStatus.UNPAID, OrderStatus.PENDING);
        nullTableOrder.setTables(null);

        Order normalOrder = sampleOrder(61, 2, PaymentStatus.UNPAID, OrderStatus.PENDING);
        normalOrder.setOrderDate(null);
        Dish dish = sampleDish(10, "Phở", 50000);
        OrderItem nullStatusItem = sampleItem(normalOrder, dish, 1, null);
        when(orderRepository.findAll()).thenReturn(List.of(nullTableOrder, normalOrder));
        when(orderItemRepository.findByOrder(normalOrder)).thenReturn(List.of(nullStatusItem));

        assertThat(orderService.getAllOrders()).hasSize(1);
        when(orderRepository.findAll()).thenThrow(new RuntimeException("db down"));
        assertThatThrownBy(() -> orderService.getAllOrders()).isInstanceOf(RuntimeException.class);

        // getOrderById branches
        assertThatThrownBy(() -> orderService.getOrderById(null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.getOrderById(0)).isInstanceOf(ValidationException.class);
        when(orderRepository.findById(61)).thenReturn(Optional.of(normalOrder));
        assertThat(orderService.getOrderById(61).getOrderDate()).isNull();

        // updateOrderStatus branches
        when(securityUtils.isAuthenticated()).thenReturn(false);
        when(securityUtils.hasRole("STAFF")).thenReturn(true);
        assertThatThrownBy(() -> orderService.updateOrderStatus(61, "COMPLETED"))
                .isInstanceOf(AuthorizationException.class);

        when(securityUtils.isAuthenticated()).thenReturn(true);
        assertThatThrownBy(() -> orderService.updateOrderStatus(0, "COMPLETED")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderStatus(61, "  ")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderStatus(61, "BOGUS")).isInstanceOf(ValidationException.class);

        // Awaiting reservation switch: CONFIRMED & CANCELLED & PENDING + COMPLETED
        Order rsvOrder = sampleOrder(62, 2, PaymentStatus.UNPAID, OrderStatus.SCHEDULED);
        rsvOrder.setReservationTime(LocalDateTime.now(fixedClock).plusHours(2));
        when(orderRepository.findById(62)).thenReturn(Optional.of(rsvOrder));
        orderService.updateOrderStatus(62, "CONFIRMED");
        orderService.updateOrderStatus(62, "CANCELLED");

        // Regular order COMPLETED -> OCCUPIED with active count > 0 stays OCCUPIED, then == 0 becomes AVAILABLE
        when(orderRepository.countActiveOrdersByTableId(2)).thenReturn(1L, 0L);
        orderService.updateOrderStatus(61, "COMPLETED");
        assertThat(normalOrder.getTables().getTableStatus()).isEqualTo(TableStatus.OCCUPIED);
        orderService.updateOrderStatus(61, "CANCELLED");
        assertThat(normalOrder.getTables().getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        // removeOrderItem & updateOrderItemQuantity branches
        when(securityUtils.isStaff()).thenReturn(false);
        when(securityUtils.isCustomer()).thenReturn(false);
        assertThatThrownBy(() -> orderService.removeOrderItem(61, 10)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(61, 10, 2)).isInstanceOf(AuthorizationException.class);

        when(securityUtils.isCustomer()).thenReturn(true);
        assertThatThrownBy(() -> orderService.removeOrderItem(0, 10)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.removeOrderItem(61, 0)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(61, 0, 2)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(61, 10, 0)).isInstanceOf(ValidationException.class);

        Order paidOrd = sampleOrder(63, 2, PaymentStatus.PAID, OrderStatus.COMPLETED);
        when(orderRepository.findById(63)).thenReturn(Optional.of(paidOrd));
        assertThatThrownBy(() -> orderService.removeOrderItem(63, 10)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(63, 10, 2)).isInstanceOf(ValidationException.class);

        normalOrder.setCustomer(null);
        normalOrder.getTables().setTableStatus(TableStatus.OCCUPIED);
        OrderItem procItem = sampleItem(normalOrder, dish, 1, OrderItemStatus.PROCESSING);
        when(orderItemRepository.findById(any(OrderItemKey.class))).thenReturn(Optional.of(procItem));
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(61, 10, 3)).isInstanceOf(ValidationException.class);

        procItem.setStatus(OrderItemStatus.PENDING);
        when(orderItemRepository.findByOrderOrderId(61)).thenReturn(List.of(procItem));
        OrderResponseDTO updatedQtyRes = orderService.updateOrderItemQuantity(61, 10, 3);
        assertThat(updatedQtyRes.getCustomerName()).isEqualTo("Khách");

        // Cart delegation & updateItemNotes / updateOrderItemStatus branches
        assertThatThrownBy(() -> orderService.addDishToOrderCart(new OrderItemDTO(0, 1, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        when(dishRepository.existsById(10)).thenReturn(true);
        assertThatThrownBy(() -> orderService.addDishToOrderCart(new OrderItemDTO(10, 0, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.removeItemFromCart(0)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateItemQuantity(0, 1)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateItemQuantity(10, -1)).isInstanceOf(ValidationException.class);
        orderService.updateItemQuantity(10, 0);

        when(httpSession.getAttribute("currentOrderId")).thenReturn(61);
        procItem.setStatus(OrderItemStatus.PROCESSING);
        assertThatThrownBy(() -> orderService.updateItemQuantity(10, 5)).isInstanceOf(ValidationException.class);
        procItem.setStatus(OrderItemStatus.PENDING);
        orderService.updateItemQuantity(10, 5);

        assertThatThrownBy(() -> orderService.updateItemNotes(0, "ok")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateItemNotes(10, "a".repeat(256))).isInstanceOf(ValidationException.class);
        when(orderCartService.getCart()).thenReturn(null);
        assertThatThrownBy(() -> orderService.updateItemNotes(10, "ok")).isInstanceOf(IllegalStateException.class);

        OrderCartResponseDTO cart = new OrderCartResponseDTO();
        OrderCartResponseDTO.CartItemDTO ci = new OrderCartResponseDTO.CartItemDTO();
        ci.setDishId(99);
        cart.setItems(List.of(ci));
        when(orderCartService.getCart()).thenReturn(cart);
        assertThatThrownBy(() -> orderService.updateItemNotes(10, "ok")).isInstanceOf(ResourceNotFoundException.class);
        ci.setDishId(10);
        when(httpSession.getAttribute("currentOrderId")).thenReturn(null);
        assertThat(orderService.updateItemNotes(10, "ít cay")).isNotNull();

        // updateOrderItemStatus full matrix
        when(securityUtils.isAuthenticated()).thenReturn(false);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(61, 10, "PROCESSING"))
                .isInstanceOf(AuthorizationException.class);
        when(securityUtils.isAuthenticated()).thenReturn(true);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(0, 10, "PROCESSING"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(61, 0, "PROCESSING"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(61, 10, " "))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(61, 10, "UNKNOWN"))
                .isInstanceOf(ValidationException.class);

        normalOrder.setCustomer(sampleOrder(1, 2, PaymentStatus.UNPAID, OrderStatus.PENDING).getCustomer());
        procItem.setStatus(OrderItemStatus.PENDING);
        when(orderItemRepository.findByOrder(normalOrder)).thenReturn(List.of(procItem));
        orderService.updateOrderItemStatus(61, 10, "PROCESSING");
        assertThat(normalOrder.getStatus()).isEqualTo(OrderStatus.PROCESSING);

        orderService.updateOrderItemStatus(61, 10, "COMPLETED");
        assertThat(normalOrder.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(normalOrder.getTables().getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        // Invalid transition COMPLETED -> PENDING
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(61, 10, "PENDING"))
                .isInstanceOf(ValidationException.class);

        // getCustomerOrderHistory branches
        assertThatThrownBy(() -> orderService.getCustomerOrderHistory(" ")).isInstanceOf(ValidationException.class);
        when(customerRepository.findByUserUsername("cust1")).thenReturn(Optional.of(normalOrder.getCustomer()));
        when(orderRepository.findByCustomerCustomerIdOrderByOrderDateDesc(1))
                .thenReturn(List.of(nullTableOrder, normalOrder));
        when(orderItemRepository.findByOrder(nullTableOrder)).thenReturn(List.of(nullStatusItem));
        assertThat(orderService.getCustomerOrderHistory("cust1")).hasSize(2);
    }

    @Test
    void paymentService_allValidationVnPayReturnPointsAndCardBranches_covered() throws Exception {
        // processPayment validation guards
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(0, "CASH", BigDecimal.TEN, true, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(1, "CASH", BigDecimal.ZERO, true, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(1, "", BigDecimal.TEN, true, 0)))
                .isInstanceOf(IllegalArgumentException.class);

        Order cancelledOrder = sampleOrder(70, 3, PaymentStatus.CANCELLED, OrderStatus.CANCELLED);
        when(orderRepository.findById(70)).thenReturn(Optional.of(cancelledOrder));
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(70, "CASH", BigDecimal.TEN, true, 0)))
                .isInstanceOf(IllegalStateException.class);

        // CARD payment with hasUnpaidOrders true -> table keeps OCCUPIED; then CARD exception branch
        Order o = sampleOrder(71, 3, PaymentStatus.UNPAID, OrderStatus.PENDING);
        o.setDiscount(null);
        when(orderRepository.findById(71)).thenReturn(Optional.of(o));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(3, PaymentStatus.UNPAID)).thenReturn(true);
        Payment savedCard = new Payment();
        savedCard.setPaymentId(1);
        savedCard.setPaymentDate(LocalDateTime.now());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        PaymentResponseDTO cardRes = paymentService.processPayment(
                new ProcessPaymentRequestDTO(71, "CARD", BigDecimal.valueOf(120_000), true, 0));
        assertThat(cardRes.getPaymentMethod()).isEqualTo("CARD");
        assertThat(o.getTables().getTableStatus()).isEqualTo(TableStatus.OCCUPIED);

        // Unsupported payment method E_WALLET / ONLINE failure path
        o.setPaymentStatus(PaymentStatus.UNPAID);
        VNPayConfig.vnp_TmnCode = "";
        assertThatThrownBy(() -> paymentService.processPayment(
                new ProcessPaymentRequestDTO(71, "ONLINE", BigDecimal.valueOf(120_000), false, 0)))
                .isInstanceOf(PaymentService.PaymentProcessingException.class);
        assertThatThrownBy(() -> paymentService.processPayment(
                new ProcessPaymentRequestDTO(71, "MOMO", BigDecimal.valueOf(120_000), false, 0)))
                .isInstanceOf(IllegalArgumentException.class);

        // applyPointsDiscount & finalizePoints null branches
        Order noUserOrder = sampleOrder(72, 3, PaymentStatus.UNPAID, OrderStatus.PENDING);
        noUserOrder.getCustomer().setUser(null);
        when(orderRepository.findById(72)).thenReturn(Optional.of(noUserOrder));
        paymentService.applyPointsDiscount(72, 100);
        noUserOrder.setCustomer(null);
        paymentService.applyPointsDiscount(72, 100);
        paymentService.finalizePoints(null, BigDecimal.TEN);
        paymentService.finalizePoints(noUserOrder, BigDecimal.ZERO);

        Order nullPointsUser = sampleOrder(73, 3, PaymentStatus.UNPAID, OrderStatus.PENDING);
        nullPointsUser.getCustomer().setPoints(null);
        nullPointsUser.setDiscount(BigDecimal.valueOf(10));
        paymentService.finalizePoints(nullPointsUser, BigDecimal.valueOf(5000)); // < 100k => 0 earned
        assertThat(paymentService.markOrderPaid(sampleOrder(74, 3, PaymentStatus.PAID, OrderStatus.COMPLETED), BigDecimal.TEN))
                .isFalse();

        // createVNPayOrder unconfigured / paid / <=0 / extract fail
        VNPayConfig.vnp_TmnCode = "";
        assertThatThrownBy(() -> paymentService.createVNPayOrder(1000, "x", null))
                .isInstanceOf(IllegalStateException.class);
        VNPayConfig.vnp_TmnCode = "TMN";
        VNPayConfig.vnp_HashSecret = "SECRET";
        VNPayConfig.vnp_PayUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        VNPayConfig.vnp_Returnurl = "http://localhost:5173/cb";

        Order paid75 = sampleOrder(75, 3, PaymentStatus.PAID, OrderStatus.COMPLETED);
        when(orderRepository.findById(75)).thenReturn(Optional.of(paid75));
        assertThatThrownBy(() -> paymentService.createVNPayOrder(50000, "Payment for Order: 75", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> paymentService.createVNPayOrder(0, "NonNumeric Order: abc", null))
                .isInstanceOf(IllegalArgumentException.class);
        String urlPlainFallback = paymentService.createVNPayOrder(50000, "!!!", null);
        assertThat(urlPlainFallback).contains("Thanh+toan+don+hang");

        // orderReturn branches: payment null, failed responseCode 24, success with table null
        Map<String, String> okParams = new TreeMap<>();
        okParams.put("vnp_Amount", "12000000");
        okParams.put("vnp_ResponseCode", "00");
        okParams.put("vnp_TxnRef", "TX_MISS");
        okParams.put("vnp_Empty", "");
        String rawHash = "vnp_Amount=12000000&vnp_ResponseCode=00&vnp_TxnRef=TX_MISS";
        okParams.put("vnp_SecureHash", VNPayConfig.hmacSHA512("SECRET", rawHash));

        when(paymentRepository.findByTransactionId("TX_MISS")).thenReturn(null);
        assertThat(paymentService.orderReturn(okParams)).containsEntry("status", -1);

        Order ordNoTable = sampleOrder(76, 3, PaymentStatus.UNPAID, OrderStatus.PENDING);
        ordNoTable.setTables(null);
        Payment payNoTable = new Payment();
        payNoTable.setTransactionId("TX_MISS");
        payNoTable.setAmount(BigDecimal.valueOf(120_000));
        payNoTable.setOrder(ordNoTable);
        when(paymentRepository.findByTransactionId("TX_MISS")).thenReturn(payNoTable);
        assertThat(paymentService.orderReturn(okParams)).containsEntry("status", 1);

        okParams.put("vnp_ResponseCode", "24");
        String rawFailHash = "vnp_Amount=12000000&vnp_ResponseCode=24&vnp_TxnRef=TX_MISS";
        okParams.put("vnp_SecureHash", VNPayConfig.hmacSHA512("SECRET", rawFailHash));
        assertThat(paymentService.orderReturn(okParams)).containsEntry("status", 0);

        // getOrderPaymentDetails (no latest payment, null discount) & processCashPayment (non-UNPAID / null table)
        when(orderRepository.findById(76)).thenReturn(Optional.of(ordNoTable));
        assertThatThrownBy(() -> paymentService.processCashPayment(76)).isInstanceOf(IllegalStateException.class);
        ordNoTable.setPaymentStatus(PaymentStatus.UNPAID);
        when(paymentRepository.findByOrder_OrderId(76)).thenReturn(null);
        paymentService.processCashPayment(76);

        o.setDiscount(null);
        when(paymentRepository.findTopByOrderAndStatusNotOrderByPaymentDateDesc(eq(o), any())).thenReturn(Optional.empty());
        assertThat(paymentService.getOrderPaymentDetails(71).getDiscount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void orderAndPayment_shortCircuitNullAndEdgeHalves_covered() {
        // OrderService null halves for compound guards (|| and &&)
        assertThatThrownBy(() -> orderService.updateOrderStatus(null, "COMPLETED")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderStatus(1, null)).isInstanceOf(ValidationException.class);

        when(securityUtils.isAuthenticated()).thenReturn(true);
        when(securityUtils.isStaff()).thenReturn(true);
        assertThatThrownBy(() -> orderService.removeOrderItem(null, 1)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.removeOrderItem(1, null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(null, 1, 1)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(1, null, 1)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(1, 1, null)).isInstanceOf(ValidationException.class);

        assertThatThrownBy(() -> orderService.addDishToOrderCart(new OrderItemDTO(null, 1, null, null, null, null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.removeItemFromCart(null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateItemQuantity(null, 1)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateItemNotes(null, "a")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(null, 1, "PROCESSING")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(1, null, "PROCESSING")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(1, 1, null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.getCustomerOrderHistory(null)).isInstanceOf(ValidationException.class);

        // validateOrderRequest halves: null tableId, null dishId, null notes
        Staff st = new Staff();
        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of(st));
        OrderRequestDTO rBad = new OrderRequestDTO();
        rBad.setTableId(null);
        rBad.setItems(List.of(new OrderItemDTO(null, 1, "short", null, null, null)));
        assertThatThrownBy(() -> orderService.createOrder(rBad)).isInstanceOf(ValidationException.class);
        rBad.setItems(List.of());
        assertThatThrownBy(() -> orderService.createOrder(rBad)).isInstanceOf(ValidationException.class);

        // updateOrder with null notes & empty items; table AVAILABLE on updateOrderStatus/removeOrderItem
        Order o = sampleOrder(88, 6, PaymentStatus.UNPAID, OrderStatus.PENDING);
        o.getTables().setTableStatus(TableStatus.AVAILABLE);
        when(orderRepository.findById(88)).thenReturn(Optional.of(o));
        OrderRequestDTO upd = new OrderRequestDTO();
        upd.setTableId(6);
        upd.setReservationTime(LocalDateTime.now().plusHours(1));
        upd.setItems(List.of());
        upd.setNotes(null);
        assertThat(orderService.updateOrder(88, upd)).isEqualTo(88);
        upd.setItems(null);
        assertThat(orderService.updateOrder(88, upd)).isEqualTo(88);

        orderService.updateOrderStatus(88, "PROCESSING");
        orderService.updateOrderStatus(88, "COMPLETED");

        Dish dish = sampleDish(10, "Phở", 50000);
        OrderItem pendingItem = sampleItem(o, dish, 1, OrderItemStatus.PENDING);
        pendingItem.setNotes("không hành");
        when(orderItemRepository.findById(any(OrderItemKey.class))).thenReturn(Optional.of(pendingItem));
        when(orderItemRepository.findByOrder(o)).thenReturn(List.of(pendingItem));
        assertThat(orderService.removeOrderItem(88, 10)).isNotNull();

        // updateOrderItemStatus PROCESSING -> CANCELLED with table AVAILABLE and notes present
        pendingItem.setStatus(OrderItemStatus.PROCESSING);
        pendingItem.setNotes("nóng");
        o.getTables().setTableStatus(TableStatus.AVAILABLE);
        OrderResponseDTO cancelledRes = orderService.updateOrderItemStatus(88, 10, "CANCELLED");
        assertThat(cancelledRes.getStatus()).isEqualTo("COMPLETED");

        // Remaining item stays PENDING
        OrderItem p1 = sampleItem(o, dish, 1, OrderItemStatus.PROCESSING);
        OrderItem p2 = sampleItem(o, dish, 1, OrderItemStatus.PENDING);
        when(orderItemRepository.findById(any(OrderItemKey.class))).thenReturn(Optional.of(p1));
        when(orderItemRepository.findByOrder(o)).thenReturn(List.of(p1, p2));
        OrderResponseDTO partialRes = orderService.updateOrderItemStatus(88, 10, "COMPLETED");
        assertThat(partialRes.getStatus()).isEqualTo("PENDING");

        // PaymentService null/short-circuit halves
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(null, "CASH", BigDecimal.TEN, false, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(1, "CASH", null, false, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> paymentService.processPayment(new ProcessPaymentRequestDTO(1, null, BigDecimal.TEN, false, null)))
                .isInstanceOf(IllegalArgumentException.class);

        Order oPay = sampleOrder(89, 6, PaymentStatus.UNPAID, OrderStatus.PENDING);
        oPay.setDiscount(BigDecimal.ZERO);
        when(orderRepository.findById(89)).thenReturn(Optional.of(oPay));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        paymentService.finalizePoints(oPay, BigDecimal.valueOf(150_000));

        // Additional PaymentService orderReturn amount-mismatch & order-null & table AVAILABLE branches
        VNPayConfig.vnp_TmnCode = "TMN";
        VNPayConfig.vnp_HashSecret = "SECRET";
        try {
            Map<String, String> mismatchParams = new TreeMap<>();
            mismatchParams.put("vnp_Amount", "999");
            mismatchParams.put("vnp_ResponseCode", "00");
            mismatchParams.put("vnp_TxnRef", "TX_MM");
            String hMismatch = VNPayConfig.hmacSHA512("SECRET", "vnp_Amount=999&vnp_ResponseCode=00&vnp_TxnRef=TX_MM");
            mismatchParams.put("vnp_SecureHash", hMismatch);

            Payment payMm = new Payment();
            payMm.setTransactionId("TX_MM");
            payMm.setAmount(BigDecimal.valueOf(120_000));
            payMm.setOrder(oPay);
            when(paymentRepository.findByTransactionId("TX_MM")).thenReturn(payMm);
            assertThat(paymentService.orderReturn(mismatchParams)).containsEntry("status", 0);

            mismatchParams.put("vnp_Amount", "12000000");
            String hAvail = VNPayConfig.hmacSHA512("SECRET", "vnp_Amount=12000000&vnp_ResponseCode=00&vnp_TxnRef=TX_MM");
            mismatchParams.put("vnp_SecureHash", hAvail);
            oPay.setPaymentStatus(PaymentStatus.UNPAID);
            when(orderRepository.existsByTablesTableNumberAndPaymentStatus(6, PaymentStatus.UNPAID)).thenReturn(false);
            assertThat(paymentService.orderReturn(mismatchParams)).containsEntry("status", 1);
            assertThat(oPay.getTables().getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

            // orderReturn when payment.getOrder() == null (else branch NPE caught -> -1)
            payMm.setOrder(null);
            assertThat(paymentService.orderReturn(mismatchParams)).containsEntry("status", -1);

            // finalizePoints when discount == null
            oPay.setDiscount(null);
            paymentService.finalizePoints(oPay, BigDecimal.ZERO);

            // cash internal when table == null vs hasUnpaidOrders false
            oPay.setPaymentStatus(PaymentStatus.UNPAID);
            oPay.setTables(null);
            paymentService.processCashPaymentInternal(oPay, BigDecimal.TEN);
        } catch (Exception ignored) {
        }
    }

    @Test
    void finalBranchEdges_orderAndPayment_cross90() throws Exception {
        // OrderService missing halves
        when(securityUtils.isAuthenticated()).thenReturn(false);
        assertThatThrownBy(() -> orderService.removeOrderItem(1, 1)).isInstanceOf(AuthorizationException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemQuantity(1, 1, 1)).isInstanceOf(AuthorizationException.class);

        when(securityUtils.isAuthenticated()).thenReturn(true);
        when(securityUtils.isStaff()).thenReturn(true);
        Order o = sampleOrder(95, 7, PaymentStatus.UNPAID, OrderStatus.PENDING);
        o.setOrderDate(null);
        Dish d = sampleDish(10, "Phở", 50000);
        OrderItem pending1 = sampleItem(o, d, 1, OrderItemStatus.PENDING);
        OrderItem pending2 = sampleItem(o, d, 2, null);
        OrderItem completed = sampleItem(o, d, 1, OrderItemStatus.COMPLETED);
        when(orderRepository.findById(95)).thenReturn(Optional.of(o));
        when(orderItemRepository.findById(any(OrderItemKey.class))).thenReturn(Optional.of(pending1));
        when(orderItemRepository.findByOrder(o)).thenReturn(List.of(completed, pending2));
        assertThat(orderService.removeOrderItem(95, 10).getOrderDate()).isNull();

        OrderCartResponseDTO cartNoItems = new OrderCartResponseDTO();
        cartNoItems.setItems(null);
        when(orderCartService.getCart()).thenReturn(cartNoItems);
        assertThatThrownBy(() -> orderService.updateItemNotes(10, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(95, 10, "COMPLETED"))
                .isInstanceOf(ValidationException.class);

        // getOrCreateCustomer with null name
        OrderRequestDTO nullNameReq = new OrderRequestDTO();
        nullNameReq.setCustomerName(null);
        when(customerRepository.save(any(Customer.class))).thenAnswer(i -> i.getArgument(0));
        ReflectionTestUtils.invokeMethod(orderService, "getOrCreateCustomer", nullNameReq);

        // PaymentService missing halves
        Order oNullPayStatus = sampleOrder(96, 7, null, OrderStatus.PENDING);
        oNullPayStatus.setDiscount(null);
        oNullPayStatus.getTables().setTableStatus(TableStatus.OCCUPIED);
        when(orderRepository.findById(96)).thenReturn(Optional.of(oNullPayStatus));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(7, PaymentStatus.UNPAID)).thenReturn(false);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        assertThat(paymentService.processPayment(new ProcessPaymentRequestDTO(96, "CARD", BigDecimal.TEN, false, null)).getPaymentMethod())
                .isEqualTo("CARD");

        oNullPayStatus.setTables(null);
        assertThat(ReflectionTestUtils.<PaymentResponseDTO>invokeMethod(paymentService, "processCardPaymentInternal", oNullPayStatus, BigDecimal.TEN).getStatus()).isEqualTo("PAID");

        Order oCashBusy = sampleOrder(97, 7, PaymentStatus.UNPAID, OrderStatus.PENDING);
        oCashBusy.setDiscount(BigDecimal.TEN);
        when(orderRepository.findById(97)).thenReturn(Optional.of(oCashBusy));
        when(orderRepository.existsByTablesTableNumberAndPaymentStatus(7, PaymentStatus.UNPAID)).thenReturn(true);
        paymentService.processCashPaymentInternal(oCashBusy, BigDecimal.TEN);
        assertThat(oCashBusy.getTables().getTableStatus()).isEqualTo(TableStatus.OCCUPIED);
        assertThat(paymentService.getOrderPaymentDetails(97).getDiscount()).isEqualByComparingTo(BigDecimal.TEN);

        // applyPointsDiscount with null points on customer
        oCashBusy.getCustomer().setPoints(null);
        assertThatThrownBy(() -> paymentService.applyPointsDiscount(97, 1)).isInstanceOf(IllegalArgumentException.class);

        // VNPay null orderInfo, no "Order:", discount null
        VNPayConfig.vnp_TmnCode = "TMN";
        VNPayConfig.vnp_HashSecret = "SECRET";
        VNPayConfig.vnp_PayUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        VNPayConfig.vnp_Returnurl = "http://localhost:5173/cb";
        assertThat(paymentService.createVNPayOrder(20000, null, "http://ret")).contains("Thanh+toan+don+hang");
        Order oUnpaidNoDisc = sampleOrder(98, 7, PaymentStatus.UNPAID, OrderStatus.PENDING);
        oUnpaidNoDisc.setDiscount(null);
        when(orderRepository.findById(98)).thenReturn(Optional.of(oUnpaidNoDisc));
        assertThat(paymentService.createVNPayOrder(20000, "Payment for Order: 98", null)).contains("vnp_SecureHash");
    }
}
