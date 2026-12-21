package ru.practicum.stats.client;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;
import ru.practicum.stats.dto.EndpointHitDto;
import ru.practicum.stats.dto.ViewStatsDto;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class StatsClientTest {
    private static final LocalDateTime START = LocalDateTime.of(2025, 1, 1, 10, 20, 30);
    private static final LocalDateTime END = START.plusDays(1);
    private static final String URL = "http://stats-server:9090";
    private static final String STATS = URL + "/stats?start=2025-01-01%2010:20:30&end=2025-01-02%2010:20:30";

    private final RestTemplate restTemplate = new RestTemplate();
    private final MockRestServiceServer server = MockRestServiceServer.createServer(restTemplate);
    private final StatsClient client = new StatsClientImpl(restTemplate, URL);

    @Test
    void registersClientBean() {
        try (var context = new AnnotationConfigApplicationContext(StatsClientConfig.class)) {
            assertEquals(1, context.getBeansOfType(StatsClient.class).size());
        }
    }

    @Test
    void sendsHitAsJson() {
        server.expect(requestTo(URL + "/hit"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"app\":\"ewm\",\"uri\":\"/events\",\"ip\":\"127.0.0.1\"," +
                        "\"timestamp\":\"2025-01-01 10:20:30\"}"))
                .andRespond(withStatus(HttpStatus.CREATED));

        client.hit(new EndpointHitDto("ewm", "/events", "127.0.0.1", START));
        server.verify();
    }

    @Test
    void requestsUniqueStatsForMultipleUris() {
        server.expect(requestTo(STATS + "&uris=/events/1&uris=/events/2&unique=true"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        [{"app":"ewm","uri":"/events/1","hits":7}]
                        """, MediaType.APPLICATION_JSON));

        assertEquals(List.of(new ViewStatsDto("ewm", "/events/1", 7L)),
                client.getStats(START, END, List.of("/events/1", "/events/2"), true));
        server.verify();
    }

    @Test
    void omitsEmptyUriFilter() {
        server.expect(requestTo(STATS + "&unique=false")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertEquals(List.of(), client.getStats(START, END, List.of(), false));
        server.verify();
    }

    @Test
    void propagatesServerErrors() {
        server.expect(requestTo(STATS + "&unique=false")).andRespond(withServerError());

        assertThrows(HttpServerErrorException.class, () -> client.getStats(START, END, null, false));
        server.verify();
    }
}
