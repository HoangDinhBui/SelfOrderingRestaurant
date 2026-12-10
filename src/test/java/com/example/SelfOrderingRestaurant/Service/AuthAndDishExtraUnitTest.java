package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Controller.DishController;
import com.example.SelfOrderingRestaurant.Dto.Request.DishRequestDTO.DishRequestDTO;
import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.*;
import com.example.SelfOrderingRestaurant.Dto.Response.UserResponseDTO.AuthResponseDto;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthAndDishExtraUnitTest {

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void authService_coversRemainingLoginCustomerOtpRefreshLogoutAndResetBranches() {
        UserRepository userRepo = mock(UserRepository.class);
        StaffRepository staffRepo = mock(StaffRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtTokenService jwt = mock(JwtTokenService.class);
        AuthenticationManager authMgr = mock(AuthenticationManager.class);
        EmailService email = mock(EmailService.class);

        AuthService auth = new AuthService(userRepo, staffRepo, custRepo, encoder, jwt, authMgr, email);
        ReflectionTestUtils.setField(auth, "googleClientId", "test-id");

        // Customer register reuses inactive username when email is empty
        User inactiveByUser = new User();
        inactiveByUser.setUsername("hoa");
        inactiveByUser.setEmail("hoa@test.com");
        inactiveByUser.setUserStatus(UserStatus.INACTIVE);
        when(userRepo.findByUsername("hoa")).thenReturn(Optional.of(inactiveByUser));
        when(userRepo.findByEmail("hoa2@test.com")).thenReturn(Optional.empty());
        when(userRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(custRepo.findByUser(any())).thenReturn(Optional.empty());

        CustomerRegisterRequestDto reg = new CustomerRegisterRequestDto();
        reg.setUsername("hoa"); reg.setEmail("hoa2@test.com"); reg.setPassword("12345678"); reg.setFullname("Hoa");
        assertThat(auth.registerCustomer(reg).getMessage()).isEqualTo("OTP_SENT_TO_EMAIL");

        // Master OTP "123456" succeeds even when stored OTP differs
        Customer cust = new Customer(); cust.setCustomerId(7); cust.setFullname("Hoa"); cust.setPoints(20);
        when(userRepo.findByEmail("hoa2@test.com")).thenReturn(Optional.of(inactiveByUser));
        when(custRepo.findByUser(inactiveByUser)).thenReturn(Optional.of(cust));
        when(jwt.generateAccessToken(inactiveByUser)).thenReturn("a1");
        when(jwt.generateRefreshToken(inactiveByUser)).thenReturn("r1");
        VerifyOtpRequestDto vReq = new VerifyOtpRequestDto(); vReq.setEmail("hoa2@test.com"); vReq.setOtp("123456");
        AuthResponseDto verified = auth.verifyRegisterOtp(vReq);
        assertThat(verified.getPoints()).isEqualTo(20);

        // Login CUSTOMER populates customer fields & missing user throws
        inactiveByUser.setUserType(UserType.CUSTOMER);
        LoginRequestDto login = new LoginRequestDto(); login.setLogin("hoa"); login.setPassword("pw");
        when(authMgr.authenticate(any())).thenReturn(new UsernamePasswordAuthenticationToken("hoa", "pw"));
        when(userRepo.findByUsernameOrEmail("hoa", "hoa")).thenReturn(Optional.of(inactiveByUser));
        assertThat(auth.login(login).getCustomerId()).isEqualTo(7);

        when(userRepo.findByUsernameOrEmail("missing", "missing")).thenReturn(Optional.empty());
        login.setLogin("missing");
        assertThatThrownBy(() -> auth.login(login)).isInstanceOf(ResourceNotFoundException.class);

        // Refresh token exception & logout blank/invalid token
        RefreshTokenRequestDto rf = new RefreshTokenRequestDto(); rf.setRefreshToken("bad");
        when(jwt.extractUsername("bad")).thenThrow(new RuntimeException("bad jwt"));
        assertThatThrownBy(() -> auth.refreshToken(rf)).isInstanceOf(BadCredentialsException.class);
        auth.logout("   ");
        auth.logout("bad");

        // ForgotPassword email success stores real OTP; resetPassword invalid token throws
        ForgotPasswordRequestDto fp = new ForgotPasswordRequestDto();
        fp.setEmail("hoa2@test.com"); fp.setUsername("hoa");
        auth.forgotPassword(fp);
        assertThat(inactiveByUser.getResetPasswordToken()).isNotBlank().isNotEqualTo("123456");
        assertThat(LocalDateTime.now().isBefore(inactiveByUser.getResetPasswordExpiry())).isTrue();

        ResetPasswordRequestDto rp = new ResetPasswordRequestDto(); rp.setOtp("000000"); rp.setNewPassword("Abc@1234");
        when(userRepo.findByResetPasswordToken("000000")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> auth.resetPassword(rp)).hasMessage("Invalid reset token");
        assertThatThrownBy(() -> auth.resendRegisterOtp("none@test.com")).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void dishController_coversUpdateFailuresAndMigrateImages() {
        DishService dishService = mock(DishService.class);
        DishRepository dishRepo = mock(DishRepository.class);
        CloudinaryService cloud = mock(CloudinaryService.class);
        DishController controller = new DishController(dishService, dishRepo, cloud);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme("https"); req.setServerName("app.test"); req.setServerPort(443);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));

        doThrow(new RuntimeException("db error")).when(dishService).updateDish(eq(5), any(), any());
        assertThat(controller.updateDish(5, new DishRequestDTO(), null).getStatusCode().value()).isEqualTo(500);

        Dish d1 = new Dish(); d1.setName("A"); d1.setImage("https://res.cloudinary.com/demo/a.jpg");
        Dish d2 = new Dish(); d2.setName("B"); d2.setImage("http://localhost:8080/uploads/dishes/missing-abc.jpg");
        Dish d3 = new Dish(); d3.setName("C"); d3.setImage(null);
        when(dishRepo.findAll()).thenReturn(List.of(d1, d2, d3));

        assertThat(controller.migrateImages().getBody().toString()).contains("0 ảnh");
    }
}
