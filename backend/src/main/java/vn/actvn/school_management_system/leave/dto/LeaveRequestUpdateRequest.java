package vn.actvn.school_management_system.leave.dto;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record LeaveRequestUpdateRequest(
        LocalDate fromDate,

        LocalDate toDate,

        @Size(max = 500, message = "Lý do nghỉ không được vượt quá 500 ký tự.") String reason) {
}