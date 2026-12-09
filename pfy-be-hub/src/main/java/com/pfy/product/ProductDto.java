package com.pfy.product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Matches the Angular `Product` interface field-for-field (ids are strings on the wire). */
public record ProductDto(
        String id,
        String title,
        String description,
        BigDecimal price,
        List<String> images,
        String category,
        List<String> sizes,
        List<String> tags,
        String sellerId,
        String sellerName,
        int stock,
        double rating,
        int reviewCount,
        boolean isActive,
        boolean isFeatured,
        Instant createdAt,
        Instant updatedAt) {}
