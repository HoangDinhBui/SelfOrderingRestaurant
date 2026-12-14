package com.example.SelfOrderingRestaurant.Controller;

import com.example.SelfOrderingRestaurant.Entity.Attendance;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Repository.AttendanceRepository;
import com.example.SelfOrderingRestaurant.Service.StaffPasswordService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/admin/staff")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class StaffAccountController {
    private final AttendanceRepository attendanceRepository;
    private final StaffPasswordService staffPasswordService;

    @GetMapping("/{id}/attendance")
    public List<AttendanceEntry> attendance(@PathVariable Integer id) {
        return attendanceRepository.findByStaffIdOrderByCheckInTimeDesc(id).stream()
                .map(AttendanceEntry::from)
                .toList();
    }

    @PostMapping("/{id}/password/otp")
    public ResponseEntity<Void> sendPasswordCode(@PathVariable Integer id) {
        staffPasswordService.sendCode(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/password")
    public ResponseEntity<Void> changePassword(@PathVariable Integer id,
                                               @Valid @RequestBody PasswordChange request) {
        if (!staffPasswordService.changePassword(id, request.code(), request.newPassword())) {
            throw new BadRequestException("Mã OTP sai, hết hạn hoặc đã vượt số lần thử. Hãy kiểm tra mã hoặc gửi lại.");
        }
        return ResponseEntity.noContent().build();
    }

    public record PasswordChange(@NotBlank @Pattern(regexp = "[0-9]{6}") String code,
                                 @NotBlank @Size(min = 8, max = 72) String newPassword) {
    }

    public record AttendanceEntry(Integer attendanceId, LocalDateTime checkInTime, LocalDateTime checkOutTime,
                                  Double workingHours, boolean manual, Boolean approved) {
        static AttendanceEntry from(Attendance record) {
            return new AttendanceEntry(record.getAttendanceId(), record.getCheckInTime(), record.getCheckOutTime(),
                    record.getWorkingHours(), Boolean.TRUE.equals(record.getManual()), record.getApproved());
        }
    }
}
