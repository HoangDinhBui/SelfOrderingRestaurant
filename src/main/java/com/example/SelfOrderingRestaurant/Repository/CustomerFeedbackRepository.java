package com.example.SelfOrderingRestaurant.Repository;

import com.example.SelfOrderingRestaurant.Entity.CustomerFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CustomerFeedbackRepository extends JpaRepository<CustomerFeedback, Integer>{
    boolean existsByOrder_OrderId(Integer orderId);

    @Query("""
            SELECT cf FROM CustomerFeedback cf
            LEFT JOIN FETCH cf.customer c
            WHERE (CAST(:search AS string) IS NULL OR LOWER(c.fullname) LIKE LOWER(CONCAT('%', :search, '%')))
            AND (CAST(:rating AS integer) IS NULL OR cf.rating = :rating)
            AND (CAST(:startDate AS timestamp) IS NULL OR cf.feedbackDate >= :startDate)
            AND (CAST(:endDate AS timestamp) IS NULL OR cf.feedbackDate < :endDate)
            ORDER BY cf.feedbackDate DESC, cf.feedbackId DESC
            """)
    List<CustomerFeedback> findFeedbacksWithFilters(
            @Param("search") String search,
            @Param("rating") Integer rating,
            @Param("startDate") java.time.LocalDateTime startDate,
            @Param("endDate") java.time.LocalDateTime endDate);
}
