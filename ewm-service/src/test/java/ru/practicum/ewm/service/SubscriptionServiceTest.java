package ru.practicum.ewm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import ru.practicum.ewm.dto.user.UserShortDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.model.Subscription;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.SubscriptionRepository;
import ru.practicum.ewm.repository.UserRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

    @Mock
    private SubscriptionRepository subscriptions;
    @Mock
    private UserRepository users;

    private SubscriptionService service;
    private final User subscriber = new User(1L, "Иван", "ivan@example.ru");
    private final User target = new User(2L, "Пётр", "petr@example.ru");

    @BeforeEach
    void setUp() {
        service = new SubscriptionServiceImpl(subscriptions, users);
    }

    @Test
    void rejectsSelfSubscription() {
        assertThrows(BadRequestException.class, () -> service.subscribe(1L, 1L));
    }

    @Test
    void createsSubscription() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(subscriptions.existsBySubscriberIdAndTargetId(1L, 2L)).thenReturn(false);

        service.subscribe(1L, 2L);

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptions).saveAndFlush(captor.capture());
        assertSame(subscriber, captor.getValue().getSubscriber());
        assertSame(target, captor.getValue().getTarget());
    }

    @Test
    void rejectsDuplicateSubscription() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(subscriptions.existsBySubscriberIdAndTargetId(1L, 2L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.subscribe(1L, 2L));
        verify(subscriptions, never()).saveAndFlush(any());
    }

    @Test
    void handlesDuplicateCreatedConcurrently() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(subscriptions.existsBySubscriberIdAndTargetId(1L, 2L)).thenReturn(false);
        when(subscriptions.saveAndFlush(any(Subscription.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThrows(ConflictException.class, () -> service.subscribe(1L, 2L));
    }

    @Test
    void rejectsSubscriptionToMissingUser() {
        when(users.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.subscribe(1L, 2L));
        verify(subscriptions, never()).saveAndFlush(any());
    }

    @Test
    void rejectsSubscriptionToMissingTarget() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(users.findById(2L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.subscribe(1L, 2L));
        verify(subscriptions, never()).saveAndFlush(any());
    }

    @Test
    void unsubscribes() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(subscriptions.deleteBySubscriberIdAndTargetId(1L, 2L)).thenReturn(1L);

        service.unsubscribe(1L, 2L);

        verify(subscriptions).deleteBySubscriberIdAndTargetId(1L, 2L);
    }

    @Test
    void rejectsMissingSubscriptionOnUnsubscribe() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(subscriptions.deleteBySubscriberIdAndTargetId(1L, 2L)).thenReturn(0L);

        assertThrows(NotFoundException.class, () -> service.unsubscribe(1L, 2L));
    }

    @Test
    void returnsSubscriptionsWithOffset() {
        Subscription subscription = Subscription.builder()
                .subscriber(subscriber)
                .target(target)
                .build();
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));
        when(subscriptions.findAllBySubscriberId(eq(1L), any(Pageable.class))).thenAnswer(invocation -> {
            Pageable pageable = invocation.getArgument(1);
            assertEquals(7, pageable.getOffset());
            assertEquals(5, pageable.getPageSize());
            return new PageImpl<>(List.of(subscription));
        });

        List<UserShortDto> result = service.getSubscriptions(1L, 7, 5);

        assertEquals(List.of(new UserShortDto(2L, "Пётр")), result);
    }

    @Test
    void rejectsInvalidPagination() {
        when(users.findById(1L)).thenReturn(Optional.of(subscriber));

        assertThrows(BadRequestException.class, () -> service.getSubscriptions(1L, -1, 10));
        assertThrows(BadRequestException.class, () -> service.getSubscriptions(1L, 0, 0));
    }

    @Test
    void returnsNotFoundForMissingUserSubscriptions() {
        when(users.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.getSubscriptions(1L, 0, 10));
    }
}
