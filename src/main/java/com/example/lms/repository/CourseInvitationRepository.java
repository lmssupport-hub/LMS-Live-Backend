package com.example.lms.repository;

import com.example.lms.entity.CourseInvitationEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface CourseInvitationRepository extends JpaRepository<CourseInvitationEntity, Long> {

    interface InvitedLearnerRow {
        Long getUserId();
        String getFirstName();
        String getLastName();
        LocalDateTime getInvitedAt();
    }

    /** Invited learners who have not enrolled yet ("Not Enrolled" rows). Pass an unsorted Pageable. */
    @Query("""
            select i.userId as userId,
                   u.firstName as firstName,
                   u.lastName as lastName,
                   i.invitedAt as invitedAt
            from CourseInvitationEntity i
            join User u on u.id = i.userId
            where i.courseId = :courseId
              and not exists (select 1 from EnrollmentEntity e
                              where e.courseId = i.courseId and e.userId = i.userId)
            order by u.firstName asc, u.lastName asc, i.id asc
            """)
    List<InvitedLearnerRow> findNotEnrolled(@Param("courseId") Long courseId, Pageable pageable);

    @Query("""
            select count(i) from CourseInvitationEntity i
            where i.courseId = :courseId
              and not exists (select 1 from EnrollmentEntity e
                              where e.courseId = i.courseId and e.userId = i.userId)
            """)
    long countNotEnrolled(@Param("courseId") Long courseId);

    @Query("select i.userId from CourseInvitationEntity i where i.courseId = :courseId and i.userId in :userIds")
    List<Long> findInvitedUserIds(@Param("courseId") Long courseId, @Param("userIds") Collection<Long> userIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from CourseInvitationEntity i where i.courseId = :courseId and i.userId in :userIds")
    int deleteByCourseIdAndUserIdIn(@Param("courseId") Long courseId, @Param("userIds") Collection<Long> userIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from CourseInvitationEntity i where i.courseId = :courseId")
    int deleteByCourseId(@Param("courseId") Long courseId);
}