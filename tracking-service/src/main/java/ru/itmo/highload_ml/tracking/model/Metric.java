package ru.itmo.highload_ml.tracking.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Getter
@Setter
@NoArgsConstructor
@Table("metrics")
public class Metric {
    @Id
    private UUID id;
    private UUID runId;
    private String name;
    private BigDecimal value;
    private long step;
    private Instant recordedAt;

    public Metric(UUID runId, String name, BigDecimal value, long step) {
        this.runId = runId; this.name = name; this.value = value; this.step = step;
        this.recordedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
