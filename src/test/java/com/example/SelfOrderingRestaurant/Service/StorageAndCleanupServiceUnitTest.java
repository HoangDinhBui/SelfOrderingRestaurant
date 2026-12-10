package com.example.SelfOrderingRestaurant.Service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.example.SelfOrderingRestaurant.Entity.Order;
import com.example.SelfOrderingRestaurant.Entity.Payment;
import com.example.SelfOrderingRestaurant.Enum.PaymentStatus;
import com.example.SelfOrderingRestaurant.Repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StorageAndCleanupServiceUnitTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    @Test
    void paymentCleanupJob_cancelsExpiredPendingPayments() {
        Order order = new Order();
        order.setOrderId(42);
        Payment expired = new Payment();
        expired.setOrder(order);
        expired.setTransactionId("TXN-1");
        expired.setStatus(PaymentStatus.PENDING);

        when(paymentRepository.findByStatusAndPaymentDateBefore(eq(PaymentStatus.PENDING), any()))
                .thenReturn(List.of(expired));

        PaymentCleanupJob job = new PaymentCleanupJob(paymentRepository);
        job.cleanupExpiredPendingPayments();

        assertThat(expired.getStatus()).isEqualTo(PaymentStatus.CANCELLED);
        verify(paymentRepository).save(expired);
    }

    @Test
    void cloudinaryService_uploadsMultipartAndBytes() throws Exception {
        CloudinaryService service = new CloudinaryService();
        ReflectionTestUtils.setField(service, "cloudinary", cloudinary);
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), any()))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/demo/image/upload/v1/a.jpg"));

        MockMultipartFile file = new MockMultipartFile(
                "file", "a.jpg", "image/jpeg", "img-bytes".getBytes(StandardCharsets.UTF_8));
        String url = service.uploadImage(file);
        assertThat(url).isEqualTo("https://res.cloudinary.com/demo/image/upload/v1/a.jpg");
    }

    @Test
    void fileStorageService_savesUpdatesAndDeletes(@TempDir Path tempDir) throws Exception {
        FileStorageService storage = new FileStorageService();
        ReflectionTestUtils.setField(storage, "uploadDir", tempDir.toString());

        assertThat(storage.saveFile(null, "dishes")).isNull();
        MockMultipartFile empty = new MockMultipartFile("f", "empty.png", "image/png", new byte[0]);
        assertThat(storage.saveFile(empty, "dishes")).isNull();

        MockMultipartFile valid = new MockMultipartFile("f", "pho.png", "image/png", "png".getBytes(StandardCharsets.UTF_8));
        String savedName = storage.saveFile(valid, "dishes");
        assertThat(savedName).endsWith("_pho.png");
        assertThat(Files.exists(tempDir.resolve("dishes").resolve(savedName))).isTrue();

        assertThat(storage.deleteFile(null)).isFalse();
        assertThat(storage.deleteFile("")).isFalse();
        assertThat(storage.deleteFile("dishes/" + savedName)).isTrue();
        assertThat(storage.deleteFile("dishes/" + savedName)).isFalse();

        // Update replaces old file with new file
        MockMultipartFile first = new MockMultipartFile("f", "one.png", "image/png", "1".getBytes(StandardCharsets.UTF_8));
        String firstName = storage.saveFile(first, "dishes");
        MockMultipartFile second = new MockMultipartFile("f", "two.png", "image/png", "2".getBytes(StandardCharsets.UTF_8));
        String secondName = storage.updateFile(second, "dishes/" + firstName, "dishes");
        assertThat(Files.exists(tempDir.resolve("dishes").resolve(firstName))).isFalse();
        assertThat(Files.exists(tempDir.resolve("dishes").resolve(secondName))).isTrue();

        // IOException during copy throws clear RuntimeException
        MultipartFile broken = mock(MultipartFile.class);
        when(broken.isEmpty()).thenReturn(false);
        when(broken.getOriginalFilename()).thenReturn("broken.png");
        when(broken.getInputStream()).thenThrow(new IOException("disk full"));
        assertThatThrownBy(() -> storage.saveFile(broken, "dishes"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("broken.png");
    }
}
