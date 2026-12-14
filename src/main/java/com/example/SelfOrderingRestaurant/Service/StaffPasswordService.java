package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class StaffPasswordService {
    static final String TOKEN_PREFIX = "staff:";
    private static final int VALID_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StaffRepository staffRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public void sendCode(Integer staffId) {
        User account = loadAccount(staffId);
        if (account.getEmail() == null || account.getEmail().isBlank()) {
            throw new BadRequestException("Hãy lưu email của nhân viên trước khi gửi mã.");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiry = account.getResetPasswordExpiry();
        if (isStaffToken(account.getResetPasswordToken()) && expiry != null
                && expiry.minusMinutes(VALID_MINUTES).plusMinutes(1).isAfter(now)) {
            throw new BadRequestException("Vui lòng chờ một phút trước khi gửi mã mới.");
        }
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        emailService.sendStaffPasswordOtp(account.getEmail(), code);
        account.setResetPasswordToken(TOKEN_PREFIX + "0:" + passwordEncoder.encode(code));
        account.setResetPasswordExpiry(now.plusMinutes(VALID_MINUTES));
    }

    @Transactional
    public boolean changePassword(Integer staffId, String code, String newPassword) {
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadRequestException("Mật khẩu quá dài. Vui lòng nhập tối đa 72 byte.");
        }
        User account = loadAccount(staffId);
        String token = account.getResetPasswordToken();
        LocalDateTime expiry = account.getResetPasswordExpiry();
        if (!isStaffToken(token) || expiry == null || !expiry.isAfter(LocalDateTime.now())) {
            return false;
        }
        String[] tokenParts = token.split(":", 3);
        int attempts = Integer.parseInt(tokenParts[1]);
        if (attempts >= MAX_ATTEMPTS) {
            return false;
        }
        if (!passwordEncoder.matches(code, tokenParts[2])) {
            account.setResetPasswordToken(TOKEN_PREFIX + (attempts + 1) + ":" + tokenParts[2]);
            return false;
        }
        account.setPassword(passwordEncoder.encode(newPassword));
        account.setResetPasswordToken(null);
        account.setResetPasswordExpiry(null);
        account.setTokensValidAfter(Instant.now().plusSeconds(1));
        return true;
    }

    private static boolean isStaffToken(String token) {
        return token != null && token.startsWith(TOKEN_PREFIX);
    }

    private User loadAccount(Integer staffId) {
        var staff = staffRepository.findWithLockByStaffId(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhân viên."));
        User linkedAccount = staff.getUser();
        if (linkedAccount == null || linkedAccount.getUserType() != UserType.STAFF) {
            throw new BadRequestException("Nhân viên chưa có tài khoản đăng nhập hợp lệ.");
        }
        return linkedAccount;
    }
}
