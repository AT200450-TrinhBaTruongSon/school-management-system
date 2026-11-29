package vn.actvn.school_management_system.attendance;

import java.time.LocalDate;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vn.actvn.school_management_system.attendance.dto.AttendanceBatchRequest;
import vn.actvn.school_management_system.attendance.dto.AttendanceHistoryItem;
import vn.actvn.school_management_system.attendance.dto.ClassAttendanceItem;
import vn.actvn.school_management_system.auth.AuthUser;
import vn.actvn.school_management_system.common.response.ApiResponse;

@RestController
@RequestMapping("/api")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    /**
     * Phụ huynh xem lịch sử điểm danh của học sinh.
     */
    @GetMapping("/students/{studentId}/attendance")
    @PreAuthorize("hasRole('PARENT')")
    public ResponseEntity<ApiResponse<?>> getStudentAttendanceHistory(
            @AuthenticationPrincipal AuthUser actor,
            @PathVariable long studentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        attendanceService.getStudentAttendanceHistory(
                                actor,
                                studentId,
                                from,
                                to)));
    }

    /**
     * Giáo viên chủ nhiệm xem điểm danh của lớp theo ngày.
     */
    @GetMapping("/classes/{classId}/attendance")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<?>> getClassAttendance(
            @AuthenticationPrincipal AuthUser actor,
            @PathVariable long classId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        attendanceService.getClassAttendance(
                                actor,
                                classId,
                                date)));
    }

    /**
     * Giáo viên chủ nhiệm ghi nhận điểm danh cho cả lớp.
     */
    @PutMapping("/classes/{classId}/attendance")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<?>> recordClassAttendance(
            @AuthenticationPrincipal AuthUser actor,
            @PathVariable long classId,
            @Valid @RequestBody AttendanceBatchRequest request) {
        return ResponseEntity.ok(
                ApiResponse.ok(
                        attendanceService.recordClassAttendance(
                                actor,
                                classId,
                                request)));
    }
}