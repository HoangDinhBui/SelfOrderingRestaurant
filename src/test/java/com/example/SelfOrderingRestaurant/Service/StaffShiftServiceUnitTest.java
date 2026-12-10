package com.example.SelfOrderingRestaurant.Service;

import com.example.SelfOrderingRestaurant.Dto.Request.ShiftRequestDTO.ShiftRegistrationDTO;
import com.example.SelfOrderingRestaurant.Entity.*;
import com.example.SelfOrderingRestaurant.Enum.StaffShiftStatus;
import com.example.SelfOrderingRestaurant.Exception.BadRequestException;
import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Exception.UnauthorizedException;
import com.example.SelfOrderingRestaurant.Repository.ShiftRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffShiftRepository;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StaffShiftServiceUnitTest {

    @Mock private ShiftRepository shiftRepository;
    @Mock private StaffRepository staffRepository;
    @Mock private StaffShiftRepository staffShiftRepository;
    @Mock private UserRepository userRepository;

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void scheduleAndAvailableShifts_branchesCovered() {
        StaffShiftService service = new StaffShiftService(
                shiftRepository, staffRepository, staffShiftRepository, userRepository);

        Shift s1 = new Shift(); s1.setShiftId(1); s1.setName("Sáng");
        s1.setStartTime(LocalTime.of(7, 0)); s1.setEndTime(LocalTime.of(12, 0));
        when(shiftRepository.findAll()).thenReturn(List.of(s1));
        assertThat(service.getAvailableShifts()).hasSize(1);

        assertThatThrownBy(() -> service.getStaffSchedule(null)).isInstanceOf(UnauthorizedException.class);

        Staff staff = new Staff(); staff.setStaffId(10); staff.setFullname("An");
        StaffShift ss = new StaffShift();
        ss.setStaffShiftKey(55);
        ss.setStaff(staff);
        ss.setShift(s1);
        ss.setDate(LocalDate.now());
        ss.setStatus(StaffShiftStatus.ASSIGNED);

        when(staffShiftRepository.findByStaffAndDateBetween(eq(staff), any(), any())).thenReturn(List.of(ss));
        assertThat(service.getStaffSchedule(staff)).hasSize(7);

        // Week availability filters out shifts with 3+ staff
        StaffShift ss2 = new StaffShift(); ss2.setShift(s1);
        StaffShift ss3 = new StaffShift(); ss3.setShift(s1);
        when(staffShiftRepository.findByDate(any())).thenReturn(List.of(ss, ss2, ss3));
        assertThat(service.getAvailableShiftsForWeek(LocalDate.now()).values())
                .allMatch(List::isEmpty);

        // getCurrentStaff branches
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("nobody", null));
        when(userRepository.findByUsername("nobody")).thenReturn(Optional.empty());
        assertThat(service.getCurrentStaff()).isNull();

        User u = new User(); u.setUsername("an");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("an", null));
        when(userRepository.findByUsername("an")).thenReturn(Optional.of(u));
        when(staffRepository.findByUser(u)).thenReturn(staff);
        assertThat(service.getCurrentStaff()).isEqualTo(staff);
    }

    @Test
    void registerCancelAndAdminAssignments_validateAllRules() {
        StaffShiftService service = new StaffShiftService(
                shiftRepository, staffRepository, staffShiftRepository, userRepository);

        Staff staff = new Staff(); staff.setStaffId(1); staff.setFullname("An");
        Shift s1 = new Shift(); s1.setShiftId(1); s1.setName("Sáng");
        s1.setStartTime(LocalTime.of(7, 0)); s1.setEndTime(LocalTime.of(12, 0));
        Shift overlapShift = new Shift(); overlapShift.setShiftId(2); overlapShift.setName("Trùng");
        overlapShift.setStartTime(LocalTime.of(10, 0)); overlapShift.setEndTime(LocalTime.of(14, 0));
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        ShiftRegistrationDTO dto = new ShiftRegistrationDTO();
        assertThatThrownBy(() -> service.registerShift(null, dto)).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> service.registerShift(staff, dto)).isInstanceOf(BadRequestException.class);

        dto.setShiftId(1); dto.setDate(LocalDate.now().minusDays(1));
        when(staffRepository.findWithLockByStaffId(1)).thenReturn(Optional.of(staff));
        when(shiftRepository.findWithLockByShiftId(1)).thenReturn(Optional.of(s1));
        assertThatThrownBy(() -> service.registerShift(staff, dto)).isInstanceOf(BadRequestException.class);

        // Full shift (3 staff)
        dto.setDate(tomorrow);
        when(staffShiftRepository.findByDateAndShift(tomorrow, s1))
                .thenReturn(List.of(new StaffShift(), new StaffShift(), new StaffShift()));
        assertThatThrownBy(() -> service.registerShift(staff, dto)).isInstanceOf(BadRequestException.class);

        // Duplicate assignment
        when(staffShiftRepository.findByDateAndShift(tomorrow, s1)).thenReturn(List.of());
        when(staffShiftRepository.findByStaffAndShiftAndDate(staff, s1, tomorrow)).thenReturn(new StaffShift());
        assertThatThrownBy(() -> service.registerShift(staff, dto)).isInstanceOf(BadRequestException.class);

        // Overlapping shift
        when(staffShiftRepository.findByStaffAndShiftAndDate(staff, s1, tomorrow)).thenReturn(null);
        StaffShift existingOverlap = new StaffShift(); existingOverlap.setShift(overlapShift);
        when(staffShiftRepository.findByStaffAndDate(staff, tomorrow)).thenReturn(List.of(existingOverlap));
        assertThatThrownBy(() -> service.registerShift(staff, dto)).isInstanceOf(BadRequestException.class);

        // Successful registration
        when(staffShiftRepository.findByStaffAndDate(staff, tomorrow)).thenReturn(List.of());
        when(staffShiftRepository.save(any())).thenAnswer(inv -> {
            StaffShift ss = inv.getArgument(0);
            ss.setStaffShiftKey(77);
            return ss;
        });
        assertThat(service.registerShift(staff, dto).get("registeredShiftIds")).isEqualTo(List.of(77));

        // Cancel validations
        assertThatThrownBy(() -> service.cancelShift(null, 77)).isInstanceOf(UnauthorizedException.class);
        when(staffShiftRepository.findById(99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.cancelShift(staff, 99)).isInstanceOf(ResourceNotFoundException.class);

        Staff other = new Staff(); other.setStaffId(2);
        StaffShift ss = new StaffShift(); ss.setStaffShiftKey(77); ss.setStaff(other);
        ss.setDate(tomorrow); ss.setStatus(StaffShiftStatus.ASSIGNED);
        when(staffShiftRepository.findById(77)).thenReturn(Optional.of(ss));
        assertThatThrownBy(() -> service.cancelShift(staff, 77)).isInstanceOf(UnauthorizedException.class);

        ss.setStaff(staff); ss.setDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> service.cancelShift(staff, 77)).isInstanceOf(BadRequestException.class);

        ss.setDate(tomorrow); ss.setStatus(StaffShiftStatus.COMPLETED);
        assertThatThrownBy(() -> service.cancelShift(staff, 77)).isInstanceOf(BadRequestException.class);

        ss.setStatus(StaffShiftStatus.ASSIGNED);
        service.cancelShift(staff, 77);
        verify(staffShiftRepository).delete(ss);

        // Admin methods
        assertThatThrownBy(() -> service.getAssignments(tomorrow, tomorrow.minusDays(1)))
                .isInstanceOf(BadRequestException.class);
        ss.setShift(s1);
        when(staffShiftRepository.findByDateBetweenOrderByDateAsc(tomorrow, tomorrow)).thenReturn(List.of(ss));
        assertThat(service.getAssignments(tomorrow, tomorrow)).hasSize(1);

        service.removeAssignmentByAdmin(77);
        ss.setDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> service.removeAssignmentByAdmin(77)).isInstanceOf(BadRequestException.class);
    }
}
