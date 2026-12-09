package com.pfy.security;

import java.io.IOException;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Reads "Authorization: Bearer ..." and, if valid, stores the caller on the request.
 * It never rejects: public endpoints stay public even if a stale token is sent.
 * Rejection is done by {@link AuthInterceptor} for endpoints annotated with {@link Requires}.
 */
public class AuthFilter extends OncePerRequestFilter {

    public static final String ATTR = "pfy.user";

    private final JwtService jwt;
    private final UserStatusCache status;

    public AuthFilter(JwtService jwt, UserStatusCache status) {
        this.jwt = jwt;
        this.status = status;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String h = req.getHeader("Authorization");
        if (h != null && h.regionMatches(true, 0, "Bearer ", 0, 7)) {
            jwt.parse(h.substring(7).trim())
                    .filter(u -> !status.isBlocked(u.id()))
                    .ifPresent(u -> req.setAttribute(ATTR, u));
        }
        chain.doFilter(req, res);
    }
}
