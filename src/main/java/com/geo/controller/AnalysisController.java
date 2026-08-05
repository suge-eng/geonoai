package com.geo.controller;

import com.geo.common.Result;
import com.geo.dto.AnalysisReportResponse;
import com.geo.service.AnalysisService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/analysis")
public class AnalysisController {

    private static final Logger log = LoggerFactory.getLogger(AnalysisController.class);

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @GetMapping("/{taskNo}/report")
    public ResponseEntity<Result<AnalysisReportResponse>> getReport(@PathVariable String taskNo) {
        log.info("获取分析报告: taskNo={}", taskNo);
        AnalysisReportResponse report = analysisService.generateReport(taskNo);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header(HttpHeaders.EXPIRES, "0")
                .body(Result.success(report));
    }

    @PostMapping("/{taskNo}/regenerate")
    public ResponseEntity<Result<AnalysisReportResponse>> regenerateReport(
            @PathVariable String taskNo,
            @RequestBody(required = false) Map<String, Object> options) {
        log.info("重新生成分析报告: taskNo={}, options={}", taskNo, options);
        AnalysisReportResponse report = analysisService.generateReport(taskNo, true);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate, max-age=0")
                .body(Result.success("报告已重新生成", report));
    }
}