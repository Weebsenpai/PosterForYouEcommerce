package com.pfy.common;

import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorBody(Instant timestamp, int status, String error, String message, Map<String, String> errors) {

    public static ErrorBody of(int status, String error, String message) {
        return new ErrorBody(Instant.now(), status, error, message, null);
    }
}
