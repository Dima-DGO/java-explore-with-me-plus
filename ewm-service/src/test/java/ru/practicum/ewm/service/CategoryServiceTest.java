package ru.practicum.ewm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ru.practicum.ewm.dto.category.CategoryDto;
import ru.practicum.ewm.dto.category.NewCategoryDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.CategoryMapper;
import ru.practicum.ewm.model.Category;
import ru.practicum.ewm.repository.CategoryRepository;
import ru.practicum.ewm.repository.EventRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categories;
    @Mock
    private EventRepository events;

    private CategoryService service;
    private final Category category = new Category(1L, "Кино");

    @BeforeEach
    void setUp() {
        service = new CategoryServiceImpl(categories, events, new CategoryMapper());
    }

    @Test
    void rejectsInvalidPagination() {
        assertThrows(BadRequestException.class, () -> service.getCategories(-1, 10));
        assertThrows(BadRequestException.class, () -> service.getCategories(0, 0));
        assertThrows(BadRequestException.class, () -> service.getCategories(0, -1));
    }

    @Test
    void passesExactOffsetBeyondFirstPage() {
        when(categories.findAll(any(Pageable.class))).thenAnswer(invocation -> {
            Pageable pageable = invocation.getArgument(0);
            assertEquals(7, pageable.getOffset());
            assertEquals(5, pageable.getPageSize());
            return Page.empty();
        });

        assertEquals(List.of(), service.getCategories(7, 5));
    }

    @Test
    void allowsKeepingSameName() {
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        when(categories.saveAndFlush(category)).thenReturn(category);

        assertEquals(new CategoryDto(1L, "Кино"), service.updateCategory(1L, new NewCategoryDto("Кино")));
    }

    @Test
    void rejectsDuplicateNameOnUpdate() {
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        when(categories.saveAndFlush(category)).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThrows(ConflictException.class, () -> service.updateCategory(1L, new NewCategoryDto("Спорт")));
    }

    @Test
    void cannotDeleteMissingCategory() {
        assertThrows(NotFoundException.class, () -> service.deleteCategory(1L));
        verify(events, never()).existsByCategoryId(1L);
    }

    @Test
    void cannotDeleteCategoryWithEvents() {
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        when(events.existsByCategoryId(1L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.deleteCategory(1L));
        verify(categories, never()).delete(category);
    }

    @Test
    void handlesEventCreatedBetweenCheckAndDeletion() {
        when(categories.findById(1L)).thenReturn(Optional.of(category));
        doThrow(new DataIntegrityViolationException("foreign key")).when(categories).flush();

        assertThrows(ConflictException.class, () -> service.deleteCategory(1L));
    }
}
