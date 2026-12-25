package ru.practicum.ewm.controller.subscription;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.practicum.ewm.dto.event.EventShortDto;
import ru.practicum.ewm.service.SubscriptionFeedService;

import java.util.List;

@RestController
@RequestMapping("/users/{userId}/subscriptions/events")
@RequiredArgsConstructor
public class SubscriptionFeedController {

    private final SubscriptionFeedService subscriptionFeedService;

    @GetMapping
    public List<EventShortDto> getFeed(@PathVariable Long userId,
                                       @RequestParam(defaultValue = "0") int from,
                                       @RequestParam(defaultValue = "10") int size) {
        return subscriptionFeedService.getFeed(userId, from, size);
    }
}
