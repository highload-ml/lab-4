package ru.itmo.highload_ml.project.service;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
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
import ru.itmo.highload_ml.project.exception.NicknameAlreadyTakenException;
import ru.itmo.highload_ml.project.exception.UserHasMembershipsException;
import ru.itmo.highload_ml.project.exception.UserNotFoundException;
import ru.itmo.highload_ml.project.mapper.UserMapper;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.repository.ProjectMembershipRepository;
import ru.itmo.highload_ml.project.repository.UserRepository;
import ru.itmo.highload_ml.shared.security.PasswordValidator;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class UserService {

    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final ProjectMembershipRepository membershipRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @PreAuthorize("hasRole('SUPERVISOR')")
    public UserResponse create(CreateUserRequest request) {

        requireNicknameFree(request.nickname());
        try {
            var user = new User(request.nickname(), passwordEncoder.encode(request.password()), request.role());
            return userMapper.toResponse(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException e) {
            throw new NicknameAlreadyTakenException(request.nickname());
        }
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
        User user = findUser(id);
        if (!user.getNickname().equals(request.nickname())) {
            requireNicknameFree(request.nickname());
            user.setNickname(request.nickname());
        }
        user.setRole(request.role());
        try {
            userRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new NicknameAlreadyTakenException(request.nickname());
        }
        return userMapper.toResponse(user);
    }

    @Transactional
    @PreAuthorize("hasRole('SUPERVISOR')")
    public void delete(UUID id) {
        User user = findUser(id);
        if (membershipRepository.existsByIdUserId(id)) {
            throw new UserHasMembershipsException(id);
        }
        userRepository.delete(user);
    }

    @Transactional
    @PreAuthorize("hasRole('SUPERVISOR')")
    public void resetPassword(UUID id, String password) {
        if (!PasswordValidator.valid(password))
            throw new IllegalArgumentException("Invalid password length");
        findUser(id).resetPassword(passwordEncoder.encode(password));
    }

    private User findUser(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    private void requireNicknameFree(String nickname) {
        if (userRepository.existsByNickname(nickname)) {
            throw new NicknameAlreadyTakenException(nickname);
        }
    }
}
