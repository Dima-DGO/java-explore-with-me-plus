package ru.practicum.ewm.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.practicum.ewm.model.Compilation;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CompilationRepository extends JpaRepository<Compilation, Long> {

    @Query(value = """
            select id from compilations
            where (cast(:pinned as boolean) is null or pinned = :pinned)
            order by id
            limit :size offset :from
            """, nativeQuery = true)
    List<Long> findPageIds(@Param("pinned") Boolean pinned, @Param("from") int from, @Param("size") int size);

    @Query("""
            select c from Compilation c
            left join fetch c.events e
            left join fetch e.category
            left join fetch e.initiator
            where c.id in :ids
            order by c.id
            """)
    List<Compilation> findAllWithEventsByIds(@Param("ids") Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Compilation c where c.id = :id")
    Optional<Compilation> findByIdForUpdate(@Param("id") Long id);
}
