package com.ecommerceengine.ecommerce_engine.controller;

import com.ecommerceengine.ecommerce_engine.service.StressTestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/stress-test")
@RequiredArgsConstructor
@Slf4j
public class StressTestDemoController {

    private final StressTestService stressTestService;


    @GetMapping("/run")
    public ResponseEntity<?> runStressTest(
            @RequestParam(defaultValue = "100") int concurrentUsers,
            @RequestParam(defaultValue = "1") int quantityPerUser,
            @RequestParam(defaultValue = "false") boolean pessimistic) {
        try {
            Map<String, Object> report = stressTestService.runFullStressTest(
                    concurrentUsers, quantityPerUser, pessimistic);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("[STRESS-TEST] فشل: {}", e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage(), "type", e.getClass().getSimpleName()));
        }
    }


    @GetMapping("/quick")
    public ResponseEntity<?> quickTest() {
        try {
            return ResponseEntity.ok(stressTestService.runFullStressTest(50, 1, false));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", e.getMessage()));
        }
    }
}
