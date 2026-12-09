package com.pfy.mail;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns a plain-text message into a simple, branded HTML email. Everything is escaped; bare URLs become links. */
public final class MailTemplates {

    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"]+");

    private MailTemplates() {}

    public static String html(String subject, String text) {
        String body = linkify(escape(text)).replace("\n\n", "</p><p style=\"margin:0 0 14px\">").replace("\n", "<br>");
        return "<!doctype html><html><body style=\"margin:0;background:#F8F7F4;font-family:Arial,Helvetica,sans-serif;color:#0F0F0F\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\" style=\"padding:24px 12px\">"
                + "<table role=\"presentation\" width=\"560\" style=\"max-width:560px;background:#fff;border-radius:12px;border:1px solid #E5E5E0\" cellpadding=\"0\" cellspacing=\"0\">"
                + "<tr><td style=\"padding:20px 28px;border-bottom:1px solid #E5E5E0;font-weight:800;font-size:18px\"><span style=\"color:#E84040\">&#9679;</span> PosterForYou</td></tr>"
                + "<tr><td style=\"padding:28px;font-size:15px;line-height:1.6\"><h1 style=\"margin:0 0 16px;font-size:20px\">" + escape(subject) + "</h1>"
                + "<p style=\"margin:0 0 14px\">" + body + "</p></td></tr>"
                + "<tr><td style=\"padding:16px 28px;border-top:1px solid #E5E5E0;font-size:12px;color:#6B7280\">You are receiving this because of activity on your PosterForYou account.</td></tr>"
                + "</table></td></tr></table></body></html>";
    }

    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String linkify(String escaped) {
        Matcher m = URL.matcher(escaped);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String url = m.group();
            m.appendReplacement(out, Matcher.quoteReplacement("<a href=\"" + url + "\" style=\"color:#E84040\">" + url + "</a>"));
        }
        m.appendTail(out);
        return out.toString();
    }
}
