package com.vijay.account.controller;

import com.vijay.account.dto.HealthResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;

@RestController
public class HealthController {

    private static final String SERVICE_NAME = "account-service";

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        String databaseStatus = databaseStatus();
        String serviceStatus = "UP".equals(databaseStatus) ? "UP" : "DOWN";
        HttpStatus httpStatus = "UP".equals(serviceStatus)
                ? HttpStatus.OK
                : HttpStatus.SERVICE_UNAVAILABLE;

        return ResponseEntity.status(httpStatus)
                .body(new HealthResponse(serviceStatus, SERVICE_NAME, databaseStatus, Instant.now()));
    }

    private String databaseStatus() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(1) ? "UP" : "DOWN";
        } catch (Exception exception) {
            return "DOWN";
        }
    }
}
