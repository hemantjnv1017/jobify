package com.jobify.profile;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileServiceTest {

    private static final String VALID = """
            {
              "fullName": "Asha Verma",
              "phone": "+91 90000 00000",
              "senderEmail": "asha@example.com",
              "intro": "I’m **Asha**",
              "subjectTagline": "Java | Immediate Joiner",
              "snapshot": [{"label": "Backend", "value": "Java"}],
              "skills": ["Java", "Kafka"],
              "links": {"github": "https://github.com/asha"},
              "cvFileName": "Asha_CV.pdf",
              "twitter": "@asha"
            }
            """;

    private final JsonMapper json = JsonMapper.builder().build();
    private final AppProfileRepository repository = mock(AppProfileRepository.class);
    private ProfileService service;

    @BeforeEach
    void setUp() {
        service = new ProfileService(repository, json, seed(VALID));
    }

    private static Resource seed(String content) {
        return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getDescription() {
                return "test seed";
            }
        };
    }

    private JsonNode tree(String raw) {
        return json.readTree(raw);
    }

    @Test
    void validProfileParsesAndWarnsAboutUnknownKeys() {
        ProfileService.Parsed parsed = service.parse(tree(VALID));

        assertThat(parsed.problems()).isEmpty();
        assertThat(parsed.warnings()).singleElement().asString().contains("\"twitter\" is not used");
        assertThat(parsed.profile().skills()).containsExactly("Java", "Kafka");
        assertThat(parsed.profile().highlights()).isEmpty();
    }

    @Test
    void reportsEveryProblemAtOnce() {
        ProfileService.Parsed parsed = service.parse(tree("""
                {"fullName": " ", "senderEmail": "not-an-email", "cvFileName": "../secret.txt",
                 "snapshot": [{"label": "Backend"}], "links": {"github": "javascript:alert(1)"}}
                """));

        assertThat(parsed.problems()).containsExactlyInAnyOrder(
                "fullName is required",
                "phone is required",
                "intro is required",
                "subjectTagline is required",
                "senderEmail is not a valid email address",
                "cvFileName must be a plain file name ending in .pdf (no folders), e.g. My_CV.pdf",
                "snapshot[0] needs both \"label\" and \"value\"",
                "links.github must start with https://");
    }

    @Test
    void wrongTypeIsAProblemNotACrash() {
        ProfileService.Parsed parsed = service.parse(tree("{\"skills\": {\"a\": 1}}"));

        assertThat(parsed.problems()).singleElement().asString().startsWith("Wrong value type");
    }

    @Test
    void firstStartSeedsTheTableAndLoads() {
        when(repository.existsById(AppProfile.SINGLE_ROW_ID)).thenReturn(false);
        ArgumentCaptor<AppProfile> saved = ArgumentCaptor.forClass(AppProfile.class);
        when(repository.save(saved.capture())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findById(AppProfile.SINGLE_ROW_ID)).thenAnswer(inv -> Optional.of(saved.getValue()));

        service.loadOnStartup();

        assertThat(tree(saved.getValue().getData()).get("fullName").asString()).isEqualTo("Asha Verma");
        assertThat(service.get().fullName()).isEqualTo("Asha Verma");
    }

    @Test
    void existingRowIsNeverOverwrittenBySeed() {
        when(repository.existsById(AppProfile.SINGLE_ROW_ID)).thenReturn(true);
        when(repository.findById(AppProfile.SINGLE_ROW_ID))
                .thenReturn(Optional.of(new AppProfile(VALID.replace("Asha Verma", "Changed In DB"))));

        service.loadOnStartup();

        verify(repository, never()).save(any());
        assertThat(service.get().fullName()).isEqualTo("Changed In DB");
    }

    @Test
    void brokenRowKeepsAppUpButExplainsWhatToFix() {
        when(repository.existsById(AppProfile.SINGLE_ROW_ID)).thenReturn(true);
        when(repository.findById(AppProfile.SINGLE_ROW_ID))
                .thenReturn(Optional.of(new AppProfile("{\"fullName\": \"A\"}")));

        service.loadOnStartup();

        assertThat(service.find()).isEmpty();
        assertThatThrownBy(service::get)
                .isInstanceOf(ProfileNotReadyException.class)
                .hasMessageContaining("phone is required")
                .hasMessageContaining("PUT /api/profile");
    }

    @Test
    void updateSavesAndRefreshesTheCacheWithoutRestart() {
        when(repository.findById(AppProfile.SINGLE_ROW_ID)).thenReturn(Optional.empty());

        ProfileService.UpdateResult result = service.update(tree(VALID.replace("+91 90000 00000", "+91 1")));

        verify(repository).save(any(AppProfile.class));
        assertThat(service.get().phone()).isEqualTo("+91 1");
        assertThat(result.warnings()).hasSize(1);
    }

    @Test
    void invalidUpdateIsRejectedAndOldProfileKept() {
        when(repository.findById(AppProfile.SINGLE_ROW_ID)).thenReturn(Optional.empty());
        service.update(tree(VALID));

        assertThatThrownBy(() -> service.update(tree("{\"fullName\": \"Only name\"}")))
                .isInstanceOf(ProfileValidationException.class);
        assertThat(service.get().fullName()).isEqualTo("Asha Verma");
    }

    @Test
    void factsForAiLeaveOutContactDetails() {
        Profile profile = service.parse(tree(VALID)).profile();

        assertThat(profile.factsForAi())
                .contains("Name: Asha Verma", "Skills: Java, Kafka", "- Backend: Java", "About: I’m Asha")
                .doesNotContain("+91")
                .doesNotContain("asha@example.com")
                .doesNotContain("github.com");
    }
}
