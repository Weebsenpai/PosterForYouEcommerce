package com.pfy.mail;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import jakarta.annotation.PreDestroy;

/**
 * Sends email without ever slowing down or breaking the request that caused it:
 *  - delivery happens on a background thread (a slow or failing provider only produces a log line),
 *  - if called inside a database transaction, the email is sent only after that transaction commits.
 */
@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final Mailer mailer;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(500),
            r -> { Thread t = new Thread(r, "mail-sender"); t.setDaemon(true); return t; });

    public MailService(Mailer mailer) {
        this.mailer = mailer;
    }

    public void send(String to, String subject, String body) {
        if (to == null || to.isBlank()) return;
        Runnable job = () -> {
            try {
                pool.execute(() -> deliver(to, subject, body));
            } catch (RejectedExecutionException e) {
                log.warn("Mail queue is full; dropped \"{}\" to {}", subject, to);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { job.run(); }
            });
        } else {
            job.run();
        }
    }

    private void deliver(String to, String subject, String body) {
        try {
            mailer.send(to, subject, body);
        } catch (RuntimeException e) {
            log.warn("Could not send \"{}\" to {}: {}", subject, to, e.getMessage());
        }
    }

    @PreDestroy
    void stop() {
        pool.shutdown();
    }
}
