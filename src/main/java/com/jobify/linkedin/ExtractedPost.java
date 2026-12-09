package com.jobify.linkedin;

import java.util.ArrayList;
import java.util.List;

/**
 * What could be read out of a pasted LinkedIn post, plus a suggested "why I fit" paragraph.
 * Any field may be null/empty; the UI lets the user fix it before sending.
 */
public record ExtractedPost(
        String hrEmail,
        String hrName,
        String role,
        List<String> otherEmails,
        String company,
        List<String> requiredSkills,
        List<String> instructions,
        String jobId,
        String subjectFromPost,
        String fitParagraph,
        List<String> warnings
) {
    public ExtractedPost {
        otherEmails = otherEmails == null ? List.of() : List.copyOf(otherEmails);
        requiredSkills = requiredSkills == null ? List.of() : List.copyOf(requiredSkills);
        instructions = instructions == null ? List.of() : List.copyOf(instructions);
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
    }

    public ExtractedPost withWarningFirst(String warning) {
        List<String> all = new ArrayList<>();
        all.add(warning);
        all.addAll(warnings);
        return new ExtractedPost(hrEmail, hrName, role, otherEmails, company, requiredSkills,
                instructions, jobId, subjectFromPost, fitParagraph, all);
    }
}
