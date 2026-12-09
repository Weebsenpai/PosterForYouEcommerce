package com.pfy.payment;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.pfy.common.ApiException;

/** The only class that talks to Razorpay's servers. Kept tiny so tests can replace it. */
@Component
public class RazorpayGateway {

    private final RestClient http;
    private final boolean enabled;

    public RazorpayGateway(@Value("${PFY_RAZORPAY_KEY_ID:${RAZOR_PAY_TEST_API_KEY:}}") String keyId,
                           @Value("${PFY_RAZORPAY_KEY_SECRET:${RAZOR_PAY_TEST_API_SECRET:}}") String keySecret) {
        this.enabled = !keyId.isBlank() && !keySecret.isBlank();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(10_000);
        this.http = RestClient.builder().requestFactory(factory).baseUrl("https://api.razorpay.com/v1")
                .defaultHeaders(h -> { if (enabled) h.setBasicAuth(keyId, keySecret); }).build();
    }

    /** Creates a payment order for {@code amountPaise} (1 rupee = 100 paise) and returns Razorpay's order id. */
    public String createOrder(long amountPaise, String receipt) {
        if (!enabled) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payments are not configured");
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> res = http.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("amount", amountPaise, "currency", "INR", "receipt", receipt)).retrieve().body(Map.class);
            Object id = res == null ? null : res.get("id");
            if (id == null) throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider did not return an order");
            return id.toString();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not reach the payment provider. Please try again.");
        }
    }
}
