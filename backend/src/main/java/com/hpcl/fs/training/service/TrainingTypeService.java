package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.dto.TrainingTypeDtos;
import com.hpcl.fs.training.repository.QuestionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Training programme master: standard list, frequency rules and officer-added custom programmes. */
@Service
public class TrainingTypeService {

    private final TrainingTypeRepository typeRepository;
    private final QuestionRepository questionRepository;
    private final AuditService auditService;

    public TrainingTypeService(TrainingTypeRepository typeRepository, QuestionRepository questionRepository,
                               AuditService auditService) {
        this.typeRepository = typeRepository;
        this.questionRepository = questionRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<TrainingTypeDtos.TrainingTypeDto> list() {
        return typeRepository.findAllByOrderBySortOrderAscCreatedAtAsc().stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public TrainingTypeDtos.TrainingTypeDto get(String id) {
        return toDto(require(id));
    }

    @Transactional
    public TrainingTypeDtos.TrainingTypeDto create(TrainingTypeDtos.TrainingTypeRequest request) {
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty()) {
            throw ApiException.badRequest("Training name is required.");
        }
        if (typeRepository.existsByNameIgnoreCase(name)) {
            throw ApiException.conflict("A training type named \"" + name + "\" already exists.");
        }
        if (request.recurringReport() && request.frequencyMonths() == null) {
            throw ApiException.badRequest("Enter a frequency (in months) to include this training in the pending compliance list.");
        }
        TrainingType type = new TrainingType();
        type.setName(name);
        type.setFrequencyMonths(request.frequencyMonths());
        type.setRecurringReport(request.recurringReport() && request.frequencyMonths() != null);
        type.setApplicableDepartments(cleanDepartments(request.applicableDepartments(), request.recurringReport()));
        type.setCustom(true);
        type.setActive(request.active() == null || request.active());
        int maxOrder = typeRepository.findAll().stream().mapToInt(TrainingType::getSortOrder).max().orElse(0);
        type.setSortOrder(maxOrder + 1);
        TrainingType saved = typeRepository.save(type);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("name", saved.getName());
        details.put("frequencyMonths", saved.getFrequencyMonths());
        details.put("recurringReport", saved.isRecurringReport());
        details.put("applicableDepartments", splitDepartments(saved.getApplicableDepartments()));
        auditService.record("TRAINING_TYPE_CREATED", AuditService.CATEGORY_TRAINING_TYPE, "TrainingType",
                saved.getId(), saved.getName(), "Added training programme \"" + saved.getName() + "\"",
                details, "TRAINING_TYPE_CREATE", auditService.snapshotTrainingType(saved));
        return toDto(saved);
    }

    @Transactional
    public TrainingTypeDtos.TrainingTypeDto update(String id, TrainingTypeDtos.TrainingTypeRequest request) {
        TrainingType type = require(id);
        AuditSnapshots.TrainingTypeSnapshot before = auditService.snapshotTrainingType(type);
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty()) {
            throw ApiException.badRequest("Training name is required.");
        }
        if (type.isOther() && !type.getName().equals(name)) {
            throw ApiException.badRequest("\"Other training\" is a fixed option (it reveals the custom training name field) and cannot be renamed.");
        }
        if (!type.getName().equalsIgnoreCase(name) && typeRepository.existsByNameIgnoreCase(name)) {
            throw ApiException.conflict("A training type named \"" + name + "\" already exists.");
        }
        if (request.recurringReport() && request.frequencyMonths() == null) {
            throw ApiException.badRequest("Enter a frequency (in months) to include this training in the pending compliance list.");
        }
        type.setName(name);
        type.setFrequencyMonths(request.frequencyMonths());
        type.setRecurringReport(request.recurringReport() && request.frequencyMonths() != null);
        type.setApplicableDepartments(cleanDepartments(request.applicableDepartments(), request.recurringReport()));
        if (request.active() != null) {
            if (!request.active() && type.isOther()) {
                throw ApiException.badRequest("\"Other training\" is required for custom training names and cannot be deactivated.");
            }
            type.setActive(request.active());
        }
        TrainingType saved = typeRepository.save(type);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("name", saved.getName());
        details.put("frequencyMonths", saved.getFrequencyMonths());
        details.put("recurringReport", saved.isRecurringReport());
        details.put("applicableDepartments", splitDepartments(saved.getApplicableDepartments()));
        details.put("active", saved.isActive());
        auditService.record("TRAINING_TYPE_UPDATED", AuditService.CATEGORY_TRAINING_TYPE, "TrainingType",
                saved.getId(), saved.getName(), "Updated training programme \"" + saved.getName() + "\"",
                details, "TRAINING_TYPE_UPDATE", before);
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public TrainingType require(String id) {
        return typeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Training type not found."));
    }

    private TrainingTypeDtos.TrainingTypeDto toDto(TrainingType t) {
        return new TrainingTypeDtos.TrainingTypeDto(
                t.getId(), t.getName(), t.getFrequencyMonths(), t.isRecurringReport(),
                splitDepartments(t.getApplicableDepartments()),
                t.isCustom(), t.isActive(), t.isOther(), questionRepository.countByTrainingTypeIdAndActiveTrue(t.getId()));
    }

    static List<String> splitDepartments(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(csv.split(",")).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    private static String cleanDepartments(List<String> departments, boolean recurring) {
        if (!recurring || departments == null || departments.isEmpty()) {
            return null;
        }
        String joined = departments.stream().filter(d -> d != null && !d.isBlank()).map(String::trim).distinct().reduce((a, b) -> a + "," + b).orElse("");
        if (joined.isEmpty()) {
            return null;
        }
        // Guard against overly long values for the 500-char column.
        if (joined.length() > 500) {
            throw ApiException.badRequest("The list of applicable departments is too long.");
        }
        return joined;
    }
}
