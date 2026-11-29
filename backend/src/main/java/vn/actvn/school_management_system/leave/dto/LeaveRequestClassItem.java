
package vn.actvn.school_management_system.leave.dto;

import java.time.LocalDate;

public record LeaveRequestClassItem(
        String id,
        String studentId,
        String studentName,
        LocalDate fromDate,
        LocalDate toDate,
        String reason,
        String status) {
}
