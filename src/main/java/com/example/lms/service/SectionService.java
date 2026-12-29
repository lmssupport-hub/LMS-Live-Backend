package com.example.lms.service;

import com.example.lms.dto.SectionDto;
import com.example.lms.entity.CourseEntity;
import com.example.lms.entity.SectionEntity;
import com.example.lms.repository.SectionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class SectionService {

    // Section Name rule: 3..100 CHARACTERS. Keep in sync with organize-sections.ts (MIN_CHARS / MAX_CHARS).
    private static final int MIN_NAME_CHARS = 3;
    private static final int MAX_NAME_CHARS = 100;

    private final SectionRepository sectionRepository;
    private final CourseAccessService courseAccess;

    private final ContentProgressService contentProgress;

    public SectionService(SectionRepository sectionRepository, CourseAccessService courseAccess,
                          ContentProgressService contentProgress) {
        this.contentProgress = contentProgress;
        this.sectionRepository = sectionRepository;
        this.courseAccess = courseAccess;
    }

    @Transactional
    public SectionDto.SectionResponse createSection(Long courseId, SectionDto.SectionRequest request) {
        CourseEntity course = getCourseOrThrow(courseId);

        String name = validateAndNormalizeName(request.getName());

        if (sectionRepository.existsByCourseIdAndNameIgnoreCase(courseId, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A section with the same name already exists in this course.");
        }

        Integer maxOrder = sectionRepository.findMaxOrderByCourseId(courseId);
        int nextOrder = (maxOrder == null ? 0 : maxOrder) + 1;

        SectionEntity section = SectionEntity.builder()
                .course(course)
                .name(name)
                .sectionOrder(nextOrder)
                .build();

        return toResponse(sectionRepository.save(section));
    }

    @Transactional(readOnly = true)
    public List<SectionDto.SectionResponse> getAllSections(Long courseId, boolean withSubSections) {
        courseAccess.requireReadableCourse(courseId);
        return sectionRepository.findByCourseIdOrderBySectionOrderAsc(courseId)
                .stream()
                .map(section -> {
                    SectionDto.SectionResponse response = toResponse(section);
                    if (withSubSections) {
                        response.setSubSections(subSectionsOf(section.getId()));
                    }
                    return response;
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public SectionDto.SectionResponse getSectionById(Long courseId, Long sectionId) {
        courseAccess.requireReadableCourse(courseId);
        return toResponse(getSectionOrThrow(courseId, sectionId));
    }

    @Transactional
    public SectionDto.SectionResponse updateSection(Long courseId, Long sectionId, SectionDto.SectionRequest request) {
        SectionEntity section = getSectionOrThrow(courseId, sectionId);
        String name = validateAndNormalizeName(request.getName());

        if (sectionRepository.existsByCourseIdAndNameIgnoreCaseAndIdNot(courseId, name, sectionId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A section with the same name already exists in this course.");
        }

        section.setName(name);
        return toResponse(sectionRepository.save(section));
    }

    @Transactional
    public void deleteSection(Long courseId, Long sectionId) {
        SectionEntity section = getSectionOrThrow(courseId, sectionId);

        sectionRepository.delete(section);

        List<SectionEntity> remaining = sectionRepository.findByCourseIdOrderBySectionOrderAsc(courseId);
        int order = 1;
        for (SectionEntity s : remaining) {
            if (!s.getSectionOrder().equals(order)) {
                s.setSectionOrder(order);
            }
            order++;
        }
        sectionRepository.saveAll(remaining);
    }

    @Transactional
    public List<SectionDto.SectionResponse> reorderSections(Long courseId, SectionDto.ReorderRequest request) {
        getCourseOrThrow(courseId);
        long total = sectionRepository.countByCourseId(courseId);
        if (total < 2) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Reordering requires at least two sections in the course.");
        }

        List<SectionEntity> allSections = sectionRepository.findByCourseIdOrderBySectionOrderAsc(courseId);
        Map<Long, SectionEntity> byId = allSections.stream()
                .collect(Collectors.toMap(SectionEntity::getId, s -> s));

        for (SectionDto.ReorderItem item : request.getItems()) {
            SectionEntity section = byId.get(item.getSectionId());
            if (section == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Section not found with id: " + item.getSectionId() + " in course: " + courseId);
            }
            section.setSectionOrder(item.getNewOrder());
        }

        List<SectionEntity> saved = sectionRepository.saveAll(allSections);
        saved.sort((a, b) -> a.getSectionOrder().compareTo(b.getSectionOrder()));
        return saved.stream().map(this::toResponse).toList();
    }

    // ---------- helpers ----------

    private CourseEntity getCourseOrThrow(Long courseId) {
        // CHANGED: only a course of the caller's own organization (404 otherwise).
        return courseAccess.requireCourseInOrganization(courseId);
    }

    private SectionEntity getSectionOrThrow(Long courseId, Long sectionId) {
        courseAccess.requireCourseInOrganization(courseId);
        return sectionRepository.findByIdAndCourseId(sectionId, courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Section not found with id: " + sectionId + " in course: " + courseId));
    }

    /** Same items that learner progress counts: e-books, multimedia, then quizzes that have questions. */
    private List<SectionDto.SubSection> subSectionsOf(Long sectionId) {
        return contentProgress.itemsOfSection(sectionId, Map.of()).stream()
                .map(i -> new SectionDto.SubSection(i.getItemId(), i.getName(), i.getItemType()))
                .toList();
    }

    private String validateAndNormalizeName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section Name is required.");
        }
        // CHANGED: character-based minimum instead of word-based.
        if (name.length() < MIN_NAME_CHARS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Section Name must be at least " + MIN_NAME_CHARS + " characters.");
        }
        if (name.length() > MAX_NAME_CHARS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Section Name must not exceed " + MAX_NAME_CHARS + " characters.");
        }
        return name;
    }

    private SectionDto.SectionResponse toResponse(SectionEntity s) {
        return SectionDto.SectionResponse.builder()
                .id(s.getId())
                .courseId(s.getCourse().getId())
                .name(s.getName())
                .sectionOrder(s.getSectionOrder())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}