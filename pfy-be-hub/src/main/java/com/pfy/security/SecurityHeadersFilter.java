package com.pfy.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Adds hardening headers and rejects oversized request bodies before any parsing happens. */
public class SecurityHeadersFilter extends OncePerRequestFilter {

    private static final long MAX_BODY_BYTES = 1_000_000; // 1 MB: JSON only, images are URLs

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("X-Frame-Options", "DENY");
        res.setHeader("Referrer-Policy", "no-referrer");

        if (req.getContentLengthLong() > MAX_BODY_BYTES) {
            res.setStatus(413);
            res.setContentType("application/json");
            res.getOutputStream().write(
                    "{\"status\":413,\"error\":\"Payload Too Large\",\"message\":\"Request body too large\"}"
                            .getBytes(StandardCharsets.UTF_8));
            return;
        }
        chain.doFilter(req, res);
    }
}
