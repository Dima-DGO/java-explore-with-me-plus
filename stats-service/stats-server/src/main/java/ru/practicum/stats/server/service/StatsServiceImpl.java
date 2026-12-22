package ru.practicum.stats.server.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.stats.dto.EndpointHitDto;
import ru.practicum.stats.dto.ViewStatsDto;
import ru.practicum.stats.server.mapper.EndpointHitMapper;
import ru.practicum.stats.server.repository.EndpointHitRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StatsServiceImpl implements StatsService {

    private final EndpointHitRepository endpointHitRepository;
    private final EndpointHitMapper endpointHitMapper;

    @Override
    @Transactional
    public void saveHit(EndpointHitDto dto) {
        endpointHitRepository.save(endpointHitMapper.toEntity(dto));
    }

    @Override
    public List<ViewStatsDto> getStats(LocalDateTime start, LocalDateTime end, List<String> uris, boolean unique) {
        boolean hasUris = uris != null && !uris.isEmpty();
        if (hasUris) {
            return unique
                    ? endpointHitRepository.findUniqueStatsByUris(start, end, uris)
                    : endpointHitRepository.findStatsByUris(start, end, uris);
        }
        return unique
                ? endpointHitRepository.findUniqueStats(start, end)
                : endpointHitRepository.findStats(start, end);
    }
}
