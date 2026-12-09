package com.jobify.profile;

/** The profile is missing or invalid, so mails can't be built. */
public class ProfileNotReadyException extends RuntimeException {
    public ProfileNotReadyException(String message) {
        super(message);
    }
}
