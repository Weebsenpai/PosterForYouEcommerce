package com.pfy.review;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Matches the Angular `Review` interface. */
/** `verified` = written by someone whose order for the poster was delivered. `photos` are ids for /api/review-photos/{id}. */
public record ReviewDto(String id, String productId, String userId, String userName, int rating, String comment,
                        Instant createdAt, boolean verified, List<String> photos) {

    public ReviewDto withPhotos(List<String> ids) {
        return new ReviewDto(id, productId, userId, userName, rating, comment, createdAt, verified, ids);
    }

    public record Create(@NotNull @Min(1) @Max(5) Integer rating, @NotBlank @Size(max = 2000) String comment) {}
}
