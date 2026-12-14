package com.example.SelfOrderingRestaurant.Service;


import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Dto.Request.CustomerRequestDTO.CreateFeedbackRequest;
import com.example.SelfOrderingRestaurant.Dto.Response.CustomerResponseDTO.CustomerFeedbackDTO;
import com.example.SelfOrderingRestaurant.Entity.Customer;
import com.example.SelfOrderingRestaurant.Entity.CustomerFeedback;
import com.example.SelfOrderingRestaurant.Entity.Order;
import com.example.SelfOrderingRestaurant.Enum.FeedbackStatus;
import com.example.SelfOrderingRestaurant.Repository.CustomerFeedbackRepository;
import com.example.SelfOrderingRestaurant.Repository.CustomerRepository;
import com.example.SelfOrderingRestaurant.Repository.OrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class CustomerFeedbackService {
    @Autowired
    private CustomerFeedbackRepository feedbackRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private OrderRepository orderRepository;

    // Tạo mới đánh giá
    public CustomerFeedbackDTO createFeedback(CreateFeedbackRequest request) {
        CustomerFeedback feedback = new CustomerFeedback();

        Order order = request.getOrderId() != null ?
                orderRepository.findById(request.getOrderId())
                        .orElseThrow(() -> new ResourceNotFoundException("Order not found with ID: " + request.getOrderId())) :
                null;

        // Guests have no account: fall back to the customer recorded on the order
        Customer customer;
        if (request.getCustomerId() != null) {
            customer = customerRepository.findById(request.getCustomerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Customer not found with ID: " + request.getCustomerId()));
        } else if (order != null && order.getCustomer() != null) {
            customer = order.getCustomer();
        } else {
            throw new BadRequestException("Cần mã đơn hàng để gửi đánh giá");
        }

        if (order != null && feedbackRepository.existsByOrder_OrderId(order.getOrderId())) {
            throw new BadRequestException("Đơn hàng này đã được đánh giá");
        }

        feedback.setCustomer(customer);
        feedback.setOrder(order);
        feedback.setRating(request.getRating());
        String comment = request.getFeedback() != null ? request.getFeedback() : "";
        if (request.getSelectedTags() != null && !request.getSelectedTags().isEmpty()) {
            comment += (comment.isEmpty() ? "" : "\n") + "Tags: " + String.join(", ", request.getSelectedTags());
        }
        feedback.setComment(comment);

        CustomerFeedback savedFeedback = feedbackRepository.save(feedback);
        return mapToDTO(savedFeedback);
    }

    // Xóa đánh giá
    public void deleteFeedback(Integer id) {
        feedbackRepository.deleteById(id);
    }

    // Đánh dấu đã đọc
    public CustomerFeedbackDTO markAsRead(Integer id) {
        CustomerFeedback feedback = feedbackRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Feedback not found with ID: " + id));
        feedback.setStatus(FeedbackStatus.REVIEWED);
        CustomerFeedback updatedFeedback = feedbackRepository.save(feedback);
        return mapToDTO(updatedFeedback);
    }

    // Lấy tất cả đánh giá với bộ lọc
    public List<CustomerFeedbackDTO> getAllFeedbacks(String search, String filterRating, String filterDate) {
        Integer rating = filterRating == null || "All".equals(filterRating) ? null : Integer.parseInt(filterRating);
        
        java.time.LocalDateTime startDate = null;
        java.time.LocalDateTime endDate = null;
        if (filterDate != null && !"All".equals(filterDate)) {
            try {
                java.time.LocalDate parsedDate = java.time.LocalDate.parse(filterDate, DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                startDate = parsedDate.atStartOfDay();
                endDate = parsedDate.plusDays(1).atStartOfDay();
            } catch (Exception e) {
                System.err.println("Invalid date format: " + filterDate);
            }
        }

        List<CustomerFeedback> feedbacks = feedbackRepository.findFeedbacksWithFilters(search, rating, startDate, endDate);
        return feedbacks.stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    // Chuyển đổi từ Entity sang DTO
    private CustomerFeedbackDTO mapToDTO(CustomerFeedback feedback) {
        CustomerFeedbackDTO dto = new CustomerFeedbackDTO();
        dto.setId(feedback.getFeedbackId());
        dto.setCustomerName(feedback.getCustomer() != null ? feedback.getCustomer().getFullname() : "Khách hàng");
        dto.setOrderId(feedback.getOrder() != null ? feedback.getOrder().getOrderId() : null);
        dto.setRating(feedback.getRating());
        dto.setComment(feedback.getComment());
        if (feedback.getFeedbackDate() != null) {
            dto.setTime(feedback.getFeedbackDate().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            dto.setDate(feedback.getFeedbackDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        }
        dto.setChecked(feedback.getStatus() == FeedbackStatus.REVIEWED || feedback.getStatus() == FeedbackStatus.RESOLVED);
        return dto;
    }
}
