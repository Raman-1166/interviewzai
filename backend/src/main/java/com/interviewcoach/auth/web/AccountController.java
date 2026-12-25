package com.interviewcoach.auth.web;

import com.interviewcoach.auth.dto.AuthDtos;
import com.interviewcoach.auth.service.AccountDeletionService;
import com.interviewcoach.auth.service.ConsentService;
import com.interviewcoach.security.CookieService;
import com.interviewcoach.security.UserPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/account")
public class AccountController {

    private final ConsentService consentService;
    private final AccountDeletionService accountDeletionService;
    private final CookieService cookieService;

    public AccountController(
            ConsentService consentService,
            AccountDeletionService accountDeletionService,
            CookieService cookieService
    ) {
        this.consentService = consentService;
        this.accountDeletionService = accountDeletionService;
        this.cookieService = cookieService;
    }

    @GetMapping("/consents")
    public ResponseEntity<List<AuthDtos.ConsentStatusDto>> getConsents(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(consentService.getLatestConsents(principal.id()));
    }

    @PostMapping("/consents")
    public ResponseEntity<List<AuthDtos.ConsentStatusDto>> updateConsents(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AuthDtos.UpdateConsentsRequest request
    ) {
        return ResponseEntity.ok(consentService.recordConsents(principal.id(), request.consents()));
    }

    @DeleteMapping
    public ResponseEntity<Void> deleteAccount(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AuthDtos.DeleteAccountRequest request,
            HttpServletResponse httpResponse
    ) {
        accountDeletionService.deleteAccount(principal.id(), request);
        cookieService.clearAuthCookies(httpResponse);
        return ResponseEntity.noContent().build();
    }
}
