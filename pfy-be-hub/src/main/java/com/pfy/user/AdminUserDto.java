package com.pfy.user;

import java.math.BigDecimal;
import java.time.Instant;

/** What an admin sees about a user: profile, account status and a summary of their buying and selling. */
public record AdminUserDto(
        String id,
        String name,
        String email,
        String role,
        String phone,
        AddressDto address,
        String status,
        String statusReason,
        Instant statusChangedAt,
        Instant createdAt,
        Instant lastLoginAt,
        long ordersPlaced,
        BigDecimal totalSpent,
        long productsListed,
        long unitsSold,
        BigDecimal salesRevenue) {}
