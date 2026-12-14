package com.example.SelfOrderingRestaurant.Controller;

import com.example.SelfOrderingRestaurant.Entity.StaffMonthlySalary;
import com.example.SelfOrderingRestaurant.Repository.StaffMonthlySalaryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/salary")
public class SalaryController {
    @Autowired
    private StaffMonthlySalaryRepository repository;

    @GetMapping("/monthly")
    @Transactional(readOnly = true)
    public List<MonthlySalary> getAllMonthlySalaries() {
        return repository.findAll().stream().map(MonthlySalary::from).toList();
    }

    public record MonthlySalary(Integer salaryId, Integer staffId, String staffName, LocalDate monthYear,
                                Double totalWorkingHours, BigDecimal hourlySalary, BigDecimal totalSalary) {
        static MonthlySalary from(StaffMonthlySalary row) {
            var staff = row.getStaff();
            return new MonthlySalary(row.getSalaryId(), staff == null ? null : staff.getStaffId(),
                    staff == null ? null : staff.getFullname(), row.getMonthYear(),
                    row.getTotalWorkingHours(), row.getHourlySalary(), row.getTotalSalary());
        }
    }
}