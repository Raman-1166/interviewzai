package com.hrroundtrainer.service;

import com.hrroundtrainer.domain.User;
import com.hrroundtrainer.dto.request.LoginRequest;
import com.hrroundtrainer.dto.request.RegisterRequest;
import com.hrroundtrainer.dto.response.UserResponse;
import com.hrroundtrainer.exception.EmailAlreadyUsedException;
import com.hrroundtrainer.exception.InvalidCredentialsException;
import com.hrroundtrainer.exception.NotFoundException;
import com.hrroundtrainer.repository.UserRepository;
import com.hrroundtrainer.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthSession register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyUsedException(email);
        }

        User user = new User(email, passwordEncoder.encode(request.password()), request.displayName().trim());
        try {
            // Flush now so a unique-constraint race is reported here, not at commit time.
            user = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyUsedException(email);
        }

        log.info("Registered user id={}", user.getId());
        return new AuthSession(toResponse(user), issueToken(user));
    }

    @Transactional(readOnly = true)
    public AuthSession login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmail(email).orElseThrow(InvalidCredentialsException::new);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        log.info("Login user id={}", user.getId());
        return new AuthSession(toResponse(user), issueToken(user));
    }

    /**
     * Ends every session of the user: the token version changes, so all issued JWTs stop working.
     */
    @Transactional
    public void logout(long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User does not exist."));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        log.info("Logout user id={}", userId);
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(long userId) {
        return userRepository.findById(userId)
                .map(AuthService::toResponse)
                .orElseThrow(() -> new NotFoundException("User does not exist."));
    }

    private String issueToken(User user) {
        return jwtService.generateToken(user.getId(), user.getTokenVersion());
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName());
    }
}
