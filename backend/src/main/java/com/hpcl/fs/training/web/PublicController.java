package com.hpcl.fs.training.web;

import com.hpcl.fs.training.dto.PublicDtos;
import com.hpcl.fs.training.service.AssessmentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public participant endpoints, reached through the online link shared by the F&S officer. */
@RestController
@RequestMapping("/api/public/sessions/{token}")
public class PublicController {

    private final AssessmentService assessmentService;

    public PublicController(AssessmentService assessmentService) {
        this.assessmentService = assessmentService;
    }

    @GetMapping
    public PublicDtos.PublicSessionDto session(@PathVariable String token) {
        return assessmentService.getPublicSession(token);
    }

    @PostMapping("/verify")
    public PublicDtos.ParticipantStateDto verify(@PathVariable String token,
                                                 @Valid @RequestBody PublicDtos.VerifyRequest request) {
        return assessmentService.verify(token, request.empNo());
    }

    @PostMapping("/assessment/start")
    public PublicDtos.AssessmentStartDto start(@PathVariable String token,
                                               @Valid @RequestBody PublicDtos.VerifyRequest request) {
        return assessmentService.startAssessment(token, request.empNo());
    }

    @PostMapping("/assessment/submit")
    public PublicDtos.AssessmentResultDto submit(@PathVariable String token,
                                                 @Valid @RequestBody PublicDtos.SubmitAssessmentRequest request) {
        return assessmentService.submitAssessment(token, request);
    }

    @PostMapping("/feedback")
    public PublicDtos.FeedbackThanksDto feedback(@PathVariable String token,
                                                 @Valid @RequestBody PublicDtos.FeedbackRequest request) {
        return assessmentService.submitFeedback(token, request);
    }
}
