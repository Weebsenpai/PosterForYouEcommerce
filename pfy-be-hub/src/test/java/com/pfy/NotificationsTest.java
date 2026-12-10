package com.pfy;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** The emails the shop sends. Delivery is asynchronous, so every check waits for it with a timeout. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notify;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class NotificationsTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @MockitoBean Mailer mailer;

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
    void welcomeEmailOnRegister() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New Person\",\"email\":\"new.person@example.com\",\"password\":\"password123\",\"role\":\"seller\"}"))
                .andExpect(status().isCreated());
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(mailer, timeout(3000)).send(eq("new.person@example.com"), contains("Welcome"), body.capture());
        org.junit.jupiter.api.Assertions.assertTrue(body.getValue().contains("New Person"));
    }

    @Test
    void resetEmailsLimitedToThreePerDay() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Forgetful\",\"email\":\"forgetful@example.com\",\"password\":\"password123\",\"role\":\"buyer\"}"))
                .andExpect(status().isCreated());
        for (int i = 0; i < 5; i++) { // five requests: the answer is always the same, only three emails go out
            mvc.perform(post("/api/auth/forgot").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"forgetful@example.com\"}"))
                    .andExpect(status().isNoContent());
        }
        verify(mailer, timeout(4000).times(3)).send(eq("forgetful@example.com"), contains("Reset your"), anyString());
        verify(mailer, after(800).times(3)).send(eq("forgetful@example.com"), contains("Reset your"), anyString()); // no fourth
        // other emails are not limited: the welcome mail and a later notice still go through
        verify(mailer, timeout(3000)).send(eq("forgetful@example.com"), contains("Welcome"), anyString());
    }

    @Test
    void orderLifecycleEmails() throws Exception {
        String buyer = login("buyer@pfy.com"), seller = login("seller@pfy.com"), admin = login("admin@pfy.com");
        JsonNode p = json(mvc.perform(get("/api/products"))).get("products").get(0);
        String body = "{\"items\":[{\"productId\":\"" + p.get("id").asText() + "\",\"quantity\":1,\"size\":\""
                + p.get("sizes").get(0).asText() + "\"}],\"shippingAddress\":" + ADDRESS + ",\"paymentMethod\":\"card\"}";
        String oid = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Authorization", b(buyer))).andExpect(status().isCreated())).get("id").asText();

        // buyer gets the receipt, the seller gets the "ship this" notice
        verify(mailer, timeout(3000)).send(eq("buyer@pfy.com"), contains("Order #" + oid + " confirmed"), contains("Total:"));
        verify(mailer, timeout(3000)).send(eq("seller@pfy.com"), contains("New order #" + oid), contains("Pune"));

        mvc.perform(patch("/api/orders/" + oid + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"processing\"}").header("Authorization", b(seller))).andExpect(status().isOk());
        verify(mailer, after(300).never()).send(eq("buyer@pfy.com"), contains("processing"), anyString()); // not worth an email

        mvc.perform(patch("/api/orders/" + oid + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"shipped\",\"trackingNumber\":\"TRK123\"}").header("Authorization", b(seller))).andExpect(status().isOk());
        verify(mailer, timeout(3000)).send(eq("buyer@pfy.com"), contains("has shipped"), contains("TRK123"));

        mvc.perform(patch("/api/orders/" + oid + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"delivered\"}").header("Authorization", b(seller))).andExpect(status().isOk());
        verify(mailer, timeout(3000)).send(eq("buyer@pfy.com"), contains("was delivered"), contains("review"));

        // admin records a payout: the seller is told how much is still owed
        String sellerId = p.get("sellerId").asText();
        mvc.perform(post("/api/admin/payouts").contentType(MediaType.APPLICATION_JSON)
                .content("{\"sellerId\":" + sellerId + ",\"amount\":1.00,\"note\":\"UPI\"}").header("Authorization", b(admin)))
                .andExpect(status().isCreated());
        verify(mailer, timeout(3000)).send(eq("seller@pfy.com"), contains("Payout"), contains("Still owed"));
    }

    @Test
    void blockedAccountsAreToldAndReportsAlertAdmins() throws Exception {
        String admin = login("admin@pfy.com"), buyer = login("buyer@pfy.com");
        JsonNode p = json(mvc.perform(get("/api/products"))).get("products").get(0);
        mvc.perform(post("/api/products/" + p.get("id").asText() + "/report").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"spam\",\"details\":\"looks fake\"}").header("Authorization", b(buyer))).andExpect(status().isNoContent());
        verify(mailer, timeout(3000)).send(eq("admin@pfy.com"), contains("Poster reported"), contains("spam"));

        String victimId = json(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Troll\",\"email\":\"troll@example.com\",\"password\":\"password123\"}")).andExpect(status().isCreated())).get("user").get("id").asText();
        mvc.perform(patch("/api/admin/users/" + victimId + "/status").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"blocked\",\"reason\":\"abuse\"}").header("Authorization", b(admin))).andExpect(status().isOk());
        verify(mailer, timeout(3000)).send(eq("troll@example.com"), contains("blocked"), contains("abuse"));
    }
}
