package com.example.SelfOrderingRestaurant.Service;


import com.example.SelfOrderingRestaurant.Exception.ResourceNotFoundException;
import com.example.SelfOrderingRestaurant.Dto.Request.StaffRequestDTO.UpdateStaffDTO;
import com.example.SelfOrderingRestaurant.Dto.Response.StaffResponseDTO.GetAllStaffResponseDTO;
import com.example.SelfOrderingRestaurant.Entity.Shift;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Entity.StaffMonthlySalary;
import com.example.SelfOrderingRestaurant.Entity.StaffShift;
import com.example.SelfOrderingRestaurant.Enum.StaffShiftStatus;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Repository.ShiftRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffMonthlySalaryRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffShiftRepository;
import com.example.SelfOrderingRestaurant.Repository.StaffRepository;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import com.example.SelfOrderingRestaurant.Service.Imp.IStaffService;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;

@AllArgsConstructor
@Service
@Slf4j
public class StaffService implements IStaffService {

    private final StaffRepository staffRepository;

    private final StaffShiftRepository staffShiftRepository;

    private final ShiftRepository shiftRepository;

    private final StaffMonthlySalaryRepository staffMonthlySalaryRepository;
    private final UserRepository userRepository;

    @Transactional
    @Override
    public List<GetAllStaffResponseDTO> getAllStaff() {
        return staffRepository.findAllByStatus(UserStatus.ACTIVE).stream()
                .map(GetAllStaffResponseDTO::from)
                .collect(Collectors.toList());
    }

    @Transactional
    @Override
    public void assignStaffShift(Integer staffId, Integer shiftId, LocalDate date) {
        if (date.isBefore(LocalDate.now())) {
            throw new RuntimeException("Cannot assign a shift to a past date.");
        }

        Staff staff = staffRepository.findById(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found"));

        Shift shift = shiftRepository.findById(shiftId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));

        if (staffShiftRepository.existsByStaffAndShiftAndDate(staff, shift, date)) {
            throw new RuntimeException("Staff is already assigned to this shift on this date");
        }

        StaffShift staffShift = new StaffShift();
        staffShift.setStaff(staff);
        staffShift.setShift(shift);
        staffShift.setDate(date);
        staffShift.setStatus(StaffShiftStatus.ASSIGNED);

        staffShiftRepository.save(staffShift);
    }

    @Transactional
    @Override
    public GetAllStaffResponseDTO getStaffById(Integer id) {
        Staff staff = staffRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found with id: " + id));
        return GetAllStaffResponseDTO.from(staff);
    }

    @Transactional
    @Override
    public void updateStaff(Integer id, UpdateStaffDTO staffUpdateDTO) {
        boolean updatesAccount = staffUpdateDTO.getUsername() != null || staffUpdateDTO.getEmail() != null;
        Staff staff = (updatesAccount ? staffRepository.findWithLockByStaffId(id) : staffRepository.findById(id))
                .orElseThrow(() -> new EntityNotFoundException("Staff not found with id: " + id));

        if (staffUpdateDTO.getPosition() == null || staffUpdateDTO.getPosition().trim().isEmpty()) {
            throw new IllegalArgumentException("Position cannot be empty");
        }
        if (staffUpdateDTO.getSalary() == null || staffUpdateDTO.getSalary().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Salary must be positive");
        }
        if (staffUpdateDTO.getStatus() == null) {
            throw new IllegalArgumentException("Status cannot be null");
        }

        if (staffUpdateDTO.getFullname() != null) {
            String fullname = staffUpdateDTO.getFullname().strip();
            if (fullname.isEmpty()) throw new IllegalArgumentException("Vui lòng nhập họ và tên.");
            staff.setFullname(fullname);
        }
        if (updatesAccount) {
            User user = staff.getUser();
            if (user == null) throw new IllegalArgumentException("Nhân viên chưa có tài khoản đăng nhập.");
            String username = staffUpdateDTO.getUsername() == null
                    ? user.getUsername() : staffUpdateDTO.getUsername().strip();
            String email = staffUpdateDTO.getEmail() == null
                    ? user.getEmail() : staffUpdateDTO.getEmail().strip();
            if (username.length() < 3 || email != null && email.isEmpty()) {
                throw new IllegalArgumentException("Tên đăng nhập hoặc email không hợp lệ.");
            }
            if (!username.equals(user.getUsername()) && userRepository.existsByUsername(username)) {
                throw new IllegalArgumentException("Tên đăng nhập đã được sử dụng.");
            }
            if (!java.util.Objects.equals(email, user.getEmail()) && userRepository.existsByEmail(email)) {
                throw new IllegalArgumentException("Email đã được sử dụng.");
            }
            if (!username.equals(user.getUsername()) || !java.util.Objects.equals(email, user.getEmail())) {
                user.setResetPasswordToken(null);
                user.setResetPasswordExpiry(null);
            }
            user.setUsername(username);
            user.setEmail(email);
        }
        staff.setPosition(staffUpdateDTO.getPosition());
        staff.setSalary(staffUpdateDTO.getSalary());
        staff.setStatus(staffUpdateDTO.getStatus());

        if (staff.getHireDate() == null) {
            log.warn("hireDate is null for staff ID {}. Setting to current time.", id);
            staff.setHireDate(LocalDate.now());
        }

        staffRepository.save(staff);
    }

    @Transactional
    @Override
    public void deleteStaff(Integer id) {
        Staff staff = staffRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Staff not found with id: " + id));

        if (staff.getHireDate() == null) {
            log.warn("hireDate is null for staff ID {}. Setting to current time.", id);
            staff.setHireDate(LocalDate.now());
        }

        // Soft delete by setting status to INACTIVE
        staff.setStatus(UserStatus.INACTIVE);
        staffRepository.save(staff);
    }

    @Transactional(readOnly = true)
    public List<GetAllStaffResponseDTO> getAllStaffSortedBySalary(LocalDate targetDate) {
        // Fetch all staff
        List<Staff> allStaff = staffRepository.findAllByStatus(UserStatus.ACTIVE);

        // Fetch monthly salaries for the specified month/year
        List<StaffMonthlySalary> monthlySalaries = staffMonthlySalaryRepository
                .findByMonthYear(targetDate.withDayOfMonth(1));

        Map<Integer, StaffMonthlySalary> salaryMap = monthlySalaries.stream()
                .collect(Collectors.toMap(
                        sms -> sms.getStaff().getStaffId(),
                        java.util.function.Function.identity(),
                        (s1, s2) -> s1));

        // Map staff to DTO and sort by salary
        return allStaff.stream()
                .map(staff -> {
                    StaffMonthlySalary monthly = salaryMap.get(staff.getStaffId());
                    double hours = monthly != null && monthly.getTotalWorkingHours() != null
                            ? monthly.getTotalWorkingHours() : 0;
                    BigDecimal salary = staff.getSalary() != null ? staff.getSalary() : BigDecimal.ZERO;
                    if (monthly != null) {
                        if (monthly.getTotalSalary() != null) {
                            salary = monthly.getTotalSalary();
                        } else if (monthly.getHourlySalary() != null) {
                            salary = monthly.getHourlySalary().multiply(BigDecimal.valueOf(hours));
                        }
                    }
                    return new GetAllStaffResponseDTO(
                            staff.getStaffId(),
                            staff.getFullname(),
                            staff.getPosition(),
                            staff.getStatus(),
                            staff.getPosition(),
                            staff.getUser() != null ? staff.getUser().getEmail() : null,
                            staff.getUser() != null ? staff.getUser().getPhone() : null,
                            salary,
                            hours
                    );
                })
                .sorted((s1, s2) -> s2.getSalary().compareTo(s1.getSalary())) // Sort descending
                .collect(Collectors.toList());

    }
}
