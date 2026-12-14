package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StaffPasswordServiceTest {
    private static final String NEW_PASSWORD = "staff-test-password";
    private final StaffRepository repository = mock(StaffRepository.class);
    private final EmailService email = mock(EmailService.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final StaffPasswordService service = new StaffPasswordService(repository, email, encoder);
    private final User account = new User();

    @BeforeEach
    void setup() {
        account.setEmail("staff@example.test");
        account.setUserType(UserType.STAFF);
        Staff staff = new Staff();
        staff.setUser(account);
        when(repository.findWithLockByStaffId(7)).thenReturn(Optional.of(staff));
        Staff other = new Staff();
        User otherAccount = new User();
        otherAccount.setUserType(UserType.STAFF);
        other.setUser(otherAccount);
        when(repository.findWithLockByStaffId(8)).thenReturn(Optional.of(other));
    }

    @Test
    void otpIsBoundToStaffAccountAndCannotBeReused() {
        String code = requestCode();
        assertThat(account.getResetPasswordToken()).startsWith("staff:0:");
        assertThatThrownBy(() -> service.sendCode(7)).isInstanceOf(BadRequestException.class);
        assertThat(service.changePassword(8, code, NEW_PASSWORD)).isFalse();
        assertThat(service.changePassword(7, code, NEW_PASSWORD)).isTrue();
        assertThat(encoder.matches(NEW_PASSWORD, account.getPassword())).isTrue();
        assertThat(account.getTokensValidAfter()).isNotNull();
        assertThat(service.changePassword(7, code, "another-password")).isFalse();
    }

    @Test
    void otpExpiresAndStopsAcceptingGuessesAfterFiveTries() {
        String code = requestCode();
        String wrong = "000000".equals(code) ? "000001" : "000000";
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(service.changePassword(7, wrong, NEW_PASSWORD)).isFalse();
        }
        assertThat(account.getResetPasswordToken()).startsWith("staff:5:");
        assertThat(service.changePassword(7, code, NEW_PASSWORD)).isFalse();

        account.setResetPasswordToken("staff:0:" + encoder.encode(code));
        account.setResetPasswordExpiry(LocalDateTime.now().minusSeconds(1));
        assertThat(service.changePassword(7, code, NEW_PASSWORD)).isFalse();
        assertThat(account.getPassword()).isNull();
    }

    private String requestCode() {
        service.sendCode(7);
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(email).sendStaffPasswordOtp(eq("staff@example.test"), code.capture());
        assertThat(code.getValue()).matches("[0-9]{6}");
        return code.getValue();
    }
}
