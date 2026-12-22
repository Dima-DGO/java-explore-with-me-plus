package ru.practicum.ewm.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import ru.practicum.ewm.exception.BadRequestException;

final class OffsetPageRequest extends PageRequest {

    private final int from;

    private OffsetPageRequest(int from, int size) {
        super(from / size, size, Sort.by("id"));
        this.from = from;
    }

    public static OffsetPageRequest of(int from, int size) {
        if (from < 0 || size <= 0) {
            throw new BadRequestException("Параметры пагинации from и size некорректны");
        }
        return new OffsetPageRequest(from, size);
    }

    @Override
    public long getOffset() {
        return from;
    }
}
