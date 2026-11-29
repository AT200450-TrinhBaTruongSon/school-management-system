package vn.actvn.school_management_system.attendance.dto;

/**
 * Thông tin điểm danh của một học sinh trong lớp.
 *
 * @param studentId   ID học sinh
 * @param studentName Họ tên học sinh
 * @param status      Trạng thái điểm danh
 */
public record ClassAttendanceItem(
        String studentId,
        String studentName,
        String status) {
}