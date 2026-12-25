package ru.practicum.ewm.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import ru.practicum.ewm.model.Category;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.Subscription;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.CategoryRepository;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.SubscriptionRepository;
import ru.practicum.ewm.repository.UserRepository;
import ru.practicum.ewm.service.StatsService;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "COMPILATION_TEST_DB_URL", matches = "jdbc:postgresql:.*")
class SubscriptionFeedPostgresTest {

    private static final String SCHEMA = "subscription_feed_test_" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UserRepository users;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private SubscriptionRepository subscriptions;
    @Autowired
    private EventRepository events;
    @MockBean
    private StatsService statsService;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("COMPILATION_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("COMPILATION_TEST_DB_USER", "ewm"));
        registry.add("spring.datasource.password",
                () -> System.getenv().getOrDefault("COMPILATION_TEST_DB_PASSWORD", "ewm"));
        registry.add("spring.datasource.hikari.connection-init-sql", () -> "set search_path to " + SCHEMA);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.hbm2ddl.create_namespaces", () -> true);
    }

    @Test
    void returnsOnlyUpcomingPublishedEventsInDateOrder() throws Exception {
        User subscriber = users.save(User.builder().name("Subscriber").email("subscriber@example.org").build());
        User author = users.save(User.builder().name("Author").email("author@example.org").build());
        Category category = categories.save(Category.builder().name("Concerts").build());
        subscriptions.save(Subscription.builder().subscriber(subscriber).target(author).build());

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime createdOn = now.minusDays(3);
        saveEvent(author, category, "Past event", createdOn, now.minusDays(1), EventState.PUBLISHED);
        Event later = saveEvent(author, category, "Later event", createdOn, now.plusDays(2), EventState.PUBLISHED);
        Event earlier = saveEvent(author, category, "Earlier event", createdOn, now.plusDays(1), EventState.PUBLISHED);
        saveEvent(author, category, "Pending event", createdOn, now.plusDays(3), EventState.PENDING);
        when(statsService.getViewsMap(anyList(), eq(StatsService.APP))).thenReturn(Map.of());

        mvc.perform(get("/users/{userId}/subscriptions/events", subscriber.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(earlier.getId().intValue(), later.getId().intValue())));
    }

    private Event saveEvent(User author, Category category, String title, LocalDateTime createdOn,
                            LocalDateTime eventDate, EventState state) {
        return events.save(Event.builder()
                .initiator(author)
                .category(category)
                .title(title)
                .annotation("Event annotation")
                .description("Event description")
                .createdOn(createdOn)
                .eventDate(eventDate)
                .state(state)
                .build());
    }
}
