package com.pfy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pfy.cart.CartService;
import com.pfy.mail.Mailer;
import com.pfy.stock.StockAlertService;

/** Review photos + verified label, cart reminders (and unsubscribe), PDF invoices, back-in-stock alerts. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:phase3;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.cart-reminder-hours=0",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class Phase3FeaturesTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcClient jdbc;
    @Autowired CartService carts;
    @Autowired StockAlertService stockAlerts;
    @MockitoBean Mailer mailer;

    private static final String ADDRESS =
            "{\"street\":\"1 Main St\",\"city\":\"Pune\",\"state\":\"MH\",\"zip\":\"411001\",\"country\":\"IN\"}";
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==");

    private JsonNode json(ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String login(String email) throws Exception {
        return json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isOk())).get("token").asText();
    }

    private String register(String name, String email) throws Exception {
        return json(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isCreated())).get("token").asText();
    }

    private String b(String t) {
        return "Bearer " + t;
    }

    private JsonNode product(int index) throws Exception {
        return json(mvc.perform(get("/api/products"))).get("products").get(index);
    }

    private String placeOrder(String buyer, JsonNode p) throws Exception {
        String body = "{\"items\":[{\"productId\":\"" + p.get("id").asText() + "\",\"quantity\":1,\"size\":\"" + p.get("sizes").get(0).asText()
                + "\"}],\"shippingAddress\":" + ADDRESS + ",\"paymentMethod\":\"card\"}";
        return json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", b(buyer))).andExpect(status().isCreated())).get("id").asText();
    }

    private void deliver(String seller, String orderId) throws Exception {
        for (String st : new String[] {"processing", "shipped", "delivered"}) {
            mvc.perform(patch("/api/orders/" + orderId + "/status").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"" + st + "\"}").header("Authorization", b(seller))).andExpect(status().isOk());
        }
    }

    @Test
    void verifiedReviewsWithPhotos() throws Exception {
        String buyer = register("Photo Buyer", "photo.buyer@example.com"), seller = login("seller@pfy.com");
        String stranger = register("Stranger", "stranger@example.com");
        JsonNode p = product(2);
        String pid = p.get("id").asText();
        deliver(seller, placeOrder(buyer, p));

        String rid = json(mvc.perform(post("/api/products/" + pid + "/reviews").contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5,\"comment\":\"Looks great on my wall\"}").header("Authorization", b(buyer))).andExpect(status().isCreated())).get("id").asText();

        MockMultipartFile png = new MockMultipartFile("file", "wall.png", "image/png", PNG);
        String photoId = json(mvc.perform(multipart("/api/reviews/" + rid + "/photos").file(png).header("Authorization", b(buyer)))
                .andExpect(status().isCreated())).get("id").asText();

        // the list says verified, and carries the photo id
        mvc.perform(get("/api/products/" + pid + "/reviews")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].verified").value(true)).andExpect(jsonPath("$.items[0].photos[0]").value(photoId));
        // the photo is public, typed by what it really is
        mvc.perform(get("/api/review-photos/" + photoId)).andExpect(status().isOk()).andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG));

        // not an image (claimed as one), not the owner, too many
        mvc.perform(multipart("/api/reviews/" + rid + "/photos").file(new MockMultipartFile("file", "x.png", "image/png", "<script>alert(1)</script> not an image".getBytes()))
                .header("Authorization", b(buyer))).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/reviews/" + rid + "/photos").file(png).header("Authorization", b(stranger))).andExpect(status().isForbidden());
        for (int i = 0; i < 2; i++) mvc.perform(multipart("/api/reviews/" + rid + "/photos").file(png).header("Authorization", b(buyer))).andExpect(status().isCreated());
        mvc.perform(multipart("/api/reviews/" + rid + "/photos").file(png).header("Authorization", b(buyer))).andExpect(status().isConflict());

        // deleting the review removes its photos
        mvc.perform(delete("/api/reviews/" + rid).header("Authorization", b(buyer))).andExpect(status().isNoContent());
        mvc.perform(get("/api/review-photos/" + photoId)).andExpect(status().isNotFound());
    }

    @Test
    void invoicePdf() throws Exception {
        String buyer = register("Invoice Buyer", "invoice.buyer@example.com"), other = register("Other", "other.buyer@example.com");
        String seller = login("seller@pfy.com"), admin = login("admin@pfy.com");
        String oid = placeOrder(buyer, product(3));

        byte[] pdf = mvc.perform(get("/api/orders/" + oid + "/invoice").header("Authorization", b(buyer))).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(pdf, 0, 5).startsWith("%PDF"), "a real PDF");
        assertTrue(pdf.length > 1500);
        mvc.perform(get("/api/orders/" + oid + "/invoice").header("Authorization", b(admin))).andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + oid + "/invoice").header("Authorization", b(other))).andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/" + oid + "/invoice").header("Authorization", b(seller))).andExpect(status().isNotFound());
        mvc.perform(get("/api/orders/" + oid + "/invoice")).andExpect(status().isUnauthorized());

        // a cancelled (unpaid-for) order has no invoice
        String oid2 = placeOrder(buyer, product(3));
        mvc.perform(post("/api/orders/" + oid2 + "/cancel").header("Authorization", b(buyer))).andExpect(status().isOk());
        mvc.perform(get("/api/orders/" + oid2 + "/invoice").header("Authorization", b(buyer))).andExpect(status().isConflict());
    }

    @Test
    void cartReminderAndUnsubscribe() throws Exception {
        String user = register("Cart Person", "cart.person@example.com");
        JsonNode p = product(4);
        String cart = "{\"items\":[{\"productId\":\"" + p.get("id").asText() + "\",\"size\":\"" + p.get("sizes").get(0).asText() + "\",\"quantity\":2}]}";
        mvc.perform(put("/api/cart").contentType(MediaType.APPLICATION_JSON).content(cart).header("Authorization", b(user))).andExpect(status().isNoContent());
        mvc.perform(put("/api/cart").contentType(MediaType.APPLICATION_JSON).content("{\"items\":[{\"productId\":\"abc\",\"size\":\"A4\",\"quantity\":1}]}")
                .header("Authorization", b(user))).andExpect(status().isBadRequest());

        Thread.sleep(50);
        carts.remindAbandoned();
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailer, timeout(3000)).send(eq("cart.person@example.com"), contains("cart"), body.capture());
        assertTrue(body.getValue().contains(p.get("title").asText()));
        carts.remindAbandoned(); // only once per cart
        verify(mailer, after(500).times(1)).send(eq("cart.person@example.com"), contains("cart"), anyString());

        // the unsubscribe link works, and a forged one does not
        Matcher m = Pattern.compile("(/api/email/unsubscribe\\?u=\\d+&t=[0-9a-f]+)").matcher(body.getValue());
        assertTrue(m.find());
        mvc.perform(get(m.group(1).replaceAll("t=[0-9a-f]+", "t=deadbeef"))).andExpect(status().isBadRequest());
        mvc.perform(get(m.group(1))).andExpect(status().isOk());
        assertEquals(true, jdbc.sql("SELECT marketing_opt_out FROM users WHERE email = 'cart.person@example.com'").query(Boolean.class).single());

        // emptying the cart removes it
        mvc.perform(put("/api/cart").contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}").header("Authorization", b(user))).andExpect(status().isNoContent());
        assertEquals(0L, jdbc.sql("SELECT COUNT(*) FROM carts c JOIN users u ON u.id = c.user_id WHERE u.email = 'cart.person@example.com'").query(Long.class).single());
    }

    @Test
    void backInStockAlert() throws Exception {
        String user = register("Waiting Fan", "waiting.fan@example.com");
        JsonNode p = product(5);
        String pid = p.get("id").asText();
        int original = p.get("stock").asInt();

        mvc.perform(post("/api/products/" + pid + "/stock-alert").header("Authorization", b(user))).andExpect(status().isConflict()); // in stock

        jdbc.sql("UPDATE products SET stock = 0 WHERE id = :id").param("id", Long.parseLong(pid)).update();
        mvc.perform(post("/api/products/" + pid + "/stock-alert").header("Authorization", b(user))).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + pid + "/stock-alert").header("Authorization", b(user))).andExpect(jsonPath("$.subscribed").value(true));

        stockAlerts.sendDueAlerts(); // still sold out: nothing yet
        verify(mailer, after(300).never()).send(eq("waiting.fan@example.com"), contains("back in stock"), anyString());

        jdbc.sql("UPDATE products SET stock = :s WHERE id = :id").param("s", original).param("id", Long.parseLong(pid)).update();
        stockAlerts.sendDueAlerts();
        verify(mailer, timeout(3000)).send(eq("waiting.fan@example.com"), contains("back in stock"), contains("/products/" + pid));
        stockAlerts.sendDueAlerts(); // one email per request
        verify(mailer, after(500).times(1)).send(eq("waiting.fan@example.com"), contains("back in stock"), anyString());
        mvc.perform(get("/api/products/" + pid + "/stock-alert").header("Authorization", b(user))).andExpect(jsonPath("$.subscribed").value(false));
    }
}
