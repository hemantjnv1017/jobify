package com.jobify.profile;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * All personal details used in mails and AI prompts. Stored as one JSON document in app_profile.
 * Text fields may use **bold** (rendered as <strong> in the mail).
 */
public record Profile(
        String fullName,
        String phone,
        String senderEmail,
        String intro,
        String subjectTagline,
        List<SnapshotItem> snapshot,
        String availability,
        List<String> skills,
        List<String> highlights,
        Map<String, String> links,
        String cvFileName
) {

    public record SnapshotItem(String label, String value) {
    }

    public Profile {
        snapshot = snapshot == null ? List.of() : List.copyOf(snapshot);
        skills = skills == null ? List.of() : List.copyOf(skills);
        highlights = highlights == null ? List.of() : List.copyOf(highlights);
        links = links == null ? Map.of() : Map.copyOf(links);
    }

    /**
     * The candidate's facts for the AI "why I fit" paragraph. Contact details (phone, email, links)
     * are deliberately left out: the model doesn't need them.
     */
    public String factsForAi() {
        StringBuilder text = new StringBuilder();
        text.append("Name: ").append(fullName).append('\n');
        text.append("About: ").append(plain(intro)).append('\n');
        if (availability != null && !availability.isBlank()) {
            text.append("Availability: ").append(plain(availability)).append('\n');
        }
        if (!skills.isEmpty()) {
            text.append("Skills: ").append(String.join(", ", skills)).append('\n');
        }
        if (!snapshot.isEmpty()) {
            text.append("Experience snapshot:\n");
            snapshot.forEach(item -> text.append("- ").append(item.label()).append(": ")
                    .append(plain(item.value())).append('\n'));
        }
        if (!highlights.isEmpty()) {
            text.append("Highlights:\n").append(highlights.stream()
                    .map(h -> "- " + plain(h)).collect(Collectors.joining("\n"))).append('\n');
        }
        return text.toString().strip();
    }

    private static String plain(String value) {
        return value == null ? "" : value.replace("**", "");
    }
}
