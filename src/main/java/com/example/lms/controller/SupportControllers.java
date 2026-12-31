package com.example.lms.controller;
 
import com.example.lms.dto.ApiResponse;
import com.example.lms.dto.SupportDto;
import com.example.lms.service.SupportServices.TicketService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
 
/** All Technical Support controller classes in one file (static nested classes). */
public class SupportControllers {
 
    private SupportControllers() {
    }
 
    @RestController
    @RequestMapping("/api/learner/support")
    @RequiredArgsConstructor
    @SecurityRequirement(name = "bearerAuth")
    public static class LearnerSupportController {
 
        private final TicketService service;
 
        @GetMapping("/tickets")
        public ResponseEntity<ApiResponse<List<SupportDto.Ticket>>> tickets() {
            return ResponseEntity.ok(ApiResponse.success("Tickets fetched successfully.", service.myTickets()));
        }
 
        // required = false: the service answers a missing field with the right message instead of a 500.
        @PostMapping(value = "/tickets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ResponseEntity<ApiResponse<SupportDto.Ticket>> create(
                @RequestParam(required = false) String subject,
                @RequestParam(required = false) String description,
                @RequestParam(required = false) String clientRequestId,
                @RequestParam(required = false) MultipartFile file) {
            SupportDto.Ticket ticket = service.create(subject, description, clientRequestId, file);
            return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                    "Your ticket has been submitted successfully. Please check your email for the reply.", ticket));
        }
 
        @GetMapping("/contact")
        public ResponseEntity<ApiResponse<SupportDto.Contact>> contact() {
            return ResponseEntity.ok(ApiResponse.success("Support contact fetched.", service.contact()));
        }
    }
 
    /** Admin / selected Instructor side. Access rules are checked in the service. */
    @RestController
    @RequestMapping("/api/admin/support")
    @RequiredArgsConstructor
    @SecurityRequirement(name = "bearerAuth")
    public static class AdminSupportController {
 
        private final TicketService service;
 
        @GetMapping("/tickets")
        public ResponseEntity<ApiResponse<List<SupportDto.TicketDetail>>> tickets() {
            return ResponseEntity.ok(ApiResponse.success("Tickets fetched successfully.", service.allTickets()));
        }
 
        @PostMapping("/tickets/{ticketId}/replies")
        public ResponseEntity<ApiResponse<SupportDto.Reply>> reply(
                @PathVariable Long ticketId, @Valid @RequestBody SupportDto.ReplyRequest request) {
            SupportDto.Reply reply = service.reply(ticketId, request.message());
            return ResponseEntity.ok(ApiResponse.success(emailMessage(reply), reply));
        }
 
        @PostMapping("/tickets/{ticketId}/replies/{replyId}/resend")
        public ResponseEntity<ApiResponse<SupportDto.Reply>> resend(
                @PathVariable Long ticketId, @PathVariable Long replyId) {
            SupportDto.Reply reply = service.resend(ticketId, replyId);
            return ResponseEntity.ok(ApiResponse.success(emailMessage(reply), reply));
        }
 
        @PatchMapping("/tickets/{ticketId}/resolve")
        public ResponseEntity<ApiResponse<Void>> resolve(@PathVariable Long ticketId) {
            service.resolve(ticketId);
            return ResponseEntity.ok(ApiResponse.success("Ticket marked as resolved."));
        }
 
        @GetMapping("/settings")
        public ResponseEntity<ApiResponse<SupportDto.Settings>> settings() {
            return ResponseEntity.ok(ApiResponse.success("Settings fetched.", service.getSettings()));
        }
 
        @PutMapping("/settings")
        public ResponseEntity<ApiResponse<SupportDto.Settings>> save(@Valid @RequestBody SupportDto.Settings request) {
            return ResponseEntity.ok(ApiResponse.success("Settings saved.", service.saveSettings(request)));
        }
 
        private static String emailMessage(SupportDto.Reply reply) {
            return reply.emailSent()
                    ? "Reply sent to the learner's email."
                    : "Reply saved, but the email could not be sent. Please resend it.";
        }
    }
}
