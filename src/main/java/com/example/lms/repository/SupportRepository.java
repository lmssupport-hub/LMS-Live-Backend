package com.example.lms.repository;
 
import com.example.lms.entity.SupportEntities.SupportSettingsEntity;
import com.example.lms.entity.SupportEntities.SupportTicketEntity;
import com.example.lms.entity.SupportEntities.SupportTicketReplyEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
 
import java.util.List;
import java.util.Optional;
 
/** All Technical Support queries in one place. */
@Repository
@Transactional(readOnly = true)
public class SupportRepository {
 
    @PersistenceContext
    private EntityManager em;
 
    public List<SupportTicketEntity> ticketsOfLearner(Long learnerId) {
        return em.createQuery("SELECT t FROM SupportTicketEntity t WHERE t.learnerId = :id "
                        + "ORDER BY t.createdAt DESC", SupportTicketEntity.class)
                .setParameter("id", learnerId)
                .getResultList();
    }
 
    public List<SupportTicketEntity> ticketsOfOrganization(Long organizationId) {
        return em.createQuery("SELECT t FROM SupportTicketEntity t WHERE t.organizationId = :id "
                        + "ORDER BY t.createdAt DESC", SupportTicketEntity.class)
                .setParameter("id", organizationId)
                .getResultList();
    }
 
    public Optional<SupportTicketEntity> ticket(Long id, Long organizationId) {
        return Optional.ofNullable(em.find(SupportTicketEntity.class, id))
                .filter(t -> t.getOrganizationId().equals(organizationId));
    }
 
    public Optional<SupportTicketEntity> ticketByRequest(Long learnerId, String clientRequestId) {
        return em.createQuery("SELECT t FROM SupportTicketEntity t WHERE t.learnerId = :learnerId "
                        + "AND t.clientRequestId = :requestId", SupportTicketEntity.class)
                .setParameter("learnerId", learnerId)
                .setParameter("requestId", clientRequestId)
                .getResultStream()
                .findFirst();
    }
 
    public List<SupportTicketReplyEntity> replies(Long ticketId) {
        return em.createQuery("SELECT r FROM SupportTicketReplyEntity r WHERE r.ticketId = :id "
                        + "ORDER BY r.createdAt", SupportTicketReplyEntity.class)
                .setParameter("id", ticketId)
                .getResultList();
    }
 
    public Optional<SupportTicketReplyEntity> reply(Long replyId, Long ticketId) {
        return Optional.ofNullable(em.find(SupportTicketReplyEntity.class, replyId))
                .filter(r -> r.getTicketId().equals(ticketId));
    }
 
    public Optional<SupportSettingsEntity> settings(Long organizationId) {
        return Optional.ofNullable(em.find(SupportSettingsEntity.class, organizationId));
    }
 
    /** merge() inserts a new row or updates an existing one; flush() surfaces duplicates at once. */
    @Transactional
    public <T> T save(T entity) {
        T saved = em.merge(entity);
        em.flush();
        return saved;
    }
}
 