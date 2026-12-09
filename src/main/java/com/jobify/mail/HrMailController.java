package com.jobify.mail;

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

    // TODO: take this from the logged-in user once login exists.
    private static final String FROM_EMAIL = "hemantjnv1017@gmail.com";

    private final HrMailService hrMailService;

    public HrMailController(HrMailService hrMailService) {
        this.hrMailService = hrMailService;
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

        hrMailService.sendToHr(FROM_EMAIL, request);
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
        hrMailService.sendFollowUp(FROM_EMAIL, id);
        return ResponseEntity.ok(Map.of("status", "sent", "followUpOf", id));
    }

    public record RepliedRequest(boolean replied) {
    }

    @PutMapping("/mail/{id}/replied")
    public ResponseEntity<Map<String, Object>> setReplied(@PathVariable Long id, @RequestBody RepliedRequest request) {
        hrMailService.setReplied(FROM_EMAIL, id, request.replied());
        return ResponseEntity.ok(Map.of("id", id, "replied", request.replied()));
    }
}
