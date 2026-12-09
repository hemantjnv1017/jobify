package com.jobify.mail;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class MailComposerTest {

    private final MailComposer composer = new MailComposer();

    @Test
    void defaultMailMatchesTheOriginalTemplate() {
        MailComposer.MailContent mail = composer.application(new MailComposer.ApplicationDetails(
                "Priya", "Java Developer", null, null, null, false));

        assertThat(mail.subject()).isEqualTo(
                "Application for Java Developer | Java & Spring Boot | FinTech & Payments | Immediate Joiner");
        assertThat(mail.html())
                .contains("<p>Dear Priya,</p>")
                .contains("<p>I hope you’re doing well.</p>")
                .contains("<strong>Java Developer</strong> opportunities\n")
                .doesNotContain("LinkedIn")
                .doesNotContain("{{");
    }

    @Test
    void personalisedMailMentionsPostCompanyAndFitParagraph() {
        MailComposer.MailContent mail = composer.application(new MailComposer.ApplicationDetails(
                "Priya", "Java Developer", "Acme Payments",
                "I built UPI mandate flows with Kafka.\nAvailable immediately.",
                "Java Developer - Hemant Kumar", true));

        assertThat(mail.subject()).isEqualTo("Java Developer - Hemant Kumar");
        assertThat(mail.html())
                .contains("I came across your LinkedIn post about the <strong>Java Developer</strong> opening at Acme Payments.")
                .contains("I built UPI mandate flows with Kafka.<br>")
                .contains("opportunities at <strong>Acme Payments</strong>");
    }

    @Test
    void userTextIsHtmlEscaped() {
        MailComposer.MailContent mail = composer.application(new MailComposer.ApplicationDetails(
                "<script>x</script>", "Dev & Ops", "A<B>", "<b>bold</b>", null, true));

        assertThat(mail.html())
                .doesNotContain("<script>")
                .doesNotContain("<b>bold</b>")
                .contains("&lt;script&gt;")
                .contains("Dev &amp; Ops");
    }

    @Test
    void subjectSuggestion() {
        assertThat(MailComposer.suggestSubject("Java Dev", null, null)).isNull();
        assertThat(MailComposer.suggestSubject("Java Dev", "JD-1", null)).startsWith("Application for Java Dev (Job ID: JD-1) |");
        assertThat(MailComposer.suggestSubject("Java Dev", "JD-1", "Java Dev - Hemant")).isEqualTo("Java Dev - Hemant");
    }

    @Test
    void followUpRepliesToOriginalSubject() {
        MailComposer.MailContent mail = composer.followUp("Priya", "Java Developer", "Acme",
                "Application for Java Developer", LocalDateTime.of(2026, 12, 2, 10, 0));

        assertThat(mail.subject()).isEqualTo("Re: Application for Java Developer");
        assertThat(mail.html())
                .contains("<strong>Java Developer</strong> role at Acme, which I sent on 2 December")
                .contains("Dear Priya,");
        assertThat(composer.followUp("P", "R", null, "Re: X", null).subject()).isEqualTo("Re: X");
    }
}
