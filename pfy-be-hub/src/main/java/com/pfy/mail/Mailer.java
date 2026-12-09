package com.pfy.mail;

/** Outgoing email. The default implementation only logs; swap in an SMTP/API-backed bean when going live. */
public interface Mailer {
    void send(String to, String subject, String body);
}
