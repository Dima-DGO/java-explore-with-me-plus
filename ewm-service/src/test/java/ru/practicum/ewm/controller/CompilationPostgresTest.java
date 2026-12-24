package ru.practicum.ewm.controller;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import ru.practicum.ewm.model.Category;
import ru.practicum.ewm.model.Compilation;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.ParticipationRequest;
import ru.practicum.ewm.model.RequestStatus;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.CategoryRepository;
import ru.practicum.ewm.repository.CompilationRepository;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.ParticipationRequestRepository;
import ru.practicum.ewm.repository.UserRepository;
import ru.practicum.ewm.service.StatsService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "COMPILATION_TEST_DB_URL", matches = "jdbc:postgresql:.*")
class CompilationPostgresTest {

    private static final String SCHEMA = "compilation_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final String BASE_PATH = "/compilations";
    private static final String ADMIN_PATH = "/admin/compilations";
    private static final String STATS_APP = "ewm-main-service";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @Autowired
    private CompilationRepository compilations;
    @Autowired
    private EventRepository events;
    @Autowired
    private UserRepository users;
    @Autowired
    private CategoryRepository categories;
    @Autowired
    private ParticipationRequestRepository requests;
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
        registry.add("spring.jpa.properties.hibernate.generate_statistics", () -> true);
        registry.add("spring.jpa.properties.hibernate.session.events.log", () -> false);
    }

    @BeforeEach
    void clearDatabase() {
        jdbc.execute("truncate subscriptions, compilation_events, requests, compilations, events, categories, users");
    }

    @Test
    void createsEmptyCompilationWithDefaultPinned() throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"A\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.title").value("A"))
                .andExpect(jsonPath("$.pinned").value(false))
                .andExpect(jsonPath("$.events").isEmpty());
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        verifyNoInteractions(statsService);
    }

    @Test
    void createsCompilationWithEventsAndRejectsMissingEvent() throws Exception {
        Event event = event("Concert");
        String body = "{\"title\":\"Concerts\",\"pinned\":true,\"events\":[%d,%d]}"
                .formatted(event.getId(), event.getId());
        mvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pinned").value(true))
                .andExpect(jsonPath("$.events[*].id", contains(event.getId().intValue())));

        mvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Invalid\",\"events\":[%d,-1]}".formatted(event.getId())))
                .andExpect(status().isNotFound());
        assertThat(compilations.count()).isEqualTo(1);
    }

    @Test
    void updatesPinnedAndTitleIndependentlyFromEvents() throws Exception {
        Event event = event("Concert");
        Long id = compilation("Original", true, event).getId();

        update(id, "{\"title\":null,\"pinned\":null,\"events\":null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinned").value(true))
                .andExpect(jsonPath("$.title").value("Original"))
                .andExpect(jsonPath("$.events[*].id", contains(event.getId().intValue())));

        update(id, "{\"pinned\":false,\"events\":null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinned").value(false))
                .andExpect(jsonPath("$.title").value("Original"))
                .andExpect(jsonPath("$.events[*].id", contains(event.getId().intValue())));

        update(id, "{\"title\":\"Updated\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinned").value(false))
                .andExpect(jsonPath("$.title").value("Updated"))
                .andExpect(jsonPath("$.events[*].id", contains(event.getId().intValue())));
    }

    @Test
    void replacesAndClearsEventsAndPreservesDataOnInvalidUpdate() throws Exception {
        Event original = event("Original");
        Event replacement = event("Replacement");
        Long id = compilation("Selection", false, original).getId();

        update(id, "{\"events\":[-1],\"title\":\"Invalid\"}").andExpect(status().isNotFound());
        mvc.perform(get(BASE_PATH + "/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Selection"))
                .andExpect(jsonPath("$.events[*].id", contains(original.getId().intValue())));

        update(id, "{\"events\":[%d]}".formatted(replacement.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events[*].id", contains(replacement.getId().intValue())));

        update(id, "{\"events\":[]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events").isEmpty());
        assertThat(events.count()).isEqualTo(2);
    }

    @Test
    void returnsNotFoundForMissingCompilation() throws Exception {
        mvc.perform(get(BASE_PATH + "/{id}", -1)).andExpect(status().isNotFound());
        update(-1L, "{}").andExpect(status().isNotFound());
        mvc.perform(delete(ADMIN_PATH + "/{id}", -1)).andExpect(status().isNotFound());
    }

    @Test
    void filtersAndPaginatesByExactOffsetInIdOrder() throws Exception {
        for (int i = 0; i < 12; i++) {
            compilation("Selection " + i, i % 2 == 0);
        }

        mvc.perform(get(BASE_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(10));

        mvc.perform(get(BASE_PATH).param("from", "3").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Selection 3", "Selection 4")));

        mvc.perform(get(BASE_PATH).param("pinned", "true").param("from", "3").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Selection 6", "Selection 8")));

        mvc.perform(get(BASE_PATH).param("pinned", "false").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", contains("Selection 1", "Selection 3")));

        mvc.perform(get(BASE_PATH).param("from", "12"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        mvc.perform(get(BASE_PATH).param("from", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE_PATH).param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get(BASE_PATH).param("pinned", "invalid")).andExpect(status().isBadRequest());
        verifyNoInteractions(statsService);
    }

    @Test
    void deletesOnlyCompilationAndJoinRows() throws Exception {
        Event event = event("Concert");
        Long id = compilation("Selection", false, event).getId();
        Long remainingId = compilation("Other selection", false, event).getId();

        mvc.perform(delete(ADMIN_PATH + "/{id}", id))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        assertThat(compilations.existsById(id)).isFalse();
        assertThat(events.existsById(event.getId())).isTrue();
        assertThat(jdbc.queryForList("select compilation_id from compilation_events", Long.class))
                .containsExactly(remainingId);
    }

    @Test
    void loadsEventsAndMetricsInBatches() throws Exception {
        Event first = event("Concert");
        Event second = event("Exhibition");
        compilation("First", false, first, second);
        compilation("Second", false, first);
        request(first, RequestStatus.CONFIRMED, "confirmed");
        request(first, RequestStatus.PENDING, "pending");

        String firstUri = "/events/" + first.getId();
        String secondUri = "/events/" + second.getId();
        when(statsService.getViewsMap(argThat(uris -> uris.size() == 2 && uris.containsAll(List.of(firstUri, secondUri))),
                eq(STATS_APP))).thenReturn(Map.of(firstUri, 42L));

        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        mvc.perform(get(BASE_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].events[*].confirmedRequests", containsInAnyOrder(1, 0)))
                .andExpect(jsonPath("$[0].events[*].views", containsInAnyOrder(42, 0)))
                .andExpect(jsonPath("$[0].events[*].category.name",
                        containsInAnyOrder("Concert category", "Exhibition category")))
                .andExpect(jsonPath("$[0].events[*].initiator.name", containsInAnyOrder("Concert", "Exhibition")))
                .andExpect(jsonPath("$[1].events[0].confirmedRequests").value(1))
                .andExpect(jsonPath("$[1].events[0].views").value(42));

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);
        verify(statsService).getViewsMap(argThat(uris -> uris.size() == 2
                && uris.containsAll(List.of(firstUri, secondUri))), eq(STATS_APP));
        verifyNoMoreInteractions(statsService);
    }

    @Test
    void mergesStatsBatchesWithoutRequestingSharedEventsTwice() throws Exception {
        Event shared = event("Shared event");
        LocalDateTime now = LocalDateTime.now();
        List<Event> remaining = IntStream.range(0, 104)
                .mapToObj(i -> Event.builder()
                        .title("Event " + i)
                        .annotation("Annotation")
                        .description("Description")
                        .initiator(shared.getInitiator())
                        .category(shared.getCategory())
                        .createdOn(now)
                        .eventDate(now.plusDays(1))
                        .state(EventState.PENDING)
                        .build())
                .toList();
        List<Event> selection = new ArrayList<>(events.saveAll(remaining));
        selection.add(shared);
        compilation("First", false, selection.toArray(Event[]::new));
        compilation("Second", false, shared);

        List<List<String>> batches = new ArrayList<>();
        when(statsService.getViewsMap(anyList(), eq(STATS_APP))).thenAnswer(invocation -> {
            List<String> uris = invocation.getArgument(0);
            batches.add(List.copyOf(uris));
            return Map.of(uris.getFirst(), (long) uris.size());
        });

        mvc.perform(get(BASE_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].events.length()").value(105))
                .andExpect(jsonPath("$[0].events[*].views", hasItems(100, 5)));

        assertThat(batches).extracting(List::size).containsExactly(100, 5);
        List<String> expectedUris = selection.stream().map(event -> "/events/" + event.getId()).toList();
        assertThat(batches.stream().flatMap(List::stream))
                .containsExactlyInAnyOrderElementsOf(expectedUris);
    }

    @Test
    void returnsConflictForDatabaseIntegrityViolation() throws Exception {
        jdbc.execute("alter table compilations add constraint test_title_check check (title <> 'Blocked')");
        try {
            mvc.perform(post(ADMIN_PATH).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Blocked\"}"))
                    .andExpect(status().isConflict());
            Long id = compilation("Allowed", true).getId();
            update(id, "{\"title\":\"Blocked\",\"pinned\":false}").andExpect(status().isConflict());
            mvc.perform(get(BASE_PATH + "/{id}", id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.pinned").value(true))
                    .andExpect(jsonPath("$.title").value("Allowed"));
        } finally {
            jdbc.execute("alter table compilations drop constraint test_title_check");
        }
    }

    private ResultActions update(Long id, String body) throws Exception {
        return mvc.perform(patch(ADMIN_PATH + "/{id}", id).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Compilation compilation(String title, boolean pinned, Event... selection) {
        return compilations.save(Compilation.builder().title(title).pinned(pinned).events(Set.of(selection)).build());
    }

    private Event event(String name) {
        return events.save(Event.builder()
                .title(name)
                .annotation("Annotation")
                .description("Description")
                .initiator(users.save(User.builder().name(name).email(name + "@example.org").build()))
                .category(categories.save(Category.builder().name(name + " category").build()))
                .createdOn(LocalDateTime.now())
                .eventDate(LocalDateTime.now().plusDays(1))
                .state(EventState.PENDING)
                .build());
    }

    private void request(Event event, RequestStatus status, String name) {
        User requester = users.save(User.builder().name(name).email(name + "@example.org").build());
        requests.save(ParticipationRequest.builder()
                .event(event)
                .requester(requester)
                .status(status)
                .created(LocalDateTime.now())
                .build());
    }
}
