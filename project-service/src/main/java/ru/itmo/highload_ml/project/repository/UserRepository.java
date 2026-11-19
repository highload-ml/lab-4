package ru.itmo.highload_ml.project.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ru.itmo.highload_ml.project.model.User;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByNickname(String nickname);

    boolean existsByNickname(String nickname);
}
