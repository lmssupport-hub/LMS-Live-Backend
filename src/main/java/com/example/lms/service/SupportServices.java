package com.example.lms.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import com.example.lms.dto.SupportDto;
import com.example.lms.entity.SupportEntities.SupportSettingsEntity;
import com.example.lms.entity.SupportEntities.SupportTicketEntity;
import com.example.lms.entity.SupportEntities.SupportTicketReplyEntity;
import com.example.lms.entity.SupportEntities.SupportTicketStatus;
import com.example.lms.entity.User;
import com.example.lms.exception.ApiException;
import com.example.lms.repository.SupportRepository;
import com.example.lms.repository.UserRepository;
import com.example.lms.util.AfterCommit;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.HtmlUtils;

/** All Technical Support service classes in one file (static nested classes). */
public class SupportServices {

    private SupportServices() {
    }

    @Service
    @RequiredArgsConstructor
    public static class TicketService {

        private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");
        private static final HttpStatus INVALID = HttpStatus.valueOf(422);

        private final SupportRepository support;
        private final UserRepository users;
        private final CourseAccessService courseAccess;
        private final AttachmentStorageService storage;
        private final MailService mail;

        // ---------- learner ----------

        public List<SupportDto.Ticket> myTickets() {
            User learner = requireLearner();
            return support.ticketsOfLearner(learner.getId())
                    .stream().map(this::toTicket).toList();
        }

        /**
         * Not @Transactional on purpose: the save commits on its own, so a duplicate submission that
         * loses the race is caught here and answered with the ticket that won.
         */
        public SupportDto.Ticket create(String subject, String description, String clientRequestId,
                                        MultipartFile file) {
            User learner = requireLearner();
            String cleanSubject = checkText(subject, 3, 100, "Please enter a subject.",
                    "Subject must contain at least 3 characters", "Subject cannot exceed 100 characters");
            String cleanDescription = checkText(description, 10, 1000, "Please describe your issue.",
                    "Description must contain at least 10 characters.",
                    "Description cannot exceed 1,000 characters.");
            if (clientRequestId == null || !REQUEST_ID.matcher(clientRequestId).matches()) {
                throw new ApiException("Invalid request. Please refresh and try again.", INVALID);
            }

            Optional<SupportTicketEntity> existing =
                    support.ticketByRequest(learner.getId(), clientRequestId);
            if (existing.isPresent()) {
                return toTicket(existing.get());
            }

            AttachmentStorageService.Stored stored =
                    file == null || file.isEmpty() ? null : storage.store(file);

            SupportTicketEntity ticket = new SupportTicketEntity();
            ticket.setLearnerId(learner.getId());
            ticket.setOrganizationId(PackageService.resolveOwnerId(learner));
            ticket.setSubject(cleanSubject);
            ticket.setDescription(cleanDescription);
            ticket.setClientRequestId(clientRequestId);
            ticket.setAttachmentUrl(stored == null ? null : stored.url());
            ticket.setCreatedAt(Instant.now());
            ticket.setUpdatedAt(ticket.getCreatedAt());

            try {
                ticket = support.save(ticket);
            } catch (DataIntegrityViolationException e) {
                storage.delete(stored);
                return support.ticketByRequest(learner.getId(), clientRequestId)
                        .map(this::toTicket)
                        .orElseThrow(() -> e);
            }
            notifyHandlers(ticket, learner);
            return toTicket(ticket);
        }

        public SupportDto.Contact contact() {
            User learner = requireLearner();
            Long organizationId = PackageService.resolveOwnerId(learner);
            boolean enabled = support.settings(organizationId)
                    .map(SupportSettingsEntity::isContactEnabled).orElse(false);
            if (!enabled) {
                return new SupportDto.Contact(false, false, null, null);
            }
            String phone = users.findById(organizationId)
                    .filter(this::isUsable)
                    .map(TicketService::dialNumber)
                    .orElse(null);
            return new SupportDto.Contact(true, phone != null, phone,
                    phone != null ? null : "Support contact is not available right now. Please submit a ticket.");
        }

        // ---------- admin / instructor ----------

        public List<SupportDto.TicketDetail> allTickets() {
            User handler = requireHandler();
            return support.ticketsOfOrganization(PackageService.resolveOwnerId(handler))
                    .stream().map(this::toDetail).toList();
        }

        public SupportDto.Reply reply(Long ticketId, String message) {
            User handler = requireHandler();
            SupportTicketEntity ticket = requireTicket(ticketId, handler);
            if (ticket.getStatus() == SupportTicketStatus.RESOLVED) {
                throw new ApiException("This ticket is already resolved.", HttpStatus.CONFLICT);
            }
            SupportTicketReplyEntity reply = new SupportTicketReplyEntity();
            reply.setTicketId(ticket.getId());
            reply.setSenderId(handler.getId());
            reply.setMessage(message.trim());
            reply.setCreatedAt(Instant.now());
            reply = support.save(reply);

            ticket.setStatus(SupportTicketStatus.AWAITING_REPLY);
            ticket.setUpdatedAt(Instant.now());
            support.save(ticket);

            return toReply(deliver(ticket, reply, handler));
        }

        public SupportDto.Reply resend(Long ticketId, Long replyId) {
            User handler = requireHandler();
            SupportTicketEntity ticket = requireTicket(ticketId, handler);
            SupportTicketReplyEntity reply = support.reply(replyId, ticket.getId())
                    .orElseThrow(() -> new ApiException("Reply not found.", HttpStatus.NOT_FOUND));
            return toReply(deliver(ticket, reply, handler));
        }

        public void resolve(Long ticketId) {
            SupportTicketEntity ticket = requireTicket(ticketId, requireHandler());
            ticket.setStatus(SupportTicketStatus.RESOLVED);
            ticket.setUpdatedAt(Instant.now());
            support.save(ticket);
        }

        // ---------- settings (company admin only) ----------

        public SupportDto.Settings getSettings() {
            User admin = requireAdmin();
            return support.settings(admin.getId())
                    .map(s -> new SupportDto.Settings(s.isContactEnabled(), s.getHandlerIds()))
                    .orElseGet(() -> new SupportDto.Settings(false, Set.of()));
        }

        public SupportDto.Settings saveSettings(SupportDto.Settings request) {
            User admin = requireAdmin();
            Set<Long> ids = request.instructorIds() == null ? Set.of() : request.instructorIds();
            for (Long id : ids) {
                users.findById(id)
                        .filter(u -> admin.getId().equals(u.getCompanyAdminId()))
                        .filter(u -> "INSTRUCTOR".equalsIgnoreCase(u.getRole()))
                        .filter(this::isUsable)
                        .orElseThrow(() -> new ApiException("Please select valid instructors.", INVALID));
            }
            SupportSettingsEntity entity = support.settings(admin.getId()).orElseGet(() -> {
                SupportSettingsEntity created = new SupportSettingsEntity();
                created.setOrganizationId(admin.getId());
                return created;
            });
            entity.setContactEnabled(request.contactEnabled());
            entity.setHandlerIds(new HashSet<>(ids));
            support.save(entity);
            return new SupportDto.Settings(entity.isContactEnabled(), ids);
        }

        // ---------- helpers ----------

        private User requireLearner() {
            User user = courseAccess.currentUser();
            if (!"LEARNER".equalsIgnoreCase(user.getRole()) || user.getCompanyAdminId() == null) {
                throw forbidden();
            }
            return user;
        }

        private User requireAdmin() {
            User user = courseAccess.currentUser();
            if (!PackageService.isPackageGatedAdmin(user)) {
                throw forbidden();
            }
            return user;
        }

        /** The company admin, or an instructor the admin selected. */
        private User requireHandler() {
            User user = courseAccess.currentUser();
            if (PackageService.isPackageGatedAdmin(user)) {
                return user;
            }
            boolean selected = user.getCompanyAdminId() != null
                    && "INSTRUCTOR".equalsIgnoreCase(user.getRole())
                    && support.settings(user.getCompanyAdminId())
                    .map(s -> s.getHandlerIds().contains(user.getId())).orElse(false);
            if (!selected) {
                throw forbidden();
            }
            return user;
        }

        private static ApiException forbidden() {
            return new ApiException("You do not have permission to perform this action.", HttpStatus.FORBIDDEN);
        }

        private SupportTicketEntity requireTicket(Long ticketId, User handler) {
            return support.ticket(ticketId, PackageService.resolveOwnerId(handler))
                    .orElseThrow(() -> new ApiException("Ticket not found.", HttpStatus.NOT_FOUND));
        }

        private SupportTicketReplyEntity deliver(SupportTicketEntity ticket, SupportTicketReplyEntity reply,
                                                 User handler) {
            User learner = users.findById(ticket.getLearnerId())
                    .orElseThrow(() -> new ApiException("Learner not found.", HttpStatus.NOT_FOUND));
            reply.setEmailSent(mail.sendReply(learner.getEmail(), handler.getEmail(), ticket.getId(),
                    ticket.getSubject(), reply.getMessage()));
            return support.save(reply);
        }

        private void notifyHandlers(SupportTicketEntity ticket, User learner) {
            Set<Long> ids = support.settings(ticket.getOrganizationId())
                    .map(SupportSettingsEntity::getHandlerIds).orElse(Set.of());
            List<User> handlers = new ArrayList<>(users.findAllById(ids));
            handlers.removeIf(u -> !isUsable(u));
            if (handlers.isEmpty()) {
                users.findById(ticket.getOrganizationId()).ifPresent(handlers::add);
            }
            String name = learner.getFirstName() + " " + learner.getLastName();
            for (User handler : handlers) {
                String email = handler.getEmail();
                AfterCommit.runAsync(() -> mail.sendNewTicket(email, ticket.getId(), ticket.getSubject(),
                        name, ticket.getDescription()));
            }
        }

        private boolean isUsable(User user) {
            return Boolean.TRUE.equals(user.getActive()) && !user.isDeleted();
        }

        /** "+91" + "98765 43210" -> "+919876543210"; null when there is no usable number. */
        private static String dialNumber(User user) {
            String code = digits(user.getCountryCode());
            String number = digits(user.getPhoneNumber());
            if (number.length() < 6) {
                return null;
            }
            return code.isEmpty() ? number : "+" + code + number;
        }

        private static String digits(String value) {
            return value == null ? "" : value.replaceAll("\\D", "");
        }

        private static String checkText(String value, int min, int max, String required,
                                        String tooShort, String tooLong) {
            String text = value == null ? "" : value.trim().replace("\r\n", "\n");
            if (text.isEmpty()) throw new ApiException(required, INVALID);
            if (text.length() < min) throw new ApiException(tooShort, INVALID);
            if (text.length() > max) throw new ApiException(tooLong, INVALID);
            return text;
        }

        private SupportDto.Ticket toTicket(SupportTicketEntity t) {
            return new SupportDto.Ticket(t.getId(), t.getSubject(), t.getStatus().name());
        }

        private SupportDto.Reply toReply(SupportTicketReplyEntity r) {
            return new SupportDto.Reply(r.getId(), r.getMessage(), r.isEmailSent(), r.getCreatedAt());
        }

        private SupportDto.TicketDetail toDetail(SupportTicketEntity t) {
            User learner = users.findById(t.getLearnerId()).orElse(null);
            return new SupportDto.TicketDetail(t.getId(), t.getSubject(), t.getDescription(), t.getStatus().name(),
                    t.getAttachmentUrl(),
                    learner == null ? null : learner.getFirstName() + " " + learner.getLastName(),
                    learner == null ? null : learner.getEmail(),
                    t.getCreatedAt(),
                    support.replies(t.getId()).stream().map(this::toReply).toList());
        }
    }

    /** Ticket files (PDF, JPG, PNG up to 5 MB) on Cloudinary. The type is decided from the file's first bytes. */
    @Slf4j
    @Service
    public static class AttachmentStorageService {

        private static final long MAX_BYTES = 5L * 1024 * 1024;

        private final Cloudinary cloudinary;

        public AttachmentStorageService(Cloudinary cloudinary) {
            this.cloudinary = cloudinary;
        }

        public record Stored(String url, String publicId, String resourceType) {
        }

        public Stored store(MultipartFile file) {
            if (file.getSize() > MAX_BYTES) {
                throw new ApiException("File size exceeds the allowed limit.", HttpStatus.valueOf(413));
            }
            try {
                byte[] bytes = file.getBytes();
                String extension = extensionOf(bytes);
                if (extension == null) {
                    throw new ApiException("Unsupported file format.", HttpStatus.UNSUPPORTED_MEDIA_TYPE);
                }
                // PDF is stored as a "raw" file, whose public id must carry the extension.
                boolean pdf = "pdf".equals(extension);
                String resourceType = pdf ? "raw" : "image";
                Map<?, ?> result = cloudinary.uploader().upload(bytes, ObjectUtils.asMap(
                        "folder", "lms/support",
                        "public_id", UUID.randomUUID() + (pdf ? ".pdf" : ""),
                        "resource_type", resourceType));
                return new Stored((String) result.get("secure_url"), (String) result.get("public_id"), resourceType);
            } catch (ApiException e) {
                throw e;
            } catch (IOException | RuntimeException e) {
                log.error("Could not upload support attachment", e);
                throw new ApiException("Unable to upload the file. Please try again.", HttpStatus.INTERNAL_SERVER_ERROR);
            }
        }

        /** Best effort, used when the ticket itself could not be saved. */
        public void delete(Stored stored) {
            if (stored == null) return;
            try {
                cloudinary.uploader().destroy(stored.publicId(),
                        ObjectUtils.asMap("resource_type", stored.resourceType()));
            } catch (IOException | RuntimeException e) {
                log.warn("Could not delete support attachment {}", stored.publicId(), e);
            }
        }

        private static String extensionOf(byte[] h) {
            if (h.length >= 5 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F' && h[4] == '-') {
                return "pdf";
            }
            if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
                return "jpg";
            }
            if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                    && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
                return "png";
            }
            return null;
        }
    }

    /** Support ticket mails through Resend. Both methods return false instead of throwing. */
    @Slf4j
    @Service
    public static class MailService {

        private final WebClient webClient;
        private final String apiKey;
        private final String from;

        public MailService(@Value("${resend.base-url}") String baseUrl,
                                  @Value("${resend.api-key}") String apiKey,
                                  @Value("${resend.from-email}") String fromEmail,
                                  @Value("${resend.from-name}") String fromName) {
            this.webClient = WebClient.builder().baseUrl(baseUrl).build();
            this.apiKey = apiKey;
            this.from = fromName + " <" + fromEmail + ">";
        }

        /** Reply to the learner. "Reply" in his mail app goes to the person who answered. */
        public boolean sendReply(String learnerEmail, String replyToEmail, Long ticketId,
                                 String subject, String message) {
            String text = message + "\n\nReply to this email to continue the conversation.";
            return send(learnerEmail, replyToEmail,
                    "Re: [Ticket #" + ticketId + "] " + oneLine(subject), text);
        }

        /** Tells the Admin / Instructor that a ticket is waiting. */
        public boolean sendNewTicket(String handlerEmail, Long ticketId, String subject,
                                     String learnerName, String description) {
            String text = learnerName + " raised a support ticket.\n\n" + description;
            return send(handlerEmail, null, "New ticket #" + ticketId + ": " + oneLine(subject), text);
        }

        private boolean send(String to, String replyTo, String subject, String text) {
            try {
                Map<String, Object> payload = new java.util.HashMap<>();
                payload.put("from", from);
                payload.put("to", new String[]{to});
                payload.put("subject", subject);
                payload.put("text", text);
                payload.put("html", "<div style=\"font-family:sans-serif;white-space:pre-wrap\">"
                        + HtmlUtils.htmlEscape(text) + "</div>");
                if (replyTo != null) {
                    payload.put("reply_to", replyTo);
                }
                webClient.post()
                        .uri("")
                        .header("Authorization", "Bearer " + apiKey)
                        .header("Content-Type", "application/json")
                        .bodyValue(payload)
                        .retrieve()
                        .toBodilessEntity()
                        .block(Duration.ofSeconds(8));
                return true;
            } catch (Exception e) {
                log.error("Support mail could not be sent: {}", e.getMessage());
                return false;
            }
        }

        private static String oneLine(String value) {
            return value.replaceAll("[\\r\\n\\p{Cntrl}]+", " ").trim();
        }
    }
}
