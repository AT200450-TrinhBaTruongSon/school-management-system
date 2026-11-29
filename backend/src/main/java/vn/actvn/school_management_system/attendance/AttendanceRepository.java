package vn.actvn.school_management_system.attendance;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.actvn.school_management_system.attendance.dto.AttendanceHistoryItem;
import vn.actvn.school_management_system.attendance.dto.ClassAttendanceItem;

@Repository
public class AttendanceRepository {

    private final JdbcClient jdbcClient;

    public AttendanceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Kiểm tra giáo viên có phải GVCN của lớp hay không.
     */
    public boolean isHomeroomTeacher(long teacherId, long classId) {
        Integer count = jdbcClient.sql("""
                SELECT COUNT(1)
                FROM classes
                WHERE id = :classId
                  AND homeroom_teacher_id = :teacherId
                """)
                .param("classId", classId)
                .param("teacherId", teacherId)
                .query(Integer.class)
                .single();

        return count > 0;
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
     * Lấy lịch sử điểm danh của học sinh trong khoảng thời gian.
     * Chỉ trả về dữ liệu nếu học sinh thuộc phụ huynh đang đăng nhập.
     */
    public List<AttendanceHistoryItem> findAttendanceHistory(
            long parentId,
            long studentId,
            LocalDate from,
            LocalDate to) {
        return jdbcClient.sql("""
                SELECT a.date, a.status
                FROM attendance a
                JOIN parent_students ps
                  ON ps.student_id = a.student_id
                WHERE ps.parent_id = :parentId
                  AND a.student_id = :studentId
                  AND a.date BETWEEN :fromDate AND :toDate
                ORDER BY a.date DESC
                """)
                .param("parentId", parentId)
                .param("studentId", studentId)
                .param("fromDate", from.toString())
                .param("toDate", to.toString())
                .query((rs, rowNum) -> new AttendanceHistoryItem(
                        LocalDate.parse(rs.getString("date")),
                        rs.getString("status")))
                .list();
    }

    /**
     * Lấy danh sách học sinh và trạng thái điểm danh của lớp theo ngày.
     * Chỉ trả về dữ liệu nếu giáo viên là GVCN của lớp.
     */
    public List<ClassAttendanceItem> findClassAttendance(
            long teacherId,
            long classId,
            LocalDate date) {
        return jdbcClient.sql("""
                SELECT
                    s.id AS student_id,
                    s.full_name AS student_name,
                    a.status
                FROM classes c
                JOIN students s ON s.class_id = c.id
                LEFT JOIN attendance a
                  ON a.student_id = s.id
                 AND a.date = :date
                WHERE c.id = :classId
                  AND c.homeroom_teacher_id = :teacherId
                ORDER BY s.id
                """)
                .param("teacherId", teacherId)
                .param("classId", classId)
                .param("date", date.toString())
                .query((rs, rowNum) -> new ClassAttendanceItem(
                        String.valueOf(rs.getLong("student_id")),
                        rs.getString("student_name"),
                        rs.getString("status")))
                .list();
    }

    /**
     * Lấy ID các học sinh thuộc lớp do giáo viên làm GVCN.
     */
    public List<Long> findStudentIdsInClass(
            long teacherId,
            long classId) {
        return jdbcClient.sql("""
                SELECT s.id
                FROM classes c
                JOIN students s ON s.class_id = c.id
                WHERE c.id = :classId
                  AND c.homeroom_teacher_id = :teacherId
                """)
                .param("teacherId", teacherId)
                .param("classId", classId)
                .query(Long.class)
                .list();
    }

    /**
     * Thêm hoặc cập nhật trạng thái điểm danh của một học sinh.
     */
    public void upsertAttendance(
            long studentId,
            LocalDate date,
            String status,
            long recordedBy,
            String createdAt) {
        jdbcClient.sql("""
                INSERT INTO attendance (
                    student_id,
                    date,
                    status,
                    recorded_by,
                    created_at
                )
                VALUES (
                    :studentId,
                    :date,
                    :status,
                    :recordedBy,
                    :createdAt
                )
                ON CONFLICT(student_id, date)
                DO UPDATE SET
                    status = excluded.status,
                    recorded_by = excluded.recorded_by
                """)
                .param("studentId", studentId)
                .param("date", date.toString())
                .param("status", status)
                .param("recordedBy", recordedBy)
                .param("createdAt", createdAt)
                .update();
    }
}