package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.TrainingType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TrainingTypeRepository extends JpaRepository<TrainingType, String> {
    Optional<TrainingType> findByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCase(String name);

    List<TrainingType> findAllByOrderBySortOrderAscCreatedAtAsc();

    List<TrainingType> findByRecurringReportTrueAndActiveTrueOrderBySortOrderAsc();
}
