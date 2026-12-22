package ru.practicum.ewm.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCompilationRequest {

    @JsonDeserialize(using = CompilationJson.EventIds.class)
    private Set<@NotNull Long> events;

    @JsonDeserialize(using = CompilationJson.Pinned.class)
    private Boolean pinned;

    @JsonDeserialize(using = CompilationJson.Title.class)
    @Size(min = 1, max = 50)
    @Pattern(regexp = "(?s).*\\P{javaWhitespace}.*", message = "must not be blank")
    private String title;
}
