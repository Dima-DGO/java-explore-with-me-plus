package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.practicum.stats.client.StatsClient;
import ru.practicum.stats.dto.EndpointHitDto;
import ru.practicum.stats.dto.ViewStatsDto;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class StatsService {

    public static final String APP = "ewm-main-service";
    public static final String EVENT_URI_PREFIX = "/events/";

    private final StatsClient statsClient;

    public void saveHit(String app, String uri, String ip) {
        statsClient.hit(new EndpointHitDto(app, uri, ip, LocalDateTime.now()));
    }

    public long getViews(String uri, String app) {
        List<ViewStatsDto> stats = statsClient.getStats(
                LocalDateTime.now().minusYears(1),
                LocalDateTime.now().plusYears(1),
                List.of(uri),
                true);
        return stats.stream()
                .filter(s -> app.equals(s.getApp()) && uri.equals(s.getUri()))
                .mapToLong(s -> s.getHits() == null ? 0L : s.getHits())
                .findFirst()
                .orElse(0L);
    }

    public Map<String, Long> getViewsMap(List<String> uris, String app) {
        Map<String, Long> result = new HashMap<>();
        if (uris == null || uris.isEmpty()) {
            return result;
        }
        List<ViewStatsDto> stats = statsClient.getStats(
                LocalDateTime.now().minusYears(1),
                LocalDateTime.now().plusYears(1),
                uris,
                true);
        for (ViewStatsDto s : stats) {
            if (app.equals(s.getApp())) {
                result.put(s.getUri(), s.getHits() == null ? 0L : s.getHits());
            }
        }
        return result;
    }
}
