package com.hpcl.fs.training.web;

import com.hpcl.fs.training.dto.QuestionDtos;
import com.hpcl.fs.training.service.QuestionService;
import jakarta.validation.Valid;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/questions")
public class QuestionController {

    private final QuestionService questionService;

    public QuestionController(QuestionService questionService) {
        this.questionService = questionService;
    }

    @GetMapping
    public List<QuestionDtos.QuestionDto> list(@RequestParam String trainingTypeId) {
        return questionService.list(trainingTypeId);
    }

    @PostMapping
    public QuestionDtos.QuestionDto create(@Valid @RequestBody QuestionDtos.QuestionRequest request) {
        return questionService.create(request);
    }

    @PutMapping("/{id}")
    public QuestionDtos.QuestionDto update(@PathVariable String id, @Valid @RequestBody QuestionDtos.QuestionRequest request) {
        return questionService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable String id) {
        questionService.delete(id);
        return Map.of("message", "Question removed from the bank.");
    }

    @PostMapping("/import")
    public QuestionDtos.QuestionImportResult importCsv(@RequestParam String trainingTypeId,
                                                        @RequestParam("file") MultipartFile file) {
        return questionService.importCsv(trainingTypeId, file);
    }

    @GetMapping("/template")
    public ResponseEntity<ByteArrayResource> template() {
        byte[] bytes = questionService.templateCsv().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("question_bank_template.csv").build().toString())
                .body(new ByteArrayResource(bytes));
    }
}
