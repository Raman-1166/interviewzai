package com.hrroundtrainer.security;

/**
 * The authenticated user taken from a valid JWT cookie.
 */
public record UserPrincipal(long id, String email, int tokenVersion) {
}
