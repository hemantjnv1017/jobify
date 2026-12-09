package com.jobify.mail;

import org.springframework.http.HttpStatus;

/** A follow-up / reply action that can't be done, with a message meant for the user. */
public class MailActionException extends RuntimeException {

    private final HttpStatus status;

    public MailActionException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
