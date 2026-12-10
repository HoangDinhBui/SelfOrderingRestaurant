package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.CustomerController;
import com.example.SelfOrderingRestaurant.Controller.CustomerFeedbackController;
import com.example.SelfOrderingRestaurant.Dto.Response.CustomerResponseDTO.CustomerFeedbackDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.CustomerResponseDTO.CustomerResponseDTO;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Security.SecurityUtils;
import com.example.SelfOrderingRestaurant.Service.CustomerFeedbackService;
import com.example.SelfOrderingRestaurant.Service.CustomerService;
import com.example.SelfOrderingRestaurant.Service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustomerAndFeedbackApiTest {

    private CustomerService customerService;
    private OrderService orderService;
    private SecurityUtils securityUtils;
    private CustomerFeedbackService feedbackService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        customerService = mock(CustomerService.class);
        orderService = mock(OrderService.class);
        securityUtils = mock(SecurityUtils.class);
        feedbackService = mock(CustomerFeedbackService.class);

        CustomerController customerController = new CustomerController(customerService, orderService, securityUtils);
        CustomerFeedbackController feedbackController = new CustomerFeedbackController();
        ReflectionTestUtils.setField(feedbackController, "feedbackService", feedbackService);

        mvc = MockMvcBuilders.standaloneSetup(customerController, feedbackController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void customerEndpoints_handleHistoryAuthAndCrud() throws Exception {
        when(securityUtils.isAuthenticated()).thenReturn(false);
        mvc.perform(get("/api/customers/history"))
                .andExpect(status().isUnauthorized());

        when(securityUtils.isAuthenticated()).thenReturn(true);
        when(securityUtils.getCurrentUsername()).thenReturn("lan");
        when(orderService.getCustomerOrderHistory("lan")).thenReturn(List.of());
        mvc.perform(get("/api/customers/history"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        when(orderService.getCustomerOrderHistory("lan")).thenThrow(new RuntimeException("not found"));
        mvc.perform(get("/api/customers/history"))
                .andExpect(status().isBadRequest());

        CustomerResponseDTO dto = new CustomerResponseDTO(1, "Lan", new Date(), 200);
        when(customerService.getAllCustomers()).thenReturn(List.of(dto));
        when(customerService.getCustomerById(1)).thenReturn(dto);
        when(customerService.createCustomer(any())).thenReturn(dto);
        when(customerService.updateCustomer(eq(1), any())).thenReturn(dto);

        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullname").value("Lan"));
        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.points").value(200));
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullname\":\"Lan\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/customers/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullname\":\"Lan 2\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(content().string("Customer deleted successfully"));
    }

    @Test
    void feedbackEndpoints_createValidateListMarkReadAndDelete() throws Exception {
        CustomerFeedbackDTO fb = new CustomerFeedbackDTO();
        fb.setId(5); fb.setRating(5); fb.setComment("Tuyệt vời"); fb.setChecked(false);
        when(feedbackService.createFeedback(any())).thenReturn(fb);

        mvc.perform(post("/api/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10,\"rating\":5,\"feedback\":\"Tuyệt vời\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rating").value(5));

        mvc.perform(post("/api/feedback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":10,\"rating\":6}"))
                .andExpect(status().isBadRequest());

        when(feedbackService.getAllFeedbacks("pho", "5", "10/12/2026")).thenReturn(List.of(fb));
        mvc.perform(get("/api/feedback")
                        .param("search", "pho")
                        .param("filterRating", "5")
                        .param("filterDate", "10/12/2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(5));

        fb.setChecked(true);
        when(feedbackService.markAsRead(5)).thenReturn(fb);
        mvc.perform(put("/api/feedback/5/mark-as-read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checked").value(true));

        when(feedbackService.markAsRead(99)).thenThrow(new ResourceNotFoundException("Not found"));
        mvc.perform(put("/api/feedback/99/mark-as-read"))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/feedback/5"))
                .andExpect(status().isNoContent());
        verify(feedbackService).deleteFeedback(5);
    }
}
