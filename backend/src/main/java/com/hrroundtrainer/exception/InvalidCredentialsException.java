package com.hrroundtrainer.exception;

/**
 * Raised for a wrong email or a wrong password. The message is the same in both cases on purpose.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Email or password is incorrect.");
    }
}
