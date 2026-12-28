package com.hpcl.fs.training.service;

import com.hpcl.fs.training.domain.Question;
import com.hpcl.fs.training.domain.TrainingType;
import com.hpcl.fs.training.dto.QuestionDtos;
import com.hpcl.fs.training.repository.QuestionRepository;
import com.hpcl.fs.training.repository.TrainingTypeRepository;
import com.hpcl.fs.training.web.ApiException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Question bank management: add/edit questions and bulk upload a CSV question bank. */
@Service
public class QuestionService {

    public static final String TEMPLATE_HEADER = "question,optionA,optionB,optionC,optionD,correctOption";

    private final QuestionRepository questionRepository;
    private final TrainingTypeRepository trainingTypeRepository;
    private final Validator validator;
    private final AuditService auditService;

    public QuestionService(QuestionRepository questionRepository,
                           TrainingTypeRepository trainingTypeRepository,
                           Validator validator,
                           AuditService auditService) {
        this.questionRepository = questionRepository;
        this.trainingTypeRepository = trainingTypeRepository;
        this.validator = validator;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<QuestionDtos.QuestionDto> list(String trainingTypeId) {
        TrainingType type = requireType(trainingTypeId);
        // Returns the whole bank (active + removed) so the officer can restore removed questions.
        // Participants are only ever served active questions (see AssessmentService).
        return questionRepository.findByTrainingTypeIdOrderByCreatedAtAsc(type.getId()).stream()
                .map(q -> toDto(q, type)).toList();
    }

    @Transactional(readOnly = true)
    public long count(String trainingTypeId) {
        return questionRepository.countByTrainingTypeIdAndActiveTrue(trainingTypeId);
    }

    @Transactional
    public QuestionDtos.QuestionDto create(QuestionDtos.QuestionRequest request) {
        TrainingType type = requireType(request.trainingTypeId());
        Question q = new Question();
        q.setTrainingType(type);
        apply(q, request);
        q.setActive(true);
        Question saved = questionRepository.save(q);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("trainingType", type.getName());
        details.put("questionText", saved.getQuestionText());
        details.put("correctOption", saved.getCorrectOption());
        auditService.record("QUESTION_CREATED", AuditService.CATEGORY_QUESTION, "Question", saved.getId(),
                type.getName(), "Added a question to " + type.getName(), details,
                "QUESTION_CREATE", auditService.snapshotQuestion(saved));
        return toDto(saved, type);
    }

    @Transactional
    public QuestionDtos.QuestionDto update(String id, QuestionDtos.QuestionRequest request) {
        Question q = requireQuestion(id);
        AuditSnapshots.QuestionSnapshot before = auditService.snapshotQuestion(q);
        TrainingType type = requireType(request.trainingTypeId());
        q.setTrainingType(type);
        apply(q, request);
        // Editing a previously removed question brings it back into the active bank.
        q.setActive(true);
        Question saved = questionRepository.save(q);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("trainingType", type.getName());
        details.put("questionText", saved.getQuestionText());
        details.put("correctOption", saved.getCorrectOption());
        auditService.record("QUESTION_UPDATED", AuditService.CATEGORY_QUESTION, "Question", saved.getId(),
                type.getName(), "Updated a question in " + type.getName(), details,
                "QUESTION_UPDATE", before);
        return toDto(saved, type);
    }

    /** Soft delete: the question disappears from the bank but old attempts can still be reviewed. */
    @Transactional
    public void delete(String id) {
        Question q = requireQuestion(id);
        AuditSnapshots.QuestionSnapshot before = auditService.snapshotQuestion(q);
        q.setActive(false);
        questionRepository.save(q);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("trainingType", q.getTrainingType().getName());
        details.put("questionText", q.getQuestionText());
        auditService.record("QUESTION_REMOVED", AuditService.CATEGORY_QUESTION, "Question", q.getId(),
                q.getTrainingType().getName(),
                "Removed a question from " + q.getTrainingType().getName() + " (" + summarize(q.getQuestionText()) + ")",
                details, "QUESTION_DELETE", before);
    }

    private static String summarize(String text) {
        if (text == null) return "";
        String clean = text.trim();
        return clean.length() <= 80 ? clean : clean.substring(0, 77) + "...";
    }

    @Transactional
    public QuestionDtos.QuestionImportResult importCsv(String trainingTypeId, MultipartFile file) {
        TrainingType type = requireType(trainingTypeId);
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please choose a CSV file to upload.");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!filename.endsWith(".csv")) {
            throw ApiException.badRequest("Please upload a .csv file (in Excel use File > Save As > CSV).");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
            if (content.startsWith("\uFEFF")) {
                content = content.substring(1);
            }
        } catch (IOException ex) {
            throw ApiException.badRequest("The uploaded file could not be read.");
        }
        if (content.isBlank()) {
            throw ApiException.badRequest("The uploaded file is empty.");
        }

        Set<String> existing = new HashSet<>();
        for (Question q : questionRepository.findByTrainingTypeIdOrderByCreatedAtAsc(type.getId())) {
            existing.add(q.getQuestionText().trim().toLowerCase(Locale.ROOT));
        }

        int imported = 0;
        List<String> errors = new ArrayList<>();
        List<String> createdIds = new ArrayList<>();
        try (CSVParser parser = csvFormat().parse(new StringReader(content))) {
            if (!hasColumn(parser, "question")) {
                throw ApiException.badRequest("The header row must contain the columns: " + TEMPLATE_HEADER + ". Download the template and keep the header unchanged.");
            }
            for (CSVRecord record : parser) {
                if (isBlankRecord(record)) {
                    continue;
                }
                String qText = value(record, "question");
                try {
                    QuestionDtos.QuestionRequest req = new QuestionDtos.QuestionRequest(
                            type.getId(),
                            value(record, "question"),
                            value(record, "optionA"),
                            value(record, "optionB"),
                            value(record, "optionC"),
                            value(record, "optionD"),
                            value(record, "correctOption").toUpperCase(Locale.ROOT));
                    validate(req);
                    String key = qText.trim().toLowerCase(Locale.ROOT);
                    if (!existing.add(key)) {
                        throw ApiException.badRequest("a question with the same text already exists in this bank.");
                    }
                    Question q = new Question();
                    q.setTrainingType(type);
                    apply(q, req);
                    q.setActive(true);
                    Question saved = questionRepository.save(q);
                    createdIds.add(saved.getId());
                    imported++;
                } catch (ApiException ex) {
                    if (errors.size() < 50) {
                        errors.add("Row " + record.getRecordNumber() + ": " + ex.getMessage());
                    }
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw ApiException.badRequest("The CSV file could not be read. " + ex.getMessage());
        }
        if (imported > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("trainingType", type.getName());
            details.put("imported", imported);
            details.put("errorCount", errors.size());
            auditService.record("QUESTIONS_IMPORTED", AuditService.CATEGORY_QUESTION, "Question", null,
                    type.getName(), "Imported " + imported + " question(s) into " + type.getName(),
                    details, "QUESTION_IMPORT", new AuditSnapshots.QuestionImportUndo(createdIds));
        }
        return new QuestionDtos.QuestionImportResult(imported, errors);
    }

    public String templateCsv() {
        return TEMPLATE_HEADER + "\n"
                + "\"Which gas is commonly used in portable fire extinguishers for electrical fires?\",Carbon dioxide (CO2),Water foam,Compressed air,Sand, A\n";
    }

    private void apply(Question q, QuestionDtos.QuestionRequest req) {
        q.setQuestionText(clean(req.questionText()));
        q.setOptionA(clean(req.optionA()));
        q.setOptionB(clean(req.optionB()));
        q.setOptionC(clean(req.optionC()));
        q.setOptionD(clean(req.optionD()));
        q.setCorrectOption(clean(req.correctOption()).toUpperCase(Locale.ROOT));
    }

    private void validate(QuestionDtos.QuestionRequest req) {
        Set<ConstraintViolation<QuestionDtos.QuestionRequest>> violations = validator.validate(req);
        if (!violations.isEmpty()) {
            throw ApiException.badRequest(violations.iterator().next().getMessage());
        }
    }

    private TrainingType requireType(String id) {
        if (id == null || id.isBlank()) {
            throw ApiException.badRequest("Choose the training programme for this question.");
        }
        return trainingTypeRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Training type not found."));
    }

    private Question requireQuestion(String id) {
        return questionRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Question not found."));
    }

    private QuestionDtos.QuestionDto toDto(Question q, TrainingType type) {
        return new QuestionDtos.QuestionDto(q.getId(), type.getId(), type.getName(), q.getQuestionText(),
                q.getOptionA(), q.getOptionB(), q.getOptionC(), q.getOptionD(), q.getCorrectOption(), q.isActive());
    }

    private static CSVFormat csvFormat() {
        return CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .get();
    }

    private static boolean hasColumn(CSVParser parser, String name) {
        return parser.getHeaderMap().keySet().stream().anyMatch(k -> k != null && k.trim().equalsIgnoreCase(name));
    }

    private static String value(CSVRecord record, String column) {
        if (!record.isMapped(column)) {
            return "";
        }
        String v = record.get(column);
        return v == null ? "" : v.trim();
    }

    private static boolean isBlankRecord(CSVRecord record) {
        for (String v : record) {
            if (v != null && !v.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }
}
