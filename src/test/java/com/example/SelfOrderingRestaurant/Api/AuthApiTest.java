package com.example.SelfOrderingRestaurant.Api;

import com.example.SelfOrderingRestaurant.Controller.AuthController;
import com.example.SelfOrderingRestaurant.Dto.Response.UserResponseDTO.AuthResponseDto;
import com.example.SelfOrderingRestaurant.Exception.GlobalExeptionHandler;
import com.example.SelfOrderingRestaurant.Service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthApiTest {

    private AuthService authService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExeptionHandler())
                .build();
    }

    @Test
    void login_validAndErrorAndMethodNotAllowed() throws Exception {
        AuthResponseDto res = new AuthResponseDto();
        res.setAccessToken("acc-jwt");
        res.setRefreshToken("ref-jwt");
        res.setUsername("staff1");
        res.setUserType("STAFF");
        when(authService.login(any())).thenReturn(res);

        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/auth/login")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"staff1\",\"password\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("acc-jwt"))
                .andExpect(jsonPath("$.userType").value("STAFF"));

        assertThat(session.getAttribute("isConnected")).isEqualTo(true);
        assertThat(session.getAttribute("tableNumber")).isEqualTo("1");

        // Blank password rejected by @Valid -> 400
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"staff1\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        // Wrong credentials -> 401
        when(authService.login(any())).thenThrow(new BadCredentialsException("bad"));
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"staff1\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        // GET /api/auth/login -> 405
        mvc.perform(get("/api/auth/login"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void registerVerifyResendAndGoogleLogin_coverAllEndpoints() throws Exception {
        AuthResponseDto otpSent = new AuthResponseDto();
        otpSent.setMessage("OTP_SENT_TO_EMAIL");
        when(authService.registerCustomer(any())).thenReturn(otpSent);

        mvc.perform(post("/api/auth/customer/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"khach1\",\"email\":\"k1@test.com\",\"password\":\"12345678\",\"fullname\":\"Khách 1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("OTP_SENT_TO_EMAIL"));

        mvc.perform(post("/api/auth/customer/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"a\",\"email\":\"bad\",\"password\":\"123\",\"fullname\":\"\"}"))
                .andExpect(status().isBadRequest());

        AuthResponseDto verified = new AuthResponseDto();
        verified.setMessage("VERIFICATION_SUCCESSFUL");
        when(authService.verifyRegisterOtp(any())).thenReturn(verified);
        mvc.perform(post("/api/auth/customer/verify-register-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"k1@test.com\",\"otp\":\"888999\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("VERIFICATION_SUCCESSFUL"));

        mvc.perform(post("/api/auth/customer/resend-register-otp").param("email", "k1@test.com"))
                .andExpect(status().isOk());
        verify(authService).resendRegisterOtp("k1@test.com");

        AuthResponseDto google = new AuthResponseDto();
        google.setUserType("STAFF");
        when(authService.staffGoogleLogin(any())).thenReturn(google);
        mvc.perform(post("/api/auth/staff/google-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"google-id-tok\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userType").value("STAFF"));
    }

    @Test
    void refreshLogoutAndPasswordReset_coverBodyAndHeaderTokens() throws Exception {
        AuthResponseDto refreshed = new AuthResponseDto();
        refreshed.setAccessToken("new-acc");
        when(authService.refreshToken(any())).thenReturn(refreshed);

        mvc.perform(post("/api/auth/refresh-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"ref-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-acc"));

        // Logout with body token, then Bearer fallback, then empty
        mvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"ref-body\"}"))
                .andExpect(status().isOk());
        verify(authService).logout("ref-body");

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer acc-hdr"))
                .andExpect(status().isOk());
        verify(authService).logout("acc-hdr");

        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isOk());
        verify(authService).logout(null);

        mvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"staff@test.com\",\"username\":\"staff1\"}"))
                .andExpect(status().isOk());
        verify(authService).forgotPassword(any());

        mvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\":\"654321\",\"newPassword\":\"NewPass@123\"}"))
                .andExpect(status().isOk());
        verify(authService).resetPassword(any());
    }
}
