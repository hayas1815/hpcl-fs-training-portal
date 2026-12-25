package com.hpcl.fs.training.web;

import com.hpcl.fs.training.dto.TrainingTypeDtos;
import com.hpcl.fs.training.service.TrainingTypeService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/training-types")
public class TrainingTypeController {

    private final TrainingTypeService trainingTypeService;

    public TrainingTypeController(TrainingTypeService trainingTypeService) {
        this.trainingTypeService = trainingTypeService;
    }

    @GetMapping
    public List<TrainingTypeDtos.TrainingTypeDto> list() {
        return trainingTypeService.list();
    }

    @PostMapping
    public TrainingTypeDtos.TrainingTypeDto create(@Valid @RequestBody TrainingTypeDtos.TrainingTypeRequest request) {
        return trainingTypeService.create(request);
    }

    @PutMapping("/{id}")
    public TrainingTypeDtos.TrainingTypeDto update(@PathVariable String id,
                                                   @Valid @RequestBody TrainingTypeDtos.TrainingTypeRequest request) {
        return trainingTypeService.update(id, request);
    }
}
