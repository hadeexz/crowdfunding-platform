package com.hadee.crowdfunding_platform.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.Role;
import com.hadee.crowdfunding_platform.repository.UserRepository;
import com.hadee.crowdfunding_platform.service.JwtService;

import io.jsonwebtoken.JwtException;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @Mock private JwtService jwtService;
    @Mock private UserRepository userRepository;

    private JwtAuthenticationFilter filter() {
        return new JwtAuthenticationFilter(jwtService, userRepository);
    }

    private User user(boolean banned) {
        User u = new User();
        u.setId(7L);
        u.setFullName("Test User");
        u.setEmail("t@test.com");
        u.setRole(Role.USER);
        u.setBanned(banned);
        return u;
    }

    private MockHttpServletRequest requestWithToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer some.token.value");
        return request;
    }

    @AfterEach
    void clean() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void validToken_normalUser_isAuthenticated() throws Exception {
        when(jwtService.extractUserId("some.token.value")).thenReturn(7L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(false)));

        filter().doFilter(requestWithToken(), new MockHttpServletResponse(), new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        UserPrincipal principal =
                (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(7L, principal.id());
    }

    @Test
    void validToken_bannedUser_staysAnonymous() throws Exception {
        when(jwtService.extractUserId("some.token.value")).thenReturn(7L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(true)));

        filter().doFilter(requestWithToken(), new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void tamperedOrExpiredToken_staysAnonymous_andRequestContinues() throws Exception {
        when(jwtService.extractUserId("some.token.value")).thenThrow(new JwtException("bad"));
        MockFilterChain chain = new MockFilterChain();

        filter().doFilter(requestWithToken(), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest()); // the chain was still called, security rules answer 401
    }

    @Test
    void noHeader_staysAnonymous() throws Exception {
        filter().doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void tokenForDeletedUser_staysAnonymous() throws Exception {
        when(jwtService.extractUserId("some.token.value")).thenReturn(7L);
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        filter().doFilter(requestWithToken(), new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}