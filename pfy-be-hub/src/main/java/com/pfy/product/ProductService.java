package com.pfy.product;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.pfy.common.ApiException;
import com.pfy.common.PageResult;
import com.pfy.common.TtlCache;
import com.pfy.product.ProductRepository.NewProduct;
import com.pfy.product.ProductRepository.Query;
import com.pfy.product.ProductRequests.Create;
import com.pfy.product.ProductRequests.Update;
import com.pfy.security.AuthUser;
import com.pfy.security.Role;

@Service
public class ProductService {

    /** 10s cache: a traffic spike on the home/list pages costs one DB query per distinct query string, not one per user. */
    private final TtlCache cache = new TtlCache(10_000, 2_000);
    private final ProductRepository repo;

    public ProductService(ProductRepository repo) {
        this.repo = repo;
    }

    public Map<String, Object> list(String category, String search, BigDecimal min, BigDecimal max, String sort,
                                    Integer page, Integer limit) {
        int p = PageResult.page(page);
        int l = PageResult.limit(limit, 12, 48);
        String cat = category == null || category.isBlank() ? null : ProductRules.category(category);
        String s = search == null ? null : search.trim().substring(0, Math.min(search.trim().length(), 60));
        String key = String.join("|", String.valueOf(cat), String.valueOf(s), String.valueOf(min), String.valueOf(max),
                String.valueOf(sort), String.valueOf(p), String.valueOf(l));
        return cache.get("list:" + key, () -> {
            PageResult<ProductDto> r = repo.search(new Query(cat, s, min, max, sort, p, l, null, true));
            return Map.of("products", r.items(), "total", r.total(), "page", r.page(), "limit", r.limit());
        });
    }

    public record Suggestion(String id, String title, String category, String image) {}

    /** Type-ahead for the search box: a handful of matching live posters. Cached briefly like the lists. */
    public List<Suggestion> suggest(String q) {
        String s = q == null ? "" : q.trim();
        if (s.length() < 2) return List.of();
        String term = s.substring(0, Math.min(s.length(), 40));
        return cache.get("suggest:" + term.toLowerCase(), () -> repo.search(new Query(null, term, null, null, "popular", 1, 6, null, true))
                .items().stream().map(p -> new Suggestion(p.id(), p.title(), p.category(), p.images().isEmpty() ? null : p.images().get(0))).toList());
    }

    public List<ProductDto> featured() {
        return cache.get("featured", () -> repo.featured(8));
    }

    /** Public callers only see active products; the owner and admins can also see their inactive ones. */
    public ProductDto get(long id, AuthUser viewer) {
        ProductDto p = repo.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
        if (!canManage(viewer, p) && (!p.isActive() || !repo.sellerActive(id))) {
            throw ApiException.notFound("Product not found");
        }
        return p;
    }

    public PageResult<ProductDto> mine(AuthUser seller, Integer page, Integer limit) {
        return repo.search(new Query(null, null, null, null, "newest", PageResult.page(page),
                PageResult.limit(limit, 50, 100), seller.id(), false));
    }

    public PageResult<ProductDto> adminList(String search, Integer page, Integer limit) {
        return repo.search(new Query(null, search, null, null, "newest", PageResult.page(page),
                PageResult.limit(limit, 50, 100), null, false));
    }

    public ProductDto create(AuthUser user, Create req) {
        long id = repo.insert(new NewProduct(user.id(), req.title().trim(), req.description().trim(), req.price(),
                ProductRules.category(req.category()), ProductRules.images(req.images()),
                ProductRules.sizes(req.sizes()), ProductRules.tags(req.tags()), req.stock(), false, 0, 0));
        cache.clear();
        return repo.findById(id).orElseThrow();
    }

    public ProductDto update(AuthUser user, long id, Update req) {
        ProductDto cur = repo.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
        if (!canManage(user, cur)) throw ApiException.forbidden("You can only edit your own products");

        ProductDto merged = new ProductDto(cur.id(),
                req.title() != null ? req.title().trim() : cur.title(),
                req.description() != null ? req.description().trim() : cur.description(),
                req.price() != null ? req.price() : cur.price(),
                req.images() != null ? ProductRules.images(req.images()) : cur.images(),
                req.category() != null ? ProductRules.category(req.category()) : cur.category(),
                req.sizes() != null ? ProductRules.sizes(req.sizes()) : cur.sizes(),
                req.tags() != null ? ProductRules.tags(req.tags()) : cur.tags(),
                cur.sellerId(), cur.sellerName(),
                req.stock() != null ? req.stock() : cur.stock(),
                cur.rating(), cur.reviewCount(),
                req.isActive() != null ? req.isActive() : cur.isActive(),
                cur.isFeatured(), cur.createdAt(), cur.updatedAt());
        repo.update(id, merged);
        cache.clear();
        return repo.findById(id).orElseThrow();
    }

    public void delete(AuthUser user, long id) {
        ProductDto cur = repo.findById(id).orElseThrow(() -> ApiException.notFound("Product not found"));
        if (!canManage(user, cur)) throw ApiException.forbidden("You can only delete your own products");
        repo.softDelete(id);
        cache.clear();
    }

    public ProductDto setFeatured(long id, boolean featured) {
        if (!repo.setFeatured(id, featured)) throw ApiException.notFound("Product not found");
        cache.clear();
        return repo.findById(id).orElseThrow();
    }

    public List<String> categories() {
        return ProductRules.CATEGORIES;
    }

    /** Called by the review module so the cache does not keep serving a stale rating. */
    public void invalidate() {
        cache.clear();
    }

    private static boolean canManage(AuthUser u, ProductDto p) {
        return u != null && (u.is(Role.ADMIN) || Long.toString(u.id()).equals(p.sellerId()));
    }
}
