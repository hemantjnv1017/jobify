package com.jobify.mail;

import jakarta.validation.constraints.Size;

/** Same fields as a send, but nothing is required: the preview updates while the user types. */
public record MailPreviewRequest(
        @Size(max = 255) String hrName,
        @Size(max = 255) String role,
        @Size(max = 120) String company,
        @Size(max = 1500) String fitParagraph,
        @Size(max = 300) String subject,
        Boolean fromLinkedInPost
) {
    public MailComposer.ApplicationDetails details() {
        return new MailComposer.ApplicationDetails(
                hrName, role, company, fitParagraph, subject, Boolean.TRUE.equals(fromLinkedInPost));
    }
}
