
package vn.actvn.school_management_system.leave;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.actvn.school_management_system.audit.AuditAction;
import vn.actvn.school_management_system.audit.AuditService;
import vn.actvn.school_management_system.auth.AuthUser;
import vn.actvn.school_management_system.common.exception.AppException;
import vn.actvn.school_management_system.common.exception.ErrorCode;
import vn.actvn.school_management_system.leave.dto.LeaveRequestClassItem;
import vn.actvn.school_management_system.leave.dto.LeaveRequestCreateRequest;
import vn.actvn.school_management_system.leave.dto.LeaveRequestHistoryItem;
import vn.actvn.school_management_system.leave.dto.LeaveRequestReviewRequest;
import vn.actvn.school_management_system.leave.dto.LeaveRequestUpdateRequest;

@Service
public class LeaveService {

    private static final List<String> VALID_STATUSES = List.of("PENDING", "APPROVED", "REJECTED");

    private final LeaveRepository leaveRepository;
    private final AuditService auditService;
    private final java.time.Clock clock;

    public LeaveService(
            LeaveRepository leaveRepository,
            AuditService auditService,
            java.time.Clock clock) {

        this.leaveRepository = leaveRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Phụ huynh xem lịch sử đơn nghỉ của học sinh.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getStudentLeaveRequests(
            AuthUser actor,
            long studentId,
            String status) {

        requireRole(actor, "PARENT");

        validateStatus(status);

        if (!leaveRepository.isParentOfStudent(actor.id(), studentId)) {
            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Không tìm thấy học sinh.");
        }

        List<LeaveRequestHistoryItem> items = leaveRepository.findParentLeaveRequests(
                actor.id(),
                studentId,
                normalizeStatus(status));

        return Map.of(
                "studentId", String.valueOf(studentId),
                "items", items);
    }

    /**
     * Phụ huynh tạo đơn xin nghỉ.
     */
    @Transactional
    public Map<String, Object> createLeaveRequest(
            AuthUser actor,
            LeaveRequestCreateRequest request) {

        requireRole(actor, "PARENT");

        long studentId = parsePositiveId(request.studentId());

        if (!leaveRepository.isParentOfStudent(actor.id(), studentId)) {
            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Không tìm thấy học sinh.");
        }

        LocalDate fromDate = request.fromDate();
        LocalDate toDate = request.toDate();

        validateDateRange(fromDate, toDate);

        if (fromDate.isBefore(LocalDate.now(clock))) {
            throw validationError(
                    "Ngày bắt đầu nghỉ không được ở trong quá khứ.");
        }

        String reason = normalizeReason(request.reason());

        String createdAt = currentTimestamp();

        long leaveRequestId = leaveRepository.insert(
                studentId,
                actor.id(),
                fromDate,
                toDate,
                reason,
                createdAt);

        auditService.record(
                actor.id(),
                studentId,
                AuditAction.CREATE,
                "leave_requests",
                String.valueOf(leaveRequestId),
                null,
                Map.of(
                        "studentId", studentId,
                        "fromDate", fromDate,
                        "toDate", toDate,
                        "reason", reason,
                        "status", "PENDING"));

        return Map.of(
                "leaveRequest",
                Map.of(
                        "id", String.valueOf(leaveRequestId),
                        "studentId", String.valueOf(studentId),
                        "status", "PENDING"));
    }

    /**
     * Phụ huynh cập nhật đơn nghỉ đang PENDING.
     */
    @Transactional
    public Map<String, Object> updateLeaveRequestByParent(
            AuthUser actor,
            long leaveRequestId,
            LeaveRequestUpdateRequest request) {

        requireRole(actor, "PARENT");

        LeaveRepository.LeaveRequestData current = leaveRepository.findById(leaveRequestId)
                .orElseThrow(() -> new AppException(
                        ErrorCode.NOT_FOUND,
                        "Không tìm thấy đơn xin nghỉ."));

        if (current.parentId() != actor.id()) {
            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Không tìm thấy đơn xin nghỉ.");
        }

        if (!"PENDING".equals(current.status())) {
            throw new AppException(
                    ErrorCode.CONFLICT,
                    "Đơn xin nghỉ không còn ở trạng thái chờ xử lý.");
        }

        if (request.fromDate() == null
                && request.toDate() == null
                && request.reason() == null) {

            throw validationError(
                    "Bạn cần cung cấp ít nhất một thông tin cần cập nhật.");
        }

        LocalDate fromDate = request.fromDate() != null
                ? request.fromDate()
                : current.fromDate();

        LocalDate toDate = request.toDate() != null
                ? request.toDate()
                : current.toDate();

        String reason = request.reason() != null
                ? normalizeReason(request.reason())
                : current.reason();

        boolean fromDateChanged = !fromDate.equals(current.fromDate());

        if (fromDateChanged
                && fromDate.isBefore(LocalDate.now(clock))) {

            throw validationError(
                    "Ngày bắt đầu nghỉ mới không được ở trong quá khứ.");
        }

        validateDateRange(fromDate, toDate);

        int updated = leaveRepository.updatePendingByParent(
                leaveRequestId,
                actor.id(),
                fromDate,
                toDate,
                reason);

        if (updated == 0) {
            throw new AppException(
                    ErrorCode.CONFLICT,
                    "Đơn xin nghỉ đã thay đổi hoặc không còn chờ xử lý.");
        }

        auditService.record(
                actor.id(),
                current.studentId(),
                AuditAction.UPDATE,
                "leave_requests",
                String.valueOf(leaveRequestId),
                Map.of(
                        "fromDate", current.fromDate(),
                        "toDate", current.toDate(),
                        "reason", current.reason(),
                        "status", current.status()),
                Map.of(
                        "fromDate", fromDate,
                        "toDate", toDate,
                        "reason", reason,
                        "status", current.status()));

        return Map.of(
                "leaveRequest",
                Map.of(
                        "id", String.valueOf(leaveRequestId),
                        "fromDate", fromDate,
                        "toDate", toDate,
                        "reason", reason));
    }

    /**
     * Giáo viên chủ nhiệm xem danh sách đơn nghỉ của lớp.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getClassLeaveRequests(
            AuthUser actor,
            long classId,
            String status) {

        requireRole(actor, "TEACHER");

        validateStatus(status);

        if (!leaveRepository.existsClass(classId)
                || !leaveRepository.isHomeroomTeacher(actor.id(), classId)) {

            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Không tìm thấy lớp học.");
        }

        List<LeaveRequestClassItem> items = leaveRepository.findClassLeaveRequests(
                actor.id(),
                classId,
                normalizeStatus(status));

        return Map.of("items", items);
    }

    /**
     * Giáo viên chủ nhiệm duyệt hoặc từ chối đơn nghỉ.
     */
    @Transactional
    public Map<String, Object> reviewLeaveRequest(
            AuthUser actor,
            long leaveRequestId,
            LeaveRequestReviewRequest request) {

        requireRole(actor, "TEACHER");

        String newStatus = request.status();

        if (newStatus == null
                || !List.of("APPROVED", "REJECTED").contains(newStatus)) {

            throw validationError(
                    "Trạng thái xử lý đơn xin nghỉ không hợp lệ.");
        }

        LeaveRepository.LeaveRequestData current = leaveRepository.findById(leaveRequestId)
                .orElseThrow(() -> new AppException(
                        ErrorCode.NOT_FOUND,
                        "Không tìm thấy đơn xin nghỉ."));

        if (!leaveRepository.isHomeroomTeacherOfStudent(
                actor.id(),
                current.studentId())) {

            throw new AppException(
                    ErrorCode.NOT_FOUND,
                    "Không tìm thấy đơn xin nghỉ.");
        }

        if (!"PENDING".equals(current.status())) {
            throw new AppException(
                    ErrorCode.CONFLICT,
                    "Đơn xin nghỉ không còn ở trạng thái chờ xử lý.");
        }

        String reviewedAt = currentTimestamp();

        int updated = leaveRepository.reviewPending(
                leaveRequestId,
                actor.id(),
                newStatus,
                reviewedAt);

        if (updated == 0) {
            throw new AppException(
                    ErrorCode.CONFLICT,
                    "Đơn xin nghỉ đã được xử lý trước đó.");
        }

        auditService.record(
                actor.id(),
                current.studentId(),
                AuditAction.UPDATE,
                "leave_requests",
                String.valueOf(leaveRequestId),
                Map.of(
                        "status", current.status(),
                        "reviewedBy", current.reviewedBy() == null
                                ? ""
                                : current.reviewedBy()),
                Map.of(
                        "status", newStatus,
                        "reviewedBy", actor.id(),
                        "reviewedAt", reviewedAt));

        return Map.of(
                "leaveRequest",
                Map.of(
                        "id", String.valueOf(leaveRequestId),
                        "status", newStatus,
                        "reviewedAt", reviewedAt));
    }

    private void requireRole(AuthUser actor, String expectedRole) {
        if (actor == null || !expectedRole.equals(actor.role())) {
            throw new AppException(
                    ErrorCode.FORBIDDEN,
                    "Bạn không có quyền thực hiện thao tác này.");
        }
    }

    private void validateStatus(String status) {
        if (status != null
                && !status.isBlank()
                && !VALID_STATUSES.contains(status)) {

            throw validationError(
                    "Trạng thái đơn xin nghỉ không hợp lệ.");
        }
    }

    private String normalizeStatus(String status) {
        return status == null || status.isBlank()
                ? null
                : status;
    }

    private long parsePositiveId(String value) {
        try {
            long id = Long.parseLong(value);

            if (id <= 0) {
                throw new NumberFormatException();
            }

            return id;
        } catch (NumberFormatException exception) {
            throw validationError("ID học sinh không hợp lệ.");
        }
    }

    private void validateDateRange(
            LocalDate fromDate,
            LocalDate toDate) {

        if (fromDate == null || toDate == null) {
            throw validationError(
                    "Ngày bắt đầu và ngày kết thúc không được để trống.");
        }

        if (toDate.isBefore(fromDate)) {
            throw validationError(
                    "Ngày kết thúc không được trước ngày bắt đầu.");
        }
    }

    private String normalizeReason(String reason) {
        if (reason == null) {
            throw validationError("Lý do nghỉ không được để trống.");
        }

        String normalized = reason.trim();

        if (normalized.length() < 10 || normalized.length() > 500) {
            throw validationError(
                    "Lý do nghỉ phải có từ 10 đến 500 ký tự.");
        }

        return normalized;
    }

    private String currentTimestamp() {
        return Instant.now(clock)
                .truncatedTo(ChronoUnit.SECONDS)
                .toString();
    }

    private AppException validationError(String message) {
        return new AppException(
                ErrorCode.VALIDATION_ERROR,
                message);
    }
}
