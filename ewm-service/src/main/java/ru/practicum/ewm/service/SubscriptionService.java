package ru.practicum.ewm.service;

import ru.practicum.ewm.dto.user.UserShortDto;

import java.util.List;

public interface SubscriptionService {

    void subscribe(Long userId, Long targetUserId);

    void unsubscribe(Long userId, Long targetUserId);

    List<UserShortDto> getSubscriptions(Long userId, int from, int size);
}
