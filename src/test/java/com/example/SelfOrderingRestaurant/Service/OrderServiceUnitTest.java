package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderItemDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderCartResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Entity.Key.OrderItemKey;
import com.example.SelfOrderingRestaurant.Enum.*;
import com.example.SelfOrderingRestaurant.Exception.AuthorizationException;
import com.example.SelfOrderingRestaurant.Exception.NoStaffOnShiftException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.*;
import com.example.SelfOrderingRestaurant.Security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.*;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceUnitTest {

    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private DishRepository dishRepository;
    @Mock private DinningTableRepository tableRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private OrderCartService orderCartService;
    @Mock private HttpServletRequest httpServletRequest;
    @Mock private HttpSession httpSession;
    @Mock private SecurityUtils securityUtils;
    @Mock private WebSocketService webSocketService;
    @Mock private StaffShiftRepository staffShiftRepository;
    @Mock private ReservationPolicy reservationPolicy;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(
                orderRepository, orderItemRepository, dishRepository, tableRepository,
                customerRepository, orderCartService, httpServletRequest, securityUtils,
                webSocketService, staffShiftRepository, clock, reservationPolicy);

        // Exercise anonymous NotificationResponseDTO methods created by OrderService when broadcasting
        lenient().doAnswer(inv -> {
            var dto = inv.getArgument(0, com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO.class);
            if (dto != null) {
                dto.getNotificationId(); dto.getTitle(); dto.getContent();
                dto.getIsRead(); dto.getType(); dto.getCreateAt();
                dto.getTableNumber(); dto.getOrderId(); dto.toJson();
            }
            return null;
        }).when(webSocketService).sendNotificationToActiveStaff(any());
        lenient().doAnswer(inv -> {
            var dto = inv.getArgument(1, com.example.SelfOrderingRestaurant.Dto.Response.NotificationResponseDTO.NotificationResponseDTO.class);
            if (dto != null) {
                dto.getNotificationId(); dto.getTitle(); dto.getContent();
                dto.getIsRead(); dto.getType(); dto.getCreateAt();
                dto.getTableNumber(); dto.getOrderId(); dto.toJson();
            }
            return null;
        }).when(webSocketService).sendNotificationToCustomer(any(), any());
    }

    private OrderItemDTO itemReq(int dishId, int qty, String notes) {
        OrderItemDTO dto = new OrderItemDTO();
        dto.setDishId(dishId);
        dto.setQuantity(qty);
        dto.setNotes(notes);
        return dto;
    }

    private Dish sampleDish(int id, String name, long price) {
        Dish d = new Dish();
        d.setDishId(id);
        d.setName(name);
        d.setPrice(BigDecimal.valueOf(price));
        return d;
    }

    @Test
    void createOrder_walkInNoShiftOccupiedMergeAndReservationBranches() {
        OrderRequestDTO walkIn = new OrderRequestDTO();
        walkIn.setTableId(5);
        walkIn.setItems(List.of(itemReq(1, 2, "Không hành")));

        // No staff on shift -> 409
        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of());
        assertThatThrownBy(() -> orderService.createOrder(walkIn)).isInstanceOf(NoStaffOnShiftException.class);

        // With staff on shift -> creates new order & marks table OCCUPIED
        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of(new Staff()));
        when(dishRepository.existsById(1)).thenReturn(true);
        DinningTable t5 = new DinningTable(); t5.setTableNumber(5); t5.setTableStatus(TableStatus.AVAILABLE);
        when(tableRepository.findById(5)).thenReturn(Optional.of(t5));
        when(customerRepository.save(any())).thenAnswer(inv -> {
            Customer c = inv.getArgument(0);
            c.setCustomerId(1);
            return c;
        });
        when(orderRepository.save(any())).thenAnswer(inv -> {
            Order o = inv.getArgument(0);
            if (o.getOrderId() == null) o.setOrderId(100);
            return o;
        });
        Dish pho = sampleDish(1, "Phở bò", 50000);
        when(dishRepository.findById(1)).thenReturn(Optional.of(pho));

        OrderItem savedItem = new OrderItem();
        savedItem.setId(new OrderItemKey(100, 1));
        savedItem.setDish(pho);
        savedItem.setUnitPrice(BigDecimal.valueOf(50000));
        savedItem.setQuantity(2);
        savedItem.setStatus(OrderItemStatus.PENDING);
        when(orderItemRepository.findByOrderOrderId(100)).thenReturn(List.of(savedItem));

        Integer id = orderService.createOrder(walkIn);
        assertThat(id).isEqualTo(100);
        assertThat(t5.getTableStatus()).isEqualTo(TableStatus.OCCUPIED);
        verify(orderCartService).clearCart();
        verify(webSocketService).sendNotificationToActiveStaff(any());
        verify(webSocketService).sendNotificationToCustomer(eq(5), any());

        // OCCUPIED table redirects to updateOrder & merges existing item
        Order existing = new Order();
        existing.setOrderId(100);
        existing.setTables(t5);
        existing.setPaymentStatus(PaymentStatus.UNPAID);
        existing.setCustomer(new Customer());
        existing.setStatus(OrderStatus.PENDING);
        when(orderRepository.findServingUnpaidOrdersOnTable(5)).thenReturn(List.of(existing));
        when(orderRepository.findById(100)).thenReturn(Optional.of(existing));
        walkIn.setNotes("Gọi thêm");
        Integer mergedId = orderService.createOrder(walkIn);
        assertThat(mergedId).isEqualTo(100);
        assertThat(savedItem.getQuantity()).isEqualTo(4);

        // Reservation path skips shift check
        OrderRequestDTO rsvReq = new OrderRequestDTO();
        rsvReq.setTableId(5);
        rsvReq.setReservationTime(LocalDateTime.of(2026, 12, 15, 19, 0));
        rsvReq.setGuestCount(4);
        assertThat(orderService.createOrder(rsvReq)).isEqualTo(100);
        verify(reservationPolicy).validateNew(eq(t5), any(), eq(4), isNull());

        assertThatThrownBy(() -> orderService.createReservationOrder(rsvReq, OrderStatus.PENDING))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void validationErrors_areCollectedCleanly() {
        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of(new Staff()));
        OrderRequestDTO bad = new OrderRequestDTO();
        bad.setTableId(0);
        bad.setItems(List.of(itemReq(0, 0, "x".repeat(260))));
        assertThatThrownBy(() -> orderService.createOrder(bad)).isInstanceOf(ValidationException.class);

        OrderRequestDTO missingDish = new OrderRequestDTO();
        missingDish.setTableId(1);
        missingDish.setItems(List.of(itemReq(999, 1, "ok")));
        when(dishRepository.existsById(999)).thenReturn(false);
        assertThatThrownBy(() -> orderService.createOrder(missingDish)).isInstanceOf(ValidationException.class);
    }

    @Test
    void queriesStatusTransitionsAndItemLifecycle_coverAllBranches() {
        Customer cust = new Customer(); cust.setFullname("Khách A");
        DinningTable t = new DinningTable(); t.setTableNumber(2); t.setTableStatus(TableStatus.OCCUPIED);
        Dish pho = sampleDish(1, "Phở bò", 50000);
        Order o = new Order();
        o.setOrderId(10); o.setCustomer(cust); o.setTables(t);
        o.setStatus(OrderStatus.PENDING); o.setPaymentStatus(PaymentStatus.UNPAID);
        o.setTotalAmount(BigDecimal.valueOf(50000)); o.setOrderDate(new java.util.Date());

        OrderItem oi = new OrderItem();
        oi.setId(new OrderItemKey(10, 1)); oi.setOrder(o); oi.setDish(pho);
        oi.setUnitPrice(BigDecimal.valueOf(50000)); oi.setQuantity(1); oi.setStatus(OrderItemStatus.PENDING);

        when(orderRepository.findAll()).thenReturn(List.of(o));
        when(orderItemRepository.findByOrder(o)).thenReturn(List.of(oi));
        assertThat(orderService.getAllOrders()).hasSize(1);

        when(orderRepository.findById(10)).thenReturn(Optional.of(o));
        assertThat(orderService.getOrderById(10).getCustomerName()).isEqualTo("Khách A");
        assertThatThrownBy(() -> orderService.getOrderById(0)).isInstanceOf(ValidationException.class);

        // Customer order history
        when(customerRepository.findByUserUsername("cust1")).thenReturn(Optional.of(cust));
        when(orderRepository.findByCustomerCustomerIdOrderByOrderDateDesc(cust.getCustomerId())).thenReturn(List.of(o));
        assertThat(orderService.getCustomerOrderHistory("cust1")).hasSize(1);
        assertThatThrownBy(() -> orderService.getCustomerOrderHistory(" ")).isInstanceOf(ValidationException.class);

        // updateOrderStatus: regular -> COMPLETED frees table; awaiting reservation routes through policy
        when(securityUtils.isAuthenticated()).thenReturn(true);
        when(orderRepository.countActiveOrdersByTableId(2)).thenReturn(0L);
        orderService.updateOrderStatus(10, "COMPLETED");
        assertThat(t.getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        Order rsv = new Order();
        rsv.setOrderId(11);
        rsv.setTables(t);
        rsv.setReservationTime(LocalDateTime.of(2026, 12, 15, 19, 0));
        rsv.setStatus(OrderStatus.SCHEDULED);
        when(orderRepository.findById(11)).thenReturn(Optional.of(rsv));
        orderService.updateOrderStatus(11, "CONFIRMED");
        verify(reservationPolicy).confirm(rsv);
        assertThatThrownBy(() -> orderService.updateOrderStatus(11, "COMPLETED")).isInstanceOf(ValidationException.class);

        // removeOrderItem & updateOrderItemQuantity & updateOrderItemStatus
        t.setTableStatus(TableStatus.OCCUPIED);
        when(securityUtils.isStaff()).thenReturn(true);
        when(orderItemRepository.findById(any(OrderItemKey.class))).thenReturn(Optional.of(oi));
        when(orderItemRepository.findByOrderOrderId(10)).thenReturn(List.of(oi));

        assertThat(orderService.updateOrderItemQuantity(10, 1, 3).getItems()).hasSize(1);
        assertThat(oi.getQuantity()).isEqualTo(3);

        var updatedStatusRes = orderService.updateOrderItemStatus(10, 1, "PROCESSING");
        assertThat(updatedStatusRes.getStatus()).isEqualTo("PROCESSING");

        assertThatThrownBy(() -> orderService.updateOrderItemStatus(10, 1, "PENDING"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> orderService.removeOrderItem(10, 1)).isInstanceOf(ValidationException.class);

        // Cancel item cleanly when PENDING
        oi.setStatus(OrderItemStatus.PENDING);
        var cancelledRes = orderService.removeOrderItem(10, 1);
        assertThat(cancelledRes.getTotalAmount()).isEqualByComparingTo("0");
        assertThat(t.getTableStatus()).isEqualTo(TableStatus.AVAILABLE);

        when(securityUtils.isAuthenticated()).thenReturn(false);
        assertThatThrownBy(() -> orderService.updateOrderItemStatus(10, 1, "PROCESSING"))
                .isInstanceOf(AuthorizationException.class);
    }

    @Test
    void cartOperations_delegateAndValidate() {
        OrderItemDTO item = itemReq(1, 2, "Không đá");
        when(dishRepository.existsById(1)).thenReturn(true);
        when(orderCartService.addItem(item)).thenReturn(new OrderCartResponseDTO(List.of(), BigDecimal.ZERO));
        assertThat(orderService.addDishToOrderCart(item).getItems()).isEmpty();
        assertThatThrownBy(() -> orderService.addDishToOrderCart(itemReq(0, 1, null))).isInstanceOf(ValidationException.class);

        when(dishRepository.existsById(9)).thenReturn(false);
        assertThatThrownBy(() -> orderService.addDishToOrderCart(itemReq(9, 1, null))).isInstanceOf(ResourceNotFoundException.class);

        OrderCartResponseDTO.CartItemDTO cartItem = new OrderCartResponseDTO.CartItemDTO(1, "Trà", "img", BigDecimal.TEN, 2, "");
        when(orderCartService.getCart()).thenReturn(new OrderCartResponseDTO(List.of(cartItem), BigDecimal.valueOf(20)));
        when(httpServletRequest.getSession()).thenReturn(httpSession);
        when(httpSession.getAttribute("currentOrderId")).thenReturn(10);

        OrderItem pending = new OrderItem(); pending.setStatus(OrderItemStatus.PENDING);
        when(orderItemRepository.findById(any(OrderItemKey.class))).thenReturn(Optional.of(pending));
        orderService.updateItemQuantity(1, 5);
        assertThat(pending.getQuantity()).isEqualTo(5);

        orderService.updateItemQuantity(1, 0);
        verify(orderCartService).removeItem(1);
        assertThatThrownBy(() -> orderService.updateItemQuantity(1, -1)).isInstanceOf(ValidationException.class);

        assertThat(orderService.updateItemNotes(1, "Ít đường").getItems().get(0).getNotes()).isEqualTo("Ít đường");
        verify(orderItemRepository).updateNotes(10, 1, "Ít đường");
        assertThatThrownBy(() -> orderService.updateItemNotes(99, "ok")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getActiveOrdersByTable_returnsUnpaidOrUnfinishedOrdersWithItemStatuses() {
        DinningTable t = new DinningTable();
        t.setTableNumber(4);
        t.setTableStatus(TableStatus.OCCUPIED);
        Customer c = new Customer();
        c.setFullname("Khách bàn 4");

        // Order 1: UNPAID and all dishes COMPLETED -> must still be visible
        Order unpaidCompleted = new Order();
        unpaidCompleted.setOrderId(77);
        unpaidCompleted.setTables(t);
        unpaidCompleted.setCustomer(c);
        unpaidCompleted.setStatus(OrderStatus.COMPLETED);
        unpaidCompleted.setPaymentStatus(PaymentStatus.UNPAID);
        unpaidCompleted.setTotalAmount(BigDecimal.valueOf(110000));
        unpaidCompleted.setOrderDate(new Date());

        Dish d = sampleDish(1, "Phở bò", 55000);
        OrderItem completedItem = new OrderItem();
        completedItem.setId(new OrderItemKey(77, 1));
        completedItem.setOrder(unpaidCompleted);
        completedItem.setDish(d);
        completedItem.setQuantity(2);
        completedItem.setStatus(OrderItemStatus.COMPLETED);

        // Order 2: PAID but still has a PROCESSING dish -> must still be visible
        Order paidUnfinished = new Order();
        paidUnfinished.setOrderId(78);
        paidUnfinished.setTables(t);
        paidUnfinished.setCustomer(c);
        paidUnfinished.setStatus(OrderStatus.PROCESSING);
        paidUnfinished.setPaymentStatus(PaymentStatus.PAID);
        paidUnfinished.setTotalAmount(BigDecimal.valueOf(55000));
        paidUnfinished.setOrderDate(new Date());

        OrderItem processingItem = new OrderItem();
        processingItem.setId(new OrderItemKey(78, 1));
        processingItem.setOrder(paidUnfinished);
        processingItem.setDish(d);
        processingItem.setQuantity(1);
        processingItem.setStatus(OrderItemStatus.PROCESSING);

        // Order 3: PAID and all dishes COMPLETED -> must be hidden
        Order paidCompleted = new Order();
        paidCompleted.setOrderId(79);
        paidCompleted.setTables(t);
        paidCompleted.setCustomer(c);
        paidCompleted.setStatus(OrderStatus.COMPLETED);
        paidCompleted.setPaymentStatus(PaymentStatus.PAID);
        paidCompleted.setTotalAmount(BigDecimal.valueOf(55000));
        paidCompleted.setOrderDate(new Date());

        OrderItem doneItem = new OrderItem();
        doneItem.setId(new OrderItemKey(79, 1));
        doneItem.setOrder(paidCompleted);
        doneItem.setDish(d);
        doneItem.setQuantity(1);
        doneItem.setStatus(OrderItemStatus.COMPLETED);

        when(orderRepository.findByTableNumber(4)).thenReturn(List.of(unpaidCompleted, paidUnfinished, paidCompleted));
        when(orderItemRepository.findByOrder(unpaidCompleted)).thenReturn(List.of(completedItem));
        when(orderItemRepository.findByOrder(paidUnfinished)).thenReturn(List.of(processingItem));
        when(orderItemRepository.findByOrder(paidCompleted)).thenReturn(List.of(doneItem));

        var result = orderService.getActiveOrdersByTable(4);
        assertThat(result).extracting(OrderResponseDTO::getOrderId).containsExactly(77, 78);
        assertThat(result.get(1).getItems().get(0).getStatus()).isEqualTo("PROCESSING");

        assertThatThrownBy(() -> orderService.getActiveOrdersByTable(0))
                .isInstanceOf(ValidationException.class);
    }
}
