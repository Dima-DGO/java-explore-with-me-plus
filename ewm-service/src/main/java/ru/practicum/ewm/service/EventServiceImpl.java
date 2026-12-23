package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.EventFullDto;
import ru.practicum.ewm.dto.EventShortDto;
import ru.practicum.ewm.dto.NewEventDto;
import ru.practicum.ewm.dto.UpdateEventAdminRequest;
import ru.practicum.ewm.dto.UpdateEventUserRequest;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.EventMapper;
import ru.practicum.ewm.model.Category;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.RequestStatus;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.CategoryRepository;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.ParticipationRequestRepository;
import ru.practicum.ewm.repository.UserRepository;

import java.util.ArrayList;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventServiceImpl implements EventService {

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ParticipationRequestRepository requestRepository;
    private final EventMapper eventMapper;
    private final StatsService statsService;

    @Override
    @Transactional
    public EventFullDto addEvent(Long userId, NewEventDto dto) {
        User user = getUser(userId);
        Category category = getCategory(dto.getCategory());
        if (dto.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
            throw new BadRequestException("Дата события не может быть раньше, чем через два часа от текущего момента");
        }
        Event event = eventMapper.toEntity(dto, category, user);
        Event saved = eventRepository.save(event);
        return eventMapper.toFullDto(saved, 0L, 0L);
    }

    @Override
    public List<EventShortDto> getUserEvents(Long userId, int from, int size) {
        getUser(userId);
        Pageable pageable = toPageable(from, size);
        List<Event> events = eventRepository.findAllByInitiatorId(userId, pageable);
        return events.stream()
                .map(event -> eventMapper.toShortDto(event, getConfirmedRequests(event.getId()), 0L))
                .toList();
    }

    @Override
    public EventFullDto getUserEvent(Long userId, Long eventId) {
        Event event = getEventForUser(userId, eventId);
        return eventMapper.toFullDto(event, getConfirmedRequests(eventId), 0L);
    }

    @Override
    @Transactional
    public EventFullDto updateUserEvent(Long userId, Long eventId, UpdateEventUserRequest dto) {
        Event event = getEventForUser(userId, eventId);
        if (event.getState() == EventState.PUBLISHED) {
            throw new ConflictException("Опубликованное событие изменять нельзя");
        }
        if (dto.getEventDate() != null) {
            if (dto.getEventDate().isBefore(LocalDateTime.now().plusHours(2))) {
                throw new BadRequestException("Дата события не может быть раньше, чем через два часа от текущего момента");
            }
            event.setEventDate(dto.getEventDate());
        }
        if (dto.getAnnotation() != null) {
            event.setAnnotation(dto.getAnnotation());
        }
        if (dto.getDescription() != null) {
            event.setDescription(dto.getDescription());
        }
        if (dto.getTitle() != null) {
            event.setTitle(dto.getTitle());
        }
        if (dto.getCategory() != null) {
            event.setCategory(getCategory(dto.getCategory()));
        }
        if (dto.getLocation() != null) {
            event.setLocation(dto.getLocation());
        }
        if (dto.getPaid() != null) {
            event.setPaid(dto.getPaid());
        }
        if (dto.getParticipantLimit() != null) {
            event.setParticipantLimit(dto.getParticipantLimit());
        }
        if (dto.getRequestModeration() != null) {
            event.setRequestModeration(dto.getRequestModeration());
        }
        if (dto.getStateAction() != null) {
            switch (dto.getStateAction()) {
                case "SEND_TO_REVIEW" -> event.setState(EventState.PENDING);
                case "CANCEL_REVIEW" -> event.setState(EventState.CANCELED);
                default -> throw new BadRequestException("Неизвестное действие: " + dto.getStateAction());
            }
        }
        return eventMapper.toFullDto(event, getConfirmedRequests(eventId), 0L);
    }

    @Override
    public List<EventShortDto> getPublicEvents(String text, List<Long> categories, Boolean paid,
                                               LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                               Boolean onlyAvailable, String sort, int from, int size,
                                               String ip) {
        if (rangeStart != null && rangeEnd != null && rangeEnd.isBefore(rangeStart)) {
            throw new BadRequestException("rangeEnd не может быть раньше rangeStart");
        }
        LocalDateTime start = rangeStart;
        LocalDateTime end = rangeEnd;
        if (start == null && end == null) {
            start = LocalDateTime.now();
        }
        boolean onlyAvail = Boolean.TRUE.equals(onlyAvailable);

        Specification<Event> spec = Specification.where(stateEquals(EventState.PUBLISHED))
                .and(textContains(text))
                .and(categoryIn(categories))
                .and(paidEquals(paid))
                .and(dateBetween(start, end));

        Pageable pageable = toPageable(from, size);
        List<Event> events = eventRepository.findAll(spec, Pageable.unpaged()).getContent();

        Map<Long, Long> confirmed = confirmedMap(events);
        List<Event> visible = onlyAvail
                ? events.stream().filter(e -> isAvailable(e, confirmed.getOrDefault(e.getId(), 0L))).toList()
                : events;
        List<Event> sorted = visible.stream()
                .sorted(Comparator.comparing(Event::getEventDate))
                .skip(pageable.getOffset())
                .limit(pageable.getPageSize())
                .toList();

        Map<Long, Long> views = viewsMap(sorted);
        statsService.saveHit(StatsService.APP, "/events", ip);
        List<EventShortDto> result = sorted.stream()
                .map(e -> eventMapper.toShortDto(e, confirmed.getOrDefault(e.getId(), 0L),
                        views.getOrDefault(eventUri(e), 0L)))
                .toList();
        if ("VIEWS".equals(sort)) {
            return result.stream()
                    .sorted(Comparator.comparing((EventShortDto d) -> d.getViews() == null ? 0L : d.getViews())
                            .reversed())
                    .toList();
        }
        return result;
    }

    @Override
    public EventFullDto getPublicEvent(Long eventId, String ip) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие id=" + eventId + " не найдено"));
        if (event.getState() != EventState.PUBLISHED) {
            throw new NotFoundException("Событие id=" + eventId + " не найдено");
        }
        long views = statsService.getViews(eventUri(event), StatsService.APP);
        statsService.saveHit(StatsService.APP, eventUri(event), ip);
        return eventMapper.toFullDto(event, getConfirmedRequests(eventId), views);
    }

    @Override
    public List<EventFullDto> getAdminEvents(List<Long> users, List<String> states, List<Long> categories,
                                             LocalDateTime rangeStart, LocalDateTime rangeEnd,
                                             int from, int size) {
        if (rangeStart != null && rangeEnd != null && rangeEnd.isBefore(rangeStart)) {
            throw new BadRequestException("rangeEnd не может быть раньше rangeStart");
        }
        Specification<Event> spec = Specification.where(initiatorIn(users))
                .and(stateIn(parseStates(states)))
                .and(categoryIn(categories))
                .and(dateBetween(rangeStart, rangeEnd));
        Pageable pageable = toPageable(from, size);
        List<Event> events = eventRepository.findAll(spec, pageable).getContent();
        Map<Long, Long> confirmed = confirmedMap(events);
        Map<Long, Long> views = viewsMap(events);
        return events.stream()
                .map(e -> eventMapper.toFullDto(e, confirmed.getOrDefault(e.getId(), 0L),
                        views.getOrDefault(e.getId(), 0L)))
                .toList();
    }

    @Override
    @Transactional
    public EventFullDto updateAdminEvent(Long eventId, UpdateEventAdminRequest dto) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие id=" + eventId + " не найдено"));
        if (dto.getEventDate() != null) {
            if (dto.getEventDate().isBefore(LocalDateTime.now().plusHours(1))) {
                throw new BadRequestException("Дата события не может быть раньше, чем через час от текущего момента");
            }
            event.setEventDate(dto.getEventDate());
        }
        if (dto.getAnnotation() != null) {
            event.setAnnotation(dto.getAnnotation());
        }
        if (dto.getDescription() != null) {
            event.setDescription(dto.getDescription());
        }
        if (dto.getTitle() != null) {
            event.setTitle(dto.getTitle());
        }
        if (dto.getCategory() != null) {
            event.setCategory(getCategory(dto.getCategory()));
        }
        if (dto.getLocation() != null) {
            event.setLocation(dto.getLocation());
        }
        if (dto.getPaid() != null) {
            event.setPaid(dto.getPaid());
        }
        if (dto.getParticipantLimit() != null) {
            event.setParticipantLimit(dto.getParticipantLimit());
        }
        if (dto.getRequestModeration() != null) {
            event.setRequestModeration(dto.getRequestModeration());
        }
        if (dto.getStateAction() != null) {
            switch (dto.getStateAction()) {
                case "PUBLISH_EVENT" -> publishEvent(event);
                case "REJECT_EVENT" -> rejectEvent(event);
                default -> throw new BadRequestException("Неизвестное действие: " + dto.getStateAction());
            }
        }
        return eventMapper.toFullDto(event, getConfirmedRequests(eventId),
                statsService.getViews(eventUri(event), StatsService.APP));
    }

    private String eventUri(Event event) {
        return StatsService.EVENT_URI_PREFIX + event.getId();
    }

    private boolean isAvailable(Event event, long confirmed) {
        return event.getParticipantLimit() == 0 || confirmed < event.getParticipantLimit();
    }

    private Specification<Event> stateEquals(EventState state) {
        return (root, query, cb) -> cb.equal(root.get("state"), state);
    }

    private Specification<Event> textContains(String text) {
        return (root, query, cb) -> {
            if (text == null || text.isBlank()) {
                return cb.conjunction();
            }
            String pattern = "%" + text.toLowerCase() + "%";
            return cb.or(cb.like(cb.lower(root.get("annotation")), pattern),
                    cb.like(cb.lower(root.get("description")), pattern));
        };
    }

    private Specification<Event> categoryIn(List<Long> categories) {
        return (root, query, cb) -> {
            if (categories == null || categories.isEmpty()) {
                return cb.conjunction();
            }
            return root.get("category").get("id").in(categories);
        };
    }

    private Specification<Event> paidEquals(Boolean paid) {
        return (root, query, cb) -> paid == null ? cb.conjunction() : cb.equal(root.get("paid"), paid);
    }

    private Specification<Event> dateBetween(LocalDateTime start, LocalDateTime end) {
        return (root, query, cb) -> {
            if (start != null && end != null) {
                return cb.between(root.get("eventDate"), start, end);
            }
            if (start != null) {
                return cb.greaterThanOrEqualTo(root.get("eventDate"), start);
            }
            if (end != null) {
                return cb.lessThanOrEqualTo(root.get("eventDate"), end);
            }
            return cb.conjunction();
        };
    }

    private Map<Long, Long> confirmedMap(List<Event> events) {
        Map<Long, Long> result = new HashMap<>();
        if (events.isEmpty()) {
            return result;
        }
        List<Long> ids = events.stream().map(Event::getId).toList();
        for (Object[] row : requestRepository.countByEventIdsAndStatus(ids, RequestStatus.CONFIRMED)) {
            result.put((Long) row[0], (Long) row[1]);
        }
        return result;
    }

    private Map<Long, Long> viewsMap(List<Event> events) {
        Map<Long, Long> result = new HashMap<>();
        List<String> uris = events.stream().map(this::eventUri).toList();
        Map<String, Long> fromStats = statsService.getViewsMap(uris, StatsService.APP);
        for (Event event : events) {
            result.put(event.getId(), fromStats.getOrDefault(eventUri(event), 0L));
        }
        return result;
    }

    private Specification<Event> initiatorIn(List<Long> users) {
        return (root, query, cb) -> {
            if (users == null || users.isEmpty()) {
                return cb.conjunction();
            }
            return root.get("initiator").get("id").in(users);
        };
    }

    private Specification<Event> stateIn(List<EventState> states) {
        return (root, query, cb) -> {
            if (states == null || states.isEmpty()) {
                return cb.conjunction();
            }
            return root.get("state").in(states);
        };
    }

    private List<EventState> parseStates(List<String> states) {
        if (states == null || states.isEmpty()) {
            return List.of();
        }
        List<EventState> result = new ArrayList<>();
        for (String state : states) {
            try {
                result.add(EventState.valueOf(state));
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Неизвестное состояние события: " + state);
            }
        }
        return result;
    }

    private void publishEvent(Event event) {
        if (event.getState() != EventState.PENDING) {
            throw new ConflictException("Опубликовать можно только событие в состоянии ожидания публикации");
        }
        if (event.getEventDate().isBefore(LocalDateTime.now().plusHours(1))) {
            throw new ConflictException("Дата начала события не может быть раньше чем через час от публикации");
        }
        event.setState(EventState.PUBLISHED);
        event.setPublishedOn(LocalDateTime.now());
    }

    private void rejectEvent(Event event) {
        if (event.getState() == EventState.PUBLISHED) {
            throw new ConflictException("Отклонить можно только неопубликованное событие");
        }
        event.setState(EventState.CANCELED);
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь id=" + userId + " не найден"));
    }

    private Category getCategory(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new NotFoundException("Категория id=" + categoryId + " не найдена"));
    }

    private Event getEventForUser(Long userId, Long eventId) {
        return eventRepository.findByIdAndInitiatorId(eventId, userId)
                .orElseThrow(() -> new NotFoundException("Событие id=" + eventId + " не найдено"));
    }

    private long getConfirmedRequests(Long eventId) {
        return requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
    }

    private Pageable toPageable(int from, int size) {
        if (from < 0 || size <= 0) {
            throw new BadRequestException("Параметры пагинации from и size некорректны");
        }
        return PageRequest.of(from / size, size);
    }
}
