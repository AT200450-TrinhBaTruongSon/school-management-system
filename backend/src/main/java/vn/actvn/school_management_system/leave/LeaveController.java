
package vn.actvn.school_management_system.leave;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import vn.actvn.school_management_system.auth.AuthUser;
import vn.actvn.school_management_system.common.response.ApiResponse;
import vn.actvn.school_management_system.leave.dto.LeaveRequestCreateRequest;
import vn.actvn.school_management_system.leave.dto.LeaveRequestReviewRequest;
import vn.actvn.school_management_system.leave.dto.LeaveRequestUpdateRequest;

@RestController
@RequestMapping("/api")
public class LeaveController {

    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    @GetMapping("/students/{studentId}/leave-requests")
    @PreAuthorize("hasRole('PARENT')")
    public ResponseEntity<ApiResponse<?>> getStudentLeaveRequests(
            @AuthenticationPrincipal AuthUser actor,
            @PathVariable long studentId,
            @RequestParam(required = false) String status) {

        return ResponseEntity.ok(
                ApiResponse.ok(
                        leaveService.getStudentLeaveRequests(actor, studentId, status)));
    }

    @PostMapping("/leave-requests")
    @PreAuthorize("hasRole('PARENT')")
    public ResponseEntity<ApiResponse<?>> createLeaveRequest(
            @AuthenticationPrincipal AuthUser actor,
            @Valid @RequestBody LeaveRequestCreateRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.ok(
                        leaveService.createLeaveRequest(actor, request)));
    }

    @PatchMapping("/leave-requests/{id}")
    @PreAuthorize("hasAnyRole('PARENT', 'TEACHER')")
    public ResponseEntity<ApiResponse<?>> patchLeaveRequest(
            @AuthenticationPrincipal AuthUser actor,
            @PathVariable long id,
            @RequestBody Map<String, Object> body) {

        if (actor == null || body == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Dữ liệu yêu cầu không hợp lệ.");
        }

        if ("PARENT".equals(actor.role())) {
            validateAllowedFields(body, Set.of("fromDate", "toDate", "reason"));

            LeaveRequestUpdateRequest request = new LeaveRequestUpdateRequest(
                    parseOptionalDate(body, "fromDate"),
                    parseOptionalDate(body, "toDate"),
                    parseOptionalString(body, "reason"));

            return ResponseEntity.ok(
                    ApiResponse.ok(
                            leaveService.updateLeaveRequestByParent(actor, id, request)));
        }

        if ("TEACHER".equals(actor.role())) {
            validateAllowedFields(body, Set.of("status"));

            LeaveRequestReviewRequest request = new LeaveRequestReviewRequest(
                    parseOptionalString(body, "status"));

            return ResponseEntity.ok(
                    ApiResponse.ok(
                            leaveService.reviewLeaveRequest(actor, id, request)));
        }

        throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Bạn không có quyền thực hiện thao tác này.");
    }

    @GetMapping("/classes/{classId}/leave-requests")
    @PreAuthorize("hasRole('TEACHER')")
    public ResponseEntity<ApiResponse<?>> getClassLeaveRequests(
            @AuthenticationPrincipal AuthUser actor,
            @PathVariable long classId,
            @RequestParam(required = false) String status) {

        return ResponseEntity.ok(
                ApiResponse.ok(
                        leaveService.getClassLeaveRequests(actor, classId, status)));
    }

    private void validateAllowedFields(
            Map<String, Object> body,
            Set<String> allowedFields) {

        if (!allowedFields.containsAll(body.keySet())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Request chứa trường dữ liệu không được phép.");
        }
    }

    private LocalDate parseOptionalDate(
            Map<String, Object> body,
            String fieldName) {

        Object value = body.get(fieldName);

        if (value == null) {
            return null;
        }

        if (!(value instanceof String dateValue)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Trường " + fieldName + " phải có định dạng ngày hợp lệ.");
        }

        try {
            return LocalDate.parse(dateValue);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Trường " + fieldName + " phải có định dạng yyyy-MM-dd.");
        }
    }

    private String parseOptionalString(
            Map<String, Object> body,
            String fieldName) {

        Object value = body.get(fieldName);

        if (value == null) {
            return null;
        }

        if (!(value instanceof String stringValue)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Trường " + fieldName + " phải là chuỗi.");
        }

        return stringValue;
    }
}
