package com.hpcl.fs.training.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Audit log and undo payloads. */
public final class AuditDtos {
    private AuditDtos() {
    }

    public record AuditLogDto(
            String id,
            LocalDateTime occurredAt,
            String actor,
            String action,
            String category,
            String entityType,
            String entityId,
            String entityLabel,
            String summary,
            Object details,
            boolean undoable,
            boolean undone,
            LocalDateTime undoneAt,
            String undoneBy,
            boolean canUndo) {
    }

    public record AuditPageDto(
            List<AuditLogDto> content,
            long totalElements,
            int page,
            int size,
            int totalPages) {
    }

    public record UndoResponse(String message, AuditLogDto log) {
    }
}
