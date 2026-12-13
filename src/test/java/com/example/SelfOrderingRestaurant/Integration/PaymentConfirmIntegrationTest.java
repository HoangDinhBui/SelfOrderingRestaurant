package com.example.SelfOrderingRestaurant.Integration;

import com.example.SelfOrderingRestaurant.Controller.PaymentController;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.*;
import com.example.SelfOrderingRestaurant.Repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class PaymentConfirmIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PaymentController paymentController;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private DinningTableRepository tableRepository;

    private DinningTable table;

    @BeforeEach
    public void setup() {
        table = new DinningTable();
        table.setTableNumber(7);
        table.setTableStatus(TableStatus.OCCUPIED);
        table.setCapacity(4);
        table = tableRepository.save(table);
    }

    private Order order(OrderStatus status, PaymentStatus paymentStatus) {
        Order order = new Order();
        order.setTables(table);
        order.setOrderDate(new Date());
        order.setTotalAmount(BigDecimal.valueOf(80000));
        order.setStatus(status);
        order.setPaymentStatus(paymentStatus);
        return orderRepository.save(order);
    }

    private void unpaidPayment(Order order) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setPaymentMethod(PaymentMethod.CASH);
        payment.setStatus(PaymentStatus.UNPAID);
        payment.setTransactionId("T" + order.getOrderId());
        payment.setPaymentDate(LocalDateTime.now());
        paymentRepository.save(payment);
    }

    @Test
    @WithMockUser(username = "staff", roles = {"STAFF"})
    public void confirmFreesTableEvenWhenAnEarlierOrderWasCancelled() {
        // A cancelled order never gets paid, so it stays UNPAID forever
        order(OrderStatus.CANCELLED, PaymentStatus.UNPAID);
        Order current = order(OrderStatus.COMPLETED, PaymentStatus.UNPAID);
        unpaidPayment(current);

        paymentController.confirmPayment(Map.of("orderId", current.getOrderId()));

        assertEquals(PaymentStatus.PAID, orderRepository.findById(current.getOrderId()).orElseThrow().getPaymentStatus());
        assertEquals(TableStatus.AVAILABLE, tableRepository.findById(table.getTableNumber()).orElseThrow().getTableStatus());
    }

    @Test
    @WithMockUser(username = "staff", roles = {"STAFF"})
    public void confirmKeepsTableOccupiedWhileAnotherOrderIsUnpaid() {
        order(OrderStatus.PROCESSING, PaymentStatus.UNPAID);
        Order current = order(OrderStatus.COMPLETED, PaymentStatus.UNPAID);
        unpaidPayment(current);

        paymentController.confirmPayment(Map.of("orderId", current.getOrderId()));

        assertEquals(TableStatus.OCCUPIED, tableRepository.findById(table.getTableNumber()).orElseThrow().getTableStatus());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    public void staffSettlesExistingCashRequestFromTableScreen() throws Exception {
        Order current = order(OrderStatus.COMPLETED, PaymentStatus.UNPAID);
        current.setDiscount(BigDecimal.valueOf(5000));
        unpaidPayment(current);

        settleTable(current.getOrderId());

        Payment payment = paymentRepository.findByOrder_OrderId(current.getOrderId());
        assertEquals(PaymentStatus.PAID, payment.getStatus());
        assertEquals(0, payment.getAmount().compareTo(BigDecimal.valueOf(75000)));
        assertEquals(PaymentStatus.PAID, current.getPaymentStatus());
        assertEquals(TableStatus.AVAILABLE, table.getTableStatus());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    public void adminSettlesMultipleOrdersWithoutChargingCancelledOrders() throws Exception {
        Order cancelled = order(OrderStatus.CANCELLED, PaymentStatus.UNPAID);
        Order first = order(OrderStatus.COMPLETED, PaymentStatus.UNPAID);
        Order second = order(OrderStatus.PROCESSING, PaymentStatus.UNPAID);

        mvc.perform(post("/api/payment/tables/{tableNumber}/cash", table.getTableNumber())
                .contentType("application/json")
                .content("[" + first.getOrderId() + "," + second.getOrderId() + "]"))
                .andExpect(status().isNoContent());

        assertEquals(PaymentStatus.PAID, first.getPaymentStatus());
        assertEquals(PaymentStatus.PAID, second.getPaymentStatus());
        assertEquals(PaymentStatus.UNPAID, cancelled.getPaymentStatus());
        assertEquals(TableStatus.AVAILABLE, table.getTableStatus());
    }

    @Test
    @WithMockUser(roles = "STAFF")
    public void staleTableBillDoesNotChangeAnyOrder() throws Exception {
        Order first = order(OrderStatus.COMPLETED, PaymentStatus.UNPAID);
        order(OrderStatus.PROCESSING, PaymentStatus.UNPAID);

        mvc.perform(post("/api/payment/tables/{tableNumber}/cash", table.getTableNumber())
                .contentType("application/json").content("[" + first.getOrderId() + "]"))
                .andExpect(status().isBadRequest());

        assertEquals(PaymentStatus.UNPAID, first.getPaymentStatus());
        assertNull(paymentRepository.findByOrder_OrderId(first.getOrderId()));
        assertEquals(TableStatus.OCCUPIED, table.getTableStatus());
    }

    @Test
    @WithMockUser(roles = "CUSTOMER")
    public void customerCannotSettleTableCash() throws Exception {
        Order current = order(OrderStatus.COMPLETED, PaymentStatus.UNPAID);

        mvc.perform(post("/api/payment/tables/{tableNumber}/cash", table.getTableNumber())
                .contentType("application/json").content("[" + current.getOrderId() + "]"))
                .andExpect(status().isForbidden());

        assertEquals(PaymentStatus.UNPAID, current.getPaymentStatus());
    }

    private void settleTable(Integer orderId) throws Exception {
        mvc.perform(post("/api/payment/tables/{tableNumber}/cash", table.getTableNumber())
                .contentType("application/json").content("[" + orderId + "]"))
                .andExpect(status().isNoContent());
    }

    @Test
    public void cancelledOrdersAreNotActive() {
        order(OrderStatus.CANCELLED, PaymentStatus.UNPAID);
        order(OrderStatus.COMPLETED, PaymentStatus.PAID);

        assertEquals(0, orderRepository.countActiveOrdersByTableId(table.getTableNumber()));
    }
}
