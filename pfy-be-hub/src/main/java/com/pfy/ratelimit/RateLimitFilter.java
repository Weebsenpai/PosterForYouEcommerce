package com.pfy.ratelimit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.common.ErrorBody;
import com.pfy.config.AppProperties;
import com.pfy.ratelimit.RateLimiter.Decision;
import com.pfy.ratelimit.RateLimiter.Tier;
import com.pfy.security.AuthFilter;
import com.pfy.security.AuthUser;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Every /api request spends one GENERAL token; login/register/password changes also spend an AUTH token
 * (brute-force protection) and any other state-changing call spends a WRITE token.
 * Clients are identified by user id when logged in (so offices behind one NAT don't throttle each other),
 * otherwise by IP.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> AUTH_PATHS =
            Set.of("/api/auth/login", "/api/auth/register", "/api/auth/change-password", "/api/auth/forgot", "/api/auth/reset");

    private final RateLimiter limiter;
    private final boolean enabled;
    private final boolean trustForwardHeader;
    private final ObjectMapper mapper;

    public RateLimitFilter(RateLimiter limiter, AppProperties props, ObjectMapper mapper) {
        this.limiter = limiter;
        this.enabled = props.rateLimit().enabled();
        this.trustForwardHeader = props.rateLimit().trustForwardHeader();
        this.mapper = mapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return !enabled || !req.getRequestURI().startsWith("/api/") || "OPTIONS".equals(req.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String client = clientKey(req);

        Tier special = specialTier(req);
        if (special != null) {
            Decision d = limiter.check(special, client);
            if (!d.allowed()) {
                reject(res, d);
                return;
            }
        }
        Decision general = limiter.check(Tier.GENERAL, client);
        if (!general.allowed()) {
            reject(res, general);
            return;
        }
        res.setHeader("X-RateLimit-Limit", Integer.toString(general.limit()));
        res.setHeader("X-RateLimit-Remaining", Integer.toString(general.remaining()));
        chain.doFilter(req, res);
    }

    private static Tier specialTier(HttpServletRequest req) {
        String method = req.getMethod();
        if ("POST".equals(method) && AUTH_PATHS.contains(req.getRequestURI())) return Tier.AUTH;
        if (!"GET".equals(method) && !"HEAD".equals(method)) return Tier.WRITE;
        return null;
    }

    private String clientKey(HttpServletRequest req) {
        if (req.getAttribute(AuthFilter.ATTR) instanceof AuthUser u) return "u:" + u.id();
        return "ip:" + clientIp(req);
    }

    private String clientIp(HttpServletRequest req) {
        if (trustForwardHeader) {
            String xff = req.getHeader("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                String first = xff.split(",", 2)[0].trim();
                if (!first.isEmpty() && first.length() <= 45) return first;
            }
        }
        return req.getRemoteAddr();
    }

    private void reject(HttpServletResponse res, Decision d) throws IOException {
        res.setStatus(429);
        res.setHeader("Retry-After", Long.toString(d.retryAfterSeconds()));
        res.setHeader("X-RateLimit-Limit", Integer.toString(d.limit()));
        res.setHeader("X-RateLimit-Remaining", "0");
        res.setContentType("application/json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        mapper.writeValue(res.getOutputStream(), ErrorBody.of(429, "Too Many Requests",
                "Rate limit exceeded. Try again in " + d.retryAfterSeconds() + " second(s)."));
    }
}
