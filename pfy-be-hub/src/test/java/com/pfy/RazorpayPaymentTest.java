package com.pfy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.payment.PaymentService;
import com.pfy.payment.RazorpayGateway;

/** Razorpay flow with the network call mocked: pending order, signature check, webhook, expiry. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:rzp;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.payments.demo=false",
        "PFY_RAZORPAY_KEY_ID=rzp_test_abc",
        "PFY_RAZORPAY_KEY_SECRET=test_secret",
        "PFY_RAZORPAY_WEBHOOK_SECRET=hook_secret",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class RazorpayPaymentTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired PaymentService payments;
    @MockitoBean RazorpayGateway gateway;

    private static final String ADDRESS =
            "{\"street\":\"1 Main St\",\"city\":\"Pune\",\"state\":\"MH\",\"zip\":\"411001\",\"country\":\"IN\"}";

    private JsonNode json(ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String login(String email) throws Exception {
        return json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isOk())).get("token").asText();
    }

    private String orderBody(JsonNode product, String method) {
        return "{\"items\":[{\"productId\":\"" + product.get("id").asText() + "\",\"quantity\":1,\"size\":\""
                + product.get("sizes").get(0).asText() + "\"}],\"shippingAddress\":" + ADDRESS + ",\"paymentMethod\":\"" + method + "\"}";
    }

    @Test
    void configAndPretendMethodsAreOff() throws Exception {
        mvc.perform(get("/api/payments/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.razorpay").value(true)).andExpect(jsonPath("$.keyId").value("rzp_test_abc"))
                .andExpect(jsonPath("$.demo").value(false));
        String buyer = login("buyer@pfy.com");
        JsonNode p = json(mvc.perform(get("/api/products"))).get("products").get(0);
        // with real payments on, the fake "card" method must not be able to create a confirmed order
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(orderBody(p, "card"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isBadRequest());
    }

    @Test
    void payThenVerify() throws Exception {
        String buyer = login("buyer@pfy.com");
        String other = login("seller@pfy.com");
        JsonNode p = json(mvc.perform(get("/api/products"))).get("products").get(2);
        int stockBefore = p.get("stock").asInt();
        when(gateway.createOrder(anyLong(), anyString())).thenReturn("order_TEST1");

        JsonNode order = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(orderBody(p, "razorpay"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("pending")));
        String oid = order.get("id").asText();
        long expectedPaise = Math.round(order.get("total").asDouble() * 100);
        mvc.perform(get("/api/products/" + p.get("id").asText())).andExpect(jsonPath("$.stock").value(stockBefore - 1)); // held

        // somebody else cannot open a payment for it
        mvc.perform(post("/api/payments/razorpay/" + oid + "/init").header("Authorization", "Bearer " + other)).andExpect(status().isForbidden());

        mvc.perform(post("/api/payments/razorpay/" + oid + "/init").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.razorpayOrderId").value("order_TEST1"))
                .andExpect(jsonPath("$.amount").value(expectedPaise)).andExpect(jsonPath("$.keyId").value("rzp_test_abc"));

        String verify = "{\"orderId\":" + oid + ",\"razorpayOrderId\":\"order_TEST1\",\"razorpayPaymentId\":\"pay_X1\",\"razorpaySignature\":\"%s\"}";
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON).content(String.format(verify, "deadbeef"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/orders/" + oid).header("Authorization", "Bearer " + buyer)).andExpect(jsonPath("$.status").value("pending"));

        String sig = PaymentService.signForTest("test_secret", "order_TEST1|pay_X1");
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON).content(String.format(verify, sig))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("confirmed"));
        // calling it again is harmless
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON).content(String.format(verify, sig))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("confirmed"));
    }

    @Test
    void webhookConfirmsAndExpiryReleasesStock() throws Exception {
        String buyer = login("buyer@pfy.com");
        JsonNode p = json(mvc.perform(get("/api/products"))).get("products").get(3);
        int stock = p.get("stock").asInt();
        when(gateway.createOrder(anyLong(), anyString())).thenReturn("order_TEST2", "order_TEST3");

        // --- paid via webhook only ---
        JsonNode o1 = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(orderBody(p, "razorpay"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isCreated()));
        mvc.perform(post("/api/payments/razorpay/" + o1.get("id").asText() + "/init").header("Authorization", "Bearer " + buyer)).andExpect(status().isOk());
        long paise = Math.round(o1.get("total").asDouble() * 100);
        String hook = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_W1\",\"order_id\":\"order_TEST2\",\"amount\":" + paise + "}}}}";
        mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON).content(hook)
                .header("X-Razorpay-Signature", "nope")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON).content(hook)
                .header("X-Razorpay-Signature", PaymentService.signForTest("hook_secret", hook))).andExpect(status().isNoContent());
        mvc.perform(get("/api/orders/" + o1.get("id").asText()).header("Authorization", "Bearer " + buyer)).andExpect(jsonPath("$.status").value("confirmed"));

        // --- never paid: cancelled by the expiry job, stock comes back ---
        JsonNode o2 = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(orderBody(p, "razorpay"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isCreated()));
        assertEquals(stock - 2, json(mvc.perform(get("/api/products/" + p.get("id").asText()))).get("stock").asInt());
        // buyer abandons it; cancelling a pending order returns the stock
        mvc.perform(post("/api/orders/" + o2.get("id").asText() + "/cancel").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("cancelled"));
        assertEquals(stock - 1, json(mvc.perform(get("/api/products/" + p.get("id").asText()))).get("stock").asInt());
    }
}
