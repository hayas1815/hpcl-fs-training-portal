package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.AssessmentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttempt, String> {

    Optional<AssessmentAttempt> findByAttendanceId(String attendanceId);

    List<AssessmentAttempt> findByAttendanceIdOrderByStartedAtAsc(String attendanceId);

    Optional<AssessmentAttempt> findTopByAttendanceIdOrderByStartedAtDesc(String attendanceId);

    long countByAttendanceId(String attendanceId);

    boolean existsByAttendanceId(String attendanceId);

    long countByQuestionIdsContaining(String questionId);

    List<AssessmentAttempt> findByAttendanceIdIn(Collection<String> attendanceIds);

    void deleteByAttendanceId(String attendanceId);

    void deleteByAttendanceIdIn(Collection<String> attendanceIds);
}
