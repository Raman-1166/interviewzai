package com.hrroundtrainer.service;

import com.hrroundtrainer.domain.User;
import com.hrroundtrainer.dto.request.LoginRequest;
import com.hrroundtrainer.dto.request.RegisterRequest;
import com.hrroundtrainer.exception.EmailAlreadyUsedException;
import com.hrroundtrainer.exception.InvalidCredentialsException;
import com.hrroundtrainer.exception.NotFoundException;
import com.hrroundtrainer.repository.UserRepository;
import com.hrroundtrainer.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtService);
    }

    private static User existingUser(long id, String email, String hash, int tokenVersion) {
        User user = new User(email, hash, "Ana");
        ReflectionTestUtils.setField(user, "id", id);
        user.setTokenVersion(tokenVersion);
        return user;
    }

    @Test
    void registerNormalizesEmailHashesPasswordAndIssuesToken() {
        RegisterRequest request = new RegisterRequest("  Ana@Example.COM ", "Password1!", " Ana ");
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Password1!")).thenReturn("bcrypt-hash");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });
        when(jwtService.generateToken(42L, 0)).thenReturn("signed-jwt");

        AuthSession session = authService.register(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("ana@example.com");
        assertThat(captor.getValue().getDisplayName()).isEqualTo("Ana");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("bcrypt-hash");
        assertThat(captor.getValue().getTokenVersion()).isZero();
        verify(passwordEncoder, never()).matches(any(), any());

        assertThat(session.token()).isEqualTo("signed-jwt");
        assertThat(session.user().id()).isEqualTo(42L);
        assertThat(session.user().email()).isEqualTo("ana@example.com");
        assertThat(session.user().displayName()).isEqualTo("Ana");
    }

    @Test
    void registerRejectsEmailThatAlreadyExists() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("ana@example.com", "Password1!", "Ana")))
                .isInstanceOf(EmailAlreadyUsedException.class);

        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerMapsUniqueConstraintRaceToEmailAlreadyUsed() {
        when(userRepository.existsByEmail("ana@example.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("bcrypt-hash");
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> authService.register(new RegisterRequest("ana@example.com", "Password1!", "Ana")))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void loginReturnsSessionWhenPasswordMatches() {
        User user = existingUser(7L, "ana@example.com", "bcrypt-hash", 2);
        when(userRepository.findByEmail("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Password1!", "bcrypt-hash")).thenReturn(true);
        when(jwtService.generateToken(7L, 2)).thenReturn("signed-jwt");

        AuthSession session = authService.login(new LoginRequest("ANA@example.com", "Password1!"));

        assertThat(session.token()).isEqualTo("signed-jwt");
        assertThat(session.user().id()).isEqualTo(7L);
    }

    @Test
    void loginRejectsWrongPasswordWithGenericError() {
        User user = existingUser(7L, "ana@example.com", "bcrypt-hash", 0);
        when(userRepository.findByEmail("ana@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password", "bcrypt-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("ana@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email or password is incorrect.");

        verify(jwtService, never()).generateToken(anyLong(), anyInt());
    }

    @Test
    void loginRejectsUnknownEmailWithTheSameError() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@example.com", "Password1!")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email or password is incorrect.");
    }

    @Test
    void logoutIncrementsTokenVersion() {
        User user = existingUser(7L, "ana@example.com", "bcrypt-hash", 2);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        authService.logout(7L);

        assertThat(user.getTokenVersion()).isEqualTo(3);
        verify(userRepository).save(user);
    }

    @Test
    void logoutFailsForUnknownUser() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.logout(99L))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getCurrentUserReturnsUserView() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(existingUser(7L, "ana@example.com", "hash", 0)));

        assertThat(authService.getCurrentUser(7L).email()).isEqualTo("ana@example.com");
    }

    @Test
    void getCurrentUserFailsForUnknownUser() {
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.getCurrentUser(7L))
                .isInstanceOf(NotFoundException.class);
    }
}
