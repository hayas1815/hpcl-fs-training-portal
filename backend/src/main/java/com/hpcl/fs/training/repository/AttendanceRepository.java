package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.Attendance;
import com.hpcl.fs.training.domain.AttendanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends JpaRepository<Attendance, String> {

    List<Attendance> findBySessionId(String sessionId);

    Optional<Attendance> findBySessionIdAndEmployeeEmpNo(String sessionId, String empNo);

    List<Attendance> findBySessionIdIn(Collection<String> sessionIds);

    long countByStatus(AttendanceStatus status);

    boolean existsByEmployeeId(String employeeId);

    @Query("""
            select a from Attendance a
            join fetch a.employee e
            join fetch a.session s
            where s.trainingType.id = :typeId and a.status = :status and s.dateFrom <= :asOn
            """)
    List<Attendance> findForPending(@Param("typeId") String typeId,
                                    @Param("status") AttendanceStatus status,
                                    @Param("asOn") LocalDate asOn);

    @Query("""
            select a from Attendance a
            join fetch a.session s
            where a.employee.empNo = :empNo and a.status = :status
              and s.dateFrom between :from and :to
            order by s.dateFrom asc, s.createdAt asc
            """)
    List<Attendance> findForEmployeeReport(@Param("empNo") String empNo,
                                           @Param("status") AttendanceStatus status,
                                           @Param("from") LocalDate from,
                                           @Param("to") LocalDate to);

    @Query("""
            select a from Attendance a
            join fetch a.employee e
            join fetch a.session s
            where s.trainingType.id = :typeId and a.status = :status and s.dateFrom <= :to
            order by e.empNo asc, s.dateFrom asc
            """)
    List<Attendance> findForTrainingReport(@Param("typeId") String typeId,
                                           @Param("status") AttendanceStatus status,
                                           @Param("to") LocalDate to);
}
