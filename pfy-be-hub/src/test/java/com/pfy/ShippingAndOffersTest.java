package com.pfy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Rs. 150 delivery under Rs. 450 (free from Rs. 450), and the public list of coupons a shopper can use. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:shipping;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class ShippingAndOffersTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    private static final String ADDRESS =
            "{\"street\":\"1 Main St\",\"city\":\"Pune\",\"state\":\"MH\",\"zip\":\"411001\",\"country\":\"IN\"}";

    private JsonNode json(ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String login(String email) throws Exception {
        return json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isOk())).get("token").asText();
    }

    private String productWithPrice(String seller, String title, String price) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"description\":\"d\",\"price\":" + price + ",\"category\":\"art\","
                + "\"sizes\":[\"A4\"],\"tags\":[\"t\"],\"stock\":5,\"images\":[\"https://example.com/a.jpg\"]}";
        return json(mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer " + seller)).andExpect(status().isCreated())).get("id").asText();
    }

    private JsonNode place(String buyer, String productId, int qty, String coupon) throws Exception {
        String body = "{\"items\":[{\"productId\":\"" + productId + "\",\"quantity\":" + qty + ",\"size\":\"A4\"}],\"shippingAddress\":"
                + ADDRESS + ",\"paymentMethod\":\"card\"" + (coupon == null ? "" : ",\"couponCode\":\"" + coupon + "\"") + "}";
        return json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isCreated()));
    }

    @Test
    void deliveryFeeIs150UnderThe450Line() throws Exception {
        mvc.perform(get("/api/shipping")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fee").value(150)).andExpect(jsonPath("$.freeOver").value(450));

        String seller = login("seller@pfy.com"), buyer = login("buyer@pfy.com");
        String under = productWithPrice(seller, "Just under", "449.99"), exact = productWithPrice(seller, "On the line", "450.00");

        JsonNode a = place(buyer, under, 1, null);
        assertEquals(0, new BigDecimal("150").compareTo(new BigDecimal(a.get("shipping").asText())));
        assertEquals(0, new BigDecimal("599.99").compareTo(new BigDecimal(a.get("total").asText())));

        JsonNode b = place(buyer, exact, 1, null);
        assertEquals(0, BigDecimal.ZERO.compareTo(new BigDecimal(b.get("shipping").asText()))); // free from Rs. 450
        assertEquals(0, new BigDecimal("450").compareTo(new BigDecimal(b.get("total").asText())));
    }

    @Test
    void freeDeliveryIsJudgedBeforeTheCouponDiscount() throws Exception {
        String admin = login("admin@pfy.com"), seller = login("seller@pfy.com"), buyer = login("buyer@pfy.com");
        mvc.perform(post("/api/admin/coupons").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"HALF\",\"kind\":\"percent\",\"value\":50,\"minOrder\":0}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isCreated());
        JsonNode o = place(buyer, productWithPrice(seller, "Five hundred", "500.00"), 1, "half");
        assertEquals(0, new BigDecimal("250").compareTo(new BigDecimal(o.get("discount").asText())));
        assertEquals(0, BigDecimal.ZERO.compareTo(new BigDecimal(o.get("shipping").asText()))); // items were Rs. 500
        assertEquals(0, new BigDecimal("250").compareTo(new BigDecimal(o.get("total").asText())));
    }

    @Test
    void shoppersSeeOnlyCouponsTheyCanUse() throws Exception {
        String admin = login("admin@pfy.com");
        for (String code : new String[] {"LIVE10", "OFF10", "ONCE"}) {
            String max = code.equals("ONCE") ? ",\"maxUses\":1" : "";
            mvc.perform(post("/api/admin/coupons").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"" + code + "\",\"kind\":\"flat\",\"value\":10,\"minOrder\":100" + max + "}")
                    .header("Authorization", "Bearer " + admin)).andExpect(status().isCreated());
        }
        JsonNode all = json(mvc.perform(get("/api/admin/coupons").header("Authorization", "Bearer " + admin)));
        for (JsonNode c : all) {
            if (c.get("code").asText().equals("OFF10")) {
                mvc.perform(patch("/api/admin/coupons/" + c.get("id").asText() + "/active").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}").header("Authorization", "Bearer " + admin)).andExpect(status().isOk());
            }
        }
        // the one-use coupon gets used up by a real order
        place(login("buyer@pfy.com"), productWithPrice(login("seller@pfy.com"), "Hundred", "100.00"), 1, "ONCE");

        String text = mvc.perform(get("/api/coupons/active")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(); // no login needed
        assertTrue(text.contains("LIVE10"));
        assertFalse(text.contains("OFF10"));                        // switched off
        assertFalse(text.contains("ONCE"));                       // used up
        assertFalse(text.contains("usedCount"));                    // internals stay private
        assertFalse(text.contains("\"id\""));
    }
}
