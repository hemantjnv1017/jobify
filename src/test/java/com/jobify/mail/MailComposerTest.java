package com.jobify.mail;

import com.jobify.profile.Profile;
import com.jobify.profile.TestProfiles;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MailComposerTest {

    private final MailComposer composer = new MailComposer();
    private final Profile profile = TestProfiles.sample();

    @Test
    void mailIsBuiltFromTheProfile() {
        MailComposer.MailContent mail = composer.application(profile, new MailComposer.ApplicationDetails(
                "Priya", "Java Developer", null, null, null, false));

        assertThat(mail.subject()).isEqualTo("Application for Java Developer | Java & Spring Boot | Immediate Joiner");
        assertThat(mail.html())
                .contains("<p>Dear Priya,</p>")
                .contains("<p>I hope you’re doing well.</p>")
                .contains("I’m <strong>Asha Verma</strong>, a Software Developer with <strong>3 years of experience</strong>")
                .contains("<strong>Backend:</strong>\n            Java, Spring Boot, Microservices")
                .contains("<strong>Data:</strong>\n            PostgreSQL, Redis &amp; Kafka")
                .contains("<strong style=\"color:#0b7a3e;\">Immediate Joiner</strong>")
                .contains("<strong>Asha Verma</strong><br>\n        +91 90000 00000<br>")
                .contains("<strong>Java Developer</strong> opportunities\n")
                .doesNotContain("LinkedIn")
                .doesNotContain("{{")
                .doesNotContain("**");
    }

    @Test
    void personalisedMailMentionsPostCompanyAndFitParagraph() {
        MailComposer.MailContent mail = composer.application(profile, new MailComposer.ApplicationDetails(
                "Priya", "Java Developer", "Acme Payments",
                "I built UPI mandate flows with Kafka.\nAvailable immediately.",
                "Java Developer - Asha Verma", true));

        assertThat(mail.subject()).isEqualTo("Java Developer - Asha Verma");
        assertThat(mail.html())
                .contains("I came across your LinkedIn post about the <strong>Java Developer</strong> opening at Acme Payments.")
                .contains("I built UPI mandate flows with Kafka.<br>")
                .contains("opportunities at <strong>Acme Payments</strong>");
    }

    @Test
    void userAndProfileTextIsHtmlEscaped() {
        Profile risky = new Profile("<b>Asha</b>", "1", "a@b.co", "I <script>x</script> **bold**", "Tag",
                List.of(new Profile.SnapshotItem("<i>L</i>", "v & w")), null, List.of(), List.of(),
                Map.of("github", "https://github.com/a\"onclick=\"x"), "a.pdf");

        String html = composer.application(risky, new MailComposer.ApplicationDetails(
                "<script>x</script>", "Dev & Ops", "A<B>", "<b>bold</b>", null, true)).html();

        assertThat(html)
                .doesNotContain("<script>")
                .doesNotContain("<b>")
                .doesNotContain("<i>")
                .doesNotContain("\"onclick")
                .contains("I &lt;script&gt;x&lt;/script&gt; <strong>bold</strong>")
                .contains("Dev &amp; Ops")
                .contains("<a href=\"https://github.com/a&quot;onclick=&quot;x\">Github</a>");
    }

    @Test
    void emptySnapshotAndAvailabilityDropTheWholeBlock() {
        Profile minimal = new Profile("A", "1", "a@b.co", "Intro", "Tag", List.of(), null,
                List.of(), List.of(), Map.of(), "a.pdf");

        String html = composer.application(minimal, new MailComposer.ApplicationDetails(
                "P", "Dev", null, null, null, false)).html();

        assertThat(html).doesNotContain("quick snapshot").doesNotContain("<ul");
    }

    @Test
    void subjectSuggestion() {
        assertThat(MailComposer.suggestSubject(profile, "Java Dev", null, null)).isNull();
        assertThat(MailComposer.suggestSubject(profile, "Java Dev", "JD-1", null))
                .isEqualTo("Application for Java Dev (Job ID: JD-1) | Java & Spring Boot | Immediate Joiner");
        assertThat(MailComposer.suggestSubject(profile, "Java Dev", "JD-1", "Java Dev - Asha")).isEqualTo("Java Dev - Asha");
    }

    @Test
    void followUpRepliesToOriginalSubject() {
        MailComposer.MailContent mail = composer.followUp(profile, "Priya", "Java Developer", "Acme",
                "Application for Java Developer", LocalDateTime.of(2026, 12, 2, 10, 0));

        assertThat(mail.subject()).isEqualTo("Re: Application for Java Developer");
        assertThat(mail.html())
                .contains("<strong>Java Developer</strong> role at Acme, which I sent on 2 December")
                .contains("Availability: <strong>Immediate Joiner</strong>.")
                .contains("<strong>Asha Verma</strong>")
                .contains("Dear Priya,");
        assertThat(composer.followUp(profile, "P", "R", null, "Re: X", null).subject()).isEqualTo("Re: X");
    }
}
