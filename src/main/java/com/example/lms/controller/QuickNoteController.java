package com.example.lms.controller;

import com.example.lms.dto.ApiResponse;
import com.example.lms.dto.QuickNoteDto;
import com.example.lms.service.QuickNoteService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Quick Notes of the content page. Access rules are checked in the service. */
@RestController
@RequestMapping("/api/courses/{courseId}/notes")
@SecurityRequirement(name = "bearerAuth")
public class QuickNoteController {

    private final QuickNoteService noteService;

    public QuickNoteController(QuickNoteService noteService) {
        this.noteService = noteService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<QuickNoteDto.Response>>> list(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success("Notes fetched successfully.", noteService.list(courseId)));
    }

    @PutMapping("/{noteKey}")
    public ResponseEntity<ApiResponse<QuickNoteDto.Response>> save(
            @PathVariable Long courseId,
            @PathVariable String noteKey,
            @Valid @RequestBody QuickNoteDto.Request request) {
        return ResponseEntity.ok(ApiResponse.success("Note saved.", noteService.save(courseId, noteKey, request)));
    }

    @DeleteMapping("/{noteKey}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long courseId, @PathVariable String noteKey) {
        noteService.delete(courseId, noteKey);
        return ResponseEntity.ok(ApiResponse.success("Note deleted."));
    }
}