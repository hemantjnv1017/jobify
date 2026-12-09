package com.jobify.linkedin;

import com.jobify.profile.Profile;
import com.jobify.profile.ProfileService;
import com.jobify.profile.TestProfiles;
import org.junit.jupiter.api.BeforeEach;
import java.util.Optional;
import com.jobify.repository.HrRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LinkedInPostController.class)
@Import({LinkedInPostExtractor.class, ClaudePostExtractor.class, PostExtractionService.class})
@TestPropertySource(properties = "jobify.ai.api-key=")
class LinkedInPostControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HrRepository hrRepository;

    @MockitoBean
    private ProfileService profileService;

    @BeforeEach
    void profile() {
        Profile profile = TestProfiles.sample();
        when(profileService.find()).thenReturn(Optional.of(profile));
        when(profileService.get()).thenReturn(profile);
    }

    @Test
    void extractsFieldsAndFlagsAlreadyContactedHr() throws Exception {
        when(hrRepository.existsByEmail("priya.sharma@acmepay.com")).thenReturn(true);

        mockMvc.perform(post("/api/linkedin/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"text": "Priya Sharma\\nWe're hiring: Java Backend Developer\\nJob ID: JB-77\\nCV to priya.sharma@acmepay.com"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hrEmail").value("priya.sharma@acmepay.com"))
                .andExpect(jsonPath("$.hrName").value("Priya Sharma"))
                .andExpect(jsonPath("$.role").value("Java Backend Developer"))
                .andExpect(jsonPath("$.alreadyContacted").value(true))
                .andExpect(jsonPath("$.source").value("rules"))
                .andExpect(jsonPath("$.jobId").value("JB-77"))
                .andExpect(jsonPath("$.suggestedSubject").value(org.hamcrest.Matchers.containsString("(Job ID: JB-77)")))
                .andExpect(jsonPath("$.fitParagraph").value(org.hamcrest.Matchers.containsString("Java")))
                .andExpect(jsonPath("$.warnings[0]").value(org.hamcrest.Matchers.containsString("already emailed")));
    }

    @Test
    void rejectsBlankText() throws Exception {
        mockMvc.perform(post("/api/linkedin/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\": \"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Paste the LinkedIn post text first"));
    }
}
