package ru.practicum.ewm.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
public class NewCompilationDto {

    @JsonDeserialize(using = CompilationJson.EventIds.class)
    private Set<@NotNull Long> events;

    @JsonDeserialize(using = CompilationJson.Pinned.class)
    @JsonSetter(nulls = Nulls.SKIP)
    private boolean pinned;

    @JsonDeserialize(using = CompilationJson.Title.class)
    @NotBlank
    @Size(min = 1, max = 50)
    private String title;
}
