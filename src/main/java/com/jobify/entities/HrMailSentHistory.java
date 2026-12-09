package com.jobify.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "hr_mail_sent_history")
public class HrMailSentHistory {

    public static final String MAIL_TYPE_APPLICATION = "APPLICATION";
    public static final String MAIL_TYPE_FOLLOW_UP = "FOLLOW_UP";


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hr_user_mapping_id", nullable = false)
    private HrUserMapping hrUserMapping;

    @Column(nullable = false, length = 255)
    private String role;

    @Column(nullable = false, length = 500)
    private String subject;

    @Column(name = "cc_emails")
    private String ccEmails;

    @Column(nullable = false, length = 50)
    private String status;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "sent_time")
    private LocalDateTime sentTime;

    @Column(length = 255)
    private String company;

    /** RFC 5322 Message-ID of the sent mail; follow-ups reply to it so they land in the same thread. */
    @Column(name = "message_id", length = 255)
    private String messageId;

    /** APPLICATION or FOLLOW_UP. Null on rows created before this column existed (= APPLICATION). */
    @Column(name = "mail_type", length = 20)
    private String mailType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "follow_up_of_id")
    private HrMailSentHistory followUpOf;

    /** Set by the user when the HR replied, so no follow-up is suggested. */
    @Column(name = "replied_time")
    private LocalDateTime repliedTime;

    @CreationTimestamp
    @Column(name = "created_time", nullable = false, updatable = false)
    private LocalDateTime createdTime;

    public Long getId() {
        return id;
    }

    public HrUserMapping getHrUserMapping() {
        return hrUserMapping;
    }

    public void setHrUserMapping(HrUserMapping hrUserMapping) {
        this.hrUserMapping = hrUserMapping;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getCcEmails() {
        return ccEmails;
    }

    public void setCcEmails(String ccEmails) {
        this.ccEmails = ccEmails;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getSentTime() {
        return sentTime;
    }

    public void setSentTime(LocalDateTime sentTime) {
        this.sentTime = sentTime;
    }

    public LocalDateTime getCreatedTime() {
        return createdTime;
    }

    public String getCompany() {
        return company;
    }

    public void setCompany(String company) {
        this.company = company;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public String getMailType() {
        return mailType == null ? MAIL_TYPE_APPLICATION : mailType;
    }

    public void setMailType(String mailType) {
        this.mailType = mailType;
    }

    public boolean isFollowUp() {
        return MAIL_TYPE_FOLLOW_UP.equals(mailType);
    }

    public HrMailSentHistory getFollowUpOf() {
        return followUpOf;
    }

    public void setFollowUpOf(HrMailSentHistory followUpOf) {
        this.followUpOf = followUpOf;
    }

    public LocalDateTime getRepliedTime() {
        return repliedTime;
    }

    public void setRepliedTime(LocalDateTime repliedTime) {
        this.repliedTime = repliedTime;
    }
}
