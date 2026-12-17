package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.CategoryController;
import com.example.SelfOrderingRestaurant.Controller.DishController;
import com.example.SelfOrderingRestaurant.Dto.Response.CategoryResponseDTO.CategoryResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.DishResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.GetAllDishesResponseDTO;
import com.example.SelfOrderingRestaurant.Enum.DishStatus;
import com.example.SelfOrderingRestaurant.Exception.ForbiddenException;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Repository.DishRepository;
import com.example.SelfOrderingRestaurant.Service.CategoryService;
import com.example.SelfOrderingRestaurant.Service.CloudinaryService;
import com.example.SelfOrderingRestaurant.Service.DishService;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DishAndCategoryApiTest {

    private DishService dishService;
    private CategoryService categoryService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        dishService = mock(DishService.class);
        categoryService = mock(CategoryService.class);
        DishController dishController = new DishController(
                dishService, mock(DishRepository.class), mock(CloudinaryService.class));
        CategoryController categoryController = new CategoryController(categoryService);

        mvc = MockMvcBuilders.standaloneSetup(dishController, categoryController)
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void dishEndpoints_coverCrudImagesAndValidation() throws Exception {
        GetAllDishesResponseDTO item = new GetAllDishesResponseDTO(
                1, "Phở bò", BigDecimal.valueOf(50000), DishStatus.AVAILABLE, "pho.jpg", "Ngon", "Món chính");
        when(dishService.getAllDishes()).thenReturn(List.of(item));

        mvc.perform(get("/api/dishes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].imageUrl").value("http://localhost/uploads/dishes/pho.jpg"));

        DishResponseDTO detail = new DishResponseDTO();
        detail.setDishId(1); detail.setDishName("Phở bò"); detail.setImageUrl("https://cdn/pho.jpg");
        when(dishService.getDishById(1)).thenReturn(detail);
        mvc.perform(get("/api/dishes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://cdn/pho.jpg"));

        when(dishService.getDishById(99)).thenThrow(new IllegalArgumentException("Not found"));
        mvc.perform(get("/api/dishes/99")).andExpect(status().isNotFound());

        mvc.perform(multipart("/api/admin/dishes")
                        .file(new MockMultipartFile("image", "p.jpg", "image/jpeg", new byte[]{1}))
                        .param("name", "Bún chả").param("price", "45000").param("categoryId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Thêm món ăn thành công!"));

        doThrow(new ForbiddenException("Forbidden")).when(dishService).createDish(any(), any());
        mvc.perform(multipart("/api/admin/dishes").param("name", "X"))
                .andExpect(status().isInternalServerError());

        mvc.perform(multipart("/api/admin/dishes/1").param("name", "Phở đặc biệt"))
                .andExpect(status().isOk());

        doThrow(new ValidationException("Invalid price")).when(dishService).updateDish(eq(1), any(), any());
        mvc.perform(multipart("/api/admin/dishes/1").param("name", "X"))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/dishes/1"))
                .andExpect(status().isOk());
        verify(dishService).deleteDish(1);

        doThrow(new RuntimeException("fail")).when(dishService).deleteDish(99);
        mvc.perform(delete("/api/dishes/99")).andExpect(status().isInternalServerError());

        mvc.perform(get("/api/images/non_existent_image.jpg")).andExpect(status().isNotFound());
    }

    @Test
    void categoryEndpoints_coverCrudAndErrorStatusMapping() throws Exception {
        when(categoryService.getAllCategories()).thenReturn(List.of(new CategoryResponseDTO(1, "Món chính")));
        mvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Món chính"));

        when(categoryService.getCategoryById(1)).thenReturn(new CategoryResponseDTO(1, "Món chính"));
        mvc.perform(get("/api/categories/1")).andExpect(status().isOk());

        when(categoryService.getCategoryById(99)).thenThrow(new IllegalArgumentException("missing"));
        mvc.perform(get("/api/categories/99")).andExpect(status().isNotFound());

        mvc.perform(post("/api/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Đồ uống\",\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string("Create category successfully"));

        doThrow(new IllegalArgumentException("Duplicate")).when(categoryService).createCategory(any());
        mvc.perform(post("/api/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Món chính\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/admin/categories/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Tráng miệng\"}"))
                .andExpect(status().isOk());

        when(categoryService.deleteCategory(1)).thenReturn(false);
        // when(categoryService.deleteCategory(99)).thenReturn(false);
        mvc.perform(delete("/api/admin/categories/1")).andExpect(status().isOk());
        mvc.perform(delete("/api/admin/categories/99")).andExpect(status().isNotFound());
    }
}
