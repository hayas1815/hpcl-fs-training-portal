package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.TrainingSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TrainingSessionRepository extends JpaRepository<TrainingSession, String> {

    List<TrainingSession> findAllByOrderByDateFromDescCreatedAtDesc();

    @Query("select s from TrainingSession s where s.dateFrom between :from and :to order by s.dateFrom desc, s.createdAt desc")
    List<TrainingSession> findInRange(@Param("from") LocalDate from, @Param("to") LocalDate to);

    Optional<TrainingSession> findByAccessToken(String accessToken);

    boolean existsByAccessToken(String accessToken);

    boolean existsByTrainingTypeId(String trainingTypeId);

    List<TrainingSession> findBySessionCodeStartingWith(String prefix);

    @Query("select s from TrainingSession s where s.dateFrom <= :asOn")
    List<TrainingSession> findUpTo(@Param("asOn") LocalDate asOn);
}
