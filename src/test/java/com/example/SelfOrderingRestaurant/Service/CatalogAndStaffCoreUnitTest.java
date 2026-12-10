package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.CategoryRequestDTO.CategoryDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.CustomerRequestDTO.CustomerRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.IngredientRequestDTO.CreateIngredienRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.IngredientRequestDTO.UpdateIngredientRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.ShiftRequestDTO.ShiftRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.SupplierRequestDTO.CreateSupplierRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.SupplierRequestDTO.UpdateSupplierRequestDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.CategoryStatus;
import com.example.SelfOrderingRestaurant.Enum.IngredientStatus;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CatalogAndStaffCoreUnitTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private IngredientRepository ingredientRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ShiftRepository shiftRepository;
    @Mock private StaffShiftRepository staffShiftRepository;

    @Test
    void customerService_crudAndNotFound() {
        CustomerService service = new CustomerService(customerRepository);
        Customer c = new Customer();
        c.setCustomerId(1);
        c.setFullname("Lan");
        c.setJoinDate(new java.util.Date());
        c.setPoints(500);

        when(customerRepository.findAll()).thenReturn(List.of(c));
        assertThat(service.getAllCustomers()).hasSize(1);

        when(customerRepository.findById(1)).thenReturn(Optional.of(c));
        assertThat(service.getCustomerById(1).getFullname()).isEqualTo("Lan");

        when(customerRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCustomerById(99)).isInstanceOf(ResourceNotFoundException.class);

        CustomerRequestDTO req = new CustomerRequestDTO();
        req.setFullname("Hoa");
        req.setJoinDate(new java.util.Date());
        req.setPoints(100);
        when(customerRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.createCustomer(req).getFullname()).isEqualTo("Hoa");
        assertThat(service.updateCustomer(1, req).getFullname()).isEqualTo("Hoa");

        when(customerRepository.existsById(1)).thenReturn(true);
        service.deleteCustomer(1);
        verify(customerRepository).deleteById(1);

        when(customerRepository.existsById(2)).thenReturn(false);
        assertThatThrownBy(() -> service.deleteCustomer(2)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void supplierService_crudAndNotFound() {
        SupplierService service = new SupplierService(supplierRepository);
        Supplier s = new Supplier();
        s.setSupplierId(3);
        s.setName("Nha cung cap A");

        when(supplierRepository.findAll()).thenReturn(List.of(s));
        assertThat(service.getAllSuppliers()).hasSize(1);

        when(supplierRepository.findById(3)).thenReturn(Optional.of(s));
        assertThat(service.getSupplierById(3).getName()).isEqualTo("Nha cung cap A");

        when(supplierRepository.findById(9)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getSupplierById(9)).isInstanceOf(ResourceNotFoundException.class);

        CreateSupplierRequestDTO createReq = new CreateSupplierRequestDTO();
        createReq.setName("NCC B");
        createReq.setAddress("HN");
        createReq.setContactPerson("Binh");
        createReq.setEmail("b@ncc.vn");
        createReq.setPhone("0901");
        service.createSupplier(createReq);
        verify(supplierRepository).save(any(Supplier.class));

        UpdateSupplierRequestDTO updReq = new UpdateSupplierRequestDTO();
        updReq.setName("NCC B2");
        updReq.setAddress("HCM");
        updReq.setPhone("0902");
        service.updateSupplier(3, updReq);
        assertThat(s.getName()).isEqualTo("NCC B2");

        when(supplierRepository.existsById(3)).thenReturn(false);
        assertThat(service.deleteSupplier(3)).isTrue();
        verify(supplierRepository).delete(s);
    }

    @Test
    void ingredientService_crudAndValidation() {
        IngredientService service = new IngredientService(ingredientRepository, supplierRepository);
        Supplier sup = new Supplier();
        sup.setSupplierId(1);
        Ingredient ing = new Ingredient();
        ing.setIngredientId(5);
        ing.setName("Thit bo");

        when(ingredientRepository.findAll()).thenReturn(List.of(ing));
        assertThat(service.getAllIngredients()).hasSize(1);

        when(ingredientRepository.findById(5)).thenReturn(Optional.of(ing));
        assertThat(service.getIngedientById(5).getName()).isEqualTo("Thit bo");
        when(ingredientRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getIngedientById(99)).isInstanceOf(ResourceNotFoundException.class);

        CreateIngredienRequestDTO create = new CreateIngredienRequestDTO();
        create.setSupplierId(1);
        create.setName("Banh pho");
        create.setCostPerUnit(BigDecimal.valueOf(25000));
        create.setUnit("kg");
        create.setStatus(IngredientStatus.AVAILABLE);
        create.setMinimumQuantity(10);

        when(supplierRepository.findById(1)).thenReturn(Optional.of(sup));
        service.createIngedient(create);
        verify(ingredientRepository).save(any(Ingredient.class));

        create.setSupplierId(999);
        when(supplierRepository.findById(999)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.createIngedient(create)).isInstanceOf(ResourceNotFoundException.class);

        UpdateIngredientRequestDTO upd = new UpdateIngredientRequestDTO();
        upd.setName("Thit bo tai");
        upd.setStatus(IngredientStatus.LOW);
        service.updateIngredient(5, upd);
        assertThat(ing.getName()).isEqualTo("Thit bo tai");

        assertThat(service.deleteIngredient(5)).isTrue();
        assertThat(service.deleteIngredient(99)).isFalse();
    }

    @Test
    void categoryService_crudAndDuplicateChecks() {
        CategoryService service = new CategoryService(categoryRepository);
        Category cat = new Category();
        cat.setCategoryId(1);
        cat.setName("Mon chinh");

        when(categoryRepository.findAll()).thenReturn(List.of(cat));
        assertThat(service.getAllCategories()).hasSize(1);

        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        assertThat(service.getCategoryById(1).getName()).isEqualTo("Mon chinh");
        when(categoryRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getCategoryById(99)).isInstanceOf(IllegalArgumentException.class);

        CategoryDTO req = new CategoryDTO();
        req.setName("");
        assertThatThrownBy(() -> service.createCategory(req)).isInstanceOf(IllegalArgumentException.class);

        req.setName("Mon chinh");
        when(categoryRepository.findByName("Mon chinh")).thenReturn(Optional.of(cat));
        assertThatThrownBy(() -> service.createCategory(req)).isInstanceOf(IllegalArgumentException.class);

        req.setName("Do uong");
        req.setStatus(CategoryStatus.ACTIVE);
        when(categoryRepository.findByName("Do uong")).thenReturn(Optional.empty());
        service.createCategory(req);
        verify(categoryRepository).save(any(Category.class));

        Category other = new Category();
        other.setCategoryId(2);
        when(categoryRepository.findByName("Mon chinh")).thenReturn(Optional.of(cat));
        when(categoryRepository.findById(2)).thenReturn(Optional.of(other));
        CategoryDTO conflict = new CategoryDTO();
        conflict.setName("Mon chinh");
        assertThatThrownBy(() -> service.updateCategory(2, conflict)).isInstanceOf(IllegalArgumentException.class);

        req.setName("Mon khai vi");
        when(categoryRepository.findByName("Mon khai vi")).thenReturn(Optional.empty());
        service.updateCategory(1, req);
        assertThat(cat.getName()).isEqualTo("Mon khai vi");

        assertThat(service.deleteCategory(1)).isTrue();
        assertThat(service.deleteCategory(99)).isFalse();

        when(categoryRepository.findAll()).thenThrow(new RuntimeException("db down"));
        assertThatThrownBy(service::getAllCategories).isInstanceOf(RuntimeException.class);
        when(categoryRepository.findById(1)).thenThrow(new RuntimeException("db down"));
        assertThatThrownBy(() -> service.getCategoryById(1)).isInstanceOf(RuntimeException.class);
        when(categoryRepository.findByName("X")).thenThrow(new RuntimeException("db down"));
        req.setName("X");
        assertThatThrownBy(() -> service.createCategory(req)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> service.updateCategory(1, req)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void shiftService_validatesCreatesUpdatesAndProtectsAssignedShifts() {
        ShiftService service = new ShiftService(shiftRepository, staffShiftRepository);
        Shift s = new Shift();
        s.setShiftId(1);
        s.setName("Ca sang");
        s.setStartTime(LocalTime.of(7, 0));
        s.setEndTime(LocalTime.of(12, 0));

        when(shiftRepository.findAll()).thenReturn(List.of(s));
        assertThat(service.getAllShifts()).hasSize(1);
        when(shiftRepository.findById(1)).thenReturn(Optional.of(s));
        assertThat(service.getShiftById(1).getName()).isEqualTo("Ca sang");
        when(shiftRepository.findById(99)).thenReturn(Optional.empty());
        assertThat(service.getShiftById(99)).isNull();

        ShiftRequestDTO bad = new ShiftRequestDTO();
        bad.setName(" ");
        assertThatThrownBy(() -> service.createShift(bad)).isInstanceOf(BadRequestException.class);

        bad.setName("Ca gay");
        assertThatThrownBy(() -> service.createShift(bad)).isInstanceOf(BadRequestException.class);

        bad.setStartTime(LocalTime.of(8, 0));
        bad.setEndTime(LocalTime.of(8, 0));
        assertThatThrownBy(() -> service.createShift(bad)).isInstanceOf(BadRequestException.class);

        ShiftRequestDTO ok = new ShiftRequestDTO();
        ok.setName("Ca chieu");
        ok.setStartTime(LocalTime.of(12, 0));
        ok.setEndTime(LocalTime.of(17, 0));
        when(shiftRepository.save(any())).thenAnswer(inv -> {
            Shift saved = inv.getArgument(0);
            saved.setShiftId(2);
            return saved;
        });
        assertThat(service.createShift(ok).getShiftId()).isEqualTo(2);
        assertThat(service.updateShift(1, ok).getName()).isEqualTo("Ca chieu");
        assertThat(service.updateShift(99, ok)).isNull();

        when(shiftRepository.existsById(99)).thenReturn(false);
        assertThatThrownBy(() -> service.deleteShift(99)).isInstanceOf(ResourceNotFoundException.class);

        when(shiftRepository.existsById(1)).thenReturn(true);
        when(shiftRepository.getReferenceById(1)).thenReturn(s);
        when(staffShiftRepository.existsByShift(s)).thenReturn(true);
        assertThatThrownBy(() -> service.deleteShift(1)).isInstanceOf(BadRequestException.class);

        when(staffShiftRepository.existsByShift(s)).thenReturn(false);
        service.deleteShift(1);
        verify(shiftRepository).deleteById(1);
    }
}
