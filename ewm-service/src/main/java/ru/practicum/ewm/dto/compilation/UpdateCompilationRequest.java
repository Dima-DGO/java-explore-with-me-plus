package ru.practicum.ewm.dto.compilation;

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

    private Set<@NotNull Long> events;

    private Boolean pinned;

    @Size(min = 1, max = 50)
    @Pattern(regexp = "(?s).*\\P{javaWhitespace}.*", message = "must not be blank")
    private String title;
}
