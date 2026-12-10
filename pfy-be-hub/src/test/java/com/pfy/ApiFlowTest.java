package com.pfy;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Walks the whole marketplace flow against a real (in-memory H2) database through the full filter chain. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:flow;DB_CLOSE_DELAY=-1",
        "app.jwt.secret=integration-test-secret-integration-test-1234",
        "app.seed.enabled=true",
        "app.rate-limit.auth.capacity=100",
        "app.rate-limit.write.capacity=500"})
@AutoConfigureMockMvc
class ApiFlowTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    private static final String ADDRESS =
            "{\"street\":\"1 Main St\",\"city\":\"Pune\",\"state\":\"MH\",\"zip\":\"411001\",\"country\":\"IN\"}";

    private JsonNode json(org.springframework.test.web.servlet.ResultActions r) throws Exception {
        return om.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String login(String email) throws Exception {
        return json(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())).get("token").asText();
    }

    private String order(String ignoredToken, String productId, int qty, String size) {
        return "{\"items\":[{\"productId\":\"" + productId + "\",\"quantity\":" + qty + ",\"size\":\"" + size
                + "\"}],\"shippingAddress\":" + ADDRESS + ",\"paymentMethod\":\"card\"}";
    }

    @Test
    void marketplaceFlow() throws Exception {
        // ---- public catalogue ----------------------------------------------------------------------------
        mvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("max-age=30")))
                .andExpect(jsonPath("$.total").value(12))
                .andExpect(jsonPath("$.products", hasSize(12)));
        mvc.perform(get("/api/products").param("category", "photography").param("sort", "price-asc"))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.products[0].title").value("Forest Path"));
        mvc.perform(get("/api/products").param("search", "jazz")).andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/products").param("search", "%")).andExpect(jsonPath("$.total").value(0)); // LIKE wildcard is escaped
        mvc.perform(get("/api/products/featured")).andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(get("/api/products").param("category", "bogus")).andExpect(status().isBadRequest());

        // ---- auth & permissions --------------------------------------------------------------------------
        String seller = login("seller@pfy.com");
        String buyer = login("buyer@pfy.com");
        String admin = login("admin@pfy.com");

        String newProduct = "{\"title\":\"Test Poster\",\"description\":\"d\",\"price\":10.00,\"category\":\"art\","
                + "\"sizes\":[\"A4\"],\"tags\":[\"Test\"],\"stock\":3,\"images\":[\"https://example.com/a.jpg\"]}";
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(newProduct))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(newProduct)
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isForbidden());
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(newProduct)
                .header("Authorization", "Bearer " + seller.substring(0, seller.length() - 3) + "abc"))
                .andExpect(status().isUnauthorized()); // forged signature
        mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content(newProduct.replace("https://example.com/a.jpg", "javascript:alert(1)"))
                .header("Authorization", "Bearer " + seller)).andExpect(status().isBadRequest());

        // ---- seller creates a product --------------------------------------------------------------------
        String pid = json(mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(newProduct)
                .header("Authorization", "Bearer " + seller))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stock").value(3))
                .andExpect(jsonPath("$.sellerName").value("Jane Seller"))
                .andExpect(jsonPath("$.tags[0]").value("test"))).get("id").asText();

        // seller dashboard "toggle active" style partial update; buyers cannot edit
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/products/" + pid)
                .contentType(MediaType.APPLICATION_JSON).content("{\"isActive\":false}")
                .header("Authorization", "Bearer " + seller))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isActive").value(false));
        mvc.perform(get("/api/products/" + pid)).andExpect(status().isNotFound()); // hidden from the public
        mvc.perform(get("/api/products/" + pid).header("Authorization", "Bearer " + seller)).andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/products/" + pid)
                .contentType(MediaType.APPLICATION_JSON).content("{\"isActive\":true}")
                .header("Authorization", "Bearer " + seller)).andExpect(status().isOk());

        // ---- ordering: server-side pricing, stock, overselling -------------------------------------------
        String first = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                .content(order(buyer, pid, 2, "A4")).header("Authorization", "Bearer " + buyer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("confirmed"))
                .andExpect(jsonPath("$.subtotal").value(20.00))
                .andExpect(jsonPath("$.shipping").value(150.00))
                .andExpect(jsonPath("$.total").value(170.00))
                .andExpect(jsonPath("$.items[0].product.title").value("Test Poster"))).get("id").asText();
        mvc.perform(get("/api/products/" + pid)).andExpect(jsonPath("$.stock").value(1));

        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(order(buyer, pid, 2, "A4"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isConflict()); // only 1 left
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(order(buyer, pid, 1, "A1"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isBadRequest()); // size not offered
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(order(buyer, pid, 0, "A4"))
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(order(seller, pid, 1, "A4"))
                .header("Authorization", "Bearer " + seller)).andExpect(status().isForbidden()); // sellers can't buy

        // cancelling puts the stock back
        mvc.perform(post("/api/orders/" + first + "/cancel").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("cancelled"));
        mvc.perform(post("/api/orders/" + first + "/cancel").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isConflict()); // cannot cancel twice (and cannot restock twice)
        mvc.perform(get("/api/products/" + pid)).andExpect(jsonPath("$.stock").value(3));

        // ---- fulfilment ----------------------------------------------------------------------------------
        String second = json(mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                .content(order(buyer, pid, 1, "A4")).header("Authorization", "Bearer " + buyer))
                .andExpect(status().isCreated())).get("id").asText();
        mvc.perform(get("/api/orders/mine").header("Authorization", "Bearer " + buyer))
                .andExpect(jsonPath("$.total").value(2));
        mvc.perform(get("/api/seller/orders").header("Authorization", "Bearer " + seller))
                .andExpect(jsonPath("$.total").value(2));

        String statusUrl = "/api/orders/" + second + "/status";
        mvc.perform(patch(statusUrl).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"processing\"}")
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isForbidden());
        mvc.perform(patch(statusUrl).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"delivered\"}")
                .header("Authorization", "Bearer " + seller)).andExpect(status().isConflict()); // can't skip steps
        mvc.perform(patch(statusUrl).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"processing\"}")
                .header("Authorization", "Bearer " + seller)).andExpect(status().isOk());
        mvc.perform(patch(statusUrl).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"shipped\",\"trackingNumber\":\"TRK123\"}")
                .header("Authorization", "Bearer " + seller))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackingNumber").value("TRK123"));

        // ---- reviews: only after delivery, once per product ---------------------------------------------
        String review = "{\"rating\":5,\"comment\":\"Great print\"}";
        mvc.perform(post("/api/products/" + pid + "/reviews").contentType(MediaType.APPLICATION_JSON).content(review)
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isForbidden()); // not delivered yet
        mvc.perform(patch(statusUrl).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"delivered\"}")
                .header("Authorization", "Bearer " + seller)).andExpect(status().isOk());
        mvc.perform(post("/api/products/" + pid + "/reviews").contentType(MediaType.APPLICATION_JSON).content(review)
                .header("Authorization", "Bearer " + buyer))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.userName").value("John Buyer"));
        mvc.perform(post("/api/products/" + pid + "/reviews").contentType(MediaType.APPLICATION_JSON).content(review)
                .header("Authorization", "Bearer " + buyer)).andExpect(status().isConflict());
        mvc.perform(get("/api/products/" + pid))
                .andExpect(jsonPath("$.rating").value(5.0)).andExpect(jsonPath("$.reviewCount").value(1));
        mvc.perform(get("/api/products/" + pid + "/reviews")).andExpect(jsonPath("$.items", hasSize(1)));

        // ---- admin ---------------------------------------------------------------------------------------
        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + buyer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/stats").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenueDelivered").value(160.00))
                .andExpect(jsonPath("$.usersByRole.buyer").value(1));
        mvc.perform(get("/api/admin/orders").param("status", "delivered").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.total").value(1));

        // ---- admin: users, what they bought, what they sell ---------------------------------------------
        String adminId = json(mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())).get("id").asText();
        String buyerId = json(mvc.perform(get("/api/admin/users").param("search", "john")
                .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].role").value("buyer"))
                .andExpect(jsonPath("$.items[0].status").value("active"))
                .andExpect(jsonPath("$.items[0].ordersPlaced").value(2))
                .andExpect(jsonPath("$.items[0].totalSpent").value(160.00)) // the cancelled order does not count
                .andExpect(jsonPath("$.items[0].lastLoginAt").exists())
                .andExpect(jsonPath("$.items[0].passwordHash").doesNotExist()))
                .get("items").get(0).get("id").asText();
        String sellerId = json(mvc.perform(get("/api/admin/users").param("role", "seller").param("search", "jane")
                .header("Authorization", "Bearer " + admin)).andExpect(status().isOk()))
                .get("items").get(0).get("id").asText();
        mvc.perform(get("/api/admin/users/" + buyerId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ordersPlaced.total").value(2))
                .andExpect(jsonPath("$.products.total").value(0));
        mvc.perform(get("/api/admin/users/" + sellerId).header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.productsListed").value(13))
                .andExpect(jsonPath("$.user.unitsSold").value(1))
                .andExpect(jsonPath("$.user.salesRevenue").value(10.0))
                .andExpect(jsonPath("$.products.total").value(13))
                .andExpect(jsonPath("$.sales.total").value(2));
        mvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + seller)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users/999999").header("Authorization", "Bearer " + admin)).andExpect(status().isNotFound());

        // ---- admin: managing account status --------------------------------------------------------------
        String adminJson = MediaType.APPLICATION_JSON_VALUE;
        mvc.perform(patch("/api/admin/users/" + adminId + "/status").contentType(adminJson)
                .content("{\"status\":\"blocked\",\"reason\":\"x\"}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest()); // cannot lock yourself out
        mvc.perform(patch("/api/admin/users/" + buyerId + "/status").contentType(adminJson)
                .content("{\"status\":\"blocked\"}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest()); // blocking needs a reason
        mvc.perform(patch("/api/admin/users/" + buyerId + "/status").contentType(adminJson)
                .content("{\"status\":\"banana\"}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/admin/users/" + buyerId + "/status").contentType(adminJson)
                .content("{\"status\":\"inactive\"}").header("Authorization", "Bearer " + buyer))
                .andExpect(status().isForbidden());

        // inactive: the existing token dies at once and login is refused
        mvc.perform(patch("/api/admin/users/" + buyerId + "/status").contentType(adminJson)
                .content("{\"status\":\"inactive\"}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("inactive"));
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + buyer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(adminJson)
                .content("{\"email\":\"buyer@pfy.com\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("inactive")));
        mvc.perform(get("/api/admin/users").param("status", "inactive").header("Authorization", "Bearer " + admin))
                .andExpect(jsonPath("$.total").value(1));
        // reinstated: can log in again
        mvc.perform(patch("/api/admin/users/" + buyerId + "/status").contentType(adminJson)
                .content("{\"status\":\"active\"}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("active"));
        login("buyer@pfy.com");

        // blocking a seller also takes their posters off the public shop
        mvc.perform(patch("/api/admin/users/" + sellerId + "/status").contentType(adminJson)
                .content("{\"status\":\"blocked\",\"reason\":\"Counterfeit prints\"}")
                .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("blocked"))
                .andExpect(jsonPath("$.statusReason").value("Counterfeit prints"));
        mvc.perform(get("/api/products")).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/products/featured")).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/products/" + pid)).andExpect(status().isNotFound());
        mvc.perform(post("/api/orders").contentType(adminJson).content(order(buyer, pid, 1, "A4"))
                .header("Authorization", "Bearer " + login("buyer@pfy.com"))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(adminJson)
                .content("{\"email\":\"seller@pfy.com\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(containsString("blocked")));
        // ...and reinstating them brings the posters back
        mvc.perform(patch("/api/admin/users/" + sellerId + "/status").contentType(adminJson)
                .content("{\"status\":\"active\"}").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statusReason").doesNotExist());
        mvc.perform(get("/api/products")).andExpect(jsonPath("$.total").value(13));
    }

    @Test
    void registrationRules() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Eve\",\"email\":\"eve@x.com\",\"password\":\"longenough1\",\"role\":\"admin\"}"))
                .andExpect(status().isForbidden()); // cannot self-register as admin
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Eve\",\"email\":\"eve@x.com\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.password").exists());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Eve\",\"email\":\"Eve@X.com\",\"password\":\"longenough1\",\"role\":\"seller\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("seller"))
                .andExpect(jsonPath("$.user.email").value("eve@x.com")).andExpect(jsonPath("$.token").exists());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Eve2\",\"email\":\"eve@x.com\",\"password\":\"longenough1\"}"))
                .andExpect(status().isConflict()); // email unique, case-insensitive
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"eve@x.com\",\"password\":\"wrongpassword\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Invalid email or password"));
    }
}
