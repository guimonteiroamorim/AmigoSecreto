package br.unitins.amigosecreto.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Problem(
    String type,
    String title,
    int status,
    String detail,
    String instance,
    OffsetDateTime timestamp,
    Map<String, String> errors
) {
    public static Problem of(String type, String title, int status, String detail, String instance) {
        return new Problem(type, title, status, detail, instance, OffsetDateTime.now(ZoneOffset.UTC), null);
    }

    public static Problem of(
        String type,
        String title,
        int status,
        String detail,
        String instance,
        Map<String, String> errors
    ) {
        return new Problem(
            type,
            title,
            status,
            detail,
            instance,
            OffsetDateTime.now(ZoneOffset.UTC),
            (errors == null || errors.isEmpty()) ? null : errors
        );
    }
}
