package com.pfy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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

/** Order timeline, seller stats + payouts, artist page, poster reports, CSV export, search suggestions, sitemap. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:phase2;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class Phase2FeaturesTest extends IntegrationTestBase {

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

    private String b(String t) {
        return "Bearer " + t;
    }

    @Test
    void timelineStatsPayoutsAndArtist() throws Exception {
        String buyer = login("buyer@pfy.com"), seller = login("seller@pfy.com"), admin = login("admin@pfy.com");
        JsonNode p = json(mvc.perform(get("/api/products"))).get("products").get(0);
        String pid = p.get("id").asText();
        BigDecimal price = new BigDecimal(p.get("price").asText());
        String sellerId = p.get("sellerId").asText();

        String body = "{\"items\":[{\"productId\":\"" + pid + "\",\"quantity\":2,\"size\":\"" + p.get("sizes").get(0).asText()
                + "\"}],\"shippingAddress\":" + ADDRESS + ",\"paymentMethod\":\"card\"}";
        String oid = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", b(buyer))).andExpect(status().isCreated())).get("id").asText();

        for (String st : new String[] {"processing", "shipped", "delivered"}) {
            mvc.perform(patch("/api/orders/" + oid + "/status").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"" + st + "\"}").header("Authorization", b(seller))).andExpect(status().isOk());
        }

        // timeline: confirmed, processing, shipped, delivered, visible to the buyer, not to strangers
        mvc.perform(get("/api/orders/" + oid + "/events").header("Authorization", b(buyer)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].status").value("confirmed")).andExpect(jsonPath("$[3].status").value("delivered"));
        mvc.perform(get("/api/orders/" + oid + "/events")).andExpect(status().isUnauthorized());

        // seller stats
        BigDecimal revenue = price.multiply(BigDecimal.valueOf(2));
        JsonNode stats = json(mvc.perform(get("/api/seller/stats").param("days", "7").header("Authorization", b(seller))).andExpect(status().isOk()));
        assertEquals(0, revenue.compareTo(new BigDecimal(stats.get("revenue").asText())));
        assertEquals(2, stats.get("units").asInt());
        assertEquals(7, stats.get("perDay").size());
        assertEquals(pid, stats.get("topProducts").get(0).get("productId").asText());
        mvc.perform(get("/api/seller/stats").header("Authorization", b(buyer))).andExpect(status().isForbidden());

        // payouts: earned minus 10% commission; admin pays part of it, never more than owed
        BigDecimal net = revenue.multiply(new BigDecimal("0.90")).setScale(2, java.math.RoundingMode.HALF_UP);
        JsonNode pay = json(mvc.perform(get("/api/seller/payouts").header("Authorization", b(seller))).andExpect(status().isOk())).get("summary");
        assertEquals(0, net.compareTo(new BigDecimal(pay.get("balance").asText())));
        mvc.perform(post("/api/admin/payouts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":" + sellerId + ",\"amount\":" + net.add(BigDecimal.ONE) + "}").header("Authorization", b(admin)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/payouts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":" + sellerId + ",\"amount\":1.00,\"note\":\"UPI\"}").header("Authorization", b(admin)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.paid").value(1.00));
        JsonNode hist = json(mvc.perform(get("/api/seller/payouts").header("Authorization", b(seller))));
        assertEquals(1, hist.get("history").size());
        assertTrue(json(mvc.perform(get("/api/admin/payouts").header("Authorization", b(admin)))).size() >= 1);
        mvc.perform(get("/api/admin/payouts").header("Authorization", b(seller))).andExpect(status().isForbidden());

        // public artist page
        mvc.perform(get("/api/sellers/" + sellerId)).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Jane Seller")).andExpect(jsonPath("$.unitsSold").value(2))
                .andExpect(jsonPath("$.products.items.length()").value(12));
        mvc.perform(get("/api/sellers/999999")).andExpect(status().isNotFound());
        String buyerId = json(mvc.perform(get("/api/auth/me").header("Authorization", b(buyer)))).get("id").asText();
        mvc.perform(get("/api/sellers/" + buyerId)).andExpect(status().isNotFound()); // buyers have no public page
    }

    @Test
    void reportsExportSuggestAndSitemap() throws Exception {
        String buyer = login("buyer@pfy.com"), seller = login("seller@pfy.com"), admin = login("admin@pfy.com");
        String pid = json(mvc.perform(get("/api/products"))).get("products").get(1).get("id").asText();

        String report = "{\"reason\":\"copyright\",\"details\":\"Not their artwork\"}";
        mvc.perform(post("/api/products/" + pid + "/report").contentType(MediaType.APPLICATION_JSON).content(report)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/products/" + pid + "/report").contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"bogus\"}")
                .header("Authorization", b(buyer))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/products/" + pid + "/report").contentType(MediaType.APPLICATION_JSON).content(report)
                .header("Authorization", b(buyer))).andExpect(status().isNoContent());
        mvc.perform(post("/api/products/" + pid + "/report").contentType(MediaType.APPLICATION_JSON).content(report)
                .header("Authorization", b(buyer))).andExpect(status().isConflict()); // once per user

        mvc.perform(get("/api/admin/reports").header("Authorization", b(seller))).andExpect(status().isForbidden());
        JsonNode list = json(mvc.perform(get("/api/admin/reports").param("status", "open").header("Authorization", b(admin))).andExpect(status().isOk()));
        assertEquals(1, list.get("total").asInt());
        String rid = list.get("items").get(0).get("id").asText();
        mvc.perform(patch("/api/admin/reports/" + rid).contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"resolved\",\"hidePoster\":true}").header("Authorization", b(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("resolved")).andExpect(jsonPath("$.productActive").value(false));
        mvc.perform(get("/api/products/" + pid)).andExpect(status().isNotFound()); // taken off sale

        // CSV export: admin only, formulas defused
        mvc.perform(get("/api/admin/export/users.csv").header("Authorization", b(buyer))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/export/users.csv").header("Authorization", b(admin)))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.startsWith("id,name,email,role,status")));
        assertEquals("\"'=SUM(1)\"", com.pfy.admin.AdminController.cell("=SUM(1)"));
        assertEquals("\"-5\"", com.pfy.admin.AdminController.cell("-5"));

        // suggestions + sitemap
        mvc.perform(get("/api/products/suggest").param("q", "j")).andExpect(jsonPath("$.length()").value(0)); // too short
        mvc.perform(get("/api/products/suggest").param("q", "jazz")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        String xml = mvc.perform(get("/api/sitemap.xml")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(xml.contains("<urlset") && xml.contains("/products/"));
        assertTrue(!xml.contains("/products/" + pid + "<")); // the taken-down poster is not advertised
    }
}
