package com.pfy.seo;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sitemap with every live poster, for search engines. Base address comes from PFY_FRONTEND_URL. */
@RestController
public class SeoController {

    private static final List<String> PAGES = List.of("/", "/products", "/faq", "/shipping", "/returns", "/contact", "/terms", "/privacy");

    private final JdbcClient jdbc;
    private final String base;

    public SeoController(JdbcClient jdbc, @Value("${PFY_FRONTEND_URL:http://localhost:4200}") String frontendUrl) {
        this.jdbc = jdbc;
        this.base = frontendUrl.replaceAll("/+$", "");
    }

    @GetMapping(value = "/api/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public String sitemap() {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        PAGES.forEach(p -> xml.append("<url><loc>").append(esc(base + p)).append("</loc></url>\n"));
        jdbc.sql("SELECT p.id, p.updated_at FROM products p JOIN users u ON u.id = p.seller_id "
                        + "WHERE p.deleted = FALSE AND p.is_active = TRUE AND u.is_active = TRUE ORDER BY p.id LIMIT 5000")
                .query((rs, n) -> "<url><loc>" + esc(base + "/products/" + rs.getLong("id")) + "</loc><lastmod>"
                        + rs.getTimestamp("updated_at").toInstant().toString().substring(0, 10) + "</lastmod></url>\n")
                .list().forEach(xml::append);
        return xml.append("</urlset>").toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
