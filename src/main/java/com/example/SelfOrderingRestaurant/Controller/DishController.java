package com.example.SelfOrderingRestaurant.Controller;

import com.example.SelfOrderingRestaurant.Dto.Request.DishRequestDTO.DishRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.DishResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.DishResponseDTO.GetAllDishesResponseDTO;
import com.example.SelfOrderingRestaurant.Service.DishService;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PermitAll
public class DishController {

    private static final Logger logger = LoggerFactory.getLogger(DishController.class);
    private static final String DISH_IMAGE_DIR = "uploads/dishes";
    private final DishService dishService;
    private final com.example.SelfOrderingRestaurant.Repository.DishRepository dishRepository;
    private final com.example.SelfOrderingRestaurant.Service.CloudinaryService cloudinaryService;

    @PostMapping(path = "/admin/dishes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> createDish(@Valid @ModelAttribute DishRequestDTO dishDTO, Authentication authentication) {
        logger.info("Creating dish with name: {}", dishDTO.getName());
        try {
            dishService.createDish(dishDTO, authentication);
            Map<String, String> response = new HashMap<>();
            response.put("message", "Thêm món ăn thành công!");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error creating dish: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body("Error creating dish: " + e.getMessage());
        }
    }

    // Local uploads are served from /uploads on this server; build the URL from the current request
    // host instead of a hardcoded localhost:8080 (broken in every deployed environment).
    static String absoluteImageUrl(String stored) {
        if (stored == null || stored.isBlank() || stored.startsWith("http")) {
            return stored;
        }
        String base = ServletUriComponentsBuilder.fromCurrentContextPath().toUriString();
        String path = stored.startsWith("/") ? stored.substring(1) : stored;
        if (path.startsWith("uploads/")) {
            return base + "/" + path;
        }
        return base + "/uploads/" + (path.contains("/") ? path : "dishes/" + path);
    }

    @GetMapping("/dishes")
    public ResponseEntity<List<GetAllDishesResponseDTO>> getDishes() {
        logger.info("Fetching all dishes");
        List<GetAllDishesResponseDTO> dishes = dishService.getAllDishes();
        dishes.forEach(dish -> dish.setImageUrl(absoluteImageUrl(dish.getImageUrl())));
        return ResponseEntity.ok(dishes);
    }

    @GetMapping("/dishes/{dishId}")
    public ResponseEntity<?> getDishById(@PathVariable Integer dishId) {
        logger.info("Fetching dish with id: {}", dishId);
        try {
            DishResponseDTO dish = dishService.getDishById(dishId);
            dish.setImageUrl(absoluteImageUrl(dish.getImageUrl()));
            return ResponseEntity.ok(dish);
        } catch (IllegalArgumentException e) {
            logger.error("Error fetching dish: {}", e.getMessage());
            return ResponseEntity.status(404).body(e.getMessage());
        }
    }

    @PostMapping(value = "/admin/dishes/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> updateDish(
            @PathVariable Integer id,
            @ModelAttribute DishRequestDTO request,
            Authentication authentication
    ) {
        logger.info("Updating dish with id: {}", id);
        try {
            dishService.updateDish(id, request, authentication);
            Map<String, String> response = new HashMap<>();
            LocalTime currentTime = LocalTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
            LocalTime startBusinessHour = LocalTime.of(7, 0);
            LocalTime endBusinessHour = LocalTime.of(23, 0);
            String message = !currentTime.isBefore(startBusinessHour) && currentTime.isBefore(endBusinessHour)
                    ? "Trạng thái đã cập nhật. Các thông tin khác sẽ áp dụng lúc 23:00."
                    : "Cập nhật món ăn thành công!";
            response.put("message", message);
            return ResponseEntity.ok(response);
        } catch (ValidationException e) {
            logger.error("Validation error updating dish {}: {}", id, e.getMessage());
            return ResponseEntity.status(400).body("Validation error: " + e.getMessage());
        } catch (Exception e) {
            logger.error("Error updating dish with id {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(500).body("Error updating dish: " + e.getMessage());
        }
    }

    @DeleteMapping("/dishes/{dishId}")
    public ResponseEntity<String> deleteDish(@PathVariable Integer dishId) {
        logger.info("Deleting dish with id: {}", dishId);
        try {
            dishService.deleteDish(dishId);
            return ResponseEntity.ok("Xóa món ăn thành công!");
        } catch (Exception e) {
            logger.error("Error deleting dish: {}", e.getMessage());
            return ResponseEntity.status(500).body("Error deleting dish: " + e.getMessage());
        }
    }

    @GetMapping(value = "/images/{imageName:.+}", produces = {
            MediaType.IMAGE_JPEG_VALUE,
            MediaType.IMAGE_PNG_VALUE,
            MediaType.IMAGE_GIF_VALUE
    })
    public ResponseEntity<Resource> getImage(@PathVariable String imageName) {
        logger.info("Fetching image: {}", imageName);
        try {
            // Construct the absolute path to the image
            Path imagePath = Paths.get(DISH_IMAGE_DIR, imageName).normalize();
            FileSystemResource resource = new FileSystemResource(imagePath);

            // Check if the file exists and is readable
            if (!resource.exists() || !resource.isReadable()) {
                logger.warn("Image not found: {}", imageName);
                return ResponseEntity.notFound().build();
            }

            // Determine the content type based on file extension
            String contentType = Files.probeContentType(imagePath);
            if (contentType == null) {
                contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + imageName + "\"")
                    .body(resource);
        } catch (IOException e) {
            logger.error("Error reading image {}: {}", imageName, e.getMessage(), e);
            return ResponseEntity.status(500).build();
        }
    }

    @GetMapping("/admin/dishes/migrate-images")
    public ResponseEntity<?> migrateImages() {
        logger.info("Bắt đầu tự động chuyển ảnh lên Cloudinary...");
        int count = 0;
        List<com.example.SelfOrderingRestaurant.Entity.Dish> dishes = dishRepository.findAll();
        for (com.example.SelfOrderingRestaurant.Entity.Dish dish : dishes) {
            String url = dish.getImage();
            if (url != null && !url.contains("cloudinary") && (!url.startsWith("http") || url.contains("localhost"))) {
                // Extract filename whether it's a full URL or a relative path
                String filename = url;
                if (url.contains("/")) {
                    filename = url.substring(url.lastIndexOf("/") + 1);
                }
                Path imagePath = Paths.get(DISH_IMAGE_DIR, filename).normalize();
                if (imagePath.toFile().exists()) {
                    try {
                        byte[] bytes = Files.readAllBytes(imagePath);
                        String newUrl = cloudinaryService.uploadImage(bytes);
                        dish.setImage(newUrl);
                        dishRepository.save(dish);
                        count++;
                        logger.info("Migrated image for dish: {}", dish.getName());
                    } catch (Exception e) {
                        logger.error("Error migrating image for dish {}", dish.getName(), e);
                    }
                }
            }
        }
        return ResponseEntity.ok("Đã chuyển thành công " + count + " ảnh lên Cloudinary!");
    }
}