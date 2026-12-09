package com.pfy.order;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.common.PageResult;
import com.pfy.order.OrderRequests.Create;
import com.pfy.order.OrderRequests.StatusChange;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
@Requires
public class OrderController {

    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @Requires({Role.BUYER})
    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDto create(AuthUser user, @Valid @RequestBody Create req) {
        return orders.create(user, req);
    }

    @Requires({Role.BUYER})
    @GetMapping("/orders/mine")
    public PageResult<OrderDto> mine(AuthUser user, @RequestParam(required = false) Integer page,
                                     @RequestParam(required = false) Integer limit) {
        return orders.mine(user, page, limit);
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @GetMapping("/seller/orders")
    public PageResult<OrderDto> forSeller(AuthUser user, @RequestParam(required = false) String status,
                                          @RequestParam(required = false) Integer page,
                                          @RequestParam(required = false) Integer limit) {
        return orders.forSeller(user, status, page, limit);
    }

    @GetMapping("/orders/{id}")
    public OrderDto get(AuthUser user, @PathVariable long id) {
        return orders.get(user, id);
    }

    /** Status history, oldest first. Same visibility rules as the order itself. */
    @GetMapping("/orders/{id}/events")
    public java.util.List<OrderRepository.Event> events(AuthUser user, @PathVariable long id) {
        return orders.events(user, id);
    }

    @Requires({Role.BUYER})
    @PostMapping("/orders/{id}/cancel")
    public OrderDto cancel(AuthUser user, @PathVariable long id) {
        return orders.cancel(user, id);
    }

    @Requires({Role.SELLER, Role.ADMIN})
    @PatchMapping("/orders/{id}/status")
    public OrderDto changeStatus(AuthUser user, @PathVariable long id, @Valid @RequestBody StatusChange req) {
        return orders.changeStatus(user, id, req);
    }
}
