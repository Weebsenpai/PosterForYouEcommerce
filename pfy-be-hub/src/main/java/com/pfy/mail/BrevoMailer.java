package com.pfy.mail;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends through Brevo's HTTP API (https://api.brevo.com/v3/smtp/email). Works from hosts that block SMTP ports
 * (Render's free plan). The "from" address must be a sender you confirmed in Brevo (Senders, domains, IPs).
 */
public class BrevoMailer implements Mailer {

    private static final Pattern NAMED = Pattern.compile("^\s*\"?([^<\"]*?)\"?\s*<([^>]+)>\s*$");

    private final RestClient http;
    private final Map<String, String> sender;

    public BrevoMailer(String apiKey, String from) {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(10_000);
        this.http = RestClient.builder().requestFactory(f).baseUrl("https://api.brevo.com")
                .defaultHeader("api-key", apiKey).build();
        this.sender = parseSender(from);
    }

    /** "PosterForYou <me@example.com>" or "me@example.com" into Brevo's {name, email} object. */
    static Map<String, String> parseSender(String from) {
        Matcher m = NAMED.matcher(from);
        if (m.matches()) {
            String name = m.group(1).trim();
            String email = m.group(2).trim();
            return name.isEmpty() ? Map.of("email", email) : Map.of("name", name, "email", email);
        }
        return Map.of("email", from.trim());
    }

    @Override
    public void send(String to, String subject, String body) {
        try {
            http.post().uri("/v3/smtp/email").contentType(MediaType.APPLICATION_JSON).accept(MediaType.APPLICATION_JSON)
                    .body(Map.of("sender", sender, "to", List.of(Map.of("email", to)), "subject", subject,
                            "textContent", body, "htmlContent", MailTemplates.html(subject, body)))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            // Brevo says why in the body (bad key, unknown sender, blocked IP...): put it in the log line
            String reason = e.getResponseBodyAsString();
            throw new IllegalStateException("Brevo " + e.getStatusCode().value() + " " + (reason.isBlank() ? "(empty reply)" : reason.strip()), e);
        }
    }
}
