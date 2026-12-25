package com.interviewcoach.auth.repository;

import com.interviewcoach.auth.domain.User;
import com.interviewcoach.auth.domain.UserRole;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("SELECT u FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("SELECT COUNT(u) > 0 FROM User u WHERE LOWER(u.email) = LOWER(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    @Query("""
            SELECT new com.interviewcoach.auth.repository.UserRepository$AuthState(
                u.id, u.email, u.displayName, u.role, u.emailVerified, u.tokenVersion
            )
            FROM User u WHERE u.id = :id
            """)
    Optional<AuthState> findAuthStateById(@Param("id") UUID id);

    record AuthState(
            UUID id,
            String email,
            String displayName,
            UserRole role,
            boolean emailVerified,
            int tokenVersion
    ) {
    }
}
