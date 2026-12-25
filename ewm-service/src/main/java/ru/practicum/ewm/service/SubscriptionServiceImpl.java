package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.user.UserShortDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.model.Subscription;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.SubscriptionRepository;
import ru.practicum.ewm.repository.UserRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubscriptionServiceImpl implements SubscriptionService {

    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public void subscribe(Long userId, Long targetUserId) {
        if (userId.equals(targetUserId)) {
            throw new BadRequestException("Нельзя подписаться на самого себя");
        }
        User subscriber = getUser(userId);
        User target = getUser(targetUserId);
        if (subscriptionRepository.existsBySubscriberIdAndTargetId(userId, targetUserId)) {
            throw new ConflictException("Подписка уже существует");
        }
        Subscription subscription = Subscription.builder()
                .subscriber(subscriber)
                .target(target)
                .build();
        try {
            subscriptionRepository.saveAndFlush(subscription);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Подписка уже существует");
        }
    }

    @Override
    @Transactional
    public void unsubscribe(Long userId, Long targetUserId) {
        getUser(userId);
        getUser(targetUserId);
        long deleted = subscriptionRepository.deleteBySubscriberIdAndTargetId(userId, targetUserId);
        if (deleted == 0) {
            throw new NotFoundException("Подписка не найдена");
        }
    }

    @Override
    public List<UserShortDto> getSubscriptions(Long userId, int from, int size) {
        getUser(userId);
        Pageable pageable = OffsetPageRequest.of(from, size);
        return subscriptionRepository.findAllBySubscriberId(userId, pageable).stream()
                .map(Subscription::getTarget)
                .map(this::toShortDto)
                .toList();
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь id=" + userId + " не найден"));
    }

    private UserShortDto toShortDto(User user) {
        return UserShortDto.builder()
                .id(user.getId())
                .name(user.getName())
                .build();
    }
}
