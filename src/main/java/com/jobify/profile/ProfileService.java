package com.jobify.profile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Owns the personal profile: one JSON document in app_profile (row id 1).
 * Loaded once at startup and kept in memory; PUT /api/profile replaces it and refreshes the cache.
 * If the table is empty on first start, it is seeded from profile-seed.json; after that the DB is
 * the only source of truth.
 */
@Service
public class ProfileService {

    private static final Logger log = LoggerFactory.getLogger(ProfileService.class);

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern SAFE_FILE_NAME = Pattern.compile("^[A-Za-z0-9._ -]+\\.pdf$");

    static final Set<String> KNOWN_KEYS = Arrays.stream(Profile.class.getRecordComponents())
            .map(component -> component.getName())
            .collect(Collectors.toUnmodifiableSet());

    public record UpdateResult(Profile profile, List<String> warnings) {
    }

    record Parsed(Profile profile, JsonNode tree, List<String> problems, List<String> warnings) {
    }

    private final AppProfileRepository repository;
    private final JsonMapper json;
    private final Resource seed;

    private volatile Profile cached;
    private volatile String notReadyReason = "Profile has not been loaded yet.";

    public ProfileService(
            AppProfileRepository repository,
            JsonMapper jsonMapper,
            @Value("${jobify.profile.seed:classpath:profile/profile-seed.json}") Resource seed
    ) {
        this.repository = repository;
        this.json = jsonMapper.rebuild()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .build();
        this.seed = seed;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void loadOnStartup() {
        try {
            seedIfEmpty();
            reload();
        } catch (DataAccessException ex) {
            // Keep the app up; mail endpoints answer with this reason until the profile is fixed.
            fail("Could not read the profile from the database: " + ex.getMostSpecificCause().getMessage());
        }
    }

    /** The profile, or empty if it's missing/invalid (callers that can work without it). */
    public Optional<Profile> find() {
        return Optional.ofNullable(cached);
    }

    /** The profile, or a clear error saying how to fix it. */
    public Profile get() {
        Profile profile = cached;
        if (profile == null) {
            throw new ProfileNotReadyException(notReadyReason);
        }
        return profile;
    }

    /** The stored JSON as-is (including keys the app doesn't use yet). */
    public Optional<JsonNode> rawJson() {
        return repository.findById(AppProfile.SINGLE_ROW_ID).map(row -> json.readTree(row.getData()));
    }

    public UpdateResult update(JsonNode body) {
        Parsed parsed = parse(body);
        if (!parsed.problems().isEmpty()) {
            throw new ProfileValidationException(parsed.problems());
        }
        AppProfile row = repository.findById(AppProfile.SINGLE_ROW_ID)
                .orElseGet(() -> new AppProfile(null));
        row.setData(json.writeValueAsString(parsed.tree()));
        repository.save(row);
        cached = parsed.profile();
        parsed.warnings().forEach(warning -> log.warn("Profile: {}", warning));
        log.info("Profile updated for {}", parsed.profile().fullName());
        return new UpdateResult(parsed.profile(), parsed.warnings());
    }

    void reload() {
        Optional<AppProfile> row = repository.findById(AppProfile.SINGLE_ROW_ID);
        if (row.isEmpty()) {
            fail("No profile saved yet. Save one with PUT /api/profile.");
            return;
        }
        Parsed parsed;
        try {
            parsed = parse(json.readTree(row.get().getData()));
        } catch (JacksonException ex) {
            fail("The saved profile is not valid JSON (" + ex.getOriginalMessage() + "). Fix it with PUT /api/profile.");
            return;
        }
        if (!parsed.problems().isEmpty()) {
            fail("The saved profile has problems: " + String.join("; ", parsed.problems())
                    + ". Fix it with PUT /api/profile.");
            return;
        }
        parsed.warnings().forEach(warning -> log.warn("Profile: {}", warning));
        cached = parsed.profile();
        log.info("Loaded profile for {} ({} skills, {} highlights)",
                cached.fullName(), cached.skills().size(), cached.highlights().size());
    }

    private void fail(String reason) {
        cached = null;
        notReadyReason = reason;
        log.error("Profile not ready: {}", reason);
    }

    private void seedIfEmpty() {
        if (repository.existsById(AppProfile.SINGLE_ROW_ID)) {
            return;
        }
        if (!seed.exists()) {
            log.warn("No profile in the database and no seed file at {}", seed.getDescription());
            return;
        }
        try {
            JsonNode tree = json.readTree(seed.getContentAsString(StandardCharsets.UTF_8));
            repository.save(new AppProfile(json.writeValueAsString(tree)));
            log.info("Seeded profile from {}. From now on the database is the source of truth.", seed.getDescription());
        } catch (IOException | JacksonException ex) {
            log.error("Could not seed profile from {}: {}", seed.getDescription(), ex.getMessage());
        }
    }

    Parsed parse(JsonNode tree) {
        List<String> problems = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (tree == null || !tree.isObject()) {
            return new Parsed(null, tree, List.of("The profile must be a JSON object"), warnings);
        }

        tree.propertyNames().forEach(key -> {
            if (!KNOWN_KEYS.contains(key)) {
                warnings.add("\"" + key + "\" is not used by the app yet (kept as-is). Typo? Known keys: "
                        + KNOWN_KEYS.stream().sorted().collect(Collectors.joining(", ")));
            }
        });

        Profile profile;
        try {
            profile = json.treeToValue(tree, Profile.class);
        } catch (JacksonException ex) {
            return new Parsed(null, tree, List.of("Wrong value type: " + ex.getOriginalMessage()), warnings);
        }

        require(problems, "fullName", profile.fullName());
        require(problems, "phone", profile.phone());
        require(problems, "senderEmail", profile.senderEmail());
        require(problems, "intro", profile.intro());
        require(problems, "subjectTagline", profile.subjectTagline());
        require(problems, "cvFileName", profile.cvFileName());

        if (notBlank(profile.senderEmail()) && !EMAIL.matcher(profile.senderEmail().trim()).matches()) {
            problems.add("senderEmail is not a valid email address");
        }
        if (notBlank(profile.cvFileName()) && !SAFE_FILE_NAME.matcher(profile.cvFileName()).matches()) {
            problems.add("cvFileName must be a plain file name ending in .pdf (no folders), e.g. My_CV.pdf");
        }
        for (int i = 0; i < profile.snapshot().size(); i++) {
            Profile.SnapshotItem item = profile.snapshot().get(i);
            if (item == null || !notBlank(item.label()) || !notBlank(item.value())) {
                problems.add("snapshot[" + i + "] needs both \"label\" and \"value\"");
            }
        }
        for (Map.Entry<String, String> link : profile.links().entrySet()) {
            String url = link.getValue();
            if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
                problems.add("links." + link.getKey() + " must start with https://");
            }
        }
        return new Parsed(profile, tree, problems, warnings);
    }

    private static void require(List<String> problems, String key, String value) {
        if (!notBlank(value)) {
            problems.add(key + " is required");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
