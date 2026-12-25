package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.Feedback;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface FeedbackRepository extends JpaRepository<Feedback, String> {

    Optional<Feedback> findByAttendanceId(String attendanceId);

    List<Feedback> findByAttendanceIdIn(Collection<String> attendanceIds);

    boolean existsByAttendanceId(String attendanceId);

    void deleteByAttendanceId(String attendanceId);

    void deleteByAttendanceIdIn(Collection<String> attendanceIds);

    long countByAttendanceIdIn(Collection<String> attendanceIds);

    /** Loads everything needed by summaries/remarks in one query (attendance -> session -> type + employee). */
    @Query("""
            select f from Feedback f
            join fetch f.attendance a
            join fetch a.session s
            join fetch s.trainingType t
            join fetch a.employee e
            order by s.dateFrom desc, e.empNo asc
            """)
    List<Feedback> findAllDetailed();
}
