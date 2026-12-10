package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.CaptivePortalController;
import com.example.SelfOrderingRestaurant.Controller.OrderController;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderResponseDTO;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrderAndCaptiveApiTest {

    private OrderService orderService;
    private CaptivePortalController captiveController;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        captiveController = new CaptivePortalController();
        ReflectionTestUtils.setField(captiveController, "restaurantCidr", "172.20.10.0/24");

        mvc = MockMvcBuilders.standaloneSetup(new OrderController(orderService), captiveController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void orderEndpoints_createUpdateQuantityAndRemoveItem() throws Exception {
        when(orderService.createOrder(any())).thenReturn(88);

        mvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\":5,\"items\":[{\"dishId\":1,\"quantity\":2}]}"))
                .andExpect(status().isOk())
                .andExpect(content().string("88"));

        OrderResponseDTO updated = new OrderResponseDTO(
                88, "Khách", 5, "PENDING", null, "UNPAID", null, null, null);
        when(orderService.updateOrderItemQuantity(88, 1, 3)).thenReturn(updated);

        mvc.perform(put("/api/orders/88/items/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(88));

        when(orderService.removeOrderItem(88, 1)).thenReturn(updated);
        mvc.perform(delete("/api/orders/88/items/1"))
                .andExpect(status().isOk());

        when(orderService.removeOrderItem(88, 2))
                .thenThrow(new ValidationException("Can only cancel PENDING items"));
        mvc.perform(delete("/api/orders/88/items/2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Can only cancel PENDING items"));
    }

    @Test
    void captivePortal_coversJwtSessionCidrIpv6AndConnect() throws Exception {
        // Logged-in user skips IP check
        mvc.perform(get("/api/captive/check-ip")
                        .header("Authorization", "Bearer jwt-tok")
                        .param("tableNumber", "5"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/table/5")));

        // Connected session skips IP check
        MockHttpSession connected = new MockHttpSession();
        connected.setAttribute("isConnected", true);
        connected.setAttribute("tableNumber", "2");
        mvc.perform(get("/api/captive/check-ip").session(connected))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/table/2")));

        // IPv4 inside CIDR
        mvc.perform(get("/api/captive/check-ip")
                        .header("X-Forwarded-For", "172.20.10.25, 10.0.0.1")
                        .param("tableNumber", "3"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"/table/3\"")));

        // IPv4 outside CIDR & IPv6 outside CIDR (BUG-003)
        mvc.perform(get("/api/captive/check-ip")
                        .header("X-Forwarded-For", "8.8.8.8")
                        .param("tableNumber", "3"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/captive-portal?tableNumber=3")));

        mvc.perform(get("/api/captive/check-ip")
                        .header("X-Forwarded-For", "2001:db8::1"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/captive-portal?tableNumber=1")));

        // Connect endpoint sets session flags
        MockHttpSession newSession = new MockHttpSession();
        mvc.perform(post("/api/captive/connect").session(newSession).param("tableNumber", "4"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"status\": \"connected\"")));
        assertThat(newSession.getAttribute("isConnected")).isEqualTo(true);
        assertThat(newSession.getAttribute("tableNumber")).isEqualTo("4");

        // Invalid CIDR config returns 500
        ReflectionTestUtils.setField(captiveController, "restaurantCidr", "invalid-cidr");
        mvc.perform(get("/api/captive/check-ip").header("X-Forwarded-For", "172.20.10.5"))
                .andExpect(status().isInternalServerError());
    }
}
