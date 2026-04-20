package TestDataDB.TestDataDB.controller;

import TestDataDB.TestDataDB.model.GenerationReport;
import TestDataDB.TestDataDB.model.GenerationRequest;
import TestDataDB.TestDataDB.service.DataGenerationOrchestratorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/data-generator")
@RequiredArgsConstructor
@Slf4j
public class DataGenerationController {

    private final DataGenerationOrchestratorService orchestrator;

    @PostMapping("/generate")
    public ResponseEntity<GenerationReport> generate(@RequestBody GenerationRequest request) {
        log.info("📥 Получен запрос на генерацию: {}", request);

        if (request.getTables() == null || request.getTables().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(GenerationReport.builder()
                            .status("FAILED")
                            .error("Список таблиц не может быть пустым")
                            .build());
        }

        GenerationReport report = orchestrator.generateData(
                request.getTables(),
                request.getRows(),
                request.getChildRecordsPerParent(),
                request.getFieldLogging(),
                request.getOutputDir(),
                request.getConnections(),
                request.getTruncateBefore()
        );

        HttpStatus status = "SUCCESS".equals(report.getStatus())
                ? HttpStatus.OK
                : HttpStatus.INTERNAL_SERVER_ERROR;

        return ResponseEntity.status(status).body(report);
    }

    @PostMapping("/generate/async")
    public ResponseEntity<Map<String, String>> generateAsync(@RequestBody GenerationRequest request) {
        String jobId = UUID.randomUUID().toString();
        log.info("🚀 Запущена асинхронная генерация, jobId: {}", jobId);
        // TODO: реализовать асинхронную очередь
        return ResponseEntity.accepted()
                .body(Map.of("jobId", jobId, "status", "queued"));
    }

    @GetMapping("/status/{jobId}")
    public ResponseEntity<GenerationReport> getStatus(@PathVariable String jobId) {
        return ResponseEntity.ok(GenerationReport.builder()
                .status("NOT_IMPLEMENTED")
                .error("Асинхронный режим пока в разработке")
                .build());
    }
}