package com.pfy.coupon;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.security.Requires;
import com.pfy.security.Role;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/coupons")
public class CouponController {

    public record Check(@NotBlank @Size(max = 30) String code, @NotNull @DecimalMin("0") BigDecimal subtotal) {}

    private final CouponService coupons;

    public CouponController(CouponService coupons) {
        this.coupons = coupons;
    }

    /** Checkout preview. The real discount is recomputed from the database when the order is placed. */
    @Requires({Role.BUYER})
    @PostMapping("/validate")
    public CouponService.Applied validate(@Valid @RequestBody Check req) {
        return coupons.preview(req.code(), req.subtotal());
    }
}
