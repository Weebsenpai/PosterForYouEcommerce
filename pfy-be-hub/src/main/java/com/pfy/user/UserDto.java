package com.pfy.user;

import java.time.Instant;

/** Matches the Angular `User` interface. Never contains the password hash. */
public record UserDto(
        String id,
        String name,
        String email,
        String role,
        String avatar,
        String phone,
        AddressDto address,
        Instant createdAt,
        boolean isActive) {}
