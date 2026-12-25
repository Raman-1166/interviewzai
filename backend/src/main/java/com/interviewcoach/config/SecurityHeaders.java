package com.interviewcoach.config;

public final class SecurityHeaders {

    public static final String PERMISSIONS_POLICY = "camera=(self), microphone=(self), geolocation=()";
    public static final String REFERRER_POLICY = "no-referrer";
    public static final String CONTENT_SECURITY_POLICY =
            "default-src 'self'; "
                    + "img-src 'self' data: blob:; "
                    + "media-src 'self' blob:; "
                    + "style-src 'self' 'unsafe-inline'; "
                    + "script-src 'self'; "
                    + "connect-src 'self'; "
                    + "frame-ancestors 'none'; "
                    + "base-uri 'self'";

    private SecurityHeaders() {
    }
}
