package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.NotificationRequestDTO.NotificationRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderItemDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.ReservationRequestDTO.ReservationRequestDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Entity.Key.OrderItemKey;
import com.example.SelfOrderingRestaurant.Enum.NotificationType;
import com.example.SelfOrderingRestaurant.Enum.OrderItemStatus;
import com.example.SelfOrderingRestaurant.Enum.OrderStatus;
import com.example.SelfOrderingRestaurant.Exception.NoStaffOnShiftException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.*;
import com.example.SelfOrderingRestaurant.Security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationAndReservationUnitTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private StaffShiftRepository staffShiftRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private DinningTableRepository dinningTableRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private WebSocketService webSocketService;

    @Mock private OrderService orderService;
    @Mock private ReservationPolicy reservationPolicy;
    @Mock private OrderItemRepository orderItemRepository;
    @Mock private SecurityUtils securityUtils;

    @Test
    void notificationService_createAllTypesAndCleanup() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-10T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        NotificationService service = new NotificationService(
                notificationRepository, userRepository, staffShiftRepository, orderRepository,
                dinningTableRepository, customerRepository, webSocketService, clock);

        NotificationRequestDTO missingTable = new NotificationRequestDTO();
        assertThatThrownBy(() -> service.createNotification(missingTable)).isInstanceOf(ValidationException.class);

        DinningTable t5 = new DinningTable(); t5.setTableNumber(5);
        when(dinningTableRepository.findById(5)).thenReturn(Optional.of(t5));

        NotificationRequestDTO req = new NotificationRequestDTO();
        req.setTableNumber(5);
        req.setType(NotificationType.NEW_ORDER);

        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.createNotification(req)).isInstanceOf(NoStaffOnShiftException.class);

        User staffUser = new User(); staffUser.setUserId(2);
        Staff staff = new Staff(); staff.setStaffId(2); staff.setUser(staffUser);
        Customer cust = new Customer(); cust.setCustomerId(9); cust.setFullname("Minh");
        Order order = new Order(); order.setOrderId(77); order.setCustomer(cust);

        when(orderRepository.findById(77)).thenReturn(Optional.of(order));
        when(staffShiftRepository.findStaffOnCurrentShift(any(), any())).thenReturn(List.of(staff));

        req.setOrderId(77);
        for (NotificationType type : List.of(
                NotificationType.NEW_ORDER,
                NotificationType.CALL_STAFF,
                NotificationType.PAYMENT_REQUEST,
                NotificationType.OTHER)) {
            req.setType(type);
            req.setAdditionalMessage("Xin thêm đũa");
            service.createNotification(req);
        }
        verify(notificationRepository, times(4)).save(any(Notification.class));
        verify(webSocketService, times(4)).sendNotificationToActiveStaff(any());

        // Read & mark & delete queries
        Notification stored = new Notification();
        stored.setNotificationId(1);
        stored.setTitle("New Order from Table 5");
        stored.setContent("Customer at table 5 would like to pay for order #77");
        stored.setType(NotificationType.PAYMENT_REQUEST);
        stored.setIsRead(false);
        stored.setCreateAt(LocalDateTime.now());

        when(notificationRepository.findByUserUserId(2)).thenReturn(List.of(stored));
        when(notificationRepository.findCurrentShiftNotifications()).thenReturn(List.of(stored));
        when(notificationRepository.findByTableNumberOrderByCreateAtDesc(5)).thenReturn(List.of(stored));
        assertThat(service.getNotificationsByUserId(2).get(0).getTableNumber()).isEqualTo(5);
        assertThat(service.getCurrentShiftNotifications().get(0).getOrderId()).isEqualTo(77);
        assertThat(service.getNotificationsByTableId(5)).hasSize(1);

        when(notificationRepository.findById(1)).thenReturn(Optional.of(stored));
        service.markNotificationAsRead(1);
        verify(notificationRepository).markAsRead(1);

        service.deleteNotification(1);
        verify(notificationRepository).delete(stored);
        service.deleteAllReadNotifications(2);
        verify(notificationRepository).deleteAllReadByUserId(2);
        service.cleanupOldNotifications();
        verify(notificationRepository).deleteOldReadNotifications(any());

        when(notificationRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteNotification(99)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reservationService_fullLifecycleAndValidation() {
        ReservationService service = new ReservationService(
                orderService, reservationPolicy, orderRepository, orderItemRepository,
                dinningTableRepository, customerRepository, securityUtils);

        DinningTable t1 = new DinningTable(); t1.setTableNumber(2); t1.setCapacity(4);
        DinningTable t2 = new DinningTable(); t2.setTableNumber(1); t2.setCapacity(2);
        when(dinningTableRepository.findAll()).thenReturn(List.of(t1, t2));
        var pub = service.getPublicTables();
        assertThat(pub).extracting("tableNumber").containsExactly(1, 2);

        // Customer creation with logged-in customer + phone normalization
        Customer cust = new Customer(); cust.setCustomerId(5); cust.setFullname("Lan");
        Order scheduled = new Order();
        scheduled.setOrderId(30);
        scheduled.setTables(t1);
        scheduled.setCustomer(cust);
        scheduled.setContactPhone("0982774889");
        scheduled.setGuestCount(3);
        scheduled.setReservationTime(LocalDateTime.of(2026, 12, 12, 19, 0));
        scheduled.setStatus(OrderStatus.SCHEDULED);
        scheduled.setTotalAmount(BigDecimal.valueOf(50000));

        Dish dish = new Dish(); dish.setDishId(1); dish.setName("Phở"); dish.setPrice(BigDecimal.valueOf(50000));
        OrderItem oi = new OrderItem();
        oi.setId(new OrderItemKey(30, 1));
        oi.setDish(dish);
        oi.setQuantity(1);
        oi.setStatus(OrderItemStatus.PENDING);

        ReservationRequestDTO req = new ReservationRequestDTO();
        req.setCustomerName(" Lan ");
        req.setContactPhone("0982 774.889");
        req.setGuestCount(3);
        req.setTableId(2);
        req.setReservationTime(scheduled.getReservationTime());
        req.setItems(List.of(new OrderItemDTO()));

        when(securityUtils.isCustomer()).thenReturn(true);
        when(securityUtils.getCurrentUsername()).thenReturn("lan");
        when(customerRepository.findByUserUsername("lan")).thenReturn(Optional.of(cust));
        when(orderService.createReservationOrder(any(), eq(OrderStatus.SCHEDULED))).thenReturn(30);
        when(orderRepository.findById(30)).thenReturn(Optional.of(scheduled));
        when(orderItemRepository.findByOrder(scheduled)).thenReturn(List.of(oi));

        assertThat(service.createByCustomer(req).getStatus()).isEqualTo("SCHEDULED");

        when(orderService.createReservationOrder(any(), eq(OrderStatus.CONFIRMED))).thenReturn(30);
        assertThat(service.createManual(req).getContactPhone()).isEqualTo("0982774889");

        // Invalid phone
        ReservationRequestDTO badPhone = new ReservationRequestDTO();
        badPhone.setCustomerName("A");
        badPhone.setContactPhone("123");
        assertThatThrownBy(() -> service.createByCustomer(badPhone)).isInstanceOf(ValidationException.class);

        // List filters
        when(orderRepository.findByReservationTimeIsNotNullOrderByReservationTimeAsc()).thenReturn(List.of(scheduled));
        assertThat(service.list(LocalDate.of(2026, 12, 12), OrderStatus.SCHEDULED)).hasSize(1);
        assertThat(service.list(LocalDate.of(2026, 12, 13), null)).isEmpty();

        // confirm / reject / cancel / changeTable / checkIn checks
        assertThatThrownBy(() -> service.checkIn(30)).isInstanceOf(ValidationException.class);
        service.confirm(30);
        verify(orderService).updateOrderStatus(30, "CONFIRMED");

        scheduled.setStatus(OrderStatus.CONFIRMED);
        service.checkIn(30);
        verify(orderService).updateOrderStatus(30, "PENDING");

        service.cancel(30);
        verify(orderService).updateOrderStatus(30, "CANCELLED");

        service.reject(30);
        verify(reservationPolicy).reject(scheduled);

        when(dinningTableRepository.findById(1)).thenReturn(Optional.of(t2));
        service.changeTable(30, 1);
        verify(reservationPolicy).changeTable(scheduled, t2);

        // Non-reservation order rejected
        Order walkIn = new Order(); walkIn.setOrderId(99); walkIn.setStatus(OrderStatus.PENDING);
        when(orderRepository.findById(99)).thenReturn(Optional.of(walkIn));
        assertThatThrownBy(() -> service.confirm(99)).isInstanceOf(ValidationException.class);

        scheduled.setStatus(OrderStatus.PENDING);
        assertThatThrownBy(() -> service.confirm(30)).isInstanceOf(ValidationException.class);
    }
}
