package vn.actvn.school_management_system.attendance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record AttendanceBatchRequest(
        @NotNull(message = "Ngày điểm danh không được để trống.") LocalDate date,

        @NotEmpty(message = "Danh sách điểm danh không được để trống.") List<@NotNull @Valid AttendanceRecordRequest> items) {
}