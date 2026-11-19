package ru.itmo.highload_ml.tracking.model;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import ru.itmo.highload_ml.tracking.exception.InvalidRunStateTransitionException;

@Getter
@Setter
@NoArgsConstructor
@Table("runs")
public class Run {
    @Id
    private UUID id;
    private UUID experimentId;
    private UUID authorId;
    private String name;
    private RunStatus status;
    private Instant createdAt;
    private Instant startedAt;
    private Instant finishedAt;

    public Run(UUID experimentId, UUID authorId, String name) {
        this.experimentId = experimentId; this.authorId = authorId; this.name = name;
        this.status = RunStatus.CREATED; this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
    public void transitionTo(RunStatus target, Instant now) {
        RunStatus expected = target == RunStatus.RUNNING ? RunStatus.CREATED : RunStatus.RUNNING;
        if (target == RunStatus.CREATED || status != expected) throw new InvalidRunStateTransitionException(id, status, target);
        if (target == RunStatus.RUNNING) startedAt = now;
        else finishedAt = now.isBefore(startedAt) ? startedAt : now;
        status = target;
    }
}
