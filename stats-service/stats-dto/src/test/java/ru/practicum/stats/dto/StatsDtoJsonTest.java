package ru.practicum.stats.dto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StatsDtoJsonTest {
    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void endpointHitMatchesRequestSchema() throws JsonProcessingException {
        String json = """
                {
                  "app": "ewm-main-service",
                  "uri": "/events/1",
                  "ip": "192.163.0.1",
                  "timestamp": "2022-09-06 11:00:23"
                }
                """;
        EndpointHitDto dto = new EndpointHitDto(
                "ewm-main-service", "/events/1", "192.163.0.1",
                LocalDateTime.of(2022, 9, 6, 11, 0, 23));

        assertEquals(objectMapper.readTree(json), objectMapper.readTree(objectMapper.writeValueAsString(dto)));
        assertEquals(dto, objectMapper.readValue(json, EndpointHitDto.class));
    }

    @Test
    void viewStatsMatchesResponseSchemaWithInt64Hits() throws JsonProcessingException {
        String json = """
                [{"app": "ewm-main-service", "uri": "/events/1", "hits": 9223372036854775807}]
                """;
        ViewStatsDto dto = new ViewStatsDto("ewm-main-service", "/events/1", Long.MAX_VALUE);
        ViewStatsDto[] response = {dto};

        assertEquals(objectMapper.readTree(json), objectMapper.readTree(objectMapper.writeValueAsString(response)));
        assertEquals(dto, objectMapper.readValue(json, ViewStatsDto[].class)[0]);
    }
}
