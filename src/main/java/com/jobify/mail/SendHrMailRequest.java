package com.jobify.mail;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;

public record SendHrMailRequest(
        @NotBlank(message = "HR email is required")
        @Email(message = "HR email must be valid")
        String email,
        @NotBlank(message = "HR name is required")
        @JsonAlias({"Hrname", "hrname"})
        String hrName,
        @NotBlank(message = "Role is required")
        @JsonAlias({"Role"})
        String role,
        ArrayList<@Email(message = "CC email must be valid") String> cc,
        @Size(max = 120, message = "Company name is too long")
        String company,
        @Size(max = 1500, message = "The 'why I fit' paragraph is too long (max 1500 characters)")
        String fitParagraph,
        @Size(max = 300, message = "Subject is too long (max 300 characters)")
        String subject,
        Boolean fromLinkedInPost
) {
    public SendHrMailRequest {
        cc = cc == null ? new ArrayList<>() : new ArrayList<>(cc);
    }

    /** Old clients (Postman) sending only email/hrName/role/cc keep working. */
    public SendHrMailRequest(String email, String hrName, String role, ArrayList<String> cc) {
        this(email, hrName, role, cc, null, null, null, false);
    }

    public MailComposer.ApplicationDetails details() {
        return new MailComposer.ApplicationDetails(
                hrName, role, company, fitParagraph, subject, Boolean.TRUE.equals(fromLinkedInPost));
    }
}
