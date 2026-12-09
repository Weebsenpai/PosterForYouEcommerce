package com.pfy.mail;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Development mailer: Mailtrap's testing inbox catches every message, so nothing reaches a real person. */
public class MailtrapMailer implements Mailer {

    private final RestClient http;
    private final String inboxId;
    private final String fromEmail;
    private final String fromName;
    /** The free sandbox accepts about one message per second, so sends are spaced out and a rejected one is retried once. */
    private static final long MIN_GAP_MS = 1_100;
    private long lastSent;

    public MailtrapMailer(String token, String inboxId, String from) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(10_000);
        this.http = RestClient.builder().requestFactory(f).baseUrl("https://sandbox.api.mailtrap.io")
                .defaultHeader("Api-Token", token).build();
        this.inboxId = inboxId;
        int lt = from.indexOf('<');
        this.fromName = lt > 0 ? from.substring(0, lt).trim() : "PosterForYou";
        this.fromEmail = lt >= 0 ? from.substring(lt + 1, from.indexOf('>', lt)).trim() : from.trim();
    }

    @Override
    public synchronized void send(String to, String subject, String body) {
        for (int attempt = 1; ; attempt++) {
            pause();
            try {
                http.post().uri("/api/send/{inbox}", inboxId).contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("from", Map.of("email", fromEmail, "name", fromName), "to", List.of(Map.of("email", to)),
                                "subject", subject, "text", body, "html", MailTemplates.html(subject, body)))
                        .retrieve().toBodilessEntity();
                return;
            } catch (HttpClientErrorException.TooManyRequests e) {
                if (attempt >= 3) throw e;
            } finally {
                lastSent = System.currentTimeMillis();
            }
        }
    }

    private void pause() {
        long wait = lastSent + MIN_GAP_MS - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
