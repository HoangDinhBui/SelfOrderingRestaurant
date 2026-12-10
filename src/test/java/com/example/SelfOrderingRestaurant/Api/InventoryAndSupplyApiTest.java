package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.*;
import com.example.SelfOrderingRestaurant.Dto.Response.InventoryResponseDTO.GetInventoryResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.InventoryResponseDTO.RemainingInventoryResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Repository.DishIngredientRepository;
import com.example.SelfOrderingRestaurant.Service.IngredientService;
import com.example.SelfOrderingRestaurant.Service.InventoryService;
import com.example.SelfOrderingRestaurant.Service.SupplierService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class InventoryAndSupplyApiTest {

    private InventoryService inventoryService;
    private IngredientService ingredientService;
    private SupplierService supplierService;
    private DishIngredientRepository dishIngredientRepository;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        inventoryService = mock(InventoryService.class);
        ingredientService = mock(IngredientService.class);
        supplierService = mock(SupplierService.class);
        dishIngredientRepository = mock(DishIngredientRepository.class);

        mvc = MockMvcBuilders.standaloneSetup(
                        new InventoryController(inventoryService),
                        new IngredientController(ingredientService),
                        new SupplierController(supplierService),
                        new DishIngredientController(dishIngredientRepository))
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void inventoryAndDishIngredientEndpoints_coverAllRoutes() throws Exception {
        RemainingInventoryResponseDTO rem = new RemainingInventoryResponseDTO(
                10, 5, "Thịt bò", "NCC A", 25.0, "kg", new Date());
        when(inventoryService.getAvailableInventories()).thenReturn(List.of(rem));
        when(inventoryService.getAllRemainingInventories()).thenReturn(List.of(rem));
        when(inventoryService.getRemainingInventoryByIngredientId(10)).thenReturn(rem);
        when(inventoryService.getAllInventories()).thenReturn(
                List.of(new GetInventoryResponseDTO(5, 10, 25.0, "kg", new Date(), "NCC A", "Thịt bò")));
        when(inventoryService.getInventoryById(5)).thenReturn(
                new GetInventoryResponseDTO(5, 10, 25.0, "kg", new Date(), "NCC A", "Thịt bò"));

        mvc.perform(get("/api/inventory/available")).andExpect(status().isOk()).andExpect(jsonPath("$[0].ingredientId").value(10));
        mvc.perform(get("/api/admin/inventory")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/inventory/5")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/inventory")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ingredientId\":10,\"quantity\":25.0,\"unit\":\"kg\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/inventory/5")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":30.0,\"unit\":\"kg\"}"))
                .andExpect(status().isOk());

        when(inventoryService.deleteInventory(5)).thenReturn(true);
        when(inventoryService.deleteInventory(99)).thenReturn(false);
        mvc.perform(delete("/api/admin/inventory/5")).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/inventory/99")).andExpect(status().isNotFound());

        mvc.perform(get("/api/admin/inventory/remaining")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/inventory/remaining/10")).andExpect(status().isOk());
        when(inventoryService.getRemainingInventoryByIngredientId(99)).thenThrow(new RuntimeException("negative"));
        mvc.perform(get("/api/admin/inventory/remaining/99")).andExpect(status().isBadRequest());

        Dish d = new Dish(); d.setDishId(1);
        Ingredient ing = new Ingredient(); ing.setIngredientId(10);
        DishIngredient di = new DishIngredient(); di.setDish(d); di.setIngredient(ing); di.setQuantity(BigDecimal.valueOf(0.5));
        when(dishIngredientRepository.findAll()).thenReturn(List.of(di));
        mvc.perform(get("/api/dish_ingredients"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].dishId").value(1))
                .andExpect(jsonPath("$[0].ingredientId").value(10));
    }

    @Test
    void ingredientAndSupplierEndpoints_coverAllCrudRoutes() throws Exception {
        Ingredient ing = new Ingredient(); ing.setIngredientId(10); ing.setName("Bánh phở");
        when(ingredientService.getAllIngredients()).thenReturn(List.of(ing));
        when(ingredientService.getIngedientById(10)).thenReturn(ing);
        when(ingredientService.deleteIngredient(10)).thenReturn(true);
        when(ingredientService.deleteIngredient(99)).thenReturn(false);

        mvc.perform(get("/api/admin/ingredient")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/ingredient/10")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/ingredient")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bánh phở\",\"supplierId\":1}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/ingredient/10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bánh phở tươi\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/ingredient/10")).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/ingredient/99")).andExpect(status().isNotFound());

        Supplier sup = new Supplier(); sup.setSupplierId(1); sup.setName("NCC Sạch");
        when(supplierService.getAllSuppliers()).thenReturn(List.of(sup));
        when(supplierService.getSupplierById(1)).thenReturn(sup);
        when(supplierService.deleteSupplier(1)).thenReturn(true);
        when(supplierService.deleteSupplier(99)).thenReturn(false);

        mvc.perform(get("/api/admin/suppliers")).andExpect(status().isOk());
        mvc.perform(get("/api/admin/suppliers/1")).andExpect(status().isOk());
        mvc.perform(post("/api/admin/suppliers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"NCC Sạch\",\"phone\":\"0901\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/suppliers/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"NCC Sạch 2\"}"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/admin/suppliers/1")).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/suppliers/99")).andExpect(status().isNotFound());
    }
}
