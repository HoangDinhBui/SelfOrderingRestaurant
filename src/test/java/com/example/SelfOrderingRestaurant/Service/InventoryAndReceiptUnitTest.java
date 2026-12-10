package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.InventoryRequestDTO.CreateInventoryRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.InventoryRequestDTO.UpdateInventoryRequestDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryAndReceiptUnitTest {

    @Mock private InventoryRepository inventoryRepository;
    @Mock private IngredientRepository ingredientRepository;
    @Mock private DishIngredientRepository dishIngredientRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private OrderItemRepository orderItemRepository;

    @Test
    void inventoryService_crudAndRemainingCalculations() {
        InventoryService service = new InventoryService(
                inventoryRepository, ingredientRepository, dishIngredientRepository, supplierRepository);

        Supplier sup = new Supplier(); sup.setSupplierId(1); sup.setName("Sạch Foods");
        Ingredient ing = new Ingredient(); ing.setIngredientId(10); ing.setName("Bò"); ing.setSupplier(sup);
        Inventory inv = new Inventory(); inv.setInventoryId(5); inv.setIngredient(ing);
        inv.setQuantity(20.0); inv.setUnit("kg"); inv.setLastUpdated(new Date());

        when(inventoryRepository.findAll()).thenReturn(List.of(inv));
        assertThat(service.getAllInventories()).hasSize(1);
        when(inventoryRepository.findById(5)).thenReturn(Optional.of(inv));
        assertThat(service.getInventoryById(5).getIngredientName()).isEqualTo("Bò");
        when(inventoryRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getInventoryById(99)).isInstanceOf(ResourceNotFoundException.class);

        Ingredient ingNoSup = new Ingredient(); ingNoSup.setIngredientId(11);
        when(ingredientRepository.findById(11)).thenReturn(Optional.of(ingNoSup));
        when(supplierRepository.findById(1)).thenReturn(Optional.of(sup));
        CreateInventoryRequestDTO createReq = new CreateInventoryRequestDTO();
        createReq.setIngredientId(11); createReq.setSupplierId(1);
        createReq.setQuantity(15.0); createReq.setUnit("kg");
        service.createInventory(createReq);
        verify(inventoryRepository).save(any(Inventory.class));
        assertThat(ingNoSup.getSupplier()).isEqualTo(sup);

        UpdateInventoryRequestDTO updReq = new UpdateInventoryRequestDTO();
        updReq.setQuantity(30.0); updReq.setUnit("kg");
        service.updateInventory(5, updReq);
        assertThat(inv.getQuantity()).isEqualTo(30.0);

        assertThat(service.deleteInventory(5)).isTrue();
        assertThat(service.deleteInventory(99)).isFalse();

        // Remaining calculations
        when(inventoryRepository.findByIngredientIngredientId(10)).thenReturn(Optional.of(inv));
        when(dishIngredientRepository.getTotalQuantityUsedByIngredientId(10)).thenReturn(BigDecimal.valueOf(5));
        assertThat(service.getRemainingInventoryByIngredientId(10).getRemainingQuantity()).isEqualTo(25.0);

        // Negative throws
        when(dishIngredientRepository.getTotalQuantityUsedByIngredientId(10)).thenReturn(BigDecimal.valueOf(100));
        assertThatThrownBy(() -> service.getRemainingInventoryByIngredientId(10)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> service.getAllRemainingInventories()).isInstanceOf(RuntimeException.class);

        inv.setQuantity(10.0);
        when(dishIngredientRepository.getTotalQuantityUsedByIngredientId(10)).thenReturn(null);
        assertThat(service.getAllRemainingInventories()).hasSize(1);
        assertThat(service.getAvailableInventories()).hasSize(1);
    }

    @Test
    void receiptService_generatesValidPdfAndHandlesMissingOrder() throws Exception {
        ReceiptService service = new ReceiptService(orderRepository, orderItemRepository);

        when(orderRepository.findById(999)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.generateReceiptPdf(999))
                .isInstanceOf(com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException.class);

        DinningTable table = new DinningTable(); table.setTableNumber(5);
        Customer customer = new Customer(); customer.setFullname("Nguyễn Văn A");
        Dish pho = new Dish(); pho.setName("Pho Bo"); pho.setPrice(BigDecimal.valueOf(50000));

        OrderItem item1 = new OrderItem();
        item1.setDish(pho);
        item1.setUnitPrice(BigDecimal.valueOf(50000));
        item1.setQuantity(2);
        item1.setNotes("Khong hanh");

        OrderItem item2 = new OrderItem();
        item2.setDish(pho);
        item2.setUnitPrice(null);
        item2.setQuantity(null);
        item2.setNotes(null);

        Order order = new Order();
        order.setOrderId(101);
        order.setTables(table);
        order.setCustomer(customer);
        order.setOrderDate(new Date());
        order.setTotalAmount(BigDecimal.valueOf(150000));
        order.setDiscount(BigDecimal.valueOf(10000));

        when(orderRepository.findById(101)).thenReturn(Optional.of(order));
        when(orderItemRepository.findByOrder(order)).thenReturn(List.of(item1, item2));

        byte[] pdfBytes = service.generateReceiptPdf(101);
        assertThat(pdfBytes).isNotEmpty();
        assertThat(new String(pdfBytes, 0, 4)).isEqualTo("%PDF");
    }
}
