package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.event.EventShortDto;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.EventMapper;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.RequestStatus;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.ParticipationRequestRepository;
import ru.practicum.ewm.repository.SubscriptionRepository;
import ru.practicum.ewm.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubscriptionFeedServiceImpl implements SubscriptionFeedService {

    private static final int STATS_BATCH_SIZE = 100;

    private final UserRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final EventRepository eventRepository;
    private final ParticipationRequestRepository requestRepository;
    private final StatsService statsService;
    private final EventMapper eventMapper;

    @Override
    public List<EventShortDto> getFeed(Long userId, int from, int size) {
        Pageable pageable = OffsetPageRequest.of(from, size);
        if (!userRepository.existsById(userId)) {
            throw new NotFoundException("Пользователь с id=" + userId + " не найден");
        }

        List<Long> targetIds = subscriptionRepository.findTargetIdsBySubscriberId(userId);
        if (targetIds.isEmpty()) {
            return List.of();
        }

        List<Event> events = eventRepository.findSubscriptionFeed(targetIds, EventState.PUBLISHED,
                LocalDateTime.now(), pageable);
        if (events.isEmpty()) {
            return List.of();
        }

        List<Long> eventIds = events.stream().map(Event::getId).toList();
        Map<Long, Long> confirmed = confirmedMap(eventIds);
        Map<String, Long> views = viewsMap(eventIds);
        return events.stream()
                .map(event -> eventMapper.toShortDto(event, confirmed.getOrDefault(event.getId(), 0L),
                        views.getOrDefault(StatsService.EVENT_URI_PREFIX + event.getId(), 0L)))
                .toList();
    }

    private Map<Long, Long> confirmedMap(List<Long> eventIds) {
        Map<Long, Long> confirmed = new HashMap<>();
        for (Object[] row : requestRepository.countByEventIdsAndStatus(eventIds, RequestStatus.CONFIRMED)) {
            confirmed.put((Long) row[0], (Long) row[1]);
        }
        return confirmed;
    }

    private Map<String, Long> viewsMap(List<Long> eventIds) {
        List<String> uris = eventIds.stream().map(id -> StatsService.EVENT_URI_PREFIX + id).toList();
        Map<String, Long> views = new HashMap<>();
        for (int start = 0; start < uris.size(); start += STATS_BATCH_SIZE) {
            int end = Math.min(start + STATS_BATCH_SIZE, uris.size());
            views.putAll(statsService.getViewsMap(uris.subList(start, end), StatsService.APP));
        }
        return views;
    }
}
