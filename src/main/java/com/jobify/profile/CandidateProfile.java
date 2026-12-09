package com.jobify.profile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The candidate's own facts (skills, experience). The only source the personalised
 * "why I fit" paragraph may draw from.
 */
@Component
public class CandidateProfile {

    private static final Logger log = LoggerFactory.getLogger(CandidateProfile.class);
    private static final Pattern SKILLS_LINE = Pattern.compile("(?im)^\\s*skills\\s*:\\s*(.+)$");

    private final String text;
    private final List<String> skills;

    @Autowired
    public CandidateProfile(@Value("${jobify.profile.location:classpath:profile/candidate-profile.md}") Resource resource) {
        this(read(resource));
    }

    CandidateProfile(String text) {
        this.text = text.replaceAll("(?s)<!--.*?-->", "").strip();
        Matcher matcher = SKILLS_LINE.matcher(this.text);
        this.skills = matcher.find()
                ? Arrays.stream(matcher.group(1).split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList()
                : List.of();
    }

    public static CandidateProfile of(String text) {
        return new CandidateProfile(text);
    }

    private static String read(Resource resource) {
        try {
            String content = resource.getContentAsString(StandardCharsets.UTF_8);
            log.info("Loaded candidate profile from {}", resource.getDescription());
            return content;
        } catch (IOException ex) {
            log.warn("Candidate profile not found at {}; personalised paragraphs will be skipped",
                    resource.getDescription());
            return "";
        }
    }

    public String text() {
        return text;
    }

    public List<String> skills() {
        return skills;
    }

    public boolean isEmpty() {
        return text.isBlank();
    }
}
