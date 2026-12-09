package com.jobify.profile;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

/** Read and replace the personal profile (the whole JSON document). */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ResponseEntity<?> get() {
        return profileService.rawJson()
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "No profile saved yet. Save one with PUT /api/profile.")));
    }

    /** Replaces the whole profile. Send every field you want to keep. */
    @PutMapping
    public ResponseEntity<Map<String, Object>> put(@RequestBody JsonNode body) {
        ProfileService.UpdateResult result = profileService.update(body);
        return ResponseEntity.ok(Map.of("status", "saved", "warnings", result.warnings()));
    }

    @ExceptionHandler(ProfileValidationException.class)
    public ResponseEntity<Map<String, Object>> invalid(ProfileValidationException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", "Profile not saved", "problems", ex.problems()));
    }

    /** Used by every controller: mails can't be built without a profile. */
    @org.springframework.web.bind.annotation.RestControllerAdvice
    static class NotReadyHandler {
        @ExceptionHandler(ProfileNotReadyException.class)
        public ResponseEntity<Map<String, Object>> notReady(ProfileNotReadyException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage(), "problems", List.of()));
        }
    }
}
