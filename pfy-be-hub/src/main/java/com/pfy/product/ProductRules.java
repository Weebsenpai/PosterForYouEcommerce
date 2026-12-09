package com.pfy.product;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.pfy.common.ApiException;

/** Allowed catalogue values (mirror the Angular `PosterCategory` / `PosterSize` types) and input cleaning. */
public final class ProductRules {

    private ProductRules() {}

    public static final List<String> CATEGORIES = List.of("abstract", "nature", "city", "vintage", "minimalist",
            "typography", "movies", "music", "sports", "anime", "photography", "art",
            "aesthetic", "cars", "games");

    public static final Set<String> SIZES = Set.of("A4", "A3", "A2", "A1", "24x36", "18x24", "12x16");

    public static String category(String c) {
        String v = c.trim().toLowerCase(Locale.ROOT);
        if (!CATEGORIES.contains(v)) throw ApiException.badRequest("Unknown category: " + c);
        return v;
    }

    public static List<String> sizes(List<String> in) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : in) {
            if (s == null || !SIZES.contains(s.trim())) throw ApiException.badRequest("Unknown size: " + s);
            out.add(s.trim());
        }
        return new ArrayList<>(out);
    }

    public static List<String> tags(List<String> in) {
        Set<String> out = new LinkedHashSet<>();
        if (in != null) {
            for (String t : in) {
                if (t == null) continue;
                String v = t.trim().toLowerCase(Locale.ROOT);
                if (v.isEmpty()) continue;
                if (v.length() > 30 || v.contains(",")) throw ApiException.badRequest("Invalid tag: " + t);
                out.add(v);
            }
        }
        return new ArrayList<>(out);
    }

    /** Images are external URLs. Only http(s) is accepted so javascript:/data: URLs cannot be stored. */
    public static List<String> images(List<String> in) {
        List<String> out = new ArrayList<>();
        for (String u : in) {
            String v = u == null ? "" : u.trim();
            boolean ok = (v.startsWith("https://") || v.startsWith("http://")) && v.length() <= 2048
                    && v.chars().noneMatch(Character::isWhitespace);
            if (!ok) throw ApiException.badRequest("Images must be http(s) URLs (max 2048 chars)");
            out.add(v);
        }
        return out;
    }
}
