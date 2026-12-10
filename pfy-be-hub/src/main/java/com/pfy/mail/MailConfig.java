package com.pfy.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Picks the mail provider. Set PFY_MAIL_PROVIDER to "mailtrap", "brevo", "resend" or "log" to force one; if it is empty
 * the first configured one wins (Mailtrap, then Brevo, then Resend, then just logging).
 */
@Configuration
public class MailConfig {

    private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

    @Bean
    Mailer mailer(@Value("${PFY_MAIL_PROVIDER:}") String provider,
                  @Value("${PFY_MAIL_FROM:PosterForYou <onboarding@resend.dev>}") String from,
                  @Value("${PFY_RESEND_API_KEY:${RESEND_EMAIL_API_KEY:${RESEND_EMAIL_API_KEy:}}}") String resendKey,
                  @Value("${PFY_BREVO_API_KEY:${BREVO_API_KEY:}}") String brevoKey,
                  @Value("${PFY_MAILTRAP_TOKEN:${MAILTRAP_EMAIL_TOKEN:}}") String mailtrapToken,
                  @Value("${PFY_MAILTRAP_INBOX_ID:${MAILTRAP_INBOX_ID:${MAILTRAP_EMAIL_INBOX_ID:}}}") String mailtrapInbox) {
        String p = provider.trim().toLowerCase();
        boolean mailtrapReady = !mailtrapToken.isBlank() && !mailtrapInbox.isBlank();
        boolean resendReady = !resendKey.isBlank();
        boolean brevoReady = !brevoKey.isBlank();
        if (p.isEmpty()) p = mailtrapReady ? "mailtrap" : brevoReady ? "brevo" : resendReady ? "resend" : "log";
        switch (p) {
            case "mailtrap" -> {
                if (mailtrapReady) { log.info("Email: sending to the Mailtrap test inbox"); return new MailtrapMailer(mailtrapToken, mailtrapInbox, from); }
                log.warn("Email: Mailtrap selected but MAILTRAP_EMAIL_TOKEN / MAILTRAP_INBOX_ID are missing; emails are only logged");
            }
            case "brevo" -> {
                if (brevoReady) { log.info("Email: sending through Brevo"); return new BrevoMailer(brevoKey, from); }
                log.warn("Email: Brevo selected but BREVO_API_KEY is missing; emails are only logged");
            }
            case "resend" -> {
                if (resendReady) { log.info("Email: sending through Resend"); return new ResendMailer(resendKey, from); }
                log.warn("Email: Resend selected but the API key is missing; emails are only logged");
            }
            default -> log.info("Email: no provider configured; emails are only logged");
        }
        return new LogMailer();
    }
}
