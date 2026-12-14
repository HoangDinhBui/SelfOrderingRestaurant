package com.example.SelfOrderingRestaurant.Dto.Response.StaffResponseDTO;

import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Entity.Staff;
import com.example.SelfOrderingRestaurant.Entity.User;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class GetAllStaffResponseDTO {
    private Integer staff_id;
    private String fullname;
    private String role;
    private UserStatus status;
    private String position;
    private String email;
    private String phone;
    private BigDecimal salary;
    private Double totalWorkingHours;
    private String username;
    private boolean hasFaceImage;

    public GetAllStaffResponseDTO(Integer staffId, String fullname, String role,
                                  UserStatus status, String position, String email,
                                  String phone, BigDecimal salary, Double totalWorkingHours) {
        this.staff_id = staffId;
        this.fullname = fullname;
        this.role = role;
        this.status = status;
        this.position = position;
        this.email = email;
        this.phone = phone;
        this.salary = salary;
        this.totalWorkingHours = totalWorkingHours;
    }

    public static GetAllStaffResponseDTO from(Staff staff) {
        User user = staff.getUser();
        GetAllStaffResponseDTO dto = new GetAllStaffResponseDTO(
                staff.getStaffId(), staff.getFullname(), staff.getPosition(), staff.getStatus(),
                staff.getPosition(), user == null ? null : user.getEmail(),
                user == null ? null : user.getPhone(), staff.getSalary(), staff.getTotalWorkingHours());
        dto.setUsername(user == null ? null : user.getUsername());
        dto.setHasFaceImage(staff.getFaceImagePath() != null && !staff.getFaceImagePath().isBlank());
        return dto;
    }
}
