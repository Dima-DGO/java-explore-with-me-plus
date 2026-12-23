package ru.practicum.ewm.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ru.practicum.ewm.dto.user.NewUserRequest;
import ru.practicum.ewm.dto.user.UserDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.UserMapper;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.UserRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository users;

    private UserService service;
    private final User user = new User(2L, "Иван", "ivan@example.ru");

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl(users, new UserMapper());
    }

    @Test
    void rejectsInvalidPaginationWithoutIds() {
        assertThrows(BadRequestException.class, () -> service.getUsers(null, -1, 10));
        assertThrows(BadRequestException.class, () -> service.getUsers(null, 0, 0));
    }

    @Test
    void rejectsInvalidPaginationWithIds() {
        assertThrows(BadRequestException.class, () -> service.getUsers(List.of(1L), -1, 10));
        assertThrows(BadRequestException.class, () -> service.getUsers(List.of(1L), 0, -1));
    }

    @Test
    void rejectsDuplicateEmail() {
        when(users.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThrows(ConflictException.class, () -> service.createUser(new NewUserRequest("Пётр", user.getEmail())));
    }

    @Test
    void sortsFilteredUsersBeforeApplyingOffsetAndLimit() {
        List<Long> ids = List.of(3L, 1L, 2L, 4L);
        when(users.findAllById(ids)).thenReturn(List.of(new User(3L, "Анна", "a@test.ru"),
                user, new User(1L, "Пётр", "p@test.ru"), new User(4L, "Ева", "e@test.ru")));

        assertEquals(List.of(2L, 3L), service.getUsers(ids, 1, 2).stream().map(UserDto::getId).toList());
    }

    @Test
    void passesExactOffsetWithoutIds() {
        when(users.findAll(any(Pageable.class))).thenAnswer(invocation -> {
            Pageable pageable = invocation.getArgument(0);
            assertEquals(3, pageable.getOffset());
            assertEquals(10, pageable.getPageSize());
            assertEquals(Sort.by("id"), pageable.getSort());
            return new PageImpl<>(List.of(user));
        });

        assertEquals(List.of(new UserDto(2L, "Иван", "ivan@example.ru")), service.getUsers(null, 3, 10));
    }

    @Test
    void deletesExistingUser() {
        when(users.findById(2L)).thenReturn(Optional.of(user));

        service.deleteUser(2L);

        verify(users).delete(user);
    }

    @Test
    void cannotDeleteMissingUser() {
        assertThrows(NotFoundException.class, () -> service.deleteUser(5L));
    }
}
