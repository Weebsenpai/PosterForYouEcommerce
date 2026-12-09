package com.pfy.analytics;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Lightweight first-party traffic counters (no cookies, no personal data: the visitor id is a random browser token). */
@Service
public class AnalyticsService {

    public record Day(String day, long views, long visitors) {}
    public record LoginDay(String day, long logins, long users) {}
    public record Page(String path, long views) {}
    public record Totals(long views, long visitors, long logins, long loggedInUsers) {}
    public record Traffic(int days, Totals totals, List<Day> viewsPerDay, List<LoginDay> loginsPerDay, List<Page> topPages) {}

    private final JdbcClient jdbc;

    public AnalyticsService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void pageView(String path, String visitor) {
        jdbc.sql("INSERT INTO page_views (path, visitor, created_at) VALUES (:p, :v, :t)")
                .param("p", path).param("v", visitor).param("t", Timestamp.from(Instant.now())).update();
    }

    public void login(long userId) {
        jdbc.sql("INSERT INTO login_events (user_id, created_at) VALUES (:u, :t)")
                .param("u", userId).param("t", Timestamp.from(Instant.now())).update();
    }

    public Traffic traffic(int days) {
        int d = Math.max(1, Math.min(days, 90));
        Timestamp since = Timestamp.from(LocalDate.now(ZoneOffset.UTC).minusDays(d - 1L).atStartOfDay().toInstant(ZoneOffset.UTC));

        var views = jdbc.sql("SELECT CAST(created_at AS DATE) AS d, COUNT(*) AS n, COUNT(DISTINCT visitor) AS v "
                        + "FROM page_views WHERE created_at >= :s GROUP BY CAST(created_at AS DATE)")
                .param("s", since).query((rs, i) -> new Object[] {rs.getDate("d").toLocalDate(), rs.getLong("n"), rs.getLong("v")}).list();
        var logins = jdbc.sql("SELECT CAST(created_at AS DATE) AS d, COUNT(*) AS n, COUNT(DISTINCT user_id) AS u "
                        + "FROM login_events WHERE created_at >= :s GROUP BY CAST(created_at AS DATE)")
                .param("s", since).query((rs, i) -> new Object[] {rs.getDate("d").toLocalDate(), rs.getLong("n"), rs.getLong("u")}).list();

        // Fill days with no traffic so charts show a continuous range.
        List<Day> viewDays = new ArrayList<>();
        List<LoginDay> loginDays = new ArrayList<>();
        LocalDate start = LocalDate.now(ZoneOffset.UTC).minusDays(d - 1L);
        for (int i = 0; i < d; i++) {
            LocalDate day = start.plusDays(i);
            Object[] v = views.stream().filter(r -> r[0].equals(day)).findFirst().orElse(new Object[] {day, 0L, 0L});
            Object[] l = logins.stream().filter(r -> r[0].equals(day)).findFirst().orElse(new Object[] {day, 0L, 0L});
            viewDays.add(new Day(day.toString(), (Long) v[1], (Long) v[2]));
            loginDays.add(new LoginDay(day.toString(), (Long) l[1], (Long) l[2]));
        }

        List<Page> top = jdbc.sql("SELECT path, COUNT(*) AS n FROM page_views WHERE created_at >= :s "
                        + "GROUP BY path ORDER BY n DESC, path LIMIT 10")
                .param("s", since).query((rs, i) -> new Page(rs.getString("path"), rs.getLong("n"))).list();

        long tv = jdbc.sql("SELECT COUNT(*) FROM page_views WHERE created_at >= :s").param("s", since).query(Long.class).single();
        long tvis = jdbc.sql("SELECT COUNT(DISTINCT visitor) FROM page_views WHERE created_at >= :s").param("s", since).query(Long.class).single();
        long tl = jdbc.sql("SELECT COUNT(*) FROM login_events WHERE created_at >= :s").param("s", since).query(Long.class).single();
        long tu = jdbc.sql("SELECT COUNT(DISTINCT user_id) FROM login_events WHERE created_at >= :s").param("s", since).query(Long.class).single();
        return new Traffic(d, new Totals(tv, tvis, tl, tu), viewDays, loginDays, top);
    }

    /** Housekeeping: keep roughly a quarter of raw page views. */
    public void prune() {
        jdbc.sql("DELETE FROM page_views WHERE created_at < :t")
                .param("t", Timestamp.from(Instant.now().minus(100, ChronoUnit.DAYS))).update();
    }
}
