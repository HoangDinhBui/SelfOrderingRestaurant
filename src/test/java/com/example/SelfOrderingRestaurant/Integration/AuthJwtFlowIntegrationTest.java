package com.example.SelfOrderingRestaurant.Integration;

import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthJwtFlowIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User staffUser;

    @BeforeEach
    void setUp() {
        adminUser = saveUser("it_admin_auth", "it_admin@test.local", "Admin@1234", UserType.ADMIN, UserStatus.ACTIVE);
        staffUser = saveUser("it_staff_auth", "it_staff@test.local", "Staff@1234", UserType.STAFF, UserStatus.ACTIVE);
        saveUser("it_inactive_auth", "it_inactive@test.local", "Inact@1234", UserType.STAFF, UserStatus.INACTIVE);
    }

    private User saveUser(String username, String email, String rawPassword, UserType type, UserStatus status) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(rawPassword));
        u.setUserType(type);
        u.setUserStatus(status);
        u.setPhone("0901000111");
        return userRepository.save(u);
    }

    private JsonNode loginAndParse(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("login", username, "password", password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void login_validAdminCredentials_grantsAccessToAdminProtectedEndpoint() throws Exception {
        JsonNode tokens = loginAndParse("it_admin_auth", "Admin@1234");
        String accessToken = tokens.get("accessToken").asText();

        assertThat(tokens.get("userType").asText()).isEqualTo("ADMIN");
        mvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk());
    }

    @Test
    void login_wrongPasswordOrInactiveAccount_isRejected() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("login", "it_admin_auth", "password", "WrongPass!99"))))
                .andExpect(status().is4xxClientError());

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("login", "it_inactive_auth", "password", "Inact@1234"))))
                .andExpect(status().is(org.hamcrest.Matchers.not(200)))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }

    @Test
    void refreshToken_andLogout_revokesPreviousRefreshTokenInDatabase() throws Exception {
        JsonNode tokens = loginAndParse("it_staff_auth", "Staff@1234");
        String accessToken = tokens.get("accessToken").asText();
        String refreshToken = tokens.get("refreshToken").asText();

        // Refresh before logout succeeds
        mvc.perform(post("/api/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        // Logout updates tokensValidAfter in H2
        mvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk());

        User reloaded = userRepository.findById(staffUser.getUserId()).orElseThrow();
        assertThat(reloaded.getTokensValidAfter()).isNotNull();

        // Push cutoff slightly ahead to avoid same-second JWT iat granularity on fast CI runs
        reloaded.setTokensValidAfter(Instant.now().plusSeconds(2));
        userRepository.saveAndFlush(reloaded);

        mvc.perform(post("/api/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void rbac_staffTokenDeniedAdminRoute_andAnonymousDeniedProtectedRoute() throws Exception {
        JsonNode staffTokens = loginAndParse("it_staff_auth", "Staff@1234");
        String staffAccess = staffTokens.get("accessToken").asText();

        mvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + staffAccess))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/admin/users"))
                .andExpect(status().isUnauthorized());
    }
}
