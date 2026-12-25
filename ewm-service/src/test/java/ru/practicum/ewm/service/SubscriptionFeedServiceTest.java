package ru.practicum.ewm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import ru.practicum.ewm.dto.event.EventShortDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.EventMapper;
import ru.practicum.ewm.model.Category;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.RequestStatus;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.ParticipationRequestRepository;
import ru.practicum.ewm.repository.SubscriptionRepository;
import ru.practicum.ewm.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionFeedServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private SubscriptionRepository subscriptions;
    @Mock
    private EventRepository events;
    @Mock
    private ParticipationRequestRepository requests;
    @Mock
    private StatsService statsService;

    private SubscriptionFeedService service;

    @BeforeEach
    void setUp() {
        service = new SubscriptionFeedServiceImpl(users, subscriptions, events, requests, statsService, new EventMapper());
    }

    @Test
    void rejectsInvalidPagination() {
        assertThrows(BadRequestException.class, () -> service.getFeed(1L, -1, 10));
        assertThrows(BadRequestException.class, () -> service.getFeed(1L, 0, 0));
        assertThrows(BadRequestException.class, () -> service.getFeed(1L, 0, -1));
    }

    @Test
    void rejectsMissingUser() {
        assertThrows(NotFoundException.class, () -> service.getFeed(1L, 0, 10));
        verifyNoInteractions(subscriptions, events, requests, statsService);
    }

    @Test
    void returnsEmptyFeedWithoutSubscriptions() {
        when(users.existsById(1L)).thenReturn(true);
        when(subscriptions.findTargetIdsBySubscriberId(1L)).thenReturn(List.of());

        assertEquals(List.of(), service.getFeed(1L, 0, 10));
        verifyNoInteractions(events, requests, statsService);
    }

    @Test
    void returnsEmptyFeedWithoutUpcomingEvents() {
        when(users.existsById(1L)).thenReturn(true);
        when(subscriptions.findTargetIdsBySubscriberId(1L)).thenReturn(List.of(2L));
        when(events.findSubscriptionFeed(eq(List.of(2L)), eq(EventState.PUBLISHED),
                any(LocalDateTime.class), any(Pageable.class))).thenReturn(List.of());

        assertEquals(List.of(), service.getFeed(1L, 0, 10));
        verifyNoInteractions(requests, statsService);
    }

    @Test
    void preservesPageOrderAndMapsRequestsAndViews() {
        User author = new User(2L, "Анна", "anna@example.ru");
        Category category = new Category(1L, "Кино");
        Event first = Event.builder().id(8L).initiator(author).category(category).build();
        Event second = Event.builder().id(5L).initiator(author).category(category).build();
        when(users.existsById(1L)).thenReturn(true);
        when(subscriptions.findTargetIdsBySubscriberId(1L)).thenReturn(List.of(2L));
        when(events.findSubscriptionFeed(eq(List.of(2L)), eq(EventState.PUBLISHED),
                any(LocalDateTime.class), any(Pageable.class))).thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(3);
                    assertEquals(3, pageable.getOffset());
                    assertEquals(2, pageable.getPageSize());
                    return List.of(first, second);
                });
        when(requests.countByEventIdsAndStatus(List.of(8L, 5L), RequestStatus.CONFIRMED))
                .thenReturn(List.<Object[]>of(new Object[]{8L, 3L}));
        when(statsService.getViewsMap(List.of("/events/8", "/events/5"), StatsService.APP))
                .thenReturn(Map.of("/events/5", 7L));

        List<EventShortDto> feed = service.getFeed(1L, 3, 2);

        assertEquals(List.of(8L, 5L), feed.stream().map(EventShortDto::getId).toList());
        assertEquals(3L, feed.getFirst().getConfirmedRequests());
        assertEquals(0L, feed.getFirst().getViews());
        assertEquals(0L, feed.getLast().getConfirmedRequests());
        assertEquals(7L, feed.getLast().getViews());
    }
}
