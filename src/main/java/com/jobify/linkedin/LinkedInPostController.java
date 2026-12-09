package com.jobify.linkedin;

import com.jobify.mail.MailComposer;
import com.jobify.profile.ProfileService;
import com.jobify.repository.HrRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads a LinkedIn post the user pasted and suggests the HR mail fields.
 * It never sends anything itself: the user reviews the result and sends via POST /api/hr/mail.
 */
@RestController
@RequestMapping("/api/linkedin")
public class LinkedInPostController {

    private static final Logger log = LoggerFactory.getLogger(LinkedInPostController.class);

    private final PostExtractionService extractionService;
    private final HrRepository hrRepository;
    private final ProfileService profileService;

    public LinkedInPostController(PostExtractionService extractionService, HrRepository hrRepository,
                                  ProfileService profileService) {
        this.extractionService = extractionService;
        this.hrRepository = hrRepository;
        this.profileService = profileService;
    }

    public record ExtractRequest(
            @NotBlank(message = "Paste the LinkedIn post text first")
            @Size(max = 20000, message = "Post text is too long")
            String text
    ) {
    }

    public record ExtractResponse(
            String hrEmail,
            String hrName,
            String role,
            List<String> otherEmails,
            String company,
            List<String> requiredSkills,
            List<String> instructions,
            String jobId,
            String suggestedSubject,
            String fitParagraph,
            List<String> warnings,
            boolean alreadyContacted,
            String source
    ) {
    }

    @PostMapping("/extract")
    public ResponseEntity<ExtractResponse> extract(@Valid @RequestBody ExtractRequest request) {
        PostExtractionService.Result result = extractionService.extract(request.text());
        ExtractedPost post = result.post();
        boolean alreadyContacted = post.hrEmail() != null && hrRepository.existsByEmail(post.hrEmail());

        List<String> warnings = new ArrayList<>(post.warnings());
        if (alreadyContacted) {
            warnings.add(0, "You've already emailed " + post.hrEmail() + " before. Check History before sending again.");
        }
        log.info("Extracted LinkedIn post via {}: hrEmail={} hrName={} role={} company={} jobId={} skills={} alreadyContacted={}",
                result.source(), post.hrEmail(), post.hrName(), post.role(), post.company(), post.jobId(),
                post.requiredSkills(), alreadyContacted);

        String suggestedSubject = profileService.find()
                .map(profile -> MailComposer.suggestSubject(profile, post.role(), post.jobId(), post.subjectFromPost()))
                .orElse(null);
        return ResponseEntity.ok(new ExtractResponse(
                post.hrEmail(), post.hrName(), post.role(), post.otherEmails(),
                post.company(), post.requiredSkills(), post.instructions(), post.jobId(),
                suggestedSubject, post.fitParagraph(),
                warnings, alreadyContacted, result.source()));
    }
}
