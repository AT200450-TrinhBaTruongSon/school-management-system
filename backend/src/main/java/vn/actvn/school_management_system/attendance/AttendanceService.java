package vn.actvn.school_management_system.attendance;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.actvn.school_management_system.attendance.dto.AttendanceBatchRequest;
import vn.actvn.school_management_system.attendance.dto.AttendanceHistoryItem;
import vn.actvn.school_management_system.attendance.dto.AttendanceRecordRequest;
import vn.actvn.school_management_system.attendance.dto.ClassAttendanceItem;
import vn.actvn.school_management_system.audit.AuditAction;
import vn.actvn.school_management_system.audit.AuditService;
import vn.actvn.school_management_system.auth.AuthUser;
import vn.actvn.school_management_system.common.exception.AppException;
import vn.actvn.school_management_system.common.exception.ErrorCode;

@Service
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final AuditService auditService;
    private final Clock clock;

    public AttendanceService(
            AttendanceRepository attendanceRepository,
            AuditService auditService,
            Clock clock) {
        this.attendanceRepository = attendanceRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Phụ huynh xem lịch sử điểm danh của học sinh đã liên kết.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getStudentAttendanceHistory(
            AuthUser actor,
            long studentId,
            LocalDate from,
            LocalDate to) {
        requireRole(actor, "PARENT");

        if (!attendanceRepository.isParentOfStudent(actor.id(), studentId)) {
            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Không tìm thấy học sinh.");
        }

        if ((from == null) != (to == null)) {
            throw validationError("Phải cung cấp đồng thời ngày bắt đầu và ngày kết thúc.");
        }

        if (from != null && from.isAfter(to)) {
            throw validationError("Ngày bắt đầu không được sau ngày kết thúc.");
        }

        // Không truyền khoảng ngày thì lấy toàn bộ lịch sử.
        if (from == null) {
            from = LocalDate.of(1, 1, 1);
            to = LocalDate.of(9999, 12, 31);
        }

        List<AttendanceHistoryItem> items = attendanceRepository.findAttendanceHistory(
                actor.id(),
                studentId,
                from,
                to);

        return Map.of(
                "studentId", String.valueOf(studentId),
                "items", items);
    }

    /**
     * Giáo viên chủ nhiệm xem điểm danh của lớp theo ngày.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getClassAttendance(
            AuthUser actor,
            long classId,
            LocalDate date) {
        requireRole(actor, "TEACHER");
        validateAttendanceDate(date);

        if (!attendanceRepository.isHomeroomTeacher(actor.id(), classId)) {
            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Bạn không phải giáo viên chủ nhiệm của lớp này.");
        }

        List<ClassAttendanceItem> items = attendanceRepository.findClassAttendance(
                actor.id(),
                classId,
                date);

        return Map.of(
                "classId", String.valueOf(classId),
                "date", date.toString(),
                "items", items);
    }

    /**
     * Giáo viên chủ nhiệm ghi nhận điểm danh theo lô.
     * Toàn bộ dữ liệu được kiểm tra trước khi ghi.
     */
    @Transactional
    public Map<String, Object> recordClassAttendance(
            AuthUser actor,
            long classId,
            AttendanceBatchRequest request) {
        requireRole(actor, "TEACHER");

        if (!attendanceRepository.isHomeroomTeacher(actor.id(), classId)) {
            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Bạn không phải giáo viên chủ nhiệm của lớp này.");
        }

        LocalDate date = request.date();
        validateAttendanceDate(date);

        List<AttendanceRecordRequest> records = request.items();

        // Lấy danh sách học sinh thực tế thuộc lớp.
        Set<Long> studentIdsInClass = new HashSet<>(
                attendanceRepository.findStudentIdsInClass(
                        actor.id(),
                        classId));

        // Kiểm tra toàn bộ batch trước khi ghi.
        Set<Long> submittedStudentIds = new HashSet<>();

        for (AttendanceRecordRequest record : records) {
            long studentId = parseStudentId(record.studentId());

            if (!submittedStudentIds.add(studentId)) {
                throw validationError(
                        "Danh sách có học sinh bị trùng.");
            }

            if (!studentIdsInClass.contains(studentId)) {
                throw validationError(
                        "Có học sinh không thuộc lớp đang điểm danh.");
            }
        }

        // Lấy trạng thái cũ để ghi audit log chính xác.
        List<ClassAttendanceItem> oldRecords = attendanceRepository.findClassAttendance(
                actor.id(),
                classId,
                date);

        Map<String, String> oldStatuses = new java.util.HashMap<>();

        for (ClassAttendanceItem item : oldRecords) {
            oldStatuses.put(item.studentId(), item.status());
        }

        String createdAt = Instant.now(clock)
                .truncatedTo(ChronoUnit.SECONDS)
                .toString();

        // Chỉ bắt đầu ghi sau khi toàn bộ batch hợp lệ.
        for (AttendanceRecordRequest record : records) {
            long studentId = parseStudentId(record.studentId());
            String oldStatus = oldStatuses.get(record.studentId());
            String newStatus = record.status();

            attendanceRepository.upsertAttendance(
                    studentId,
                    date,
                    newStatus,
                    actor.id(),
                    createdAt);

            AuditAction action = oldStatus == null
                    ? AuditAction.CREATE
                    : AuditAction.UPDATE;

            Object oldValue = oldStatus == null
                    ? null
                    : Map.of("status", oldStatus);

            Object newValue = Map.of(
                    "date", date.toString(),
                    "status", newStatus);

            // Dùng khóa tự nhiên studentId + date vì attendance
            // có UNIQUE(student_id, date).
            String entityId = studentId + ":" + date;

            auditService.record(
                    actor.id(),
                    studentId,
                    action,
                    "attendance",
                    entityId,
                    oldValue,
                    newValue);
        }

        return Map.of(
                "date", date.toString(),
                "updatedCount", records.size());
    }

    /**
     * Kiểm tra vai trò tài khoản.
     */
    private void requireRole(AuthUser actor, String expectedRole) {
        if (actor == null || !expectedRole.equals(actor.role())) {
            throw new AppException(
                    ErrorCode.FORBIDDEN,
                    "Bạn không có quyền thực hiện thao tác này.");
        }
    }

    /**
     * Kiểm tra ngày điểm danh:
     * - Không được là thứ Bảy hoặc Chủ nhật.
     * - Không được là ngày trong tương lai.
     */
    private void validateAttendanceDate(LocalDate date) {
        if (date == null) {
            throw validationError("Ngày điểm danh không được để trống.");
        }

        DayOfWeek dayOfWeek = date.getDayOfWeek();

        if (dayOfWeek == DayOfWeek.SATURDAY
                || dayOfWeek == DayOfWeek.SUNDAY) {
            throw validationError(
                    "Chỉ được điểm danh từ thứ Hai đến thứ Sáu.");
        }

        if (date.isAfter(LocalDate.now(clock))) {
            throw validationError(
                    "Không được điểm danh cho ngày trong tương lai.");
        }
    }

    /**
     * Chuyển ID dạng chuỗi sang long và kiểm tra tính hợp lệ.
     */
    private long parseStudentId(String studentId) {
        try {
            long id = Long.parseLong(studentId);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;
        } catch (NumberFormatException exception) {
            throw validationError("ID học sinh không hợp lệ.");
        }
    }

    private AppException validationError(String message) {
        return new AppException(
                ErrorCode.VALIDATION_ERROR,
                message);
    }
}