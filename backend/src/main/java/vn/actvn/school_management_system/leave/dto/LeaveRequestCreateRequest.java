
package vn.actvn.school_management_system.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record LeaveRequestCreateRequest(
        @NotBlank(message = "ID học sinh không được để trống.") @Pattern(regexp = "[1-9][0-9]*", message = "ID học sinh không hợp lệ.") String studentId,

        @NotNull(message = "Ngày bắt đầu nghỉ không được để trống.") LocalDate fromDate,

        @NotNull(message = "Ngày kết thúc nghỉ không được để trống.") LocalDate toDate,

        @NotBlank(message = "Lý do nghỉ không được để trống.") @Size(max = 500, message = "Lý do nghỉ không được vượt quá 500 ký tự.") String reason) {
}
