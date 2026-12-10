package com.example.SelfOrderingRestaurant.Security;

import com.example.SelfOrderingRestaurant.Entity.User;
import com.example.SelfOrderingRestaurant.Enum.UserStatus;
import com.example.SelfOrderingRestaurant.Enum.UserType;
import com.example.SelfOrderingRestaurant.Repository.UserRepository;
import com.example.SelfOrderingRestaurant.Service.JwtTokenService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SecurityUnitTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private CustomUserDetailsService customUserDetailsService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void customUserDetailsService_activeUser_returnsUserDetails() {
        User user = new User();
        user.setUsername("staff1");
        user.setPassword("hashed");
        user.setUserStatus(UserStatus.ACTIVE);
        when(userRepository.findByUsernameOrEmail("staff1", "staff1")).thenReturn(Optional.of(user));

        UserDetails details = customUserDetailsService.loadUserByUsername("staff1");
        assertThat(details.getUsername()).isEqualTo("staff1");
        assertThat(details.getPassword()).isEqualTo("hashed");
    }

    @Test
    void customUserDetailsService_inactiveOrMissing_throws() {
        User inactive = new User();
        inactive.setUserStatus(UserStatus.INACTIVE);
        when(userRepository.findByUsernameOrEmail("u1", "u1")).thenReturn(Optional.of(inactive));
        assertThatThrownBy(() -> customUserDetailsService.loadUserByUsername("u1"))
                .isInstanceOf(DisabledException.class);

        when(userRepository.findByUsernameOrEmail("missing", "missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> customUserDetailsService.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void jwtFilter_validToken_setsAuthenticationWithDbRole() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtTokenService, userRepository);
        User user = new User();
        user.setUsername("admin1");
        user.setPassword(null);
        user.setUserStatus(UserStatus.ACTIVE);
        user.setUserType(UserType.ADMIN);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/admin/users");
        req.addHeader("Authorization", "Bearer valid-jwt");
        MockHttpServletResponse res = new MockHttpServletResponse();

        when(jwtTokenService.extractUsername("valid-jwt")).thenReturn("admin1");
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(user));
        when(jwtTokenService.validateAccessToken("valid-jwt", user)).thenReturn(true);

        filter.doFilterInternal(req, res, filterChain);

        verify(filterChain).doFilter(req, res);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting("authority").containsExactly("ROLE_ADMIN");
    }

    @Test
    void jwtFilter_skipsInvalidInactiveMissingOrAlreadyAuthenticated() throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtTokenService, userRepository);
        MockHttpServletResponse res = new MockHttpServletResponse();

        // Missing header
        MockHttpServletRequest noHeader = new MockHttpServletRequest("GET", "/api/orders");
        filter.doFilterInternal(noHeader, res, filterChain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // Non-Bearer header
        MockHttpServletRequest basicHeader = new MockHttpServletRequest("GET", "/api/orders");
        basicHeader.addHeader("Authorization", "Basic abc");
        filter.doFilterInternal(basicHeader, res, filterChain);

        // User not found
        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/orders");
        req1.addHeader("Authorization", "Bearer t1");
        when(jwtTokenService.extractUsername("t1")).thenReturn("ghost");
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        filter.doFilterInternal(req1, res, filterChain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // Inactive user
        User inactive = new User();
        inactive.setUserStatus(UserStatus.INACTIVE);
        when(jwtTokenService.extractUsername("t2")).thenReturn("off");
        when(userRepository.findByUsername("off")).thenReturn(Optional.of(inactive));
        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/orders");
        req2.addHeader("Authorization", "Bearer t2");
        filter.doFilterInternal(req2, res, filterChain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // Forged JWT throws inside authenticate
        when(jwtTokenService.extractUsername("bad")).thenThrow(new MalformedJwtException("bad"));
        MockHttpServletRequest req3 = new MockHttpServletRequest("GET", "/api/orders");
        req3.addHeader("Authorization", "Bearer bad");
        filter.doFilterInternal(req3, res, filterChain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        // Already authenticated skips lookup
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("u", null, List.of()));
        MockHttpServletRequest req4 = new MockHttpServletRequest("GET", "/api/orders");
        req4.addHeader("Authorization", "Bearer t1");
        filter.doFilterInternal(req4, res, filterChain);

        // shouldNotFilter branches
        assertThat(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/auth/login"))).isTrue();
        assertThat(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/auth"))).isTrue();
        assertThat(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/orders"))).isFalse();
    }

    @Test
    void securityUtils_authenticationRolesAndTokenValidation() {
        SecurityUtils utils = new SecurityUtils();
        ReflectionTestUtils.setField(utils, "jwtTokenService", jwtTokenService);

        // Unauthenticated
        assertThat(utils.isAuthenticated()).isFalse();
        assertThat(utils.hasRole("ADMIN")).isFalse();
        assertThat(utils.getCurrentUsername()).isNull();
        assertThat(utils.getCurrentUserRoles()).isEmpty();

        // Anonymous user
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("anonymousUser", null, List.of()));
        assertThat(utils.isAuthenticated()).isFalse();

        // Principal as UserDetails with STAFF role
        UserDetails principal = new org.springframework.security.core.userdetails.User(
                "staff1", "pw", List.of(new SimpleGrantedAuthority("ROLE_STAFF")));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));

        assertThat(utils.isAuthenticated()).isTrue();
        assertThat(utils.getCurrentUsername()).isEqualTo("staff1");
        assertThat(utils.getCurrentUserRoles()).containsExactly("STAFF");
        assertThat(utils.isStaff()).isTrue();
        assertThat(utils.isAdmin()).isFalse();
        assertThat(utils.isCustomer()).isFalse();

        // Principal as String with ADMIN + CUSTOMER
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("owner", null,
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"),
                                new SimpleGrantedAuthority("ROLE_CUSTOMER"))));
        assertThat(utils.getCurrentUsername()).isEqualTo("owner");
        assertThat(utils.isAdmin()).isTrue();
        assertThat(utils.isStaff()).isTrue();
        assertThat(utils.isCustomer()).isTrue();

        // Token validation branches
        when(jwtTokenService.isTokenExpired("ok")).thenReturn(false);
        when(jwtTokenService.isTokenExpired("exp")).thenThrow(new ExpiredJwtException(null, null, "expired"));
        when(jwtTokenService.isTokenExpired("mal")).thenThrow(new MalformedJwtException("malformed"));
        when(jwtTokenService.isTokenExpired("err")).thenThrow(new RuntimeException("boom"));

        assertThat(utils.validateToken("ok")).isTrue();
        assertThat(utils.validateToken("exp")).isFalse();
        assertThat(utils.validateToken("mal")).isFalse();
        assertThat(utils.validateToken("err")).isFalse();
    }
}
