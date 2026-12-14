package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.DishRequestDTO.DishRequestDTO;
import com.example.SelfOrderingRestaurant.Entity.Category;
import com.example.SelfOrderingRestaurant.Entity.Dish;
import com.example.SelfOrderingRestaurant.Entity.PendingDishUpdate;
import com.example.SelfOrderingRestaurant.Enum.DishStatus;
import com.example.SelfOrderingRestaurant.Exception.ForbiddenException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.ValidationException;
import com.example.SelfOrderingRestaurant.Repository.CategoryRepository;
import com.example.SelfOrderingRestaurant.Repository.DishRepository;
import com.example.SelfOrderingRestaurant.Repository.PendingDishUpdateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DishServiceUnitTest {

    @Mock private DishRepository dishRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private FileStorageService fileStorageService;
    @Mock private CloudinaryService cloudinaryService;
    @Mock private PendingDishUpdateRepository pendingDishUpdateRepository;

    private Authentication adminAuth() {
        return new UsernamePasswordAuthenticationToken("admin", null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private Authentication staffAuth() {
        return new UsernamePasswordAuthenticationToken("staff", null,
                List.of(new SimpleGrantedAuthority("ROLE_STAFF")));
    }

    @Test
    void createDish_validatesRoleInputUploadAndSaves() throws Exception {
        DishService service = new DishService(dishRepository, categoryRepository,
                fileStorageService, cloudinaryService, pendingDishUpdateRepository);

        DishRequestDTO req = new DishRequestDTO();
        assertThatThrownBy(() -> service.createDish(req, null)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.createDish(req, staffAuth())).isInstanceOf(ForbiddenException.class);

        // Validation errors collected
        req.setPrice(BigDecimal.ZERO);
        req.setCategoryId(-1);
        assertThatThrownBy(() -> service.createDish(req, adminAuth())).isInstanceOf(ValidationException.class);

        // Duplicate name
        req.setName("Phở bò");
        req.setPrice(BigDecimal.valueOf(50000));
        req.setCategoryId(1);
        req.setStatus(DishStatus.AVAILABLE);
        when(dishRepository.existsByName("Phở bò")).thenReturn(true);
        assertThatThrownBy(() -> service.createDish(req, adminAuth())).isInstanceOf(ValidationException.class);

        // Upload failure wrapped in ValidationException
        when(dishRepository.existsByName("Bún chả")).thenReturn(false);
        req.setName("Bún chả");
        Category cat = new Category(); cat.setCategoryId(1); cat.setName("Món chính");
        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        MockMultipartFile img = new MockMultipartFile("image", "bun.png", "image/png", new byte[]{1, 2});
        req.setImage(img);
        when(cloudinaryService.uploadImage(img)).thenThrow(new RuntimeException("cloud error"));
        assertThatThrownBy(() -> service.createDish(req, adminAuth())).isInstanceOf(ValidationException.class);

        // Update failure/validation branches
        assertThatThrownBy(() -> service.updateDish(5, req, staffAuth())).isInstanceOf(ForbiddenException.class);
        when(dishRepository.findById(777)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateDish(777, req, adminAuth())).isInstanceOf(ResourceNotFoundException.class);
        Dish d5 = new Dish(); d5.setDishId(5); d5.setName("Phở bò"); d5.setCategory(cat);
        when(dishRepository.findById(5)).thenReturn(Optional.of(d5));
        DishRequestDTO badUpd = new DishRequestDTO();
        badUpd.setPrice(BigDecimal.ZERO); badUpd.setCategoryId(0);
        assertThatThrownBy(() -> service.updateDish(5, badUpd, adminAuth())).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.updateDish(5, req, adminAuth())).isInstanceOf(ValidationException.class);

        // Valid save
        doReturn("https://cdn/bun.png").when(cloudinaryService).uploadImage(img);
        service.createDish(req, adminAuth());
        verify(dishRepository).save(any(Dish.class));
    }

    @Test
    void updateDish_handlesBusinessHoursPendingVsOffHoursImmediate() throws Exception {
        DishService service = new DishService(dishRepository, categoryRepository,
                fileStorageService, cloudinaryService, pendingDishUpdateRepository);

        Category cat = new Category(); cat.setCategoryId(1); cat.setName("Món chính");
        Dish existing = new Dish();
        existing.setDishId(5);
        existing.setName("Phở bò");
        existing.setPrice(BigDecimal.valueOf(50000));
        existing.setCategory(cat);
        existing.setStatus(DishStatus.AVAILABLE);
        existing.setImage("old_local.png");

        DishRequestDTO req = new DishRequestDTO();
        req.setName("Phở bò đặc biệt");
        req.setPrice(BigDecimal.valueOf(65000));
        req.setCategoryId(1);
        req.setStatus(DishStatus.UNAVAILABLE);

        when(dishRepository.findById(5)).thenReturn(Optional.of(existing));
        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        when(dishRepository.existsByName("Phở bò đặc biệt")).thenReturn(false);

        // Inside 7h-23h -> queued as PendingDishUpdate
        ZoneId vn = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalTime noon = LocalTime.of(12, 0);
        LocalTime late = LocalTime.of(23, 30);
        try (MockedStatic<LocalTime> mockedTime = mockStatic(LocalTime.class, CALLS_REAL_METHODS)) {
            mockedTime.when(() -> LocalTime.now(vn)).thenReturn(noon);
            service.updateDish(5, req, adminAuth());
            verify(pendingDishUpdateRepository).save(any(PendingDishUpdate.class));
            assertThat(existing.getStatus()).isEqualTo(DishStatus.UNAVAILABLE);
            assertThat(existing.getPrice()).isEqualByComparingTo("50000");
        }

        // Outside 7h-23h -> applied immediately and deletes old local image
        MockMultipartFile newImg = new MockMultipartFile("image", "new.png", "image/png", new byte[]{9});
        req.setImage(newImg);
        when(cloudinaryService.uploadImage(newImg)).thenReturn("https://cdn/new.png");
        try (MockedStatic<LocalTime> mockedTime = mockStatic(LocalTime.class, CALLS_REAL_METHODS)) {
            mockedTime.when(() -> LocalTime.now(vn)).thenReturn(late);
            service.updateDish(5, req, adminAuth());
            verify(dishRepository).save(existing);
            verify(fileStorageService).deleteFile("old_local.png");
        }
    }

    @Test
    void crudAndApplyPendingUpdates_coverAllBranches() {
        DishService service = new DishService(dishRepository, categoryRepository,
                fileStorageService, cloudinaryService, pendingDishUpdateRepository);

        Category cat = new Category(); cat.setCategoryId(1); cat.setName("Đồ uống");
        Dish dish = new Dish();
        dish.setDishId(2); dish.setName("Trà đá"); dish.setPrice(BigDecimal.valueOf(5000));
        dish.setStatus(DishStatus.AVAILABLE); dish.setCategory(cat); dish.setImage("tra.png");

        when(dishRepository.findAll()).thenReturn(List.of(dish));
        assertThat(service.getAllDishes()).hasSize(1);

        when(dishRepository.findById(2)).thenReturn(Optional.of(dish));
        service.updateDishStatus(2, DishStatus.UNAVAILABLE);
        assertThat(dish.getStatus()).isEqualTo(DishStatus.UNAVAILABLE);

        when(pendingDishUpdateRepository.findByDishIdAndEffectiveDateTimeAfter(eq(2), any()))
                .thenReturn(Optional.of(new PendingDishUpdate()));
        assertThat(service.getDishById(2).getDishName()).isEqualTo("Trà đá");
        when(pendingDishUpdateRepository.findByDishIdAndEffectiveDateTimeAfter(eq(2), any()))
                .thenReturn(Optional.empty());
        assertThat(service.getDishById(2).getCategoryName()).isEqualTo("Đồ uống");

        when(dishRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getDishById(99)).isInstanceOf(ResourceNotFoundException.class);

        service.deleteDish(2);
        verify(fileStorageService).deleteFile("tra.png");
        verify(dishRepository).delete(dish);

        // applyPendingDishUpdates: empty -> no-op, valid -> applies & cleans old local image, missing dish/cat/bad status handled
        when(pendingDishUpdateRepository.findByEffectiveDateTimeBefore(any())).thenReturn(List.of());
        service.applyPendingDishUpdates();

        PendingDishUpdate validUpd = new PendingDishUpdate();
        validUpd.setPendingId(1); validUpd.setDishId(2); validUpd.setCategoryId(1);
        validUpd.setName("Trà tắc"); validUpd.setPrice(BigDecimal.valueOf(15000));
        validUpd.setStatus("AVAILABLE"); validUpd.setImage("tac.png");

        PendingDishUpdate badStatus = new PendingDishUpdate();
        badStatus.setPendingId(2); badStatus.setDishId(2); badStatus.setCategoryId(1);
        badStatus.setName("Trà tắc"); badStatus.setPrice(BigDecimal.valueOf(15000));
        badStatus.setStatus("INVALID_ENUM");

        PendingDishUpdate missingCat = new PendingDishUpdate();
        missingCat.setPendingId(3); missingCat.setDishId(2); missingCat.setCategoryId(999);
        missingCat.setName("Trà tắc"); missingCat.setPrice(BigDecimal.valueOf(15000));

        PendingDishUpdate missingDish = new PendingDishUpdate();
        missingDish.setPendingId(4); missingDish.setDishId(999);

        dish.setImage("old_tra.png");
        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        when(categoryRepository.findById(999)).thenReturn(Optional.empty());
        when(pendingDishUpdateRepository.findByEffectiveDateTimeBefore(any()))
                .thenReturn(List.of(badStatus, missingCat, missingDish, validUpd));

        service.applyPendingDishUpdates();
        assertThat(dish.getName()).isEqualTo("Trà tắc");
        verify(fileStorageService).deleteFile("old_tra.png");
        verify(pendingDishUpdateRepository).delete(validUpd);
        verify(pendingDishUpdateRepository).delete(missingDish);
    }
}
