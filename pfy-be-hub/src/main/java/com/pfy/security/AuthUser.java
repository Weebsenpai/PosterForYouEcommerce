package com.pfy.security;

/** The authenticated caller, resolved from the JWT. */
public record AuthUser(long id, Role role) {

    public boolean is(Role r) {
        return role == r;
    }
}
