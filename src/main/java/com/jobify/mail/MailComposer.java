package com.jobify.mail;

import com.jobify.profile.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the subject and HTML body of application and follow-up mails from the profile.
 * Preview and send both go through here, so what you preview is exactly what is sent.
 */
@Component
public class MailComposer {

    public record MailContent(String subject, String html) {
    }

    /** Everything that can vary per job opening. Only hrName and role are required. */
    public record ApplicationDetails(
            String hrName,
            String role,
            String company,
            String fitParagraph,
            String subject,
            boolean fromLinkedInPost
    ) {
    }

    static final String FOLLOW_UP_SUBJECT_PREFIX = "Re: ";

    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");

    private static final String BODY_TEMPLATE = """
            <html>
            <body style="margin:0; padding:0; font-family:Arial,Helvetica,sans-serif; \
                         font-size:14px; line-height:1.6; color:#333333;">

                <p>Dear {{hrName}},</p>

                <p>I hope you’re doing well.{{postReference}}</p>

                <p>
                    {{intro}}
                </p>
            {{fitParagraph}}{{snapshot}}
                <p>
                    I’m currently exploring
                    <strong>{{role}}</strong> opportunities{{atCompany}}
                    where I can contribute to building scalable, reliable and
                    high-performance backend systems.
                </p>

                <p>
                    I’ve attached my resume for your consideration. If my profile
                    matches any current or upcoming requirement, I’d be glad to
                    connect and discuss the opportunity.
                </p>

                <p>
                    Thank you for your time and consideration.
                </p>
            {{signature}}
            </body>
            </html>
            """;

    private static final String FOLLOW_UP_TEMPLATE = """
            <html>
            <body style="margin:0; padding:0; font-family:Arial,Helvetica,sans-serif; \
                         font-size:14px; line-height:1.6; color:#333333;">

                <p>Dear {{hrName}},</p>

                <p>
                    I hope you’re doing well. I’m following up on my application for the
                    <strong>{{role}}</strong> role{{atCompany}}, which I sent on {{sentDate}}.
                </p>

                <p>
                    I’m still very interested in this opportunity.{{availability}}
                    I’ve attached my resume again for your convenience.
                </p>

                <p>
                    I’d be glad to connect at a time that suits you.
                </p>
            {{signature}}
            </body>
            </html>
            """;

    private static final DateTimeFormatter SENT_DATE = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);

    public static String defaultSubject(Profile profile, String role) {
        return "Application for " + (role == null || role.isBlank() ? "your role" : role.trim())
                + " | " + profile.subjectTagline().trim();
    }

    /**
     * Subject suggestion for a post: the format the post asked for, or the default subject with the
     * job ID added. Returns null when it would just be the default subject.
     */
    public static String suggestSubject(Profile profile, String role, String jobId, String subjectFromPost) {
        if (subjectFromPost != null && !subjectFromPost.isBlank()) {
            return subjectFromPost.trim();
        }
        if (jobId != null && !jobId.isBlank()) {
            String roleWithId = (role == null || role.isBlank() ? "your role" : role.trim())
                    + " (Job ID: " + jobId.trim() + ")";
            return defaultSubject(profile, roleWithId);
        }
        return null;
    }

    public MailContent application(Profile profile, ApplicationDetails details) {
        String role = orDefault(details.role(), "your role");
        String subject = details.subject() == null || details.subject().isBlank()
                ? defaultSubject(profile, details.role())
                : details.subject().trim();

        String postReference = "";
        if (details.fromLinkedInPost()) {
            postReference = " I came across your LinkedIn post about the <strong>" + esc(role)
                    + "</strong> opening" + atCompany(details.company(), false) + ".";
        }

        String fitParagraph = "";
        if (details.fitParagraph() != null && !details.fitParagraph().isBlank()) {
            fitParagraph = "\n    <p>\n        " + esc(details.fitParagraph().trim()).replace("\n", "<br>\n        ")
                    + "\n    </p>\n";
        }

        String html = BODY_TEMPLATE
                .replace("{{hrName}}", esc(orDefault(details.hrName(), "Hiring Team")))
                .replace("{{postReference}}", postReference)
                .replace("{{intro}}", rich(profile.intro()))
                .replace("{{fitParagraph}}", fitParagraph)
                .replace("{{snapshot}}", snapshot(profile))
                .replace("{{role}}", esc(role))
                .replace("{{atCompany}}", atCompany(details.company(), true))
                .replace("{{signature}}", signature(profile));
        return new MailContent(subject, html);
    }

    public MailContent followUp(Profile profile, String hrName, String role, String company,
                                String originalSubject, LocalDateTime originalSentTime) {
        String subject = originalSubject.startsWith(FOLLOW_UP_SUBJECT_PREFIX)
                ? originalSubject
                : FOLLOW_UP_SUBJECT_PREFIX + originalSubject;
        String sentDate = originalSentTime == null ? "earlier" : originalSentTime.format(SENT_DATE);
        String availability = isBlank(profile.availability())
                ? ""
                : " Availability: <strong>" + rich(profile.availability()) + "</strong>.";
        String html = FOLLOW_UP_TEMPLATE
                .replace("{{hrName}}", esc(orDefault(hrName, "Hiring Team")))
                .replace("{{role}}", esc(orDefault(role, "open")))
                .replace("{{atCompany}}", atCompany(company, false))
                .replace("{{sentDate}}", esc(sentDate))
                .replace("{{availability}}", availability)
                .replace("{{signature}}", signature(profile));
        return new MailContent(subject, html);
    }

    private static String snapshot(Profile profile) {
        if (profile.snapshot().isEmpty() && isBlank(profile.availability())) {
            return "";
        }
        StringBuilder html = new StringBuilder("""
                    <p style="margin-bottom:8px;">
                        <strong>Here’s a quick snapshot of my experience:</strong>
                    </p>

                    <ul style="margin-top:0; padding-left:20px;">
                """);
        for (Profile.SnapshotItem item : profile.snapshot()) {
            html.append("        <li>\n            <strong>").append(esc(item.label())).append(":</strong>\n            ")
                    .append(rich(item.value())).append("\n        </li>\n\n");
        }
        if (!isBlank(profile.availability())) {
            html.append("        <li>\n            <strong>Availability:</strong>\n            ")
                    .append("<strong style=\"color:#0b7a3e;\">").append(rich(profile.availability()))
                    .append("</strong>\n        </li>\n");
        }
        html.append("    </ul>\n");
        return "\n" + html;
    }

    private static String signature(Profile profile) {
        StringBuilder html = new StringBuilder("""
                    <p style="margin-bottom:0;">
                        Best regards,<br>
                """);
        html.append("        <strong>").append(esc(profile.fullName())).append("</strong><br>\n");
        html.append("        ").append(esc(profile.phone())).append("<br>\n");
        for (Map.Entry<String, String> link : profile.links().entrySet()) {
            html.append("        <a href=\"").append(esc(link.getValue())).append("\">")
                    .append(esc(capitalize(link.getKey()))).append("</a><br>\n");
        }
        html.append("    </p>\n");
        return html.toString();
    }

    /** Escapes HTML, then turns **text** into <strong>text</strong>. */
    static String rich(String value) {
        if (value == null) {
            return "";
        }
        Matcher matcher = BOLD.matcher(esc(value.trim()));
        return matcher.replaceAll(match -> "<strong>" + Matcher.quoteReplacement(match.group(1)) + "</strong>");
    }

    private static String atCompany(String company, boolean bold) {
        if (company == null || company.isBlank()) {
            return "";
        }
        String name = esc(company.trim());
        return " at " + (bold ? "<strong>" + name + "</strong>" : name);
    }

    private static String capitalize(String value) {
        return value.isEmpty() ? value : Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value, "UTF-8");
    }
}
