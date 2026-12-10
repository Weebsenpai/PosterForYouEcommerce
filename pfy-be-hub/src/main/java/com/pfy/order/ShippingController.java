package com.pfy.order;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.config.AppProperties;

/** Public: the delivery rule, so the cart can show the fee and "add Rs. X more for free delivery". */
@RestController
@RequestMapping("/api/shipping")
public class ShippingController {

    public record Rule(BigDecimal fee, BigDecimal freeOver) {}

    private final AppProperties props;

    public ShippingController(AppProperties props) {
        this.props = props;
    }

    @GetMapping
    public Rule rule() {
        return new Rule(props.shipping().fee(), props.shipping().freeOver());
    }
}
