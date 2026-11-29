
package vn.actvn.school_management_system.leave;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.actvn.school_management_system.leave.dto.LeaveRequestClassItem;
import vn.actvn.school_management_system.leave.dto.LeaveRequestHistoryItem;

@Repository
public class LeaveRepository {

    private final JdbcClient jdbcClient;

    public LeaveRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Kiểm tra phụ huynh có quan hệ với học sinh hay không.
     */
    public boolean isParentOfStudent(long parentId, long studentId) {
        Integer count = jdbcClient.sql("""
                SELECT COUNT(1)
                FROM parent_students
                WHERE parent_id = :parentId
                  AND student_id = :studentId
                """)
                .param("parentId", parentId)
                .param("studentId", studentId)
                .query(Integer.class)
                .single();

        return count > 0;
    }

    /**
     * Kiểm tra giáo viên có phải GVCN của lớp chứa học sinh hay không.
     */
    public boolean isHomeroomTeacherOfStudent(long teacherId, long studentId) {
        Integer count = jdbcClient.sql("""
                SELECT COUNT(1)
                FROM classes c
                JOIN students s ON s.class_id = c.id
                WHERE s.id = :studentId
                  AND c.homeroom_teacher_id = :teacherId
                """)
                .param("teacherId", teacherId)
                .param("studentId", studentId)
                .query(Integer.class)
                .single();

        return count > 0;
    }

    /**
     * Kiểm tra lớp có tồn tại hay không.
     */
    public boolean existsClass(long classId) {
        Integer count = jdbcClient.sql("""
                SELECT COUNT(1)
                FROM classes
                WHERE id = :classId
                """)
                .param("classId", classId)
                .query(Integer.class)
                .single();

        return count > 0;
    }

    /**
     * Lấy lịch sử đơn nghỉ của một học sinh do phụ huynh quản lý.
     */
    public List<LeaveRequestHistoryItem> findParentLeaveRequests(
            long parentId,
            long studentId,
            String status) {

        String sql = """
                SELECT
                    id,
                    from_date,
                    to_date,
                    reason,
                    status,
                    created_at
                FROM leave_requests
                WHERE parent_id = :parentId
                  AND student_id = :studentId
                """ + (status == null ? "" : " AND status = :status ")
                + " ORDER BY created_at DESC, id DESC";

        var query = jdbcClient.sql(sql)
                .param("parentId", parentId)
                .param("studentId", studentId);

        if (status != null) {
            query = query.param("status", status);
        }

        return query.query((rs, rowNum) -> new LeaveRequestHistoryItem(
                String.valueOf(rs.getLong("id")),
                LocalDate.parse(rs.getString("from_date")),
                LocalDate.parse(rs.getString("to_date")),
                rs.getString("reason"),
                rs.getString("status"),
                Instant.parse(rs.getString("created_at")))).list();
    }

    /**
     * Lấy danh sách đơn nghỉ của học sinh thuộc lớp do giáo viên chủ nhiệm.
     */
    public List<LeaveRequestClassItem> findClassLeaveRequests(
            long teacherId,
            long classId,
            String status) {

        String sql = """
                SELECT
                    lr.id,
                    lr.student_id,
                    s.full_name AS student_name,
                    lr.from_date,
                    lr.to_date,
                    lr.reason,
                    lr.status
                FROM leave_requests lr
                JOIN students s ON s.id = lr.student_id
                JOIN classes c ON c.id = s.class_id
                WHERE c.id = :classId
                  AND c.homeroom_teacher_id = :teacherId
                """ + (status == null ? "" : " AND lr.status = :status ")
                + " ORDER BY lr.created_at DESC, lr.id DESC";

        var query = jdbcClient.sql(sql)
                .param("teacherId", teacherId)
                .param("classId", classId);

        if (status != null) {
            query = query.param("status", status);
        }

        return query.query((rs, rowNum) -> new LeaveRequestClassItem(
                String.valueOf(rs.getLong("id")),
                String.valueOf(rs.getLong("student_id")),
                rs.getString("student_name"),
                LocalDate.parse(rs.getString("from_date")),
                LocalDate.parse(rs.getString("to_date")),
                rs.getString("reason"),
                rs.getString("status"))).list();
    }

    /**
     * Lấy đơn nghỉ theo ID.
     */
    public Optional<LeaveRequestData> findById(long leaveRequestId) {
        return jdbcClient.sql("""
                SELECT
                    id,
                    student_id,
                    parent_id,
                    from_date,
                    to_date,
                    reason,
                    status,
                    reviewed_by,
                    reviewed_at,
                    created_at
                FROM leave_requests
                WHERE id = :id
                """)
                .param("id", leaveRequestId)
                .query((rs, rowNum) -> {
                    Number reviewedByValue = (Number) rs.getObject("reviewed_by");

                    return new LeaveRequestData(
                            rs.getLong("id"),
                            rs.getLong("student_id"),
                            rs.getLong("parent_id"),
                            LocalDate.parse(rs.getString("from_date")),
                            LocalDate.parse(rs.getString("to_date")),
                            rs.getString("reason"),
                            rs.getString("status"),
                            reviewedByValue == null
                                    ? null
                                    : reviewedByValue.longValue(),
                            rs.getString("reviewed_at"),
                            rs.getString("created_at"));
                })
                .optional();
    }

    /**
     * Tạo đơn nghỉ mới.
     */
    public long insert(
            long studentId,
            long parentId,
            LocalDate fromDate,
            LocalDate toDate,
            String reason,
            String createdAt) {

        return jdbcClient.sql("""
                INSERT INTO leave_requests (
                    student_id,
                    parent_id,
                    from_date,
                    to_date,
                    reason,
                    status,
                    created_at
                )
                VALUES (
                    :studentId,
                    :parentId,
                    :fromDate,
                    :toDate,
                    :reason,
                    'PENDING',
                    :createdAt
                )
                RETURNING id
                """)
                .param("studentId", studentId)
                .param("parentId", parentId)
                .param("fromDate", fromDate.toString())
                .param("toDate", toDate.toString())
                .param("reason", reason)
                .param("createdAt", createdAt)
                .query(Long.class)
                .single();
    }

    /**
     * Cập nhật đơn nghỉ của phụ huynh.
     * Chỉ cập nhật khi đơn vẫn đang PENDING và thuộc phụ huynh đó.
     */
    public int updatePendingByParent(
            long leaveRequestId,
            long parentId,
            LocalDate fromDate,
            LocalDate toDate,
            String reason) {

        return jdbcClient.sql("""
                UPDATE leave_requests
                SET from_date = :fromDate,
                    to_date = :toDate,
                    reason = :reason
                WHERE id = :id
                  AND parent_id = :parentId
                  AND status = 'PENDING'
                """)
                .param("id", leaveRequestId)
                .param("parentId", parentId)
                .param("fromDate", fromDate.toString())
                .param("toDate", toDate.toString())
                .param("reason", reason)
                .update();
    }

    /**
     * Giáo viên duyệt hoặc từ chối đơn nghỉ.
     * Chỉ cập nhật khi đơn vẫn đang PENDING.
     */
    public int reviewPending(
            long leaveRequestId,
            long teacherId,
            String status,
            String reviewedAt) {

        return jdbcClient.sql("""
                UPDATE leave_requests
                SET status = :status,
                    reviewed_by = :teacherId,
                    reviewed_at = :reviewedAt
                WHERE id = :id
                  AND status = 'PENDING'
                  AND EXISTS (
                      SELECT 1
                      FROM students s
                      JOIN classes c ON c.id = s.class_id
                      WHERE s.id = leave_requests.student_id
                        AND c.homeroom_teacher_id = :teacherId
                  )
                """)
                .param("id", leaveRequestId)
                .param("teacherId", teacherId)
                .param("status", status)
                .param("reviewedAt", reviewedAt)
                .update();
    }

    /**
     * Kiểm tra giáo viên có phải giáo viên chủ nhiệm của lớp hay không.
     */
    public boolean isHomeroomTeacher(long teacherId, long classId) {
        Integer count = jdbcClient.sql("""
                SELECT COUNT(1)
                FROM classes
                WHERE id = :classId
                  AND homeroom_teacher_id = :teacherId
                """)
                .param("teacherId", teacherId)
                .param("classId", classId)
                .query(Integer.class)
                .single();

        return count > 0;
    }

    /**
     * Dữ liệu đầy đủ của một đơn nghỉ, dùng trong Service.
     */
    public record LeaveRequestData(
            long id,
            long studentId,
            long parentId,
            LocalDate fromDate,
            LocalDate toDate,
            String reason,
            String status,
            Long reviewedBy,
            String reviewedAt,
            String createdAt) {
    }
}
