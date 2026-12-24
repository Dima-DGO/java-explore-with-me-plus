package ru.practicum.ewm.service;

import ru.practicum.ewm.dto.event.EventShortDto;

import java.util.List;

public interface SubscriptionFeedService {
    List<EventShortDto> getFeed(Long userId, int from, int size);
}
