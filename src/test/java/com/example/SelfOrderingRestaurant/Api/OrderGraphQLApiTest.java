package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.GetAllOrdersResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderCartResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.OrderPaymentDetailsDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.PaymentResponseDTO.PaymentNotificationStatusDTO;
import com.example.SelfOrderingRestaurant.GraphQL.Controller.OrderGraphQLController;
import com.example.SelfOrderingRestaurant.GraphQL.Input.OrderInput;
import com.example.SelfOrderingRestaurant.GraphQL.Input.OrderItemInput;
import com.example.SelfOrderingRestaurant.GraphQL.Input.UpdateItemNotesInput;
import com.example.SelfOrderingRestaurant.GraphQL.Input.UpdateOrderStatusInput;
import com.example.SelfOrderingRestaurant.Service.OrderService;
import com.example.SelfOrderingRestaurant.Service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrderGraphQLApiTest {

    private OrderService orderService;
    private PaymentService paymentService;
    private OrderGraphQLController controller;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        paymentService = mock(PaymentService.class);
        controller = new OrderGraphQLController(orderService, paymentService);
    }

    @Test
    void queries_coverSuccessTableValidationAndExceptionWrapping() {
        GetAllOrdersResponseDTO summary = new GetAllOrdersResponseDTO(
                10, "Lan", 5, "PENDING", BigDecimal.TEN, "UNPAID", List.of(), null, null);
        when(orderService.getAllOrders()).thenReturn(List.of(summary));
        assertThat(controller.orders()).hasSize(1);

        OrderResponseDTO unpaidAt5 = new OrderResponseDTO(
                10, "Lan", 5, "PENDING", BigDecimal.TEN, "UNPAID", List.of(), null, null);
        when(orderService.getOrderById(10)).thenReturn(unpaidAt5);
        assertThat(controller.order("10").getTableNumber()).isEqualTo(5);

        assertThat(controller.validateTableNumber("10", 5).getIsValid()).isTrue();
        var wrongTable = controller.validateTableNumber("10", 2);
        assertThat(wrongTable.getIsValid()).isFalse();
        assertThat(wrongTable.getCorrectTableNumber()).isEqualTo(5);

        OrderResponseDTO paidOrder = new OrderResponseDTO(
                11, "Bình", 3, "COMPLETED", BigDecimal.TEN, "PAID", List.of(), null, null);
        when(orderService.getOrderById(11)).thenReturn(paidOrder);
        var paidValidation = controller.validateTableNumber("11", 3);
        assertThat(paidValidation.getIsValid()).isFalse();
        assertThat(paidValidation.getError()).isEqualTo("Order has already been paid");

        when(orderService.getOrderById(99)).thenThrow(new RuntimeException("not found"));
        assertThat(controller.validateTableNumber("99", 1).getError()).isEqualTo("Order not found or invalid");

        when(orderService.getCurrentOrderCart()).thenReturn(new OrderCartResponseDTO(List.of(), BigDecimal.ZERO));
        assertThat(controller.orderCart().getItems()).isEmpty();

        OrderPaymentDetailsDTO payDetails = new OrderPaymentDetailsDTO();
        payDetails.setOrderId(10);
        when(paymentService.getOrderPaymentDetails(10)).thenReturn(payDetails);
        assertThat(controller.orderPaymentDetails("10").getOrderId()).isEqualTo(10);

        PaymentNotificationStatusDTO notifStatus = new PaymentNotificationStatusDTO();
        notifStatus.setOrderId(10);
        when(paymentService.checkPaymentNotificationStatus(10)).thenReturn(notifStatus);
        assertThat(controller.paymentNotificationStatus("10").getOrderId()).isEqualTo(10);

        // Exception wrappers
        when(orderService.getAllOrders()).thenThrow(new RuntimeException("db"));
        assertThatThrownBy(controller::orders).hasMessageContaining("Failed to fetch orders");
        assertThatThrownBy(() -> controller.order("99")).hasMessageContaining("Failed to fetch order");
    }

    @Test
    void mutations_createUpdateStatusAndCartMutations() {
        OrderItemInput item = new OrderItemInput();
        item.setDishId(1); item.setQuantity(2); item.setNotes("Ít hành");

        OrderInput input = new OrderInput();
        input.setCustomerId(3);
        input.setCustomerName("Khách");
        input.setTableId(5);
        input.setReservationTime("2026-12-20T19:00:00Z");
        input.setItems(List.of(item));

        when(orderService.createOrder(any())).thenReturn(77);
        assertThat(controller.createOrder(input)).isEqualTo(77);

        UpdateOrderStatusInput statusInput = new UpdateOrderStatusInput();
        statusInput.setStatus("PROCESSING");
        assertThat(controller.updateOrderStatus("77", statusInput)).isEqualTo("Order updated successfully!");
        verify(orderService).updateOrderStatus(77, "PROCESSING");

        OrderCartResponseDTO cart = new OrderCartResponseDTO(List.of(), BigDecimal.TEN);
        when(orderService.addDishToOrderCart(any())).thenReturn(cart);
        when(orderService.removeItemFromCart(1)).thenReturn(cart);
        when(orderService.updateItemQuantity(1, 4)).thenReturn(cart);
        when(orderService.updateItemNotes(1, "Không tiêu")).thenReturn(cart);

        assertThat(controller.addDishToOrderCart(item).getTotalAmount()).isEqualByComparingTo("10");
        assertThat(controller.removeItemFromCart("1")).isSameAs(cart);
        assertThat(controller.updateItemQuantity("1", 4)).isSameAs(cart);

        UpdateItemNotesInput notesInput = new UpdateItemNotesInput();
        notesInput.setNotes("Không tiêu");
        assertThat(controller.updateItemNotes("1", notesInput)).isSameAs(cart);

        OrderResponseDTO resDto = new OrderResponseDTO(
                77, "Khách", 5, "PROCESSING", BigDecimal.TEN, "UNPAID", List.of(), null, null);
        when(orderService.removeOrderItem(77, 1)).thenReturn(resDto);
        when(orderService.updateOrderItemStatus(77, 1, "COMPLETED")).thenReturn(resDto);

        assertThat(controller.removeOrderItem("77", "1").getOrderId()).isEqualTo(77);
        assertThat(controller.updateOrderItemStatus("77", "1", "COMPLETED").getStatus()).isEqualTo("PROCESSING");

        when(orderService.createOrder(any())).thenThrow(new RuntimeException("fail"));
        assertThatThrownBy(() -> controller.createOrder(input)).hasMessageContaining("Failed to create order");
    }
}
