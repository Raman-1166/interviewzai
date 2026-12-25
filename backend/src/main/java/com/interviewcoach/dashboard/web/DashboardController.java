package com.interviewcoach.dashboard.web;

import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.dashboard.dto.DashboardDtos;
import com.interviewcoach.dashboard.service.DashboardService;
import com.interviewcoach.dashboard.service.HistoryService;
import com.interviewcoach.security.UserPrincipal;
import java.math.BigDecimal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class DashboardController {

    private final DashboardService dashboardService;
    private final HistoryService historyService;

    public DashboardController(DashboardService dashboardService, HistoryService historyService) {
        this.dashboardService = dashboardService;
        this.historyService = historyService;
    }

    @GetMapping("/dashboard/summary")
    public ResponseEntity<DashboardDtos.DashboardSummaryDto> summary(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(dashboardService.getSummary(principal.id()));
    }

    @GetMapping("/history")
    public ResponseEntity<PageResponse<DashboardDtos.HistoryItemDto>> history(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) BigDecimal minScore,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(historyService.search(principal.id(), q, type, minScore, page, size));
    }
}
