package vn.actvn.school_management_system.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Một dòng điểm danh trong batch request.
 *
 * @param studentId ID học sinh
 * @param status    trạng thái điểm danh
 */
public record AttendanceRecordRequest(
        @NotBlank(message = "ID học sinh không được để trống.") @Pattern(regexp = "[1-9][0-9]*", message = "ID học sinh không hợp lệ.") String studentId,

        @NotBlank(message = "Trạng thái điểm danh không được để trống.") @Pattern(regexp = "PRESENT|EXCUSED|UNEXCUSED|LATE", message = "Trạng thái điểm danh không hợp lệ.") String status) {
}