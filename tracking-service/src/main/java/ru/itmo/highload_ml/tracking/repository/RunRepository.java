package ru.itmo.highload_ml.tracking.repository;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.data.r2dbc.repository.Query;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.tracking.model.Run;

@Repository
public interface RunRepository extends ReactiveCrudRepository<Run, UUID> {
    @Query("SELECT * FROM runs WHERE id = :id FOR UPDATE")
    Mono<Run> lockById(UUID id);

    Flux<Run> findByExperimentId(UUID experimentId, Pageable page);
}
