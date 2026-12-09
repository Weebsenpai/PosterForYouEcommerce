package com.pfy.mail;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Sends through Resend's HTTP API (production). */
public class ResendMailer implements Mailer {

    private final RestClient http;
    private final String from;

    public ResendMailer(String apiKey, String from) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(10_000);
        this.http = RestClient.builder().requestFactory(f).baseUrl("https://api.resend.com")
                .defaultHeaders(h -> h.setBearerAuth(apiKey)).build();
        this.from = from;
    }

    @Override
    public void send(String to, String subject, String body) {
        http.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("from", from, "to", List.of(to), "subject", subject, "text", body, "html", MailTemplates.html(subject, body)))
                .retrieve().toBodilessEntity();
    }
}
