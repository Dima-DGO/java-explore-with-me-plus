package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.category.CategoryDto;
import ru.practicum.ewm.dto.category.NewCategoryDto;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.CategoryMapper;
import ru.practicum.ewm.model.Category;
import ru.practicum.ewm.repository.CategoryRepository;
import ru.practicum.ewm.repository.EventRepository;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;
    private final EventRepository eventRepository;
    private final CategoryMapper categoryMapper;

    @Override
    @Transactional
    public CategoryDto createCategory(NewCategoryDto dto) {
        return saveCategory(categoryMapper.toEntity(dto));
    }

    @Override
    @Transactional
    public CategoryDto updateCategory(Long catId, NewCategoryDto dto) {
        Category category = findCategory(catId);
        category.setName(dto.getName());
        return saveCategory(category);
    }

    @Override
    @Transactional
    public void deleteCategory(Long catId) {
        Category category = findCategory(catId);
        if (eventRepository.existsByCategoryId(catId)) {
            throw new ConflictException("С категорией связаны события");
        }
        try {
            categoryRepository.delete(category);
            categoryRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("С категорией связаны события");
        }
    }

    @Override
    public List<CategoryDto> getCategories(int from, int size) {
        Pageable pageable = OffsetPageRequest.of(from, size);
        return categoryRepository.findAll(pageable).stream()
                .map(categoryMapper::toDto)
                .toList();
    }

    @Override
    public CategoryDto getCategory(Long catId) {
        return categoryMapper.toDto(findCategory(catId));
    }

    private Category findCategory(Long catId) {
        return categoryRepository.findById(catId)
                .orElseThrow(() -> new NotFoundException("Категория с id=" + catId + " не найдена"));
    }

    private CategoryDto saveCategory(Category category) {
        try {
            return categoryMapper.toDto(categoryRepository.saveAndFlush(category));
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Категория с таким названием уже существует");
        }
    }
}
