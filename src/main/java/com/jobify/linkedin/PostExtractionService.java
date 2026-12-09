package com.jobify.linkedin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Uses Claude when an API key is configured, otherwise (or if Claude fails) the rule-based extractor.
 */
@Service
public class PostExtractionService {

    private static final Logger log = LoggerFactory.getLogger(PostExtractionService.class);

    public static final String SOURCE_CLAUDE = "claude";
    public static final String SOURCE_RULES = "rules";

    public record Result(ExtractedPost post, String source) {
    }

    private final ClaudePostExtractor claude;
    private final LinkedInPostExtractor rules;

    public PostExtractionService(ClaudePostExtractor claude, LinkedInPostExtractor rules) {
        this.claude = claude;
        this.rules = rules;
    }

    public Result extract(String text) {
        if (!claude.isEnabled()) {
            return new Result(rules.extract(text), SOURCE_RULES);
        }
        try {
            Optional<ExtractedPost> fromClaude = claude.extract(text);
            if (fromClaude.isPresent()) {
                return new Result(fromClaude.get(), SOURCE_CLAUDE);
            }
        } catch (RuntimeException ex) {
            log.warn("Claude extraction failed, using rule-based extraction: {}", ex.getMessage());
        }
        ExtractedPost fallback = rules.extract(text).withWarningFirst(
                "AI extraction was unavailable, so these fields came from simple rules. Check them carefully.");
        return new Result(fallback, SOURCE_RULES);
    }
}
