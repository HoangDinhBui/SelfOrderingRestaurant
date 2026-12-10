package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.RevenueRequestDTO.RevenueExportDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.RevenueResponseDTO.MonthlyRevenueDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.RevenueResponseDTO.OverviewRevenueDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.RevenueResponseDTO.YearlyRevenueDTO;
import com.example.SelfOrderingRestaurant.Entity.Category;
import com.example.SelfOrderingRestaurant.Entity.Dish;
import com.example.SelfOrderingRestaurant.Entity.Order;
import com.example.SelfOrderingRestaurant.Entity.OrderItem;
import com.example.SelfOrderingRestaurant.Entity.Revenue;
import com.example.SelfOrderingRestaurant.Repository.OrderItemRepository;
import com.example.SelfOrderingRestaurant.Repository.RevenueRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RevenueServiceTest {

    // 2026-10-19 23:30 in Vietnam is still 16:30 UTC: the revenue day must be the Vietnam one
    private static final Clock VN_CLOCK = Clock.fixed(Instant.parse("2026-10-19T16:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final Clock VN_NEXT_DAY = Clock.fixed(Instant.parse("2026-10-19T17:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));

    private RevenueRepository revenueRepository;
    private OrderItemRepository orderItemRepository;
    private Order order;

    @BeforeEach
    void setUp() {
        revenueRepository = mock(RevenueRepository.class);
        orderItemRepository = mock(OrderItemRepository.class);
        order = new Order();
        order.setOrderId(1);
        order.setDiscount(BigDecimal.valueOf(5000));
        when(orderItemRepository.findByOrderOrderId(1)).thenReturn(List.of(
                item("Món chính", 50000, 2),
                item("Đồ uống", 25000, 1)));
    }

    @Test
    void firstPaidOrderOfTheDayCreatesRow() {
        when(revenueRepository.findByDate(any())).thenReturn(Optional.empty());

        new RevenueService(revenueRepository, orderItemRepository, VN_CLOCK)
                .recordPaidOrder(order, BigDecimal.valueOf(120000));

        Revenue saved = captureSaved();
        assertEquals(LocalDate.of(2026, 10, 19), saved.getDate());
        assertEquals(0, BigDecimal.valueOf(120000).compareTo(saved.getTotalRevenue()));
        assertEquals(1, saved.getTotalOrders());
        assertEquals(0, BigDecimal.valueOf(100000).compareTo(saved.getFoodRevenue()));
        assertEquals(0, BigDecimal.valueOf(25000).compareTo(saved.getDrinkRevenue()));
        assertEquals(0, BigDecimal.valueOf(5000).compareTo(saved.getTotalDiscount()));
    }

    @Test
    void laterOrderAccumulatesIntoSameRow() {
        Revenue existing = new Revenue();
        existing.setDate(LocalDate.of(2026, 10, 19));
        existing.setTotalRevenue(BigDecimal.valueOf(80000));
        existing.setTotalOrders(2);
        existing.setTotalCustomers(2);
        when(revenueRepository.findByDate(LocalDate.of(2026, 10, 19))).thenReturn(Optional.of(existing));

        new RevenueService(revenueRepository, orderItemRepository, VN_CLOCK)
                .recordPaidOrder(order, BigDecimal.valueOf(120000));

        Revenue saved = captureSaved();
        assertSame(existing, saved);
        assertEquals(0, BigDecimal.valueOf(200000).compareTo(saved.getTotalRevenue()));
        assertEquals(3, saved.getTotalOrders());
    }

    @Test
    void usesVietnamDateAfterUtcMidnightGap() {
        when(revenueRepository.findByDate(any())).thenReturn(Optional.empty());

        new RevenueService(revenueRepository, orderItemRepository, VN_NEXT_DAY)
                .recordPaidOrder(order, BigDecimal.TEN);

        assertEquals(LocalDate.of(2026, 10, 20), captureSaved().getDate());
    }

    @Test
    void queriesAndExportsPdfAndExcelReportsCleanly() {
        Revenue r = new Revenue();
        r.setRevenueId(1L);
        r.setDate(LocalDate.of(2026, 10, 19));
        r.setTotalRevenue(BigDecimal.valueOf(500000));
        r.setTotalOrders(4);
        r.setTotalCustomers(4);
        r.setFoodRevenue(BigDecimal.valueOf(400000));
        r.setDrinkRevenue(BigDecimal.valueOf(100000));
        r.setOtherRevenue(BigDecimal.ZERO);
        r.setTotalDiscount(BigDecimal.valueOf(10000));
        r.setNetRevenue(BigDecimal.valueOf(490000));
        r.setAverageOrderValue(BigDecimal.valueOf(125000));
        r.setNotes("OK");

        RevenueService service = new RevenueService(revenueRepository, orderItemRepository, VN_CLOCK);

        when(revenueRepository.findAll()).thenReturn(List.of(r));
        assertEquals(1, service.getAllRevenues().size());

        when(revenueRepository.findByDateBetweenOrderByDateDesc(any(), any())).thenReturn(List.of(r));
        OverviewRevenueDTO overview = service.getRevenueOverview();
        assertEquals(0, BigDecimal.valueOf(500000).compareTo(overview.getTotalRevenue()));
        assertEquals(12, overview.getMonthlyRevenue().size());
        assertEquals(30, overview.getDailyRevenue().size());

        assertEquals(1, service.getDailyRevenue(null, null).size());

        when(revenueRepository.findByYearAndMonth(2026, 10)).thenReturn(List.of(r));
        MonthlyRevenueDTO monthly = service.getMonthlyRevenue(2026, 10);
        assertEquals(0, BigDecimal.valueOf(490000).compareTo(monthly.getNetRevenue()));

        when(revenueRepository.findByYearAndMonth(2026, 1)).thenReturn(List.of());
        assertEquals(0, service.getMonthlyRevenue(2026, 1).getTotalOrders());

        when(revenueRepository.findByYear(2026)).thenReturn(List.of(r));
        YearlyRevenueDTO yearly = service.getYearlyRevenue(2026);
        assertEquals(12, yearly.getMonthlyRevenues().size());

        when(revenueRepository.findByYear(2025)).thenReturn(List.of());
        assertEquals(0, service.getYearlyRevenue(2025).getTotalOrders());

        // PDF & Excel exports
        RevenueExportDTO pdfDto = new RevenueExportDTO();
        pdfDto.setReportType("monthly");
        pdfDto.setExportFormat("pdf");
        byte[] pdf = service.exportRevenueReport(pdfDto);
        assertTrue(pdf.length > 0);
        assertEquals("%PDF", new String(pdf, 0, 4));

        RevenueExportDTO xlsxDto = new RevenueExportDTO();
        xlsxDto.setReportType("yearly");
        xlsxDto.setExportFormat("excel");
        xlsxDto.setRevenueIds(List.of(1L));
        when(revenueRepository.findAllById(List.of(1L))).thenReturn(List.of(r));
        byte[] xlsx = service.exportRevenueReport(xlsxDto);
        assertTrue(xlsx.length > 0);
        assertEquals("PK", new String(xlsx, 0, 2));

        RevenueExportDTO badFormat = new RevenueExportDTO();
        badFormat.setReportType("daily");
        badFormat.setExportFormat("csv");
        assertThrows(IllegalArgumentException.class, () -> service.exportRevenueReport(badFormat));
    }

    private Revenue captureSaved() {
        ArgumentCaptor<Revenue> captor = ArgumentCaptor.forClass(Revenue.class);
        verify(revenueRepository).save(captor.capture());
        return captor.getValue();
    }

    private static OrderItem item(String categoryName, long price, int qty) {
        Category category = new Category();
        category.setName(categoryName);
        Dish dish = new Dish();
        dish.setCategory(category);
        OrderItem item = new OrderItem();
        item.setDish(dish);
        item.setUnitPrice(BigDecimal.valueOf(price));
        item.setQuantity(qty);
        return item;
    }
}
