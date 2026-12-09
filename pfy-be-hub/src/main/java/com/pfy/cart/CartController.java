package com.pfy.cart;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The browser keeps the cart in localStorage; this copy exists only so a forgotten cart can be followed up once. */
@RestController
@RequestMapping("/api/cart")
@Requires({Role.BUYER})
public class CartController {

    public record Line(@NotBlank @Pattern(regexp = "\\d{1,18}") String productId, @NotBlank @Size(max = 10) String size,
                       @Min(1) @Max(99) int quantity) {}

    public record Save(@Size(max = 50) List<@Valid Line> items) {}

    private final CartService carts;

    public CartController(CartService carts) {
        this.carts = carts;
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void save(AuthUser user, @Valid @RequestBody Save req) {
        carts.save(user.id(), req.items() == null ? List.of() : req.items());
    }
}
