package com.jobify.linkedin;

import com.jobify.profile.CandidateProfile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LinkedInPostExtractorTest {

    static final CandidateProfile PROFILE = CandidateProfile.of("""
            Name: Hemant Kumar
            Skills: Java, Spring Boot, Microservices, Kafka, PostgreSQL, Redis, AWS
            """);

    private final LinkedInPostExtractor extractor = new LinkedInPostExtractor(PROFILE);

    @Test
    void extractsTypicalRecruiterPost() {
        String post = """
                Priya Sharma
                 • 2nd
                Talent Acquisition at Acme Payments
                3h •

                🚀 We're Hiring: Java Backend Developer (3-5 yrs) 🚀
                Location: Bengaluru | Hybrid
                Skills: Java, Spring Boot, Microservices, Kafka

                Interested candidates can share their resume at priya.sharma@acmepay.com
                CC: talent@acmepay.com

                #hiring #java #springboot
                """;

        ExtractedPost result = extractor.extract(post);

        assertThat(result.hrEmail()).isEqualTo("priya.sharma@acmepay.com");
        assertThat(result.otherEmails()).containsExactly("talent@acmepay.com");
        assertThat(result.hrName()).isEqualTo("Priya Sharma");
        assertThat(result.role()).isEqualTo("Java Backend Developer");
        assertThat(result.company()).isEqualTo("Acme Payments");
        assertThat(result.requiredSkills()).contains("Java", "Spring Boot", "Microservices", "Kafka")
                .doesNotContain("Payments"); // only part of the company name "Acme Payments"
        assertThat(result.fitParagraph())
                .startsWith("I noticed you're looking for experience with Java, Spring Boot, Microservices and Kafka");
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void picksUpJobIdAndApplicantInstructions() {
        String post = """
                Hiring: Backend Engineer
                Job ID: JD-2041
                Please mention your notice period and current CTC.
                Use subject "Backend Engineer - Your Name".
                Mention the job code in the subject line.
                Send CV to talent@acme.com
                """;

        ExtractedPost result = extractor.extract(post);

        assertThat(result.jobId()).isEqualTo("JD-2041");
        assertThat(result.instructions()).hasSize(3)
                .anyMatch(line -> line.contains("notice period"))
                .anyMatch(line -> line.contains("subject"));
    }

    @Test
    void noFitParagraphWithoutSkillOverlap() {
        ExtractedPost result = extractor.extract("We're hiring a React Native Developer. Mail jobs@x.com");

        assertThat(result.fitParagraph()).isNull();
        assertThat(result.jobId()).isNull();
    }

    @Test
    void readsExplicitRoleLineAndSignOff() {
        String post = """
                Urgent opening!!
                Role: Senior Software Engineer - Payments
                Experience: 2-4 years
                Send your CV to careers@fintechco.in

                Regards,
                Rahul Verma
                """;

        ExtractedPost result = extractor.extract(post);

        assertThat(result.role()).isEqualTo("Senior Software Engineer");
        assertThat(result.hrName()).isEqualTo("Rahul Verma");
        assertThat(result.hrEmail()).isEqualTo("careers@fintechco.in");
    }

    @Test
    void decodesObfuscatedEmail() {
        assertThat(extractor.findEmails("mail me: neha.k [at] startup [dot] io"))
                .isEqualTo(List.of("neha.k@startup.io"));
        assertThat(extractor.findEmails("hr(at)bigco(dot)com"))
                .isEqualTo(List.of("hr@bigco.com"));
    }

    @Test
    void fallsBackToNameFromPersonalEmail() {
        ExtractedPost result = extractor.extract("hiring a Spring Boot Developer, mail anita.rao@xyz.com");

        assertThat(result.hrName()).isEqualTo("Anita Rao");
        assertThat(result.role()).isEqualTo("Spring Boot Developer");
    }

    @Test
    void genericMailboxGivesDefaultNameAndWarning() {
        ExtractedPost result = extractor.extract("We are hiring Java Developers. Apply at jobs@company.com");

        assertThat(result.hrName()).isEqualTo(LinkedInPostExtractor.DEFAULT_HR_NAME);
        assertThat(result.warnings()).anyMatch(w -> w.contains("Hiring Team"));
    }

    @Test
    void warnsWhenNothingUseful() {
        ExtractedPost result = extractor.extract("Excited to share that I started a new position!");

        assertThat(result.hrEmail()).isNull();
        assertThat(result.role()).isNull();
        assertThat(result.warnings()).hasSize(3);
    }
}
