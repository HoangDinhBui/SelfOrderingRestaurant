package com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO;

import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderItemDTO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GetAllOrdersResponseDTO {
    private Integer  orderId;
    private String customerName;
    private int tableNumber;
    private String status;
    private BigDecimal totalAmount;
    private BigDecimal discount;
    private String paymentStatus;
    private List<OrderItemDTO> items;
    private LocalDateTime reservationTime;
    private LocalDateTime orderDate;

    public GetAllOrdersResponseDTO(Integer orderId, String customerName, int tableNumber,
                                 String status, BigDecimal totalAmount, String paymentStatus,
                                 List<OrderItemDTO> items, LocalDateTime reservationTime,
                                 LocalDateTime orderDate) {
        this(orderId, customerName, tableNumber, status, totalAmount, null, paymentStatus,
                items, reservationTime, orderDate);
    }
}
