package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.*;
import com.example.SelfOrderingRestaurant.Dto.Response.UserResponseDTO.AuthResponseDto;
import com.example.SelfOrderingRestaurant.Entity.Customer;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.CustomerRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceUnitTest {

    @Mock private UserRepository userRepository;
    @Mock private StaffRepository staffRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenService jwtTokenService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private EmailService emailService;
    @Mock private CloudinaryService cloudinaryService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, staffRepository, customerRepository,
                passwordEncoder, jwtTokenService, authenticationManager, emailService);
        ReflectionTestUtils.setField(authService, "googleClientId", "test-google-client-id");
        ReflectionTestUtils.setField(authService, "cloudinaryService", cloudinaryService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registerCustomer_handlesDuplicatesAndOtpEmailFallback() {
        CustomerRegisterRequestDto req = new CustomerRegisterRequestDto();
        req.setUsername("lan");
        req.setEmail("lan@test.com");
        req.setPassword("secret123");
        req.setPhone("0901234567");
        req.setFullname("Ngọc Lan");

        User active = new User();
        active.setUserStatus(UserStatus.ACTIVE);
        when(userRepository.findByUsername("lan")).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> authService.registerCustomer(req)).isInstanceOf(RuntimeException.class);

        when(userRepository.findByUsername("lan")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("lan@test.com")).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> authService.registerCustomer(req)).isInstanceOf(RuntimeException.class);

        // Reuse inactive account and tolerate email failure
        User inactive = new User();
        inactive.setUserStatus(UserStatus.INACTIVE);
        when(userRepository.findByEmail("lan@test.com")).thenReturn(Optional.of(inactive));
        when(passwordEncoder.encode("secret123")).thenReturn("hashed");
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(customerRepository.findByUser(inactive)).thenReturn(Optional.empty());
        doThrow(new RuntimeException("mail down")).when(emailService).sendRegistrationOtpEmail(anyString(), anyString());

        AuthResponseDto res = authService.registerCustomer(req);
        assertThat(res.getMessage()).isEqualTo("OTP_SENT_TO_EMAIL");
        assertThat(res.getUserType()).isEqualTo("CUSTOMER");
        verify(customerRepository).save(any(Customer.class));
    }

    @Test
    void verifyAndResendRegisterOtp_coverValidInvalidAndExpiredBranches() {
        User inactive = new User();
        inactive.setUsername("lan");
        inactive.setEmail("lan@test.com");
        inactive.setUserType(UserType.CUSTOMER);
        inactive.setUserStatus(UserStatus.INACTIVE);
        inactive.setVerificationToken("654321");
        inactive.setVerificationTokenExpiry(LocalDateTime.now().plusMinutes(5));

        Customer cust = new Customer();
        cust.setCustomerId(10);
        cust.setFullname("Lan");
        cust.setPoints(50);

        when(userRepository.findByEmail("lan@test.com")).thenReturn(Optional.of(inactive));

        // Wrong OTP
        VerifyOtpRequestDto wrong = new VerifyOtpRequestDto();
        wrong.setEmail("lan@test.com"); wrong.setOtp("000000");
        assertThatThrownBy(() -> authService.verifyRegisterOtp(wrong)).hasMessage("Invalid OTP");

        // Expired OTP
        inactive.setVerificationTokenExpiry(LocalDateTime.now().minusMinutes(1));
        VerifyOtpRequestDto expired = new VerifyOtpRequestDto();
        expired.setEmail("lan@test.com"); expired.setOtp("654321");
        assertThatThrownBy(() -> authService.verifyRegisterOtp(expired)).hasMessage("OTP has expired");

        // Valid OTP activates user and returns JWTs
        inactive.setVerificationTokenExpiry(LocalDateTime.now().plusMinutes(5));
        when(userRepository.save(any())).thenReturn(inactive);
        when(customerRepository.findByUser(inactive)).thenReturn(Optional.of(cust));
        when(jwtTokenService.generateAccessToken(inactive)).thenReturn("acc");
        when(jwtTokenService.generateRefreshToken(inactive)).thenReturn("ref");

        AuthResponseDto verified = authService.verifyRegisterOtp(expired);
        assertThat(verified.getMessage()).isEqualTo("VERIFICATION_SUCCESSFUL");
        assertThat(verified.getAccessToken()).isEqualTo("acc");

        // Already active cannot verify or resend
        inactive.setUserStatus(UserStatus.ACTIVE);
        assertThatThrownBy(() -> authService.verifyRegisterOtp(expired)).hasMessage("Account is already verified");
        assertThatThrownBy(() -> authService.resendRegisterOtp("lan@test.com")).hasMessage("Account is already verified");

        inactive.setUserStatus(UserStatus.INACTIVE);
        authService.resendRegisterOtp("lan@test.com");
        verify(emailService).sendRegistrationOtpEmail(eq("lan@test.com"), anyString());
    }

    @Test
    void registerStaff_handlesDuplicatesImageUploadAndTokens() throws Exception {
        RegisterRequestDto req = new RegisterRequestDto();
        req.setUsername("staff1");
        req.setEmail("staff1@test.com");
        req.setPassword("12345678");
        req.setFullname("Nguyễn An");
        req.setPosition("Phục vụ");
        req.setSalary(BigDecimal.valueOf(7000000));

        when(userRepository.existsByUsername("staff1")).thenReturn(true);
        assertThatThrownBy(() -> authService.registerStaff(req, null)).hasMessage("Username already exists");

        when(userRepository.existsByUsername("staff1")).thenReturn(false);
        when(userRepository.existsByEmail("staff1@test.com")).thenReturn(true);
        assertThatThrownBy(() -> authService.registerStaff(req, null)).hasMessage("Email already exists");

        when(userRepository.existsByEmail("staff1@test.com")).thenReturn(false);
        when(passwordEncoder.encode("12345678")).thenReturn("enc");
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(staffRepository.save(any())).thenAnswer(inv -> {
            Staff s = inv.getArgument(0);
            s.setStaffId(9);
            return s;
        });
        when(jwtTokenService.generateAccessToken(any())).thenReturn("acc-staff");
        when(jwtTokenService.generateRefreshToken(any())).thenReturn("ref-staff");

        MockMultipartFile photo = new MockMultipartFile("image", "face.jpg", "image/jpeg", new byte[]{1});
        when(cloudinaryService.uploadImage(photo)).thenReturn("https://cdn/face.jpg");

        AuthResponseDto res = authService.registerStaff(req, photo);
        assertThat(res.getStaffId()).isEqualTo(9);
        assertThat(res.getAccessToken()).isEqualTo("acc-staff");

        when(cloudinaryService.uploadImage(photo)).thenThrow(new IOException("upload fail"));
        assertThatThrownBy(() -> authService.registerStaff(req, photo)).hasMessageContaining("Failed to upload image");
    }

    @Test
    void loginRefreshLogoutAndPasswordReset_coverAllBranches() {
        User staffUser = new User();
        staffUser.setUsername("staff1");
        staffUser.setEmail("staff1@test.com");
        staffUser.setUserType(UserType.STAFF);

        Staff staff = new Staff(); staff.setStaffId(4); staff.setFullname("Bình");
        LoginRequestDto login = new LoginRequestDto();
        login.setLogin("staff1"); login.setPassword("pass");

        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("staff1", "pass"));
        when(userRepository.findByUsernameOrEmail("staff1", "staff1")).thenReturn(Optional.of(staffUser));
        when(staffRepository.findByUser(staffUser)).thenReturn(staff);
        when(jwtTokenService.generateAccessToken(staffUser)).thenReturn("acc");
        when(jwtTokenService.generateRefreshToken(staffUser)).thenReturn("ref");

        AuthResponseDto loginRes = authService.login(login);
        assertThat(loginRes.getStaffId()).isEqualTo(4);
        assertThat(loginRes.getFullname()).isEqualTo("Bình");

        // Refresh token success + failure
        RefreshTokenRequestDto rfReq = new RefreshTokenRequestDto();
        rfReq.setRefreshToken("ref");
        when(jwtTokenService.extractUsername("ref")).thenReturn("staff1");
        when(userRepository.findByUsername("staff1")).thenReturn(Optional.of(staffUser));
        when(jwtTokenService.validateRefreshToken("ref", staffUser)).thenReturn(true);
        assertThat(authService.refreshToken(rfReq).getAccessToken()).isEqualTo("acc");

        when(jwtTokenService.validateRefreshToken("ref", staffUser)).thenReturn(false);
        assertThatThrownBy(() -> authService.refreshToken(rfReq)).isInstanceOf(BadCredentialsException.class);

        // Logout revokes token and clears SecurityContext; blanks/forged tokens do not throw
        authService.logout(null);
        authService.logout("ref");
        assertThat(staffUser.getTokensValidAfter()).isNotNull();

        // ForgotPassword validation + email fallback
        ForgotPasswordRequestDto fp = new ForgotPasswordRequestDto();
        assertThatThrownBy(() -> authService.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);
        fp.setEmail("staff1@test.com");
        assertThatThrownBy(() -> authService.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);
        fp.setEmail("bad-email"); fp.setUsername("staff1");
        assertThatThrownBy(() -> authService.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);

        fp.setEmail("missing@test.com");
        when(userRepository.findByEmail("missing@test.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.forgotPassword(fp)).isInstanceOf(ResourceNotFoundException.class);

        fp.setEmail("staff1@test.com"); fp.setUsername("wrong-user");
        when(userRepository.findByEmail("staff1@test.com")).thenReturn(Optional.of(staffUser));
        assertThatThrownBy(() -> authService.forgotPassword(fp)).isInstanceOf(IllegalArgumentException.class);

        fp.setUsername("staff1");
        doThrow(new RuntimeException("smtp err")).when(emailService).sendPasswordResetEmail(anyString(), anyString());
        authService.forgotPassword(fp);
        assertThat(staffUser.getResetPasswordToken()).isEqualTo("123456");

        // Reset password expired + valid
        ResetPasswordRequestDto rp = new ResetPasswordRequestDto();
        rp.setOtp("123456"); rp.setNewPassword("NewPass@123");
        staffUser.setResetPasswordExpiry(LocalDateTime.now().minusMinutes(5));
        when(userRepository.findByResetPasswordToken("123456")).thenReturn(Optional.of(staffUser));
        assertThatThrownBy(() -> authService.resetPassword(rp)).hasMessage("OTP has expired");

        staffUser.setResetPasswordExpiry(LocalDateTime.now().plusHours(1));
        when(passwordEncoder.encode("NewPass@123")).thenReturn("new-hash");
        authService.resetPassword(rp);
        assertThat(staffUser.getPassword()).isEqualTo("new-hash");
        assertThat(staffUser.getResetPasswordToken()).isNull();
    }
}
