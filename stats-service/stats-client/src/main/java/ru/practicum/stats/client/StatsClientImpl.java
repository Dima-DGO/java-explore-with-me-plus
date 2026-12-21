package ru.practicum.stats.client;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import ru.practicum.stats.dto.EndpointHitDto;
import ru.practicum.stats.dto.ViewStatsDto;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RequiredArgsConstructor
class StatsClientImpl implements StatsClient {

    private static final Logger log = LoggerFactory.getLogger(StatsClientImpl.class);
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final RestTemplate restTemplate;
    private final String serverUrl;

    @Override
    public void hit(EndpointHitDto hit) {
        try {
            restTemplate.postForObject(serverUrl + "/hit", hit, Void.class);
        } catch (RestClientException e) {
            log.warn("Не удалось отправить хит в сервис статистики: {}", e.getMessage());
        }
    }

    @Override
    public List<ViewStatsDto> getStats(LocalDateTime start, LocalDateTime end,
                                       List<String> uris, boolean unique) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(serverUrl)
                .path("/stats")
                .queryParam("start", start.format(FORMATTER))
                .queryParam("end", end.format(FORMATTER));

        if (uris != null && !uris.isEmpty()) {
            builder.queryParam("uris", uris);
        }

        builder.queryParam("unique", unique);

        URI uri = builder.build().encode().toUri();
        ViewStatsDto[] stats = restTemplate.getForObject(uri, ViewStatsDto[].class);

        return stats == null ? List.of() : List.of(stats);
    }
}
