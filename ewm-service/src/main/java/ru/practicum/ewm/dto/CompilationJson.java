package ru.practicum.ewm.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

final class CompilationJson {

    private CompilationJson() {
    }

    static final class EventIds extends JsonDeserializer<Set<Long>> {

        @Override
        public Set<Long> deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.isExpectedStartArrayToken()) {
                return context.reportInputMismatch(Set.class, "events must be a JSON array");
            }
            Set<Long> ids = new HashSet<>();
            for (JsonToken token = parser.nextToken(); token != JsonToken.END_ARRAY; token = parser.nextToken()) {
                if (token != JsonToken.VALUE_NUMBER_INT) {
                    return context.reportInputMismatch(Long.class, "event ID must be a JSON integer");
                }
                ids.add(parser.getLongValue());
            }
            return ids;
        }
    }

    static final class Pinned extends JsonDeserializer<Boolean> {

        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.hasToken(JsonToken.VALUE_TRUE) || parser.hasToken(JsonToken.VALUE_FALSE)) {
                return parser.getBooleanValue();
            }
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                String value = parser.getText();
                if ("true".equals(value) || "false".equals(value)) {
                    return Boolean.valueOf(value);
                }
            }
            return context.reportInputMismatch(Boolean.class, "pinned must be true, false, \"true\" or \"false\"");
        }
    }

    static final class Title extends JsonDeserializer<String> {

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "title must be a JSON string");
            }
            return parser.getText();
        }
    }
}
