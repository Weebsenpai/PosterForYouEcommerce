package com.pfy.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fallback when no mail provider is configured: prints the message to the log so links can be copied from the console. */
public class LogMailer implements Mailer {
    private static final Logger log = LoggerFactory.getLogger(LogMailer.class);

    @Override
    public void send(String to, String subject, String body) {
        log.info("EMAIL (not sent, no provider configured) to={} subject=\"{}\"\n{}", to, subject, body);
    }
}
