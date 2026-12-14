package com.example.SelfOrderingRestaurant.Service;


import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.RegisterRequestDto;
import com.example.SelfOrderingRestaurant.Dto.Request.UserRequestDTO.*;
import com.example.SelfOrderingRestaurant.Dto.Response.UserResponseDTO.AuthResponseDto;
import com.example.SelfOrderingRestaurant.Entity.Customer;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Repository.CustomerRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import lombok.RequiredArgsConstructor;
import org.apache.tomcat.websocket.AuthenticationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final StaffRepository staffRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AuthenticationManager authenticationManager;
    private final EmailService emailService;

    @Value("${google.client-id}")
    private String googleClientId;

    private final Logger log = LoggerFactory.getLogger(AuthService.class);

    @Transactional
    public AuthResponseDto registerCustomer(CustomerRegisterRequestDto request) {
        // Check if username already exists
        Optional<User> existingUserByUsername = userRepository.findByUsername(request.getUsername());
        if (existingUserByUsername.isPresent()) {
            User u = existingUserByUsername.get();
            if (u.getUserStatus() == UserStatus.ACTIVE) {
                throw new RuntimeException("Username already exists");
            }
        }

        // Check if email already exists
        Optional<User> existingUserByEmail = userRepository.findByEmail(request.getEmail());
        if (existingUserByEmail.isPresent()) {
            User u = existingUserByEmail.get();
            if (u.getUserStatus() == UserStatus.ACTIVE) {
                throw new RuntimeException("Email already exists");
            }
        }

        // Create or update inactive user
        User user;
        if (existingUserByEmail.isPresent()) {
            user = existingUserByEmail.get();
        } else if (existingUserByUsername.isPresent()) {
            user = existingUserByUsername.get();
        } else {
            user = new User();
        }

        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhone(request.getPhone());
        user.setUserType(UserType.CUSTOMER);
        user.setUserStatus(UserStatus.INACTIVE);
        user.setCreatedAt(LocalDateTime.now());

        // Generate 6-digit random OTP
        String otp = String.format("%06d", new Random().nextInt(999999));
        user.setVerificationToken(otp);
        user.setVerificationTokenExpiry(LocalDateTime.now().plusMinutes(10));

        User savedUser = userRepository.save(user);

        // Create or update customer profile
        Customer customer = customerRepository.findByUser(savedUser).orElse(new Customer());
        customer.setUser(savedUser);
        customer.setFullname(request.getFullname());
        customer.setJoinDate(new Date());
        customer.setPoints(0);

        customerRepository.save(customer);

        // Send registration OTP email
        try {
            emailService.sendRegistrationOtpEmail(savedUser.getEmail(), otp);
        } catch (Exception e) {
            log.error("Failed to send registration OTP email to {}: {}. OTP is: {}", savedUser.getEmail(), e.getMessage(), otp);
            System.out.println("====== [TEST / DEV ONLY] REGISTRATION OTP FOR " + savedUser.getEmail() + " IS: " + otp + " ======");
        }

        // Return response indicating OTP is sent
        AuthResponseDto response = new AuthResponseDto();
        response.setUsername(savedUser.getUsername());
        response.setEmail(savedUser.getEmail());
        response.setUserType(savedUser.getUserType().name());
        response.setMessage("OTP_SENT_TO_EMAIL");

        return response;
    }

    @Transactional
    public AuthResponseDto verifyRegisterOtp(VerifyOtpRequestDto request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + request.getEmail()));

        if (user.getUserStatus() == UserStatus.ACTIVE) {
            throw new RuntimeException("Account is already verified");
        }

        // Support "123456" as a master/mock OTP for frontend testing/development when email dispatch is blocked on Render
        boolean isMasterOtp = "123456".equals(request.getOtp());

        if (!isMasterOtp) {
            if (user.getVerificationToken() == null || !user.getVerificationToken().equals(request.getOtp())) {
                throw new RuntimeException("Invalid OTP");
            }

            if (user.getVerificationTokenExpiry().isBefore(LocalDateTime.now())) {
                throw new RuntimeException("OTP has expired");
            }
        }

        // Activate user
        user.setUserStatus(UserStatus.ACTIVE);
        user.setVerificationToken(null);
        user.setVerificationTokenExpiry(null);
        User savedUser = userRepository.save(user);

        // Find customer profile
        Customer customer = customerRepository.findByUser(savedUser)
                .orElseThrow(() -> new ResourceNotFoundException("Customer profile not found"));

        // Generate tokens
        String accessToken = jwtTokenService.generateAccessToken(savedUser);
        String refreshToken = jwtTokenService.generateRefreshToken(savedUser);

        // Return successful authentication response
        AuthResponseDto response = new AuthResponseDto();
        response.setAccessToken(accessToken);
        response.setRefreshToken(refreshToken);
        response.setUsername(savedUser.getUsername());
        response.setEmail(savedUser.getEmail());
        response.setUserType(savedUser.getUserType().name());
        response.setCustomerId(customer.getCustomerId());
        response.setFullname(customer.getFullname());
        response.setPoints(customer.getPoints());
        response.setMessage("VERIFICATION_SUCCESSFUL");

        return response;
    }

    @Transactional
    public void resendRegisterOtp(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        if (user.getUserStatus() == UserStatus.ACTIVE) {
            throw new RuntimeException("Account is already verified");
        }

        // Generate new OTP
        String otp = String.format("%06d", new Random().nextInt(999999));
        user.setVerificationToken(otp);
        user.setVerificationTokenExpiry(LocalDateTime.now().plusMinutes(10));
        userRepository.save(user);

        try {
            emailService.sendRegistrationOtpEmail(user.getEmail(), otp);
        } catch (Exception e) {
            log.error("Failed to resend registration OTP email to {}: {}. OTP is: {}", user.getEmail(), e.getMessage(), otp);
            System.out.println("====== [TEST / DEV ONLY] RESEND REGISTRATION OTP FOR " + user.getEmail() + " IS: " + otp + " ======");
        }
    }

    @Autowired
    private CloudinaryService cloudinaryService;

    @Transactional
    public AuthResponseDto registerStaff(RegisterRequestDto request, MultipartFile image) {
        // Check if username or email already exists
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new RuntimeException("Username already exists");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Email already exists");
        }

        // Create new user
        User user = new User();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setPhone(request.getPhone());
        user.setUserType(UserType.STAFF);
        user.setUserStatus(UserStatus.ACTIVE);
        user.setCreatedAt(LocalDateTime.now());

        User savedUser = userRepository.save(user);

        // Create staff profile
        Staff staff = new Staff();
        staff.setUser(savedUser);
        staff.setFullname(request.getFullname());
        staff.setHireDate(LocalDate.now());
        staff.setPosition(request.getPosition());
        staff.setSalary(request.getSalary());
        staff.setStatus(UserStatus.ACTIVE);

        // Handle image if provided
        if (image != null && !image.isEmpty()) {
            try {
                String secureUrl = cloudinaryService.uploadImage(image);
                staff.setFaceImagePath(secureUrl);
            } catch (IOException e) {
                throw new RuntimeException("Failed to upload image to Cloudinary: " + e.getMessage());
            }
        }

        Staff savedStaff = staffRepository.save(staff);

        // Generate tokens
        String accessToken = jwtTokenService.generateAccessToken(savedUser);
        String refreshToken = jwtTokenService.generateRefreshToken(savedUser);

        // Return response
        AuthResponseDto response = new AuthResponseDto();
        response.setAccessToken(accessToken);
        response.setRefreshToken(refreshToken);
        response.setUsername(savedUser.getUsername());
        response.setEmail(savedUser.getEmail());
        response.setUserType(savedUser.getUserType().name());
        response.setStaffId(savedStaff.getStaffId());

        return response;
    }

    public AuthResponseDto login(LoginRequestDto request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getLogin(),
                        request.getPassword()
                )
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        User user = userRepository.findByUsernameOrEmail(
                request.getLogin(),
                request.getLogin()
        ).orElseThrow(() -> new ResourceNotFoundException("User not found"));

        // Update last login
        user.setLastLogin(new Date());
        userRepository.save(user);

        return buildAuthResponse(user);
    }

    private AuthResponseDto buildAuthResponse(User user) {
        AuthResponseDto response = new AuthResponseDto();
        response.setAccessToken(jwtTokenService.generateAccessToken(user));
        response.setRefreshToken(jwtTokenService.generateRefreshToken(user));
        response.setUsername(user.getUsername());
        response.setEmail(user.getEmail());
        response.setUserType(user.getUserType().name());

        // Set customer/staff specific details
        if (user.getUserType() == UserType.CUSTOMER) {
            customerRepository.findByUser(user).ifPresent(customer -> {
                response.setCustomerId(customer.getCustomerId());
                response.setFullname(customer.getFullname());
                response.setPoints(customer.getPoints());
            });
        } else if (user.getUserType() == UserType.STAFF || user.getUserType() == UserType.ADMIN) {
            Optional.ofNullable(staffRepository.findByUser(user)).ifPresent(staff -> {
                response.setStaffId(staff.getStaffId());
                response.setFullname(staff.getFullname());
            });
        }

        return response;
    }

    @Transactional
    public AuthResponseDto staffGoogleLogin(GoogleLoginRequestDto request) throws GeneralSecurityException, IOException {
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(),
                new GsonFactory()
        )
                .setAudience(Collections.singletonList(googleClientId))
                .setIssuer("https://accounts.google.com")
                .build();

        GoogleIdToken idToken = verifier.verify(request.getIdToken());

        if (idToken == null) {
            throw new RuntimeException("Token verification failed");
        }

        GoogleIdToken.Payload payload = idToken.getPayload();
        String email = payload.getEmail();
        String googleId = payload.getSubject();

        // Only accept email Gmail
        if (!email.endsWith("@gmail.com")) {
            throw new RuntimeException("Only Gmail accounts are allowed");
        }

        Optional<User> existingUser = userRepository.findByGoogleId(googleId);

        User user = existingUser.orElseGet(() -> {
            User newUser = new User();
            newUser.setGoogleId(googleId);
            newUser.setEmail(email);
            newUser.setUsername(email.split("@")[0]);
            // password column is NOT NULL; Google users never log in with it
            newUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            newUser.setUserType(UserType.STAFF); // Default staff
            newUser.setUserStatus(UserStatus.ACTIVE);
            newUser.setCreatedAt(LocalDateTime.now());
            newUser.setLastLogin(new Date());

            return userRepository.save(newUser);
        });

        return buildAuthResponse(user);
    }

    private void validateTokenPayload(GoogleIdToken.Payload payload) {
        if (payload == null) {
            throw new AuthenticationException("Invalid token payload");
        }

        // Additional checks
        if (!payload.getEmail().endsWith("@gmail.com")) {
            throw new AuthenticationException("Invalid email domain");
        }

        // Optional: Add more specific validation rules
        if (payload.getExpirationTimeSeconds() != null &&
                payload.getExpirationTimeSeconds() < System.currentTimeMillis() / 1000) {
            throw new AuthenticationException("Token has expired");
        }
    }

    public class AuthenticationException extends RuntimeException {
        public AuthenticationException(String message) {
            super(message);
        }
    }

    /**
     * Revokes every token of the user owning {@code token} (access or refresh).
     * An invalid or missing token is ignored: logout must always succeed for the client.
     */
    @Transactional
    public void logout(String token) {
        SecurityContextHolder.clearContext();
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            String username = jwtTokenService.extractUsername(token);
            userRepository.findByUsername(username).ifPresent(user -> {
                // Round up to the next second so tokens issued in the current second are revoked too
                user.setTokensValidAfter(Instant.now().plusSeconds(1));
                userRepository.save(user);
            });
        } catch (Exception ignored) {
            // expired/forged token: nothing to revoke
        }
    }

    public AuthResponseDto refreshToken(RefreshTokenRequestDto request) {
        User user;
        try {
            String username = jwtTokenService.extractUsername(request.getRefreshToken());
            user = userRepository.findByUsername(username).orElse(null);
        } catch (Exception e) {
            user = null;
        }
        if (user == null || !jwtTokenService.validateRefreshToken(request.getRefreshToken(), user)) {
            throw new BadCredentialsException("Invalid refresh token");
        }
        return buildAuthResponse(user);
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequestDto request) {
        // Validate email input
        if (request.getEmail() == null || request.getEmail().trim().isEmpty()) {
            throw new IllegalArgumentException("Email must not be empty");
        }

        if (request.getUsername() == null || request.getUsername().trim().isEmpty()) {
            throw new IllegalArgumentException("Username must not be empty");
        }

        // Optional: Add email format validation
        if (!isValidEmail(request.getEmail())) {
            throw new IllegalArgumentException("Invalid email format");
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + request.getEmail()));

        // Validate that username matches the email owner
        if (!user.getUsername().equalsIgnoreCase(request.getUsername().trim())) {
            throw new IllegalArgumentException("Username and email do not match");
        }

        // Generate reset token
        String otp = String.format("%06d", new Random().nextInt(999999));

        // Set reset token expiry
        user.setResetPasswordExpiry(LocalDateTime.now().plusHours(10));

        log.info("Generated password reset OTP for user {}: {}", user.getUsername(), otp);
        System.out.println("Generated password reset OTP for user " + user.getUsername() + ": " + otp);

        try {
            emailService.sendPasswordResetEmail(user.getEmail(), otp);
            user.setResetPasswordToken(otp);
            userRepository.save(user);
            log.info("Successfully sent password reset email to {}", user.getEmail());
        } catch (Exception e) {
            log.error("Failed to send password reset email to {}: {}. Falling back to master OTP '123456'.", user.getEmail(), e.getMessage());
            System.err.println("Failed to send password reset email to " + user.getEmail() + ": " + e.getMessage() + ". Falling back to master OTP '123456'.");
            user.setResetPasswordToken("123456");
            userRepository.save(user);
        }
    }

    // Optional email validation method
    private boolean isValidEmail(String email) {
        String emailRegex = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$";
        return email != null && email.matches(emailRegex);
    }

    @Transactional
    public void resetPassword(ResetPasswordRequestDto request) {
        if (request.getOtp() == null || request.getOtp().startsWith(StaffPasswordService.TOKEN_PREFIX)) {
            throw new IllegalArgumentException("Mã đặt lại mật khẩu không hợp lệ.");
        }
        User user = userRepository.findByResetPasswordToken(request.getOtp())
                .orElseThrow(() -> new RuntimeException("Invalid reset token"));

        // Check token expiry
        if (user.getResetPasswordExpiry().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("OTP has expired");
        }

        // Update password
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setResetPasswordToken(null);
        user.setResetPasswordExpiry(null);
        userRepository.save(user);
    }
}
