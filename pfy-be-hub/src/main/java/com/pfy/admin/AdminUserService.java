package com.pfy.admin;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.pfy.common.ApiException;
import com.pfy.common.PageResult;
import com.pfy.order.OrderDto;
import com.pfy.order.OrderRepository;
import com.pfy.product.ProductDto;
import com.pfy.product.ProductRepository;
import com.pfy.product.ProductRepository.Query;
import com.pfy.product.ProductService;
import com.pfy.security.AuthUser;
import com.pfy.security.UserStatusCache;
import com.pfy.user.AdminUserDto;
import com.pfy.user.UserRepository;

@Service
public class AdminUserService {

    /** Everything an admin needs to judge one account: what they bought, what they list and what they sold. */
    public record Detail(AdminUserDto user, PageResult<OrderDto> ordersPlaced, PageResult<ProductDto> products,
                         PageResult<OrderDto> sales) {}

    private static final Set<String> STATUSES = Set.of("active", "inactive", "blocked");

    private final UserRepository users;
    private final OrderRepository orders;
    private final ProductRepository productRepo;
    private final ProductService products;
    private final UserStatusCache statusCache;

    public AdminUserService(UserRepository users, OrderRepository orders, ProductRepository productRepo,
                            ProductService products, UserStatusCache statusCache) {
        this.users = users;
        this.orders = orders;
        this.productRepo = productRepo;
        this.products = products;
        this.statusCache = statusCache;
    }

    public PageResult<AdminUserDto> list(String role, String status, String search, Integer page, Integer limit) {
        String s = search == null ? null : search.trim().substring(0, Math.min(search.trim().length(), 60));
        return users.listAdmin(role, status, s, PageResult.page(page), PageResult.limit(limit, 25, 100));
    }

    public Detail detail(long id) {
        AdminUserDto u = users.findAdminById(id).orElseThrow(() -> ApiException.notFound("User not found"));
        PageResult<OrderDto> none = new PageResult<>(List.of(), 0, 1, 50);
        if (u.role().equals("buyer")) {
            return new Detail(u, orders.list(id, null, null, 1, 50), new PageResult<>(List.of(), 0, 1, 100), none);
        }
        // sellers (and admins who list posters): their products and the orders that contain their items
        return new Detail(u, none,
                productRepo.search(new Query(null, null, null, null, "newest", 1, 100, id, false)),
                orders.list(null, id, null, 1, 50));
    }

    public AdminUserDto setStatus(AuthUser admin, long id, String statusIn, String reasonIn) {
        String status = statusIn.trim().toLowerCase(Locale.ROOT);
        if (!STATUSES.contains(status)) throw ApiException.badRequest("Status must be active, inactive or blocked");
        if (id == admin.id()) throw ApiException.badRequest("You cannot change the status of your own account");

        String reason = reasonIn == null || reasonIn.isBlank() ? null : reasonIn.trim();
        if (status.equals("blocked") && reason == null) {
            throw ApiException.badRequest("Please give a reason for blocking this account");
        }
        if (status.equals("active")) reason = null; // a reinstated account carries no old reason

        if (!users.setStatus(id, status, reason)) throw ApiException.notFound("User not found");
        statusCache.setActive(id, status.equals("active")); // existing login tokens stop working immediately
        products.invalidate();                              // their posters leave (or return to) the public shop
        return users.findAdminById(id).orElseThrow();
    }
}
