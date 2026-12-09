package com.pfy.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an endpoint (or whole controller) as requiring login.
 * With roles listed, the caller must hold one of them; with none, any logged-in user is accepted.
 * Endpoints without this annotation are public.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface Requires {
    Role[] value() default {};
}
