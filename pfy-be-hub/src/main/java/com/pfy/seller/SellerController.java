package com.pfy.seller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

@RestController
@RequestMapping("/api")
public class SellerController {

    private final SellerService sellers;

    public SellerController(SellerService sellers) {
        this.sellers = sellers;
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @GetMapping("/seller/stats")
    public SellerService.Stats stats(AuthUser user, @RequestParam(defaultValue = "30") int days) {
        return sellers.stats(user.id(), days);
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @GetMapping("/seller/payouts")
    public SellerService.Payouts payouts(AuthUser user) {
        return sellers.payouts(user.id());
    }

    /** Public artist page: their live posters and a few totals. */
    @GetMapping("/sellers/{id}")
    public SellerService.Artist artist(@PathVariable long id, @RequestParam(required = false) Integer page,
                                       @RequestParam(required = false) Integer limit) {
        return sellers.artist(id, page, limit);
    }
}
