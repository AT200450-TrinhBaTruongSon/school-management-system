
package vn.actvn.school_management_system.leave.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LeaveRequestReviewRequest(
        @NotBlank(message = "Trạng thái xử lý không được để trống.") @Pattern(regexp = "APPROVED|REJECTED", message = "Trạng thái xử lý không hợp lệ.") String status) {
}
