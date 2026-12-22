package ru.practicum.ewm.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.practicum.ewm.dto.NewCompilationDto;
import ru.practicum.ewm.dto.UpdateCompilationRequest;
import ru.practicum.ewm.service.CompilationService;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CompilationValidationTest {

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        CompilationService service = (CompilationService) Proxy.newProxyInstance(
                CompilationService.class.getClassLoader(), new Class<?>[]{CompilationService.class},
                (proxy, method, args) -> {
                    throw new AssertionError("Invalid request reached " + method.getName());
                });
        mvc = MockMvcBuilders.standaloneSetup(new CompilationAdminController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createRequiresTitle() throws Exception {
        mvc.perform(post("/admin/compilations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":\"true\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]", startsWith("title:")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "123456789012345678901234567890123456789012345678901"})
    void rejectsInvalidTitleOnCreateAndUpdate(String title) throws Exception {
        String body = "{\"title\":\"%s\",\"pinned\":\"false\"}".formatted(title);

        mvc.perform(post("/admin/compilations").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]", startsWith("title:")));
        mvc.perform(patch("/admin/compilations/1").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]", startsWith("title:")));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void acceptsBooleanAndStringPinned(boolean pinned) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        for (String value : List.of(Boolean.toString(pinned), "\"%s\"".formatted(pinned))) {
            String body = "{\"title\":\"A\",\"pinned\":%s}".formatted(value);
            assertThat(mapper.readValue(body, NewCompilationDto.class).isPinned()).isEqualTo(pinned);
            assertThat(mapper.readValue(body, UpdateCompilationRequest.class).getPinned()).isEqualTo(pinned);
        }
    }

    @Test
    void rejectsNullEventId() throws Exception {
        mvc.perform(post("/admin/compilations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"A\",\"events\":[null]}"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"events\":[1.9]", "\"events\":[1.0]", "\"events\":[\"1\"]",
            "\"events\":[true]", "\"events\":[{}]", "\"events\":1", "\"events\":\"\"",
            "\"events\":[9223372036854775808]",
            "\"pinned\":0", "\"pinned\":1", "\"pinned\":\"1\"", "\"pinned\":\"TRUE\"",
            "\"pinned\":\"yes\"", "\"pinned\":\"\"", "\"pinned\":[]", "\"pinned\":{}",
            "\"title\":123", "\"title\":true", "\"title\":{}"
    })
    void rejectsIncompatibleJsonTypesOnCreateAndUpdate(String field) throws Exception {
        String createBody = field.startsWith("\"title\":")
                ? "{%s}".formatted(field)
                : "{\"title\":\"A\",%s}".formatted(field);
        mvc.perform(post("/admin/compilations").contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/admin/compilations/1").contentType(MediaType.APPLICATION_JSON)
                        .content("{%s}".formatted(field)))
                .andExpect(status().isBadRequest());
    }
}
