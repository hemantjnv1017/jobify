package com.jobify.mail;

import com.jobify.profile.ProfileService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/hr")
public class HrMailController {

    private static final Logger log = LoggerFactory.getLogger(HrMailController.class);

    private final HrMailService hrMailService;
    private final ProfileService profileService;

    public HrMailController(HrMailService hrMailService, ProfileService profileService) {
        this.hrMailService = hrMailService;
        this.profileService = profileService;
    }

    /** Mails go out from the profile's senderEmail, using that user's SMTP credentials. */
    private String fromEmail() {
        return profileService.get().senderEmail();
    }

    @GetMapping("/mail/history")
    public ResponseEntity<List<MailHistoryResponse>> mailHistory() {
        return ResponseEntity.ok(hrMailService.listMailHistory());
    }

    @PostMapping("/mail/preview")
    public ResponseEntity<MailComposer.MailContent> preview(@Valid @RequestBody MailPreviewRequest request) {
        return ResponseEntity.ok(hrMailService.preview(request.details()));
    }

    @PostMapping("/mail")
    public ResponseEntity<Map<String, Object>> sendMail(@Valid @RequestBody SendHrMailRequest request) {
        log.info("Received HR mail request for {} ({}) role={} company={} cc={} personalised={}",
                request.email(), request.hrName(), request.role(), request.company(), request.cc(),
                request.fitParagraph() != null && !request.fitParagraph().isBlank());

        hrMailService.sendToHr(fromEmail(), request);
        return ResponseEntity.ok(Map.of(
                "status", "sent",
                "to", request.email(),
                "hrName", request.hrName(),
                "role", request.role(),
                "cc", request.cc()
        ));
    }

    @PostMapping("/mail/{id}/follow-up")
    public ResponseEntity<Map<String, Object>> sendFollowUp(@PathVariable Long id) {
        log.info("Received follow-up request for mail id={}", id);
        hrMailService.sendFollowUp(fromEmail(), id);
        return ResponseEntity.ok(Map.of("status", "sent", "followUpOf", id));
    }

    public record RepliedRequest(boolean replied) {
    }

    @PutMapping("/mail/{id}/replied")
    public ResponseEntity<Map<String, Object>> setReplied(@PathVariable Long id, @RequestBody RepliedRequest request) {
        hrMailService.setReplied(fromEmail(), id, request.replied());
        return ResponseEntity.ok(Map.of("id", id, "replied", request.replied()));
    }
}
