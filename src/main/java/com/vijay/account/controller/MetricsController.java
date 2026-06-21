package com.vijay.account.controller;

import com.vijay.account.dto.MetricsResponse;
import com.vijay.account.service.AccountService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MetricsController {

    private final AccountService accountService;

    public MetricsController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/metrics")
    public MetricsResponse metrics() {
        return accountService.getMetrics();
    }
}
