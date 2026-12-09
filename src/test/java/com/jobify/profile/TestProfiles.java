package com.jobify.profile;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A fixed, fictional profile for tests. */
public final class TestProfiles {

    private TestProfiles() {
    }

    public static Profile sample() {
        return new Profile(
                "Asha Verma",
                "+91 90000 00000",
                "asha@example.com",
                "I’m **Asha Verma**, a Software Developer with **3 years of experience** in backend systems.",
                "Java & Spring Boot | Immediate Joiner",
                List.of(new Profile.SnapshotItem("Backend", "Java, Spring Boot, Microservices"),
                        new Profile.SnapshotItem("Data", "PostgreSQL, Redis & Kafka")),
                "Immediate Joiner",
                List.of("Java", "Spring Boot", "Microservices", "Kafka", "PostgreSQL", "Redis", "AWS"),
                List.of("Built UPI mandate flows"),
                Map.of(),
                "Asha_Verma_CV.pdf");
    }

    /** A ProfileService mock that returns the sample profile. */
    public static ProfileService service() {
        return service(sample());
    }

    public static ProfileService service(Profile profile) {
        ProfileService service = mock(ProfileService.class);
        when(service.find()).thenReturn(Optional.ofNullable(profile));
        if (profile != null) {
            when(service.get()).thenReturn(profile);
        } else {
            when(service.get()).thenThrow(new ProfileNotReadyException("No profile saved yet."));
        }
        return service;
    }
}
