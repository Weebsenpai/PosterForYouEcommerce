package com.pfy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.mail.Mailer;

/** Wishlist, coupons, traffic, audit log and password reset, through the full filter chain. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:phase1;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class Phase1FeaturesTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @MockitoBean Mailer mailer;

    private static final String ADDRESS =
            "{\"street\":\"1 Main St\",\"city\":\"Pune\",\"state\":\"MH\",\"zip\":\"411001\",\"country\":\"IN\"}";

    private JsonNode json(ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String login(String email, String password) throws Exception {
        return json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())).get("token").asText();
    }

    private String bearer(String t) {
        return "Bearer " + t;
    }

    @Test
    void wishlist() throws Exception {
        String buyer = login("buyer@pfy.com", "password123");
        String seller = login("seller@pfy.com", "password123");
        String pid = json(mvc.perform(get("/api/products"))).get("products").get(0).get("id").asText();

        mvc.perform(get("/api/wishlist")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/wishlist").header("Authorization", bearer(seller))).andExpect(status().isForbidden());

        mvc.perform(put("/api/wishlist/" + pid).header("Authorization", bearer(buyer))).andExpect(status().isNoContent());
        mvc.perform(put("/api/wishlist/" + pid).header("Authorization", bearer(buyer))).andExpect(status().isNoContent()); // idempotent
        mvc.perform(get("/api/wishlist").header("Authorization", bearer(buyer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(pid));
        mvc.perform(put("/api/wishlist/999999").header("Authorization", bearer(buyer))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/wishlist/" + pid).header("Authorization", bearer(buyer))).andExpect(status().isNoContent());
        mvc.perform(get("/api/wishlist").header("Authorization", bearer(buyer))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void couponsAuditAndTraffic() throws Exception {
        String admin = login("admin@pfy.com", "password123");
        String buyer = login("buyer@pfy.com", "password123");
        JsonNode first = json(mvc.perform(get("/api/products"))).get("products").get(0);
        String pid = first.get("id").asText();
        BigDecimal price = new BigDecimal(first.get("price").asText());

        // only admins manage coupons
        mvc.perform(get("/api/admin/coupons").header("Authorization", bearer(buyer))).andExpect(status().isForbidden());

        String create = "{\"code\":\"save20\",\"kind\":\"percent\",\"value\":20,\"minOrder\":0,\"maxUses\":1}";
        mvc.perform(post("/api/admin/coupons").contentType(MediaType.APPLICATION_JSON).content(create)
                .header("Authorization", bearer(admin)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value("SAVE20"));
        mvc.perform(post("/api/admin/coupons").contentType(MediaType.APPLICATION_JSON).content(create)
                .header("Authorization", bearer(admin))).andExpect(status().isConflict());
        mvc.perform(post("/api/admin/coupons").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"BIG\",\"kind\":\"percent\",\"value\":95}").header("Authorization", bearer(admin)))
                .andExpect(status().isBadRequest());

        // preview
        mvc.perform(post("/api/coupons/validate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"SAVE20\",\"subtotal\":100}").header("Authorization", bearer(buyer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.discount").value(20.00));
        mvc.perform(post("/api/coupons/validate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"NOPE\",\"subtotal\":100}").header("Authorization", bearer(buyer)))
                .andExpect(status().isBadRequest());

        // real order uses the coupon; the server recomputes the discount
        String body = "{\"items\":[{\"productId\":\"" + pid + "\",\"quantity\":1,\"size\":\""
                + first.get("sizes").get(0).asText() + "\"}],\"shippingAddress\":" + ADDRESS
                + ",\"paymentMethod\":\"card\",\"couponCode\":\"save20\"}";
        JsonNode order = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", bearer(buyer))).andExpect(status().isCreated()));
        BigDecimal discount = price.multiply(new BigDecimal("0.20")).setScale(2, java.math.RoundingMode.HALF_UP);
        assertEquals(0, discount.compareTo(new BigDecimal(order.get("discount").asText())));
        assertEquals("SAVE20", order.get("couponCode").asText());
        assertEquals(0, price.subtract(discount).add(new BigDecimal(order.get("shipping").asText()))
                .compareTo(new BigDecimal(order.get("total").asText())));

        // maxUses = 1, so it is now used up
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", bearer(buyer))).andExpect(status().isBadRequest());

        // disable / audit trail
        String cid = json(mvc.perform(get("/api/admin/coupons").header("Authorization", bearer(admin)))).get(0).get("id").asText();
        mvc.perform(patch("/api/admin/coupons/" + cid + "/active").contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        String audit = mvc.perform(get("/api/admin/audit").header("Authorization", bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(audit.contains("coupon.created") && audit.contains("coupon.disabled"));

        // traffic: page views are anonymous, sign-ins are counted
        mvc.perform(post("/api/track").contentType(MediaType.APPLICATION_JSON).content("{\"path\":\"/products\",\"visitor\":\"abc123\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/track").contentType(MediaType.APPLICATION_JSON).content("{\"path\":\"no-slash\",\"visitor\":\"abc123\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/traffic").param("days", "7").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewsPerDay.length()").value(7))
                .andExpect(jsonPath("$.totals.views").value(1))
                .andExpect(jsonPath("$.topPages[0].path").value("/products"));
        JsonNode t = json(mvc.perform(get("/api/admin/traffic").header("Authorization", bearer(admin))));
        assertTrue(t.get("totals").get("logins").asLong() >= 2);
        mvc.perform(get("/api/admin/traffic").header("Authorization", bearer(buyer))).andExpect(status().isForbidden());
    }

    @Test
    void passwordReset() throws Exception {
        mvc.perform(post("/api/auth/forgot").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nobody@pfy.com\"}"))
                .andExpect(status().isNoContent()); // same answer for unknown accounts
        verify(mailer, after(500).never()).send(eq("nobody@pfy.com"), anyString(), anyString());

        mvc.perform(post("/api/auth/forgot").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"buyer@pfy.com\"}"))
                .andExpect(status().isNoContent());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailer, timeout(3000)).send(eq("buyer@pfy.com"), contains("Reset your"), body.capture()); // sending is asynchronous
        Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertTrue(m.find());
        String token = m.group(1);

        mvc.perform(post("/api/auth/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"wrong\",\"newPassword\":\"brand-new-pass\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"short\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"brand-new-pass\"}")).andExpect(status().isNoContent());
        // single use
        mvc.perform(post("/api/auth/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"newPassword\":\"another-pass-1\"}")).andExpect(status().isBadRequest());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"buyer@pfy.com\",\"password\":\"password123\"}")).andExpect(status().isUnauthorized());
        login("buyer@pfy.com", "brand-new-pass");
    }
}
