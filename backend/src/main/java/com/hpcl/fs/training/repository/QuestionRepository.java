package com.hpcl.fs.training.repository;

import com.hpcl.fs.training.domain.Question;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QuestionRepository extends JpaRepository<Question, String> {

    List<Question> findByTrainingTypeIdAndActiveTrueOrderByCreatedAtAsc(String trainingTypeId);

    List<Question> findByTrainingTypeIdOrderByCreatedAtAsc(String trainingTypeId);

    long countByTrainingTypeIdAndActiveTrue(String trainingTypeId);
}
