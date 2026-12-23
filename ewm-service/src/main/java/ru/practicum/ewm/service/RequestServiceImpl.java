package ru.practicum.ewm.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.ewm.dto.request.EventRequestStatusUpdateRequest;
import ru.practicum.ewm.dto.request.EventRequestStatusUpdateResult;
import ru.practicum.ewm.dto.request.ParticipationRequestDto;
import ru.practicum.ewm.exception.BadRequestException;
import ru.practicum.ewm.exception.ConflictException;
import ru.practicum.ewm.exception.NotFoundException;
import ru.practicum.ewm.mapper.RequestMapper;
import ru.practicum.ewm.model.Event;
import ru.practicum.ewm.model.EventState;
import ru.practicum.ewm.model.ParticipationRequest;
import ru.practicum.ewm.model.RequestStatus;
import ru.practicum.ewm.model.User;
import ru.practicum.ewm.repository.EventRepository;
import ru.practicum.ewm.repository.ParticipationRequestRepository;
import ru.practicum.ewm.repository.UserRepository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RequestServiceImpl implements RequestService {

    private final ParticipationRequestRepository requestRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final RequestMapper requestMapper;

    @Override
    public List<ParticipationRequestDto> getUserRequests(Long userId) {
        getUser(userId);
        return requestRepository.findAllByRequesterId(userId).stream()
                .map(requestMapper::toDto)
                .toList();
    }

    @Override
    @Transactional
    public ParticipationRequestDto addRequest(Long userId, Long eventId) {
        User requester = getUser(userId);
        Event event = getEvent(eventId);
        if (requestRepository.existsByEventIdAndRequesterId(eventId, userId)) {
            throw new ConflictException("Заявка на участие в событии id=" + eventId + " уже подана");
        }
        if (event.getInitiator().getId().equals(userId)) {
            throw new ConflictException("Инициатор события не может подать заявку на участие в нём");
        }
        if (event.getState() != EventState.PUBLISHED) {
            throw new ConflictException("Нельзя подать заявку на неопубликованное событие");
        }
        long confirmed = requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
        if (event.getParticipantLimit() > 0 && confirmed >= event.getParticipantLimit()) {
            throw new ConflictException("Достигнут лимит участников события");
        }
        boolean autoConfirm = !event.isRequestModeration() || event.getParticipantLimit() == 0;
        ParticipationRequest request = ParticipationRequest.builder()
                .event(event)
                .requester(requester)
                .status(autoConfirm ? RequestStatus.CONFIRMED : RequestStatus.PENDING)
                .created(LocalDateTime.now())
                .build();
        return requestMapper.toDto(requestRepository.save(request));
    }

    @Override
    @Transactional
    public ParticipationRequestDto cancelRequest(Long userId, Long requestId) {
        getUser(userId);
        ParticipationRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new NotFoundException("Заявка id=" + requestId + " не найдена"));
        if (!request.getRequester().getId().equals(userId)) {
            throw new NotFoundException("Заявка id=" + requestId + " не найдена");
        }
        request.setStatus(RequestStatus.CANCELED);
        return requestMapper.toDto(request);
    }

    @Override
    public List<ParticipationRequestDto> getEventRequests(Long userId, Long eventId) {
        getEventForUser(userId, eventId);
        return requestRepository.findAllByEventId(eventId).stream()
                .map(requestMapper::toDto)
                .toList();
    }

    @Override
    @Transactional
    public EventRequestStatusUpdateResult updateEventRequests(Long userId, Long eventId,
                                                              EventRequestStatusUpdateRequest dto) {
        Event event = getEventForUser(userId, eventId);
        String status = dto.getStatus();
        if (!RequestStatus.CONFIRMED.name().equals(status) && !RequestStatus.REJECTED.name().equals(status)) {
            throw new BadRequestException("Неизвестный статус заявки: " + status);
        }
        List<Long> ids = dto.getRequestIds().stream().distinct().toList();
        List<ParticipationRequest> requests = requestRepository.findAllById(ids);
        boolean allBelongToEvent = requests.stream()
                .allMatch(r -> r.getEvent().getId().equals(eventId));
        if (requests.size() != ids.size() || !allBelongToEvent) {
            throw new NotFoundException("Заявки на событие id=" + eventId + " не найдены");
        }
        boolean allPending = requests.stream()
                .allMatch(r -> r.getStatus() == RequestStatus.PENDING);
        if (!allPending) {
            throw new ConflictException("Изменить статус можно только у заявок в состоянии ожидания");
        }
        List<ParticipationRequestDto> confirmed = new ArrayList<>();
        List<ParticipationRequestDto> rejected = new ArrayList<>();
        if (RequestStatus.REJECTED.name().equals(status)) {
            for (ParticipationRequest request : requests) {
                request.setStatus(RequestStatus.REJECTED);
                rejected.add(requestMapper.toDto(request));
            }
            return EventRequestStatusUpdateResult.builder()
                    .confirmedRequests(confirmed)
                    .rejectedRequests(rejected)
                    .build();
        }
        boolean autoConfirm = !event.isRequestModeration() || event.getParticipantLimit() == 0;
        if (autoConfirm) {
            for (ParticipationRequest request : requests) {
                request.setStatus(RequestStatus.CONFIRMED);
                confirmed.add(requestMapper.toDto(request));
            }
            return EventRequestStatusUpdateResult.builder()
                    .confirmedRequests(confirmed)
                    .rejectedRequests(rejected)
                    .build();
        }
        long alreadyConfirmed = requestRepository.countByEventIdAndStatus(eventId, RequestStatus.CONFIRMED);
        long available = event.getParticipantLimit() - alreadyConfirmed;
        if (available <= 0) {
            throw new ConflictException("Достигнут лимит участников события");
        }
        for (ParticipationRequest request : requests) {
            if (available > 0) {
                request.setStatus(RequestStatus.CONFIRMED);
                confirmed.add(requestMapper.toDto(request));
                available--;
            } else {
                request.setStatus(RequestStatus.REJECTED);
                rejected.add(requestMapper.toDto(request));
            }
        }
        if (available == 0) {
            List<ParticipationRequest> pending =
                    requestRepository.findAllByEventIdAndStatus(eventId, RequestStatus.PENDING);
            for (ParticipationRequest request : pending) {
                request.setStatus(RequestStatus.REJECTED);
                rejected.add(requestMapper.toDto(request));
            }
        }
        return EventRequestStatusUpdateResult.builder()
                .confirmedRequests(confirmed)
                .rejectedRequests(rejected)
                .build();
    }

    private User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь id=" + userId + " не найден"));
    }

    private Event getEvent(Long eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new NotFoundException("Событие id=" + eventId + " не найдено"));
    }

    private Event getEventForUser(Long userId, Long eventId) {
        getUser(userId);
        return eventRepository.findByIdAndInitiatorId(eventId, userId)
                .orElseThrow(() -> new NotFoundException("Событие id=" + eventId + " не найдено"));
    }
}
