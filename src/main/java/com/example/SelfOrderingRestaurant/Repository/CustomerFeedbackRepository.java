package com.example.SelfOrderingRestaurant.Repository;

import com.example.SelfOrderingRestaurant.Entity.CustomerFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface CustomerFeedbackRepository extends JpaRepository<CustomerFeedback, Integer> {
    boolean existsByOrder_OrderId(Integer orderId);

    @Query("""
            SELECT cf FROM CustomerFeedback cf
            LEFT JOIN FETCH cf.customer
            LEFT JOIN FETCH cf.order
            ORDER BY cf.feedbackDate DESC, cf.feedbackId DESC
            """)
    List<CustomerFeedback> findAllWithCustomerOrderByNewest();

    default List<CustomerFeedback> findFeedbacksWithFilters(
            String search,
            Integer rating,
            LocalDateTime startDate,
            LocalDateTime endDate) {
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim().toLowerCase();
        return findAllWithCustomerOrderByNewest().stream()
                .filter(cf -> normalizedSearch == null ||
                        (cf.getCustomer() != null &&
                                cf.getCustomer().getFullname() != null &&
                                cf.getCustomer().getFullname().toLowerCase().contains(normalizedSearch)))
                .filter(cf -> rating == null || rating.equals(cf.getRating()))
                .filter(cf -> startDate == null ||
                        (cf.getFeedbackDate() != null && !cf.getFeedbackDate().isBefore(startDate)))
                .filter(cf -> endDate == null ||
                        (cf.getFeedbackDate() != null && cf.getFeedbackDate().isBefore(endDate)))
                .toList();
    }
}
