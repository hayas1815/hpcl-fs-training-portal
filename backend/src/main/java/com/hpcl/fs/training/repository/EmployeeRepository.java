package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, String> {

    Optional<Employee> findByEmpNo(String empNo);

    boolean existsByEmpNo(String empNo);

    List<Employee> findByEmpNoIn(Collection<String> empNos);

    List<Employee> findByActiveTrueOrderByDepartmentAscEmpNoAsc();

    List<Employee> findByActiveTrueAndDepartmentOrderByEmpNoAsc(String department);

    // NOTE: Every query below is Oracle-safe: no `= ''` comparisons and no `LIKE ... ESCAPE ''`
    // (Oracle treats '' as NULL and H2 Oracle-mode inherits that). Blank searches use findActive instead.
    @Query("""
            select e from Employee e
            where e.active = true
              and (:department is null or e.department = :department)
            order by e.empNo
            """)
    Page<Employee> findActive(@Param("department") String department, Pageable pageable);

    @Query("""
            select e from Employee e
            where e.active = true
              and (locate(lower(:q), lower(e.empNo)) > 0
                or locate(lower(:q), lower(e.name)) > 0)
              and (:department is null or e.department = :department)
            order by e.empNo
            """)
    Page<Employee> search(@Param("q") String q, @Param("department") String department, Pageable pageable);

    @Query("""
            select e from Employee e
            where e.active = true
              and (locate(lower(:q), lower(e.empNo)) > 0
                or locate(lower(:q), lower(e.name)) > 0)
            order by e.empNo
            """)
    List<Employee> quickSearch(@Param("q") String q, Pageable pageable);

    @Query("select distinct e.department from Employee e where e.active = true order by e.department")
    List<String> findDistinctDepartments();
}
