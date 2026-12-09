package com.jobify.mail;

import com.jobify.entities.Hr;
import com.jobify.entities.HrMailSentHistory;
import com.jobify.entities.HrUserMapping;
import com.jobify.entities.User;
import com.jobify.entities.UserCredentials;
import com.jobify.profile.Profile;
import com.jobify.profile.ProfileService;
import com.jobify.repository.HrMailSentHistoryRepository;
import com.jobify.repository.HrRepository;
import com.jobify.repository.HrUserMappingRepository;
import com.jobify.repository.UserRepository;
import com.jobify.user.UserCredentialsNotFoundException;
import com.jobify.user.UserNotFoundException;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class HrMailService {

    private static final String STATUS_SENT = "SENT";
    private static final String STATUS_FAILED = "FAILED";

    @Value("${email.email-enabled}")
    private boolean emailEnabled;

    @Value("${jobify.follow-up.after-days:5}")
    private int followUpAfterDays;

    private static final Logger log = LoggerFactory.getLogger(HrMailService.class);

    static final String CV_FOLDER = "cv/";

    private final UserRepository userRepository;
    private final HrRepository hrRepository;
    private final HrUserMappingRepository hrUserMappingRepository;
    private final HrMailSentHistoryRepository hrMailSentHistoryRepository;
    private final SmtpMailSenderFactory smtpMailSenderFactory;
    private final MailComposer mailComposer;
    private final ProfileService profileService;

    public HrMailService(
            UserRepository userRepository,
            HrRepository hrRepository,
            HrUserMappingRepository hrUserMappingRepository,
            HrMailSentHistoryRepository hrMailSentHistoryRepository,
            SmtpMailSenderFactory smtpMailSenderFactory,
            MailComposer mailComposer,
            ProfileService profileService
    ) {
        this.userRepository = userRepository;
        this.hrRepository = hrRepository;
        this.hrUserMappingRepository = hrUserMappingRepository;
        this.hrMailSentHistoryRepository = hrMailSentHistoryRepository;
        this.smtpMailSenderFactory = smtpMailSenderFactory;
        this.mailComposer = mailComposer;
        this.profileService = profileService;
    }

    public MailComposer.MailContent preview(MailComposer.ApplicationDetails details) {
        return mailComposer.application(profileService.get(), details);
    }

    @Transactional
    public void sendToHr(String fromEmail, SendHrMailRequest request) {
        UserCredentials credentials = credentialsFor(fromEmail);
        User user = credentials.getUser();

        Hr hr = findOrCreateHr(request.email(), request.hrName());
        if (!hr.isActive()) {
            throw new IllegalStateException("HR contact is inactive: " + request.email());
        }

        HrUserMapping mapping = findOrCreateMapping(user, hr);
        Profile profile = profileService.get();
        MailComposer.MailContent content = mailComposer.application(profile, request.details());

        HrMailSentHistory history = new HrMailSentHistory();
        history.setHrUserMapping(mapping);
        history.setRole(request.role());
        history.setCompany(blankToNull(request.company()));
        history.setSubject(content.subject());
        history.setCcEmails(formatCcEmails(request.cc()));
        history.setMailType(HrMailSentHistory.MAIL_TYPE_APPLICATION);

        send(credentials, profile, hr.getEmail(), request.cc(), content, null, history);
    }

    /** Sends a follow-up in the same thread as an earlier application. */
    @Transactional
    public void sendFollowUp(String fromEmail, Long historyId) {
        HrMailSentHistory original = hrMailSentHistoryRepository.findWithContactById(historyId)
                .orElseThrow(() -> new MailActionException(HttpStatus.NOT_FOUND, "No mail found with id " + historyId));
        HrUserMapping mapping = original.getHrUserMapping();
        if (!mapping.getUser().getEmail().equalsIgnoreCase(fromEmail)) {
            throw new MailActionException(HttpStatus.NOT_FOUND, "No mail found with id " + historyId);
        }
        if (original.isFollowUp()) {
            throw new MailActionException(HttpStatus.CONFLICT, "This is already a follow-up. Follow up on the original application instead.");
        }
        if (!STATUS_SENT.equals(original.getStatus())) {
            throw new MailActionException(HttpStatus.CONFLICT, "The original mail was not sent, so there is nothing to follow up on.");
        }
        if (original.getRepliedTime() != null) {
            throw new MailActionException(HttpStatus.CONFLICT, "You marked this HR as replied. No follow-up needed.");
        }
        if (hrMailSentHistoryRepository.existsByFollowUpOf_IdAndStatus(historyId, STATUS_SENT)) {
            throw new MailActionException(HttpStatus.CONFLICT, "A follow-up was already sent for this application.");
        }

        UserCredentials credentials = credentialsFor(fromEmail);
        Profile profile = profileService.get();
        Hr hr = mapping.getHr();
        MailComposer.MailContent content = mailComposer.followUp(
                profile, hr.getName(), original.getRole(), original.getCompany(), original.getSubject(), original.getSentTime());

        HrMailSentHistory history = new HrMailSentHistory();
        history.setHrUserMapping(mapping);
        history.setRole(original.getRole());
        history.setCompany(original.getCompany());
        history.setSubject(content.subject());
        history.setCcEmails(original.getCcEmails());
        history.setMailType(HrMailSentHistory.MAIL_TYPE_FOLLOW_UP);
        history.setFollowUpOf(original);

        send(credentials, profile, hr.getEmail(), parseCc(original.getCcEmails()), content,
                original.getMessageId(), history);
    }

    @Transactional
    public void setReplied(String fromEmail, Long historyId, boolean replied) {
        HrMailSentHistory history = hrMailSentHistoryRepository.findWithContactById(historyId)
                .filter(h -> h.getHrUserMapping().getUser().getEmail().equalsIgnoreCase(fromEmail))
                .orElseThrow(() -> new MailActionException(HttpStatus.NOT_FOUND, "No mail found with id " + historyId));
        HrMailSentHistory application = history.isFollowUp() && history.getFollowUpOf() != null
                ? history.getFollowUpOf()
                : history;
        application.setRepliedTime(replied ? LocalDateTime.now() : null);
        hrMailSentHistoryRepository.save(application);
        log.info("Marked mail id={} as {}", application.getId(), replied ? "replied" : "not replied");
    }

    private UserCredentials credentialsFor(String fromEmail) {
        User user = userRepository.findActiveWithCredentialsByEmail(fromEmail)
                .orElseThrow(() -> new UserNotFoundException(fromEmail));
        UserCredentials credentials = user.getCredentials();
        if (credentials == null) {
            throw new UserCredentialsNotFoundException(fromEmail);
        }
        return credentials;
    }

    /**
     * Sends the mail with the CV attached and records it in history. When inReplyTo is set, the mail
     * carries In-Reply-To / References headers so mail clients show it in the same thread.
     */
    private void send(
            UserCredentials credentials,
            Profile profile,
            String to,
            List<String> cc,
            MailComposer.MailContent content,
            String inReplyTo,
            HrMailSentHistory history
    ) {
        JavaMailSender mailSender = smtpMailSenderFactory.create(
                credentials.getSmtpUsername(),
                credentials.getSmtpPassword()
        );
        String fromAddress = credentials.getSmtpUsername();

        log.info("Sending {} mail from {} to {} role={} cc={}",
                history.getMailType(), fromAddress, to, history.getRole(), cc);

        String cvPath = CV_FOLDER + profile.cvFileName();
        ClassPathResource cv = new ClassPathResource(cvPath);
        if (!cv.exists()) {
            log.error("CV PDF missing on classpath: {}", cvPath);
            throw new IllegalStateException("CV not found. Put your CV at src/main/resources/" + cvPath
                    + " or change cvFileName in your profile.");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true);
            helper.setFrom(fromAddress);
            helper.setTo(to);
            if (cc != null && !cc.isEmpty()) {
                helper.setCc(cc.toArray(String[]::new));
            }
            helper.setSubject(content.subject());
            helper.setText(content.html(), true);
            helper.addAttachment(profile.cvFileName(), cv);

            // Our own Message-ID (Spring keeps a pre-set one when sending) so a later follow-up can reply to it.
            String messageId = newMessageId(fromAddress);
            message.setHeader("Message-ID", messageId);
            if (inReplyTo != null && !inReplyTo.isBlank()) {
                message.setHeader("In-Reply-To", inReplyTo);
                message.setHeader("References", inReplyTo);
            }
            history.setMessageId(messageId);

            if (emailEnabled) {
                mailSender.send(message);
                log.info("{} mail with CV sent from {} to {}", history.getMailType(), fromAddress, to);
            } else {
                log.info("Email sending disabled; recorded history without SMTP send for {}", to);
            }
            saveMailHistory(history, STATUS_SENT, null, LocalDateTime.now());
        } catch (MessagingException ex) {
            log.error("Failed to prepare mail to {}", to, ex);
            saveMailHistory(history, STATUS_FAILED, ex.getMessage(), null);
            throw new MailPreparationException("Failed to prepare HR mail with CV attachment", ex);
        } catch (MailException ex) {
            log.error("Failed to send mail to {}", to, ex);
            saveMailHistory(history, STATUS_FAILED, ex.getMessage(), null);
            throw ex;
        }
    }

    static String newMessageId(String fromAddress) {
        int at = fromAddress == null ? -1 : fromAddress.lastIndexOf('@');
        String domain = at >= 0 ? fromAddress.substring(at + 1) : "jobify.local";
        return "<" + UUID.randomUUID() + "@" + domain + ">";
    }

    private Hr findOrCreateHr(String hrEmail, String hrName) {
        return hrRepository.findByEmail(hrEmail)
                .map(existing -> {
                    if (!existing.getName().equals(hrName)) {
                        existing.setName(hrName);
                        return hrRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    Hr hr = new Hr();
                    hr.setName(hrName);
                    hr.setEmail(hrEmail);
                    Hr saved = hrRepository.save(hr);
                    log.info("Created HR contact id={} email={}", saved.getId(), hrEmail);
                    return saved;
                });
    }

    private HrUserMapping findOrCreateMapping(User user, Hr hr) {
        return hrUserMappingRepository.findByUser_IdAndHr_Id(user.getId(), hr.getId())
                .map(existing -> {
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        return hrUserMappingRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    HrUserMapping mapping = new HrUserMapping();
                    mapping.setUser(user);
                    mapping.setHr(hr);
                    HrUserMapping saved = hrUserMappingRepository.save(mapping);
                    log.info("Created HR user mapping id={} userId={} hrId={}",
                            saved.getId(), user.getId(), hr.getId());
                    return saved;
                });
    }

    private void saveMailHistory(HrMailSentHistory history, String status, String errorMessage, LocalDateTime sentTime) {
        history.setStatus(status);
        history.setErrorMessage(errorMessage);
        history.setSentTime(sentTime);
        hrMailSentHistoryRepository.save(history);
        log.info("Saved mail history id={} type={} status={} mappingId={}",
                history.getId(), history.getMailType(), status, history.getHrUserMapping().getId());
    }

    private static String formatCcEmails(List<String> cc) {
        if (cc == null || cc.isEmpty()) {
            return null;
        }
        return String.join(",", cc);
    }

    private static List<String> parseCc(String ccEmails) {
        if (ccEmails == null || ccEmails.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(ccEmails.split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Transactional(readOnly = true)
    public List<MailHistoryResponse> listMailHistory() {
        List<HrMailSentHistory> all = hrMailSentHistoryRepository.findAllOrderByCreatedTimeDesc();
        Set<Long> followedUp = all.stream()
                .filter(h -> h.isFollowUp() && STATUS_SENT.equals(h.getStatus()) && h.getFollowUpOf() != null)
                .map(h -> h.getFollowUpOf().getId())
                .collect(Collectors.toSet());
        LocalDateTime dueBefore = LocalDateTime.now().minusDays(followUpAfterDays);

        return all.stream()
                .map(h -> {
                    boolean followUpSent = followedUp.contains(h.getId());
                    boolean due = !h.isFollowUp()
                            && STATUS_SENT.equals(h.getStatus())
                            && h.getSentTime() != null
                            && h.getSentTime().isBefore(dueBefore)
                            && h.getRepliedTime() == null
                            && !followUpSent;
                    return MailHistoryResponse.from(h, followUpSent, due);
                })
                .toList();
    }
}
