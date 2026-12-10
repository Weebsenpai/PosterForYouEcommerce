package com.pfy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.pfy.mail.BrevoMailer;

class BrevoMailerTest {

    @SuppressWarnings("unchecked")
    private static Map<String, String> parse(String from) throws Exception {
        Method m = BrevoMailer.class.getDeclaredMethod("parseSender", String.class);
        m.setAccessible(true);
        return (Map<String, String>) m.invoke(null, from);
    }

    @Test
    void parsesNameAndAddress() throws Exception {
        assertEquals(Map.of("name", "PosterForYou", "email", "shop@example.com"), parse("PosterForYou <shop@example.com>"));
        assertEquals(Map.of("name", "Poster For You", "email", "shop@example.com"), parse("\"Poster For You\" <shop@example.com>"));
    }

    @Test
    void parsesBareAddress() throws Exception {
        assertEquals(Map.of("email", "shop@example.com"), parse("shop@example.com"));
        assertEquals(Map.of("email", "shop@example.com"), parse("<shop@example.com>"));
    }
}
