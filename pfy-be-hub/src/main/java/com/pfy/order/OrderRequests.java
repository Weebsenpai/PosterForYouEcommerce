package com.pfy.order;

import java.util.List;

import com.pfy.user.AddressDto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class OrderRequests {

    private OrderRequests() {}

    /** Only ids/quantities/sizes come from the client. Prices, totals and shipping are always computed server-side. */
    public record Line(@NotBlank @Size(max = 20) String productId, @NotNull @Min(1) @Max(100) Integer quantity,
                       @NotBlank @Size(max = 10) String size) {}

    public record Create(
            @NotEmpty @Size(max = 50) List<@Valid Line> items,
            @NotNull @Valid AddressDto shippingAddress,
            @NotBlank @Size(max = 20) String paymentMethod,
            @Size(max = 30) String couponCode) {}

    public record StatusChange(@NotBlank @Size(max = 15) String status, @Size(max = 60) String trackingNumber) {}
}
