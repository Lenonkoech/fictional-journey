package com.LedgerFlow.api;

import java.time.Instant;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health")
public class HealthController {

  @GetMapping
  public ResponseEntity<Map<String, Object>> health() {
    var response =
        Map.<String, Object>of(
            "status", "UP",
            "application", "LedgerFlow",
            "timestamp", Instant.now());

    return ResponseEntity.ok(response);
  }
}
