package com.jobify.mail;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Builds the subject and HTML body of application and follow-up mails.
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

    static final String SUBJECT_TEMPLATE =
            "Application for %s | Java & Spring Boot | FinTech & Payments | Immediate Joiner";

    static final String FOLLOW_UP_SUBJECT_PREFIX = "Re: ";

    private static final String BODY_TEMPLATE = """
            <html>
            <body style="margin:0; padding:0; font-family:Arial,Helvetica,sans-serif; \
                         font-size:14px; line-height:1.6; color:#333333;">

                <p>Dear {{hrName}},</p>

                <p>I hope you’re doing well.{{postReference}}</p>

                <p>
                    I’m <strong>Hemant Kumar</strong>, a Software Developer with
                    <strong>2.5+ years of experience</strong> in building backend systems
                    for the <strong>FinTech & Payments</strong> domain.
                </p>
            {{fitParagraph}}
                <p style="margin-bottom:8px;">
                    <strong>Here’s a quick snapshot of my experience:</strong>
                </p>

                <ul style="margin-top:0; padding-left:20px;">
                    <li>
                        <strong>Backend:</strong>
                        Java, Spring Boot, Microservices, REST APIs
                    </li>

                    <li>
                        <strong>Payments:</strong>
                        Payment workflows, UPI/mandates, lending flows & third-party integrations
                    </li>

                    <li>
                        <strong>Data & Messaging:</strong>
                        PostgreSQL, Redis, Kafka & SQL, MongoDB
                    </li>

                    <li>
                        <strong>Engineering:</strong>
                        AWS, GCP, Git, Maven, CI/CD, monitoring & performance optimization
                    </li>

                    <li>
                        <strong>Availability:</strong>
                        <strong style="color:#0b7a3e;">Immediate Joiner</strong>
                    </li>
                </ul>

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
                    I’m still very interested in this opportunity and can join immediately.
                    I’ve attached my resume again for your convenience.
                </p>

                <p>
                    I’d be glad to connect at a time that suits you.
                </p>
            {{signature}}
            </body>
            </html>
            """;

    private static final String SIGNATURE = """
                <p style="margin-bottom:0;">
                    Best regards,<br>
                    <strong>Hemant Kumar</strong><br>
                    +91 7088375575<br>
                </p>
            """;

    private static final DateTimeFormatter SENT_DATE = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);

    public static String defaultSubject(String role) {
        return SUBJECT_TEMPLATE.formatted(role == null || role.isBlank() ? "your role" : role.trim());
    }

    /**
     * Subject suggestion for a post: the format the post asked for, or the default subject with the
     * job ID added. Returns null when it would just be the default subject.
     */
    public static String suggestSubject(String role, String jobId, String subjectFromPost) {
        if (subjectFromPost != null && !subjectFromPost.isBlank()) {
            return subjectFromPost.trim();
        }
        if (jobId != null && !jobId.isBlank()) {
            String roleWithId = (role == null || role.isBlank() ? "your role" : role.trim())
                    + " (Job ID: " + jobId.trim() + ")";
            return SUBJECT_TEMPLATE.formatted(roleWithId);
        }
        return null;
    }

    public MailContent application(ApplicationDetails details) {
        String role = orDefault(details.role(), "your role");
        String subject = details.subject() == null || details.subject().isBlank()
                ? defaultSubject(details.role())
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
                .replace("{{fitParagraph}}", fitParagraph)
                .replace("{{role}}", esc(role))
                .replace("{{atCompany}}", atCompany(details.company(), true))
                .replace("{{signature}}", SIGNATURE);
        return new MailContent(subject, html);
    }

    public MailContent followUp(String hrName, String role, String company,
                                String originalSubject, LocalDateTime originalSentTime) {
        String subject = originalSubject.startsWith(FOLLOW_UP_SUBJECT_PREFIX)
                ? originalSubject
                : FOLLOW_UP_SUBJECT_PREFIX + originalSubject;
        String sentDate = originalSentTime == null ? "earlier" : originalSentTime.format(SENT_DATE);
        String html = FOLLOW_UP_TEMPLATE
                .replace("{{hrName}}", esc(orDefault(hrName, "Hiring Team")))
                .replace("{{role}}", esc(orDefault(role, "open")))
                .replace("{{atCompany}}", atCompany(company, false))
                .replace("{{sentDate}}", esc(sentDate))
                .replace("{{signature}}", SIGNATURE);
        return new MailContent(subject, html);
    }

    private static String atCompany(String company, boolean bold) {
        if (company == null || company.isBlank()) {
            return "";
        }
        String name = esc(company.trim());
        return " at " + (bold ? "<strong>" + name + "</strong>" : name);
    }

    private static String orDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value, "UTF-8");
    }
}
