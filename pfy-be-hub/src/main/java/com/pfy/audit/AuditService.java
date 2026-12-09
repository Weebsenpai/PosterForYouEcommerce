package com.pfy.audit;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.pfy.common.PageResult;
import com.pfy.security.AuthUser;

/** Append-only record of admin actions: who did what to whom, and when. */
@Service
public class AuditService {

    public record Entry(String id, String actorId, String actorName, String action, String target, String detail,
                        Instant createdAt) {}

    private final JdbcClient jdbc;

    public AuditService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void record(AuthUser actor, String action, String target, String detail) {
        jdbc.sql("INSERT INTO audit_log (actor_id, actor_name, action, target, detail, created_at) "
                        + "VALUES (:a, (SELECT name FROM users WHERE id = :a), :act, :t, :d, :now)")
                .param("a", actor.id()).param("act", action).param("t", cut(target, 120)).param("d", cut(detail, 500))
                .param("now", Timestamp.from(Instant.now())).update();
    }

    public PageResult<Entry> list(Integer page, Integer limit) {
        int p = PageResult.page(page), l = PageResult.limit(limit, 30, 100);
        long total = jdbc.sql("SELECT COUNT(*) FROM audit_log").query(Long.class).single();
        List<Entry> rows = jdbc.sql("SELECT id, actor_id, actor_name, action, target, detail, created_at FROM audit_log "
                        + "ORDER BY created_at DESC, id DESC LIMIT :l OFFSET :o")
                .param("l", l).param("o", (long) (p - 1) * l)
                .query((rs, i) -> new Entry(Long.toString(rs.getLong("id")), Long.toString(rs.getLong("actor_id")),
                        rs.getString("actor_name"), rs.getString("action"), rs.getString("target"),
                        rs.getString("detail"), rs.getTimestamp("created_at").toInstant()))
                .list();
        return new PageResult<>(rows, total, p, l);
    }

    private static String cut(String s, int max) {
        return s == null ? null : s.length() <= max ? s : s.substring(0, max);
    }
}
