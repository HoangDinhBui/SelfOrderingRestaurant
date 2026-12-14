package com.example.SelfOrderingRestaurant.Integration;

import com.example.SelfOrderingRestaurant.Entity.DinningTable;
import com.example.SelfOrderingRestaurant.Entity.Dish;
import com.example.SelfOrderingRestaurant.Entity.Key.OrderItemKey;
import com.example.SelfOrderingRestaurant.Entity.Order;
import com.example.SelfOrderingRestaurant.Entity.OrderItem;
import com.example.SelfOrderingRestaurant.Enum.DishStatus;
import com.example.SelfOrderingRestaurant.Enum.OrderStatus;
import com.example.SelfOrderingRestaurant.Enum.PaymentStatus;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Repository.DinningTableRepository;
import com.example.SelfOrderingRestaurant.Repository.DishRepository;
import com.example.SelfOrderingRestaurant.Repository.OrderItemRepository;
import com.example.SelfOrderingRestaurant.Repository.OrderRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Date;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class OrderHistoryApiIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private DinningTableRepository tables;
    @Autowired private DishRepository dishes;
    @Autowired private OrderRepository orders;
    @Autowired private OrderItemRepository items;

    @ParameterizedTest
    @ValueSource(strings = {"STAFF", "ADMIN"})
    void returnsOrderDateInVietnamAndOriginalItemPrice(String role) throws Exception {
        DinningTable table = new DinningTable();
        table.setTableNumber(19);
        table.setCapacity(4);
        table.setTableStatus(TableStatus.AVAILABLE);
        tables.save(table);

        Dish dish = new Dish();
        dish.setName("Phở kiểm thử");
        dish.setPrice(BigDecimal.valueOf(65000));
        dish.setStatus(DishStatus.UNAVAILABLE);
        dishes.save(dish);

        Order order = new Order();
        order.setTables(table);
        order.setOrderDate(Date.from(Instant.parse("2026-12-13T18:24:33Z")));
        order.setStatus(OrderStatus.COMPLETED);
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setTotalAmount(BigDecimal.valueOf(50000));
        orders.save(order);

        OrderItem item = new OrderItem();
        item.setId(new OrderItemKey(order.getOrderId(), dish.getDishId()));
        item.setOrder(order);
        item.setDish(dish);
        item.setQuantity(1);
        item.setUnitPrice(BigDecimal.valueOf(50000));
        items.saveAndFlush(item);

        String result = "$.data.orders[?(@.orderId == '%s')]".formatted(order.getOrderId());
        mvc.perform(post("/graphql").with(user("demo").roles(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"query":"query OrderHistory { orders { orderId tableNumber orderDate status paymentStatus totalAmount items { dishName price } } }"}
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath(result + ".tableNumber").value(org.hamcrest.Matchers.contains(19)))
                .andExpect(jsonPath(result + ".orderDate").value(org.hamcrest.Matchers.contains("2026-12-14T01:24:33")))
                .andExpect(jsonPath(result + ".paymentStatus").value(org.hamcrest.Matchers.contains("PAID")))
                .andExpect(jsonPath(result + ".items[0].price").value(org.hamcrest.Matchers.contains(50000.0)));
    }
}
