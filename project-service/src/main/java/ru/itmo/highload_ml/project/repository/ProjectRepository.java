package ru.itmo.highload_ml.project.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import ru.itmo.highload_ml.project.model.Project;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    @Query("select p from Project p where exists (select m from ProjectMembership m where m.id.projectId = p.id and m.id.userId = :userId)")
    Page<Project> findVisible(UUID userId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Project p where p.id = :id")
    Optional<Project> lockById(UUID id);

    boolean existsByName(String name);
}
