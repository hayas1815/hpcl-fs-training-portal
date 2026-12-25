package com.hpcl.fs.training.web;

import com.hpcl.fs.training.dto.SessionDtos;
import com.hpcl.fs.training.service.SessionService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @GetMapping
    public List<SessionDtos.SessionSummaryDto> list() {
        return sessionService.list();
    }

    @GetMapping("/{id}")
    public SessionDtos.SessionDetailDto get(@PathVariable String id) {
        return sessionService.get(id);
    }

    @PostMapping
    public SessionDtos.SessionDetailDto create(@Valid @RequestBody SessionDtos.SessionRequest request,
                                               Authentication authentication) {
        return sessionService.create(request, authentication.getName());
    }

    @PutMapping("/{id}")
    public SessionDtos.SessionDetailDto update(@PathVariable String id,
                                               @Valid @RequestBody SessionDtos.SessionRequest request) {
        return sessionService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(@PathVariable String id) {
        sessionService.delete(id);
        return Map.of("message", "Training session deleted.");
    }

    @PatchMapping("/{id}/assessment-open")
    public SessionDtos.SessionDetailDto setAssessmentOpen(@PathVariable String id,
                                                         @RequestBody SessionDtos.ToggleAssessmentRequest request) {
        return sessionService.setAssessmentOpen(id, request.open());
    }

    @PostMapping("/{id}/attendance")
    public SessionDtos.AddAttendanceResult addAttendance(@PathVariable String id,
                                                         @Valid @RequestBody SessionDtos.AddAttendanceRequest request) {
        return sessionService.addAttendance(id, request.empNos());
    }

    @DeleteMapping("/{id}/attendance/{attendanceId}")
    public SessionDtos.SessionDetailDto removeAttendance(@PathVariable String id, @PathVariable String attendanceId) {
        return sessionService.removeAttendance(id, attendanceId);
    }

    @PostMapping("/{id}/attendance/{attendanceId}/reset-attempt")
    public SessionDtos.SessionDetailDto resetAttempt(@PathVariable String id, @PathVariable String attendanceId) {
        return sessionService.resetAttempt(id, attendanceId);
    }
}
