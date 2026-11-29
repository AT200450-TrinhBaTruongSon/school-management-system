package vn.actvn.school_management_system.attendance.dto;

import java.time.LocalDate;

public record AttendanceHistoryItem(
        LocalDate date,
        String status) {
}