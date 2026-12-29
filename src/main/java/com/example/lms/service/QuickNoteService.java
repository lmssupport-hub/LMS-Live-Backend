package com.example.lms.service;

import com.example.lms.dto.QuickNoteDto;
import com.example.lms.entity.QuickNoteEntity;
import com.example.lms.exception.ApiException;
import com.example.lms.repository.QuickNoteRepository;
import com.example.lms.repository.SectionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/** Every query is filtered by the signed-in user, so nobody can see or change another user's notes. */
@Service
public class QuickNoteService {

    private static final int MAX_NOTES_PER_COURSE = 200;
    private static final Pattern NOTE_KEY = Pattern.compile("[A-Za-z0-9-]{1,40}");

    private final QuickNoteRepository repository;
    private final SectionRepository sectionRepository;
    private final CourseAccessService courseAccess;

    public QuickNoteService(QuickNoteRepository repository,
                            SectionRepository sectionRepository,
                            CourseAccessService courseAccess) {
        this.repository = repository;
        this.sectionRepository = sectionRepository;
        this.courseAccess = courseAccess;
    }

    @Transactional(readOnly = true)
    public List<QuickNoteDto.Response> list(Long courseId) {
        Long userId = requireUserId(courseId);
        return repository.findByUserIdAndCourseIdOrderByUpdatedAtDesc(userId, courseId)
                .stream().map(this::toResponse).toList();
    }

    @Transactional
    public QuickNoteDto.Response save(Long courseId, String noteKey, QuickNoteDto.Request request) {
        Long userId = requireUserId(courseId);
        if (!NOTE_KEY.matcher(noteKey).matches()) {
            throw new ApiException("Invalid note id.", HttpStatus.BAD_REQUEST);
        }
        QuickNoteEntity note = repository.findByUserIdAndCourseIdAndNoteKey(userId, courseId, noteKey)
                .orElseGet(() -> {
                    if (repository.countByUserIdAndCourseId(userId, courseId) >= MAX_NOTES_PER_COURSE) {
                        throw new ApiException("You have reached the note limit for this course.",
                                HttpStatus.BAD_REQUEST);
                    }
                    QuickNoteEntity created = new QuickNoteEntity();
                    created.setUserId(userId);
                    created.setCourseId(courseId);
                    created.setNoteKey(noteKey);
                    // a section of another course (or a deleted one) is simply not stored
                    Long sectionId = request.sectionId();
                    if (sectionId != null && sectionRepository.findByIdAndCourseId(sectionId, courseId).isPresent()) {
                        created.setSectionId(sectionId);
                    }
                    return created;
                });
        note.setContent(request.text());
        note.setUpdatedAt(Instant.now());
        return toResponse(repository.save(note));
    }

    /** Deleting a note that does not exist is not an error. */
    @Transactional
    public void delete(Long courseId, String noteKey) {
        Long userId = requireUserId(courseId);
        repository.findByUserIdAndCourseIdAndNoteKey(userId, courseId, noteKey).ifPresent(repository::delete);
    }

    private Long requireUserId(Long courseId) {
        courseAccess.requireReadableCourse(courseId);
        return courseAccess.currentUser().getId();
    }

    private QuickNoteDto.Response toResponse(QuickNoteEntity n) {
        return new QuickNoteDto.Response(n.getNoteKey(), n.getSectionId(), n.getContent(),
                n.getUpdatedAt().toEpochMilli());
    }
}