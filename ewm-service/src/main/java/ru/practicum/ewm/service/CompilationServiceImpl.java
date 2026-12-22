package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.CompilationDto;
import ru.practicum.ewm.dto.EventShortDto;
import ru.practicum.ewm.dto.NewCompilationDto;
import ru.practicum.ewm.dto.UpdateCompilationRequest;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.CompilationMapper;
import ru.practicum.ewm.mapper.EventMapper;
import ru.practicum.ewm.model.Compilation;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.RequestStatus;
import ru.practicum.ewm.repository.CompilationRepository;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.ParticipationRequestRepository;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompilationServiceImpl implements CompilationService {

    private static final String STATS_APP = "ewm-main-service";
    private static final String EVENT_URI_PREFIX = "/events/";
    private static final int STATS_BATCH_SIZE = 100;

    private final CompilationRepository compilationRepository;
    private final EventRepository eventRepository;
    private final ParticipationRequestRepository requestRepository;
    private final StatsService statsService;
    private final CompilationMapper compilationMapper;
    private final EventMapper eventMapper;

    @Override
    @Transactional
    public CompilationDto createCompilation(NewCompilationDto dto) {
        Compilation compilation = compilationMapper.toEntity(dto, loadEvents(dto.getEvents()));
        try {
            compilation = compilationRepository.saveAndFlush(compilation);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Нарушение целостности данных при создании подборки");
        }
        if (compilation.getEvents().isEmpty()) {
            return compilationMapper.toDto(compilation, Map.of());
        }
        return getCompilation(compilation.getId());
    }

    @Override
    @Transactional
    public CompilationDto updateCompilation(Long compId, UpdateCompilationRequest dto) {
        Compilation compilation = findForUpdate(compId);
        if (dto.getEvents() != null) {
            compilation.setEvents(loadEvents(dto.getEvents()));
        }
        if (dto.getPinned() != null) {
            compilation.setPinned(dto.getPinned());
        }
        if (dto.getTitle() != null) {
            compilation.setTitle(dto.getTitle());
        }
        try {
            compilationRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Нарушение целостности данных при обновлении подборки");
        }
        if (dto.getEvents() != null && dto.getEvents().isEmpty()) {
            return compilationMapper.toDto(compilation, Map.of());
        }
        return getCompilation(compId);
    }

    @Override
    @Transactional
    public void deleteCompilation(Long compId) {
        Compilation compilation = findForUpdate(compId);
        try {
            compilationRepository.delete(compilation);
            compilationRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Нарушение целостности данных при удалении подборки");
        }
    }

    @Override
    public List<CompilationDto> getCompilations(Boolean pinned, int from, int size) {
        if (from < 0 || size <= 0) {
            throw new BadRequestException("Параметр from должен быть неотрицательным, а size — положительным");
        }
        List<Long> ids = compilationRepository.findPageIds(pinned, from, size);
        if (ids.isEmpty()) {
            return List.of();
        }
        List<Compilation> compilations = compilationRepository.findAllWithEventsByIds(ids);
        Map<Long, EventShortDto> eventsById = mapEvents(compilations);
        return compilations.stream()
                .map(compilation -> compilationMapper.toDto(compilation, eventsById))
                .toList();
    }

    @Override
    public CompilationDto getCompilation(Long compId) {
        List<Compilation> compilations = compilationRepository.findAllWithEventsByIds(List.of(compId));
        if (compilations.isEmpty()) {
            throw new NotFoundException("Подборка с id=" + compId + " не найдена");
        }
        return compilationMapper.toDto(compilations.getFirst(), mapEvents(compilations));
    }

    private Compilation findForUpdate(Long compId) {
        return compilationRepository.findByIdForUpdate(compId)
                .orElseThrow(() -> new NotFoundException("Подборка с id=" + compId + " не найдена"));
    }

    private Set<Event> loadEvents(Set<Long> eventIds) {
        if (eventIds == null || eventIds.isEmpty()) {
            return new HashSet<>();
        }
        List<Event> events = eventRepository.findAllById(eventIds);
        if (events.size() != eventIds.size()) {
            Set<Long> missingIds = new TreeSet<>(eventIds);
            events.forEach(event -> missingIds.remove(event.getId()));
            throw new NotFoundException("События с id=" + missingIds + " не найдены");
        }
        return new HashSet<>(events);
    }

    private Map<Long, EventShortDto> mapEvents(List<Compilation> compilations) {
        Map<Long, Event> events = new LinkedHashMap<>();
        for (Compilation compilation : compilations) {
            for (Event event : compilation.getEvents()) {
                events.putIfAbsent(event.getId(), event);
            }
        }
        if (events.isEmpty()) {
            return Map.of();
        }

        Map<Long, Long> confirmedRequests = new HashMap<>();
        for (Object[] row : requestRepository.countByEventIdsAndStatus(events.keySet(), RequestStatus.CONFIRMED)) {
            confirmedRequests.put((Long) row[0], (Long) row[1]);
        }
        List<String> uris = events.keySet().stream()
                .map(id -> EVENT_URI_PREFIX + id)
                .toList();
        Map<String, Long> views = new HashMap<>();
        for (int start = 0; start < uris.size(); start += STATS_BATCH_SIZE) {
            int end = Math.min(start + STATS_BATCH_SIZE, uris.size());
            views.putAll(statsService.getViewsMap(uris.subList(start, end), STATS_APP));
        }

        Map<Long, EventShortDto> result = new HashMap<>();
        events.forEach((id, event) -> result.put(id, eventMapper.toShortDto(event,
                confirmedRequests.getOrDefault(id, 0L), views.getOrDefault(EVENT_URI_PREFIX + id, 0L))));
        return result;
    }
}
