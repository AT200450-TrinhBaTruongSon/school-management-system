
package vn.actvn.school_management_system.leave.dto;

import java.time.Instant;
import java.time.LocalDate;

public record LeaveRequestHistoryItem(
        String id,
        LocalDate fromDate,
        LocalDate toDate,
        String reason,
        String status,
        Instant createdAt) {
}
