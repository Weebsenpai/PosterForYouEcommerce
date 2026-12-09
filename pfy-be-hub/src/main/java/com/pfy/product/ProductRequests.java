package com.pfy.product;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProductRequests {

    private ProductRequests() {}

    public record Create(
            @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 5000) String description,
            @NotNull @DecimalMin("0.01") @DecimalMax("100000") BigDecimal price,
            @NotBlank String category,
            @NotEmpty @Size(max = 7) List<String> sizes,
            @Size(max = 20) List<String> tags,
            @NotNull @Min(0) @Max(1_000_000) Integer stock,
            @NotEmpty @Size(max = 10) List<String> images) {}

    /** Partial update: only non-null fields change (the seller dashboard sends just {isActive}). */
    public record Update(
            @Size(min = 1, max = 150) String title,
            @Size(min = 1, max = 5000) String description,
            @DecimalMin("0.01") @DecimalMax("100000") BigDecimal price,
            String category,
            @Size(min = 1, max = 7) List<String> sizes,
            @Size(max = 20) List<String> tags,
            @Min(0) @Max(1_000_000) Integer stock,
            @Size(min = 1, max = 10) List<String> images,
            Boolean isActive) {}

    public record Featured(@NotNull Boolean featured) {}
}
