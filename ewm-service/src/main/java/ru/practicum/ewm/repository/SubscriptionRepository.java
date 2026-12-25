package ru.practicum.ewm.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.ewm.model.Subscription;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    boolean existsBySubscriberIdAndTargetId(Long subscriberId, Long targetId);

    @EntityGraph(attributePaths = "target")
    Optional<Subscription> findBySubscriberIdAndTargetId(Long subscriberId, Long targetId);

    long deleteBySubscriberIdAndTargetId(Long subscriberId, Long targetId);

    @EntityGraph(attributePaths = "target")
    Page<Subscription> findAllBySubscriberId(Long subscriberId, Pageable pageable);

    @Query("select s.target.id from Subscription s where s.subscriber.id = :subscriberId")
    List<Long> findTargetIdsBySubscriberId(@Param("subscriberId") Long subscriberId);
}
