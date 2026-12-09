package com.pfy.notify;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Signed one-click "stop these emails" links. The signature stops anyone unsubscribing other people by guessing ids. */
@RestController
public class Unsubscribe {

    private final JdbcClient jdbc;
    private final byte[] key;
    private final String apiUrl;

    public Unsubscribe(JdbcClient jdbc, @Value("${app.jwt.secret:}") String secret,
                       @Value("${PFY_API_URL:http://localhost:8080}") String apiUrl) {
        this.jdbc = jdbc;
        byte[] k = secret.isBlank() ? new byte[32] : secret.getBytes(StandardCharsets.UTF_8);
        if (secret.isBlank()) new SecureRandom().nextBytes(k); // dev only: links from before a restart stop working
        this.key = k;
        this.apiUrl = apiUrl.replaceAll("/+$", "");
    }

    public String linkFor(long userId) {
        return apiUrl + "/api/email/unsubscribe?u=" + userId + "&t=" + sign(userId);
    }

    @GetMapping("/api/email/unsubscribe")
    public ResponseEntity<String> unsubscribe(@RequestParam long u, @RequestParam String t) {
        if (!MessageDigest.isEqual(sign(u).getBytes(StandardCharsets.UTF_8), t.getBytes(StandardCharsets.UTF_8))) {
            return page(400, "This link is not valid.");
        }
        jdbc.sql("UPDATE users SET marketing_opt_out = TRUE WHERE id = :id").param("id", u).update();
        return page(200, "You are unsubscribed. We will not send you cart reminders any more. Order and account emails still arrive.");
    }

    private String sign(long userId) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(("unsubscribe:" + userId).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseEntity<String> page(int status, String message) {
        String html = "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>PosterForYou</title>"
                + "<body style='font-family:system-ui,sans-serif;max-width:440px;margin:15vh auto;padding:0 20px;color:#0F0F0F'>"
                + "<h2 style='margin:0 0 8px'>PosterForYou</h2><p style='color:#555;line-height:1.5'>" + message + "</p></body>";
        return ResponseEntity.status(status).contentType(MediaType.TEXT_HTML).body(html);
    }
}
