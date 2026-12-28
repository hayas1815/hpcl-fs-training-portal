package com.hpcl.fs.training.web;

import com.hpcl.fs.training.dto.AuditDtos;
import com.hpcl.fs.training.service.AuditService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Audit log browsing and undo endpoints. */
@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public AuditDtos.AuditPageDto list(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) String category,
                                       @RequestParam(required = false) Boolean undoable,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return auditService.search(q, category, undoable, page, size);
    }

    @PostMapping("/{id}/undo")
    public AuditDtos.UndoResponse undo(@PathVariable String id) {
        return auditService.undo(id);
    }
}
