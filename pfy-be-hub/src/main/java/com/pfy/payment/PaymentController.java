package com.pfy.payment;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;

import com.pfy.order.OrderDto;
import com.pfy.security.AuthUser;
import com.pfy.security.Requires;
import com.pfy.security.Role;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    public record Verify(@NotNull Long orderId, @NotBlank @Size(max = 40) String razorpayOrderId,
                         @NotBlank @Size(max = 40) String razorpayPaymentId, @NotBlank @Size(max = 200) String razorpaySignature) {}

    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    /** Public: tells the checkout page which payment options exist (never the secret). */
    @GetMapping("/config")
    public PaymentService.Config config() {
        return payments.config();
    }

    @Requires({Role.BUYER})
    @PostMapping("/razorpay/{orderId}/init")
    public PaymentService.Init init(AuthUser user, @PathVariable long orderId) {
        return payments.init(user.id(), orderId);
    }

    @Requires({Role.BUYER})
    @PostMapping("/razorpay/verify")
    public OrderDto verify(AuthUser user, @Valid @RequestBody Verify req) {
        return payments.verify(user.id(), req.orderId(), req.razorpayOrderId(), req.razorpayPaymentId(), req.razorpaySignature());
    }

    /** Called by Razorpay's servers. Authenticated by the signature header, not by a login. */
    @PostMapping("/webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void webhook(@RequestBody String body, @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        payments.webhook(body, signature);
    }
}
