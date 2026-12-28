package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, String> {

    @Query("""
            select a from AuditLog a
            where (:category is null or a.category = :category)
              and (:undoable is null or a.undoable = :undoable)
              and (:query is null
                   or locate(:query, lower(a.summary)) > 0
                   or locate(:query, lower(a.action)) > 0
                   or locate(:query, lower(a.actor)) > 0
                   or locate(:query, lower(coalesce(a.entityLabel, ''))) > 0)
            order by a.occurredAt desc, a.id desc
            """)
    Page<AuditLog> search(@Param("query") String query,
                          @Param("category") String category,
                          @Param("undoable") Boolean undoable,
                          Pageable pageable);
}
