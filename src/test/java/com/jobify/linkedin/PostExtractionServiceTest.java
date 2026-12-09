package com.jobify.linkedin;

import com.jobify.linkedin.ClaudePostExtractor.ClaudeExtraction;
import com.jobify.profile.TestProfiles;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PostExtractionServiceTest {

    private static final String POST = "Priya Sharma\nWe're hiring: Java Developer\nCV to priya.sharma@acme.com";

    private final ClaudePostExtractor claude = mock(ClaudePostExtractor.class);
    private final PostExtractionService service = new PostExtractionService(
            claude, new LinkedInPostExtractor(TestProfiles.service()));

    @Test
    void usesRulesWhenNoApiKey() {
        when(claude.isEnabled()).thenReturn(false);

        PostExtractionService.Result result = service.extract(POST);

        assertThat(result.source()).isEqualTo(PostExtractionService.SOURCE_RULES);
        assertThat(result.post().hrEmail()).isEqualTo("priya.sharma@acme.com");
        assertThat(result.post().warnings()).noneMatch(w -> w.contains("AI extraction"));
    }

    @Test
    void usesClaudeWhenItAnswers() {
        when(claude.isEnabled()).thenReturn(true);
        when(claude.extract(POST)).thenReturn(Optional.of(new ExtractedPost(
                "priya.sharma@acme.com", "Priya Sharma", "Java Developer", List.of(), "Acme",
                List.of("Java"), List.of(), null, null, "I build Java services.", List.of())));

        assertThat(service.extract(POST).source()).isEqualTo(PostExtractionService.SOURCE_CLAUDE);
    }

    @Test
    void fallsBackToRulesWhenClaudeFails() {
        when(claude.isEnabled()).thenReturn(true);
        when(claude.extract(POST)).thenThrow(new RuntimeException("401 invalid x-api-key"));

        PostExtractionService.Result result = service.extract(POST);

        assertThat(result.source()).isEqualTo(PostExtractionService.SOURCE_RULES);
        assertThat(result.post().role()).isEqualTo("Java Developer");
        assertThat(result.post().warnings().get(0)).contains("AI extraction was unavailable");
    }

    @Test
    void normalisesClaudeAnswer() {
        ExtractedPost post = ClaudePostExtractor.toExtractedPost(new ClaudeExtraction(
                " HR@Acme.com ", "", "Backend Engineer",
                List.of("hr@acme.com", "Talent@Acme.com", "", "talent@acme.com"),
                " ", List.of("Java", " "), null, "", "Backend Engineer - [Your Name]", "", false));

        assertThat(post.hrEmail()).isEqualTo("hr@acme.com");
        assertThat(post.company()).isNull();
        assertThat(post.requiredSkills()).containsExactly("Java");
        assertThat(post.instructions()).isEmpty();
        assertThat(post.fitParagraph()).isNull();
        assertThat(post.warnings()).anyMatch(w -> w.contains("[placeholder]"));
        assertThat(post.otherEmails()).containsExactly("talent@acme.com");
        assertThat(post.hrName()).isEqualTo(LinkedInPostExtractor.DEFAULT_HR_NAME);
        assertThat(post.warnings()).anyMatch(w -> w.contains("doesn't look like a hiring post"));
    }
}
