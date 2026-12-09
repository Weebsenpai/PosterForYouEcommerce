package com.pfy.security;

import java.util.Locale;

public enum Role {
    ADMIN, SELLER, BUYER;

    /** Lower-case form used on the wire and in the database, matching the Angular app ('admin' | 'seller' | 'buyer'). */
    public String wire() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Role from(String s) {
        return valueOf(s.trim().toUpperCase(Locale.ROOT));
    }
}
