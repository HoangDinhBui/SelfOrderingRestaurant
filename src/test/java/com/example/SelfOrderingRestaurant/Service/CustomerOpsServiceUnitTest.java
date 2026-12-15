package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.ChatMessageDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.ChatbotRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.CustomerRequestDTO.CreateFeedbackRequest;
import com.example.SelfOrderingRestaurant.Dto.Request.OrderRequestDTO.OrderItemDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.CreateUserRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.UpdateUserRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.ChatbotResponseDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.OrderResponseDTO.OrderCartResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.DishStatus;
import com.example.SelfOrderingRestaurant.Enum.FeedbackStatus;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@ExtendWith(MockitoExtension.class)
class CustomerOpsServiceUnitTest {

    @Mock private CustomerFeedbackRepository feedbackRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private OrderRepository orderRepository;
    @Mock private DishRepository dishRepository;
    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void customerFeedbackService_createsFiltersMarksReadAndDeletes() {
        CustomerFeedbackService service = new CustomerFeedbackService();
        ReflectionTestUtils.setField(service, "feedbackRepository", feedbackRepository);
        ReflectionTestUtils.setField(service, "customerRepository", customerRepository);
        ReflectionTestUtils.setField(service, "orderRepository", orderRepository);

        Customer cust = new Customer();
        cust.setCustomerId(10);
        cust.setFullname("Khách A");
        Order order = new Order();
        order.setOrderId(20);
        order.setCustomer(cust);

        CreateFeedbackRequest req = new CreateFeedbackRequest();
        req.setOrderId(20);
        req.setRating(5);
        req.setFeedback("Rất ngon");
        req.setSelectedTags(List.of("Nhanh", "Sạch sẽ"));

        when(orderRepository.findById(20)).thenReturn(Optional.of(order));
        when(feedbackRepository.existsByOrder_OrderId(20)).thenReturn(false);
        when(feedbackRepository.save(any())).thenAnswer(inv -> {
            CustomerFeedback fb = inv.getArgument(0);
            fb.setFeedbackId(1);
            fb.setFeedbackDate(LocalDateTime.of(2026, 12, 10, 12, 0));
            return fb;
        });

        var created = service.createFeedback(req);
        assertThat(created.getCustomerName()).isEqualTo("Khách A");
        assertThat(created.getComment()).contains("Tags: Nhanh, Sạch sẽ");

        // Duplicate feedback on order rejected
        when(feedbackRepository.existsByOrder_OrderId(20)).thenReturn(true);
        assertThatThrownBy(() -> service.createFeedback(req)).isInstanceOf(BadRequestException.class);

        // Missing both customerId and order.customer rejected
        CreateFeedbackRequest missingCust = new CreateFeedbackRequest();
        assertThatThrownBy(() -> service.createFeedback(missingCust)).isInstanceOf(BadRequestException.class);

        // Explicit customerId path
        CreateFeedbackRequest explicitCust = new CreateFeedbackRequest();
        explicitCust.setCustomerId(10);
        explicitCust.setRating(4);
        when(customerRepository.findById(10)).thenReturn(Optional.of(cust));
        assertThat(service.createFeedback(explicitCust).getRating()).isEqualTo(4);

        // Mark as read & delete
        CustomerFeedback stored = new CustomerFeedback();
        stored.setFeedbackId(1);
        stored.setCustomer(cust);
        stored.setFeedbackDate(LocalDateTime.of(2026, 12, 10, 12, 0));
        when(feedbackRepository.findById(1)).thenReturn(Optional.of(stored));
        assertThat(service.markAsRead(1).getChecked()).isTrue();
        assertThat(stored.getStatus()).isEqualTo(FeedbackStatus.REVIEWED);

        service.deleteFeedback(1);
        verify(feedbackRepository).deleteById(1);

        // Filter parsing (valid date, invalid date, "All")
        when(feedbackRepository.findFeedbacksWithFilters(any(), any(), any(), any())).thenReturn(List.of(stored));
        assertThat(service.getAllFeedbacks("ngon", "5", "10/12/2026")).hasSize(1);
        assertThat(service.getAllFeedbacks(null, "All", "bad-date")).hasSize(1);
    }

    @Test
    void customerFeedbackRepository_filtersNullAndPopulatedCriteriaSafely() {
        Customer custA = new Customer();
        custA.setFullname("Nguyễn Văn An");
        Customer custB = new Customer();
        custB.setFullname("Trần Thị Bình");

        CustomerFeedback fb1 = new CustomerFeedback();
        fb1.setFeedbackId(1);
        fb1.setCustomer(custA);
        fb1.setRating(5);
        fb1.setFeedbackDate(LocalDateTime.of(2026, 12, 15, 10, 0));

        CustomerFeedback fb2 = new CustomerFeedback();
        fb2.setFeedbackId(2);
        fb2.setCustomer(custB);
        fb2.setRating(3);
        fb2.setFeedbackDate(LocalDateTime.of(2026, 12, 14, 18, 0));

        when(feedbackRepository.findAllWithCustomerOrderByNewest()).thenReturn(List.of(fb1, fb2));
        when(feedbackRepository.findFeedbacksWithFilters(any(), any(), any(), any())).thenCallRealMethod();

        assertThat(feedbackRepository.findFeedbacksWithFilters(null, null, null, null)).containsExactly(fb1, fb2);
        assertThat(feedbackRepository.findFeedbacksWithFilters("an", 5,
                LocalDateTime.of(2026, 12, 15, 0, 0), LocalDateTime.of(2026, 12, 16, 0, 0)))
                .containsExactly(fb1);
        assertThat(feedbackRepository.findFeedbacksWithFilters("bình", 3, null, null)).containsExactly(fb2);
    }

    @Test
    void orderCartService_addsMergesUpdatesAndClearsCart() {
        OrderCartService cart = new OrderCartService(dishRepository);
        Dish pho = new Dish();
        pho.setDishId(1);
        pho.setName("Phở bò");
        pho.setPrice(BigDecimal.valueOf(50000));
        pho.setImage("pho.jpg");

        when(dishRepository.findById(1)).thenReturn(Optional.of(pho));

        OrderItemDTO first = new OrderItemDTO();
        first.setDishId(1);
        first.setQuantity(1);
        first.setNotes("Ít hành");
        OrderCartResponseDTO res1 = cart.addItem(first);
        assertThat(res1.getTotalAmount()).isEqualByComparingTo("50000");

        OrderItemDTO second = new OrderItemDTO();
        second.setDishId(1);
        second.setQuantity(2);
        second.setNotes("Thêm quẩy");
        OrderCartResponseDTO res2 = cart.addItem(second);
        assertThat(res2.getTotalAmount()).isEqualByComparingTo("150000");
        assertThat(cart.getCartItemsAsOrderItems()).hasSize(1);

        cart.updateItemNotes(1, "Không tiêu");
        assertThat(cart.updateItemQuantity(1, 2).getTotalAmount()).isEqualByComparingTo("100000");
        assertThat(cart.updateItemQuantity(1, 0).getItems()).isEmpty();

        assertThatThrownBy(() -> cart.updateItemQuantity(99, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cart.updateItemNotes(99, "x")).isInstanceOf(IllegalArgumentException.class);

        cart.addItem(first);
        cart.clearCart();
        assertThat(cart.getCart().getItems()).isEmpty();
    }

    @Test
    void userService_crudValidationAndSoftDelete() {
        UserService service = new UserService(userRepository, passwordEncoder);
        User user = new User();
        user.setUserId(1);
        user.setUsername("u1");
        user.setEmail("u1@test.com");
        user.setUserType(UserType.STAFF);
        user.setUserStatus(UserStatus.ACTIVE);

        when(userRepository.findAll()).thenReturn(List.of(user));
        assertThat(service.getAllUsers()).hasSize(1);
        when(userRepository.findById(1)).thenReturn(Optional.of(user));
        assertThat(service.getUserById(1).getUsername()).isEqualTo("u1");
        when(userRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getUserById(99)).isInstanceOf(ResourceNotFoundException.class);

        CreateUserRequestDTO create = new CreateUserRequestDTO();
        create.setUsername("dup");
        when(userRepository.existsByUsername("dup")).thenReturn(true);
        assertThatThrownBy(() -> service.createUser(create)).isInstanceOf(IllegalArgumentException.class);

        create.setUsername("newu");
        create.setEmail("dup@test.com");
        when(userRepository.existsByEmail("dup@test.com")).thenReturn(true);
        assertThatThrownBy(() -> service.createUser(create)).isInstanceOf(IllegalArgumentException.class);

        create.setEmail("newu@test.com");
        create.setPassword("secret");
        create.setUserType(UserType.ADMIN);
        when(passwordEncoder.encode("secret")).thenReturn("encoded");
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertThat(service.createUser(create).getUserStatus()).isEqualTo(UserStatus.ACTIVE);

        UpdateUserRequestDTO upd = new UpdateUserRequestDTO();
        upd.setEmail("other@test.com");
        when(userRepository.existsByEmail("other@test.com")).thenReturn(true);
        assertThatThrownBy(() -> service.updateUser(1, upd)).isInstanceOf(IllegalArgumentException.class);

        upd.setEmail("valid@test.com");
        upd.setPhone("0999");
        upd.setUserType(UserType.ADMIN);
        upd.setUserStatus(UserStatus.INACTIVE);
        assertThat(service.updateUser(1, upd).getEmail()).isEqualTo("valid@test.com");

        service.deleteUser(1);
        assertThat(user.getUserStatus()).isEqualTo(UserStatus.INACTIVE);
    }

    @Test
    void chatbotService_handlesMissingKeySuccessAndApiErrors() {
        Dish d = new Dish();
        d.setName("Phở bò");
        d.setPrice(BigDecimal.valueOf(50000));
        d.setStatus(DishStatus.AVAILABLE);
        d.setDescription("Nóng hổi");
        when(dishRepository.findAll()).thenReturn(List.of(d));

        ChatbotService service = new ChatbotService(dishRepository);
        ReflectionTestUtils.setField(service, "model", "gemini-2.5-flash");
        ReflectionTestUtils.setField(service, "apiKey", "");

        ChatbotRequestDTO req = new ChatbotRequestDTO();
        req.setMessage("Quán có món gì?");
        req.setHistory(List.of(new ChatMessageDTO(true, "Xin chào"), new ChatMessageDTO(false, "Em chào anh/chị")));

        ChatbotResponseDTO noKey = service.askChatbot(req);
        assertThat(noKey.getReply()).contains("trợ lý ảo hiện chưa được bật");

        ReflectionTestUtils.setField(service, "apiKey", "test-gemini-key");
        RestTemplate rt = (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.createServer(rt);

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-gemini-key"))
                .andRespond(withSuccess(
                        "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Quán có Phở bò 50000đ ạ.\"}]}}]}",
                        MediaType.APPLICATION_JSON));
        assertThat(service.askChatbot(req).getReply()).isEqualTo("Quán có Phở bò 50000đ ạ.");
        server.verify();

        server.reset();
        server.expect(anything()).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThat(service.askChatbot(req).getReply()).contains("vấn đề xử lý ngôn ngữ");

        server.reset();
        server.expect(anything()).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThat(service.askChatbot(req).getReply()).contains("hệ thống đang bận");
    }
}
