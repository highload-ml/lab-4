package ru.itmo.highload_ml.project.service;

import java.util.UUID;

import ru.itmo.highload_ml.project.application.UserCommands;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import ru.itmo.highload_ml.project.api.dto.CreateUserRequest;
import ru.itmo.highload_ml.project.api.dto.UpdateUserRequest;
import ru.itmo.highload_ml.project.api.dto.UserResponse;
import ru.itmo.highload_ml.project.exception.UserNotFoundException;
import ru.itmo.highload_ml.project.mapper.UserMapper;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final UserCommands<User> commands;

    public UserService(PasswordEncoder passwordEncoder, UserRepository userRepository, UserMapper userMapper,
                       UserCommands.Store<User> store) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.commands = new UserCommands<>(store, passwordEncoder::encode);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @PreAuthorize("hasRole('SUPERVISOR')")
    public UserResponse create(CreateUserRequest request) {
        return userMapper.toResponse(commands.create(request.nickname(), request.password(), request.role()));
    }

    @PreAuthorize("hasRole('SUPERVISOR') or #id == @currentUser.id()")
    public UserResponse getById(UUID id) {
        return userMapper.toResponse(findUser(id));
    }

    @PreAuthorize("hasRole('SUPERVISOR')")
    public Page<UserResponse> findAll(Pageable pageable) {
        return userRepository.findAll(pageable).map(userMapper::toResponse);
    }

    @Transactional
    @PreAuthorize("hasRole('SUPERVISOR')")
    public UserResponse update(UUID id, UpdateUserRequest request) {
        return userMapper.toResponse(commands.update(id, request.nickname(), request.role()));
    }

    @Transactional
    @PreAuthorize("hasRole('SUPERVISOR')")
    public void delete(UUID id) {
        commands.delete(id);
    }

    @Transactional
    @PreAuthorize("hasRole('SUPERVISOR')")
    public void resetPassword(UUID id, String password) {
        commands.resetPassword(id, password);
    }

    private User findUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
