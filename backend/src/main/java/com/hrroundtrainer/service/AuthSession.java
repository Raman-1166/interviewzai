package com.hrroundtrainer.service;

import com.hrroundtrainer.dto.response.UserResponse;

/**
 * Result of a successful register or login: the user view and a signed JWT to put in the cookie.
 */
public record AuthSession(UserResponse user, String token) {
}
