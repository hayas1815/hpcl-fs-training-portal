package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.NotificationRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, String> {
    List<NotificationRecord> findAllByOrderByCreatedAtDesc();
    List<NotificationRecord> findByEmployeeNoOrderByCreatedAtDesc(String employeeNo);
}
