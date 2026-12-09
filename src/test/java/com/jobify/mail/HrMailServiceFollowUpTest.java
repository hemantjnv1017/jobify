package com.jobify.mail;

import com.jobify.entities.Hr;
import com.jobify.entities.HrMailSentHistory;
import com.jobify.entities.HrUserMapping;
import com.jobify.entities.User;
import com.jobify.entities.UserCredentials;
import com.jobify.profile.TestProfiles;
import com.jobify.repository.HrMailSentHistoryRepository;
import com.jobify.repository.HrRepository;
import com.jobify.repository.HrUserMappingRepository;
import com.jobify.repository.UserRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HrMailServiceFollowUpTest {

    private static final String ME = "me@gmail.com";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final HrMailSentHistoryRepository historyRepository = mock(HrMailSentHistoryRepository.class);
    private final SmtpMailSenderFactory senderFactory = mock(SmtpMailSenderFactory.class);
    private final JavaMailSender mailSender = mock(JavaMailSender.class);

    private HrMailService service;
    private HrMailSentHistory original;

    @BeforeEach
    void setUp() {
        service = new HrMailService(userRepository, mock(HrRepository.class), mock(HrUserMappingRepository.class),
                historyRepository, senderFactory, new MailComposer(), TestProfiles.service());
        ReflectionTestUtils.setField(service, "emailEnabled", true);
        ReflectionTestUtils.setField(service, "followUpAfterDays", 5);

        User user = new User();
        ReflectionTestUtils.setField(user, "email", ME);
        UserCredentials credentials = mock(UserCredentials.class);
        when(credentials.getSmtpUsername()).thenReturn(ME);
        when(credentials.getSmtpPassword()).thenReturn("app-password");
        when(credentials.getUser()).thenReturn(user);
        ReflectionTestUtils.setField(user, "credentials", credentials);
        when(userRepository.findActiveWithCredentialsByEmail(ME)).thenReturn(Optional.of(user));

        Hr hr = new Hr();
        hr.setName("Priya Sharma");
        hr.setEmail("priya@acme.com");
        HrUserMapping mapping = new HrUserMapping();
        mapping.setUser(user);
        mapping.setHr(hr);

        original = new HrMailSentHistory();
        ReflectionTestUtils.setField(original, "id", 7L);
        original.setHrUserMapping(mapping);
        original.setRole("Java Developer");
        original.setCompany("Acme");
        original.setSubject("Application for Java Developer");
        original.setStatus("SENT");
        original.setMessageId("<abc@gmail.com>");
        original.setSentTime(LocalDateTime.now().minusDays(6));
        when(historyRepository.findWithContactById(7L)).thenReturn(Optional.of(original));

        when(senderFactory.create(ME, "app-password")).thenReturn(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void followUpGoesIntoTheSameThread() throws Exception {
        service.sendFollowUp(ME, 7L);

        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        MimeMessage message = sent.getValue();
        assertThat(message.getSubject()).isEqualTo("Re: Application for Java Developer");
        assertThat(message.getHeader("In-Reply-To", null)).isEqualTo("<abc@gmail.com>");
        assertThat(message.getHeader("References", null)).isEqualTo("<abc@gmail.com>");
        assertThat(message.getHeader("Message-ID", null)).endsWith("@gmail.com>");

        ArgumentCaptor<HrMailSentHistory> saved = ArgumentCaptor.forClass(HrMailSentHistory.class);
        verify(historyRepository).save(saved.capture());
        assertThat(saved.getValue().isFollowUp()).isTrue();
        assertThat(saved.getValue().getFollowUpOf()).isSameAs(original);
        assertThat(saved.getValue().getStatus()).isEqualTo("SENT");
    }

    @Test
    void refusesSecondFollowUp() {
        when(historyRepository.existsByFollowUpOf_IdAndStatus(7L, "SENT")).thenReturn(true);

        assertThatThrownBy(() -> service.sendFollowUp(ME, 7L))
                .isInstanceOf(MailActionException.class)
                .hasMessageContaining("already sent");
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void refusesWhenHrReplied() {
        original.setRepliedTime(LocalDateTime.now());

        assertThatThrownBy(() -> service.sendFollowUp(ME, 7L))
                .isInstanceOf(MailActionException.class)
                .hasMessageContaining("replied");
    }

    @Test
    void refusesSomeoneElsesMail() {
        assertThatThrownBy(() -> service.sendFollowUp("other@gmail.com", 7L))
                .isInstanceOf(MailActionException.class)
                .hasMessageContaining("No mail found");
    }

    @Test
    void historyMarksOldUnansweredApplicationsAsDue() {
        HrMailSentHistory recent = new HrMailSentHistory();
        ReflectionTestUtils.setField(recent, "id", 8L);
        recent.setHrUserMapping(original.getHrUserMapping());
        recent.setRole("SDE");
        recent.setSubject("s");
        recent.setStatus("SENT");
        recent.setSentTime(LocalDateTime.now().minusDays(1));
        when(historyRepository.findAllOrderByCreatedTimeDesc()).thenReturn(List.of(recent, original));

        List<MailHistoryResponse> history = service.listMailHistory();

        assertThat(history.get(0).followUpDue()).isFalse();
        assertThat(history.get(1).followUpDue()).isTrue();
        assertThat(history.get(1).mailType()).isEqualTo("APPLICATION");
    }
}
