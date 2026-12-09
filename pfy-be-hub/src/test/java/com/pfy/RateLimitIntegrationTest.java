package com.pfy;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ratelimit;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.rate-limit.general.capacity=20",
        "app.rate-limit.general.refill-per-second=0.01",
        "app.rate-limit.auth.capacity=3",
        "app.rate-limit.auth.refill-per-second=0.01"})
@AutoConfigureMockMvc
class RateLimitIntegrationTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;

    @Test
    void loginIsThrottledSeparatelyFromBrowsing() throws Exception {
        String bad = "{\"email\":\"nobody@x.com\",\"password\":\"whatever123\"}";
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(bad).with(r -> { r.setRemoteAddr("10.0.0.9"); return r; }))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(bad).with(r -> { r.setRemoteAddr("10.0.0.9"); return r; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        // a different client is unaffected
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(bad).with(r -> { r.setRemoteAddr("10.0.0.10"); return r; }))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void generalLimitReturns429WithHeaders() throws Exception {
        for (int i = 0; i < 20; i++) {
            mvc.perform(get("/api/products/categories").with(r -> { r.setRemoteAddr("10.0.0.20"); return r; }))
                    .andExpect(status().isOk()).andExpect(header().exists("X-RateLimit-Remaining"));
        }
        mvc.perform(get("/api/products/categories").with(r -> { r.setRemoteAddr("10.0.0.20"); return r; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("X-RateLimit-Remaining", "0"))
                .andExpect(header().exists("Retry-After"));
    }
}
