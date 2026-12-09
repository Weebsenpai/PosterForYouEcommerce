package com.pfy.product;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.common.PageResult;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class ProductController {

    /** Browsers/CDNs may reuse anonymous catalogue responses for 30s; combined with the 10s server cache this keeps load low. */
    private static final CacheControl PUBLIC_CACHE = CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic();

    private final ProductService products;

    public ProductController(ProductService products) {
        this.products = products;
    }

    // ---- public ---------------------------------------------------------------------------------------------

    @GetMapping("/products")
    public ResponseEntity<Map<String, Object>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok().cacheControl(PUBLIC_CACHE)
                .body(products.list(category, search, minPrice, maxPrice, sort, page, limit));
    }

    @GetMapping("/products/featured")
    public ResponseEntity<List<ProductDto>> featured() {
        return ResponseEntity.ok().cacheControl(PUBLIC_CACHE).body(products.featured());
    }

    @GetMapping("/products/suggest")
    public ResponseEntity<List<ProductService.Suggestion>> suggest(@RequestParam(required = false) String q) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic()).body(products.suggest(q));
    }

    @GetMapping("/products/categories")
    public ResponseEntity<List<String>> categories() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(products.categories());
    }

    @GetMapping("/products/{id}")
    public ResponseEntity<ProductDto> get(@PathVariable long id, AuthUser viewer) {
        ProductDto p = products.get(id, viewer);
        // Only cache publicly when the product is publicly visible and no user-specific view is involved.
        return p.isActive() && viewer == null
                ? ResponseEntity.ok().cacheControl(PUBLIC_CACHE).body(p)
                : ResponseEntity.ok(p);
    }

    // ---- seller / admin -------------------------------------------------------------------------------------

    @Requires({Role.SELLER, Role.ADMIN})
    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDto create(AuthUser user, @Valid @RequestBody ProductRequests.Create req) {
        return products.create(user, req);
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @PutMapping("/products/{id}")
    public ProductDto update(AuthUser user, @PathVariable long id, @Valid @RequestBody ProductRequests.Update req) {
        return products.update(user, id, req);
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(AuthUser user, @PathVariable long id) {
        products.delete(user, id);
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @GetMapping("/seller/products")
    public PageResult<ProductDto> mine(AuthUser user, @RequestParam(required = false) Integer page,
                                       @RequestParam(required = false) Integer limit) {
        return products.mine(user, page, limit);
    }
}
