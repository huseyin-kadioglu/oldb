package org.hk.flixly.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityConfigurationIT {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicCatalogEndpointsRemainReadableWithoutAuth() throws Exception {
        mockMvc.perform(get("/books/"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/search/suggestions").param("q", "a"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/discover/collections"))
                .andExpect(status().isOk());
    }

    @Test
    void adminMailAndPrivateSurfacesRejectAnonymous() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/catalog/editorial-shelves"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/send-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"a@b.com\",\"subject\":\"x\",\"body\":\"y\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/profile/"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/notifications"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void regularUserCannotAccessAdminOrMail() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/catalog/editorial-shelves"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/send-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"a@b.com\",\"subject\":\"x\",\"body\":\"y\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "MODERATOR")
    void moderatorCannotAccessAdminOrMail() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/send-email")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"to\":\"a@b.com\",\"subject\":\"x\",\"body\":\"y\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void actuatorHealthIsPublicButOtherActuatorEndpointsAreNot() throws Exception {
        // Health may be 200 or 503 (component DOWN); either proves anonymous access is allowed.
        mockMvc.perform(get("/actuator/health"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    if (status != 200 && status != 503) {
                        throw new AssertionError("expected 200 or 503 for /actuator/health but was " + status);
                    }
                });
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void commentWritesRequireAuthentication() throws Exception {
        mockMvc.perform(post("/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"BOOK\",\"targetId\":1,\"body\":\"x\"}"))
                .andExpect(status().isUnauthorized());
    }
}
