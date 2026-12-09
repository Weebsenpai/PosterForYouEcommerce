package com.pfy.security;

import java.util.Arrays;

import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.pfy.common.ApiException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Enforces {@link Requires} on controller methods / classes. */
public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
        if (!(handler instanceof HandlerMethod hm)) return true;

        Requires rule = hm.getMethodAnnotation(Requires.class);
        if (rule == null) rule = hm.getBeanType().getAnnotation(Requires.class);
        if (rule == null) return true; // public endpoint

        AuthUser user = (AuthUser) req.getAttribute(AuthFilter.ATTR);
        if (user == null) throw ApiException.unauthorized("Authentication required");
        if (rule.value().length > 0 && Arrays.stream(rule.value()).noneMatch(r -> r == user.role())) {
            throw ApiException.forbidden("You do not have permission to do this");
        }
        return true;
    }
}
