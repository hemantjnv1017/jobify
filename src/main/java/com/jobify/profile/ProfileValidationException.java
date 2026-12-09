package com.jobify.profile;

import java.util.List;

public class ProfileValidationException extends RuntimeException {

    private final List<String> problems;

    public ProfileValidationException(List<String> problems) {
        super("Profile is invalid: " + String.join("; ", problems));
        this.problems = List.copyOf(problems);
    }

    public List<String> problems() {
        return problems;
    }
}
