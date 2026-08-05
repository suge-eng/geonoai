package com.geo.service;

import com.geo.common.BusinessException;
import com.geo.common.ResultCode;
import com.geo.dto.AnalysisReportResponse;
import com.geo.dto.AnalysisReportResponse.*;
import com.geo.entity.Task;
import com.geo.entity.TaskResult;
import com.geo.enums.ResultStatus;
import com.geo.mapper.TaskResultMapper;
import com.geo.mapper.TaskMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final TaskMapper taskMapper;
    private final TaskResultMapper taskResultMapper;
    private final ObjectMapper objectMapper;

    @Value("${geo.ai.api-key:}")
    private String aiApiKey;

    @Value("${geo.ai.api-endpoint:https://api.deepseek.com/v1}")
    private String aiApiEndpoint;

    @Value("${geo.ai.model:deepseek-chat}")
    private String aiModel;

    @Value("${geo.ai.timeout-seconds:60}")
    private int aiTimeoutSeconds;

    @Value("${geo.ai.enabled:false}")
    private boolean aiEnabled;

    public AnalysisService(TaskMapper taskMapper, TaskResultMapper taskResultMapper,
                          ObjectMapper objectMapper) {
        this.taskMapper = taskMapper;
        this.taskResultMapper = taskResultMapper;
        this.objectMapper = objectMapper;
    }

    public AnalysisReportResponse generateReport(String taskNo) {
        return generateReport(taskNo, false);
    }

    public AnalysisReportResponse generateReport(String taskNo, boolean forceRegenerate) {
        log.info("生成分析报告: taskNo={}, forceRegenerate={}", taskNo, forceRegenerate);

        Task task = taskMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>()
                        .eq("task_no", taskNo));
        if (task == null) {
            throw new BusinessException(ResultCode.TASK_NOT_FOUND);
        }

        if (!forceRegenerate && task.getReportJson() != null && !task.getReportJson().isEmpty()) {
            try {
                AnalysisReportResponse cached = objectMapper.readValue(task.getReportJson(), AnalysisReportResponse.class);
                cached.setReportDate(LocalDateTime.now());
                log.info("使用缓存报告: taskNo={}", taskNo);
                return cached;
            } catch (Exception e) {
                log.warn("缓存报告解析失败，将重新生成: {}", e.getMessage());
            }
        }

        List<TaskResult> results = taskResultMapper.selectByTaskNo(taskNo);
        if (results == null || results.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "任务没有结果数据，无法生成报告");
        }

        List<TaskResult> validResults = results.stream()
                .filter(r -> ResultStatus.SUCCESS.name().equals(r.getStatus()))
                .collect(Collectors.toList());

        int totalResults = results.size();
        int validCount = validResults.size();

        Set<String> platforms = results.stream()
                .map(TaskResult::getAiPlatform)
                .collect(Collectors.toSet());

        Set<String> questions = results.stream()
                .map(TaskResult::getQuestionText)
                .collect(Collectors.toSet());

        String selfBrand = task.getBrandName() != null ? task.getBrandName() : "";
        List<String> competitorBrands = parseCompetitors(task.getCompetitors());

        Map<String, BrandMetrics> brandMetricsMap = analyzeBrandData(validResults, selfBrand, competitorBrands);

        MetricGroup topMetrics = buildTopMetrics(selfBrand, brandMetricsMap, validCount);
        List<MetricGroup> sideMetrics = buildSideMetrics(selfBrand, brandMetricsMap, validCount);
        List<ChartWidget> charts = buildCharts(validResults, selfBrand, competitorBrands);
        List<RankingWidget> rankings = buildRankings(brandMetricsMap, validResults);
        BrandComparisonTable brandComparison = buildBrandComparisonTable(selfBrand, competitorBrands, brandMetricsMap, validCount);
        AiSummary aiSummary = buildAiSummary(task, results, brandMetricsMap, selfBrand, competitorBrands, validCount);
        ExposureMetrics exposureMetrics = buildExposureMetrics(brandMetricsMap.get(selfBrand), validCount);

        AnalysisReportResponse report = AnalysisReportResponse.builder()
                .taskNo(taskNo)
                .title(task.getTitle() != null ? task.getTitle() : taskNo)
                .brandName(selfBrand)
                .periodLabel(buildPeriodLabel(task))
                .reportDate(LocalDateTime.now())
                .status(task.getStatus())
                .totalQuestions(questions.size())
                .totalPlatforms(platforms.size())
                .totalResults(totalResults)
                .completedResults(validCount)
                .topMetrics(topMetrics)
                .sideMetrics(sideMetrics)
                .charts(charts)
                .rankings(rankings)
                .aiSummary(aiSummary)
                .brandComparison(brandComparison)
                .exposureMetrics(exposureMetrics)
                .build();

        try {
            String reportJson = objectMapper.writeValueAsString(report);
            task.setReportJson(reportJson);
            taskMapper.updateById(task);
            log.info("报告已缓存: taskNo={}, jsonSize={}", taskNo, reportJson.length());
        } catch (Exception e) {
            log.warn("缓存报告失败: {}", e.getMessage());
        }

        log.info("分析报告生成完成: taskNo={}, totalResults={}, validCount={}",
                taskNo, totalResults, validCount);
        return report;
    }

    private List<String> parseCompetitors(String competitorsStr) {
        List<String> result = new ArrayList<>();
        if (competitorsStr == null || competitorsStr.isEmpty()) {
            return result;
        }
        try {
            List<String> parsed = objectMapper.readValue(competitorsStr, new TypeReference<List<String>>() {});
            if (parsed != null) {
                for (String s : parsed) {
                    if (s != null && !s.trim().isEmpty()) {
                        result.add(s.trim());
                    }
                }
                return result;
            }
        } catch (Exception e) {
            log.debug("竞对品牌JSON解析失败，尝试按逗号分割: {}", e.getMessage());
        }
        String[] parts = competitorsStr.split("[,，、;；\\s]+");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    public static class BrandMetrics {
        private String brandName;
        private int mentionCount;
        private int firstCount;
        private int top3Count;
        private int top5Count;
        private int totalAnswers;

        public String getBrandName() { return brandName; }
        public void setBrandName(String brandName) { this.brandName = brandName; }
        public int getMentionCount() { return mentionCount; }
        public void setMentionCount(int mentionCount) { this.mentionCount = mentionCount; }
        public int getFirstCount() { return firstCount; }
        public void setFirstCount(int firstCount) { this.firstCount = firstCount; }
        public int getTop3Count() { return top3Count; }
        public void setTop3Count(int top3Count) { this.top3Count = top3Count; }
        public int getTop5Count() { return top5Count; }
        public void setTop5Count(int top5Count) { this.top5Count = top5Count; }
        public int getTotalAnswers() { return totalAnswers; }
        public void setTotalAnswers(int totalAnswers) { this.totalAnswers = totalAnswers; }

        public double getMentionRate() {
            return totalAnswers > 0 ? (mentionCount * 100.0) / totalAnswers : 0;
        }

        public double getFirstRate() {
            return totalAnswers > 0 ? (firstCount * 100.0) / totalAnswers : 0;
        }

        public double getTop3Rate() {
            return totalAnswers > 0 ? (top3Count * 100.0) / totalAnswers : 0;
        }

        public double getTop5Rate() {
            return totalAnswers > 0 ? (top5Count * 100.0) / totalAnswers : 0;
        }
    }

    private Map<String, BrandMetrics> analyzeBrandData(List<TaskResult> validResults,
                                                       String selfBrand,
                                                       List<String> competitorBrands) {
        Map<String, BrandMetrics> metricsMap = new LinkedHashMap<>();

        List<String> allBrands = new ArrayList<>();
        if (selfBrand != null && !selfBrand.isEmpty()) {
            allBrands.add(selfBrand);
        }
        allBrands.addAll(competitorBrands);

        for (String brand : allBrands) {
            BrandMetrics metrics = new BrandMetrics();
            metrics.setBrandName(brand);
            metrics.setTotalAnswers(validResults.size());
            metricsMap.put(brand, metrics);
        }

        for (TaskResult result : validResults) {
            String answerText = result.getAnswerText() != null ? result.getAnswerText() : "";
            String thinkingContent = result.getThinkingContent() != null ? result.getThinkingContent() : "";
            String combinedText = answerText + "\n" + thinkingContent;

            Map<String, Integer> brandPositions = extractBrandPositions(combinedText, allBrands);

            for (Map.Entry<String, BrandMetrics> entry : metricsMap.entrySet()) {
                String brand = entry.getKey();
                BrandMetrics metrics = entry.getValue();

                Integer position = brandPositions.get(brand);
                if (position != null) {
                    metrics.setMentionCount(metrics.getMentionCount() + 1);
                    if (position == 1) {
                        metrics.setFirstCount(metrics.getFirstCount() + 1);
                    }
                    if (position <= 3) {
                        metrics.setTop3Count(metrics.getTop3Count() + 1);
                    }
                    if (position <= 5) {
                        metrics.setTop5Count(metrics.getTop5Count() + 1);
                    }
                } else {
                    if (containsBrandName(combinedText, brand)) {
                        metrics.setMentionCount(metrics.getMentionCount() + 1);
                    }
                }
            }
        }

        return metricsMap;
    }

    private Map<String, Integer> extractBrandPositions(String text, List<String> brands) {
        Map<String, Integer> positions = new LinkedHashMap<>();
        if (text == null || text.isEmpty() || brands == null || brands.isEmpty()) {
            return positions;
        }

        String workText = text.replaceAll("\\n", " ").replaceAll("\\s+", " ");
        Map<String, Integer> brandFirstIndex = new HashMap<>();

        for (String brand : brands) {
            if (brand == null || brand.isEmpty()) continue;
            int idx = findFirstOccurrence(workText, brand);
            if (idx >= 0) {
                brandFirstIndex.put(brand, idx);
            }
        }

        List<Map.Entry<String, Integer>> sorted = brandFirstIndex.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .collect(Collectors.toList());

        int position = 1;
        for (Map.Entry<String, Integer> entry : sorted) {
            positions.put(entry.getKey(), position);
            position++;
        }

        return positions;
    }

    private int findFirstOccurrence(String text, String brand) {
        if (text == null || brand == null || brand.isEmpty()) return -1;

        String lowerText = text.toLowerCase();
        String lowerBrand = brand.toLowerCase();

        int idx = lowerText.indexOf(lowerBrand);
        if (idx >= 0) return idx;

        for (String alias : getBrandAliases(brand)) {
            int aliasIdx = lowerText.indexOf(alias.toLowerCase());
            if (aliasIdx >= 0) return aliasIdx;
        }

        return -1;
    }

    private List<String> getBrandAliases(String brand) {
        List<String> aliases = new ArrayList<>();
        if (brand == null || brand.isEmpty()) return aliases;

        aliases.add(brand);

        if (brand.length() > 2) {
            String shortened = brand.length() > 4 ? brand.substring(0, brand.length() / 2) : brand.substring(0, 2);
            if (!shortened.equals(brand)) {
                aliases.add(shortened);
            }
        }

        String[] parts = brand.split("[\\s\\-]+");
        if (parts.length > 1) {
            for (String part : parts) {
                if (part.length() >= 2) {
                    aliases.add(part);
                }
            }
        }

        return aliases;
    }

    private boolean containsBrandName(String text, String brand) {
        if (text == null || brand == null || brand.isEmpty()) return false;
        return text.toLowerCase().contains(brand.toLowerCase());
    }

    private MetricGroup buildTopMetrics(String selfBrand, Map<String, BrandMetrics> metricsMap, int validCount) {
        MetricGroup metric = new MetricGroup();
        metric.setTitle("品牌覆盖率");

        BrandMetrics selfMetrics = metricsMap.get(selfBrand);
        if (selfMetrics != null && validCount > 0) {
            metric.setValue(String.format("%.1f", selfMetrics.getMentionRate()));
            metric.setSubValue(selfMetrics.getMentionCount() + "/" + validCount);
            metric.setUnit("%");
            metric.setTrendDirection("NONE");
            metric.setTrend("--");

            List<MetricSubItem> subItems = new ArrayList<>();
            MetricSubItem mentionItem = new MetricSubItem();
            mentionItem.setLabel("提及率");
            mentionItem.setValue(String.format("%.1f%%", selfMetrics.getMentionRate()));
            mentionItem.setPercentage(String.format("%.1f%%", selfMetrics.getMentionRate()));
            subItems.add(mentionItem);

            MetricSubItem firstItem = new MetricSubItem();
            firstItem.setLabel("首位率");
            firstItem.setValue(String.format("%.1f%%", selfMetrics.getFirstRate()));
            firstItem.setPercentage(String.format("%.1f%%", selfMetrics.getFirstRate()));
            subItems.add(firstItem);

            MetricSubItem top3Item = new MetricSubItem();
            top3Item.setLabel("前三率");
            top3Item.setValue(String.format("%.1f%%", selfMetrics.getTop3Rate()));
            top3Item.setPercentage(String.format("%.1f%%", selfMetrics.getTop3Rate()));
            subItems.add(top3Item);

            MetricSubItem top5Item = new MetricSubItem();
            top5Item.setLabel("前五率");
            top5Item.setValue(String.format("%.1f%%", selfMetrics.getTop5Rate()));
            top5Item.setPercentage(String.format("%.1f%%", selfMetrics.getTop5Rate()));
            subItems.add(top5Item);

            metric.setSubItems(subItems);
        } else {
            metric.setValue("0.0");
            metric.setSubValue("0/" + validCount);
            metric.setUnit("%");
            metric.setTrend("--");
            metric.setTrendDirection("NONE");
            metric.setSubItems(buildEmptySubItems());
        }

        return metric;
    }

    private List<MetricGroup> buildSideMetrics(String selfBrand, Map<String, BrandMetrics> metricsMap, int validCount) {
        List<MetricGroup> metrics = new ArrayList<>();

        BrandMetrics selfMetrics = metricsMap.get(selfBrand);

        MetricGroup top3Metric = new MetricGroup();
        top3Metric.setTitle("三引率");
        top3Metric.setUnit("%");
        top3Metric.setTrend("--");
        top3Metric.setTrendDirection("NONE");
        if (selfMetrics != null) {
            top3Metric.setValue(String.format("%.1f", selfMetrics.getTop3Rate()));
            List<MetricSubItem> subItems = new ArrayList<>();
            MetricSubItem item1 = new MetricSubItem();
            item1.setLabel("前三数");
            item1.setValue(String.valueOf(selfMetrics.getTop3Count()));
            MetricSubItem item2 = new MetricSubItem();
            item2.setLabel("有效回答");
            item2.setValue(String.valueOf(validCount));
            subItems.add(item1);
            subItems.add(item2);
            top3Metric.setSubItems(subItems);
        } else {
            top3Metric.setValue("0.0");
            top3Metric.setSubItems(buildEmptySubItems());
        }
        metrics.add(top3Metric);

        MetricGroup top5Metric = new MetricGroup();
        top5Metric.setTitle("五引率");
        top5Metric.setUnit("%");
        top5Metric.setTrend("--");
        top5Metric.setTrendDirection("NONE");
        if (selfMetrics != null) {
            top5Metric.setValue(String.format("%.1f", selfMetrics.getTop5Rate()));
            List<MetricSubItem> subItems = new ArrayList<>();
            MetricSubItem item1 = new MetricSubItem();
            item1.setLabel("前五数");
            item1.setValue(String.valueOf(selfMetrics.getTop5Count()));
            MetricSubItem item2 = new MetricSubItem();
            item2.setLabel("有效回答");
            item2.setValue(String.valueOf(validCount));
            subItems.add(item1);
            subItems.add(item2);
            top5Metric.setSubItems(subItems);
        } else {
            top5Metric.setValue("0.0");
            top5Metric.setSubItems(buildEmptySubItems());
        }
        metrics.add(top5Metric);

        MetricGroup firstMetric = new MetricGroup();
        firstMetric.setTitle("首位率");
        firstMetric.setUnit("%");
        firstMetric.setTrend("--");
        firstMetric.setTrendDirection("NONE");
        if (selfMetrics != null) {
            firstMetric.setValue(String.format("%.1f", selfMetrics.getFirstRate()));
            List<MetricSubItem> subItems = new ArrayList<>();
            MetricSubItem item1 = new MetricSubItem();
            item1.setLabel("首位数");
            item1.setValue(String.valueOf(selfMetrics.getFirstCount()));
            MetricSubItem item2 = new MetricSubItem();
            item2.setLabel("有效回答");
            item2.setValue(String.valueOf(validCount));
            subItems.add(item1);
            subItems.add(item2);
            firstMetric.setSubItems(subItems);
        } else {
            firstMetric.setValue("0.0");
            firstMetric.setSubItems(buildEmptySubItems());
        }
        metrics.add(firstMetric);

        MetricGroup cpmMetric = new MetricGroup();
        cpmMetric.setTitle("提及率");
        cpmMetric.setUnit("%");
        cpmMetric.setTrend("--");
        cpmMetric.setTrendDirection("NONE");
        if (selfMetrics != null) {
            cpmMetric.setValue(String.format("%.1f", selfMetrics.getMentionRate()));
            List<MetricSubItem> subItems = new ArrayList<>();
            MetricSubItem item1 = new MetricSubItem();
            item1.setLabel("提及数");
            item1.setValue(String.valueOf(selfMetrics.getMentionCount()));
            MetricSubItem item2 = new MetricSubItem();
            item2.setLabel("有效回答");
            item2.setValue(String.valueOf(validCount));
            subItems.add(item1);
            subItems.add(item2);
            cpmMetric.setSubItems(subItems);
        } else {
            cpmMetric.setValue("0.0");
            cpmMetric.setSubItems(buildEmptySubItems());
        }
        metrics.add(cpmMetric);

        return metrics;
    }

    private List<MetricSubItem> buildEmptySubItems() {
        List<MetricSubItem> items = new ArrayList<>();
        MetricSubItem item = new MetricSubItem();
        item.setLabel("暂无数据");
        item.setValue("--");
        items.add(item);
        return items;
    }

    private ExposureMetrics buildExposureMetrics(BrandMetrics selfBrandMetrics, int validCount) {
        if (selfBrandMetrics == null || validCount <= 0) {
            return ExposureMetrics.builder()
                    .mentionCount("0/0")
                    .coverageRate(0)
                    .firstRate(0)
                    .top3Rate(0)
                    .top5Rate(0)
                    .build();
        }
        int mentionCount = selfBrandMetrics.getMentionCount();
        double coverageRate = (mentionCount * 100.0) / validCount;
        double firstRate = selfBrandMetrics.getFirstRate();
        double top3Rate = selfBrandMetrics.getTop3Rate();
        double top5Rate = selfBrandMetrics.getTop5Rate();

        return ExposureMetrics.builder()
                .mentionCount(mentionCount + "/" + validCount)
                .coverageRate(Math.round(coverageRate * 10) / 10.0)
                .firstRate(Math.round(firstRate * 10) / 10.0)
                .top3Rate(Math.round(top3Rate * 10) / 10.0)
                .top5Rate(Math.round(top5Rate * 10) / 10.0)
                .build();
    }

    private BrandComparisonTable buildBrandComparisonTable(String selfBrand,
                                                           List<String> competitorBrands,
                                                           Map<String, BrandMetrics> metricsMap,
                                                           int validCount) {
        BrandComparisonTable table = new BrandComparisonTable();
        table.setTitle("曝光率对比");
        table.setTotalValidAnswers(validCount);

        List<String> columns = new ArrayList<>();
        columns.add("维度");
        columns.add(selfBrand != null ? selfBrand : "自主品牌");
        for (String comp : competitorBrands) {
            columns.add(comp);
        }
        table.setColumns(columns);

        List<ComparisonRow> rows = new ArrayList<>();

        rows.add(createComparisonRow("品牌覆盖率", selfBrand, competitorBrands, metricsMap, "mentionRate"));
        rows.add(createComparisonRow("首位率", selfBrand, competitorBrands, metricsMap, "firstRate"));
        rows.add(createComparisonRow("前三率", selfBrand, competitorBrands, metricsMap, "top3Rate"));
        rows.add(createComparisonRow("前五率", selfBrand, competitorBrands, metricsMap, "top5Rate"));

        table.setRows(rows);
        return table;
    }

    private ComparisonRow createComparisonRow(String metricName, String selfBrand,
                                              List<String> competitorBrands,
                                              Map<String, BrandMetrics> metricsMap,
                                              String rateType) {
        ComparisonRow row = new ComparisonRow();
        row.setMetric(metricName);

        List<String> values = new ArrayList<>();
        List<String> trends = new ArrayList<>();

        List<String> brands = new ArrayList<>();
        brands.add(selfBrand);
        brands.addAll(competitorBrands);

        for (String brand : brands) {
            BrandMetrics metrics = metricsMap.get(brand);
            if (metrics != null) {
                double rate;
                switch (rateType) {
                    case "firstRate": rate = metrics.getFirstRate(); break;
                    case "top3Rate": rate = metrics.getTop3Rate(); break;
                    case "top5Rate": rate = metrics.getTop5Rate(); break;
                    default: rate = metrics.getMentionRate(); break;
                }
                values.add(String.format("%.2f%%", rate));
                trends.add("—");
            } else {
                values.add("0.00%");
                trends.add("—");
            }
        }

        row.setValues(values);
        row.setTrends(trends);
        return row;
    }

    private List<ChartWidget> buildCharts(List<TaskResult> validResults,
                                          String selfBrand,
                                          List<String> competitorBrands) {
        List<ChartWidget> charts = new ArrayList<>();

        List<String> allBrands = new ArrayList<>();
        if (selfBrand != null && !selfBrand.isEmpty()) {
            allBrands.add(selfBrand);
        }
        if (competitorBrands != null) {
            allBrands.addAll(competitorBrands);
        }

        List<String> dateLabels = buildDateLabels(validResults);
        Map<String, List<TaskResult>> byDate = groupByDate(validResults);
        Set<String> platforms = validResults.stream()
                .map(TaskResult::getAiPlatform)
                .collect(Collectors.toSet());

        charts.add(createMetricChart("mention_trend", "品牌提及率趋势", "LINE", "提及率(%)",
                validResults, selfBrand, allBrands, byDate, dateLabels, platforms, "MENTION"));

        charts.add(createMetricChart("first_rate_trend", "首位率趋势", "LINE", "首位率(%)",
                validResults, selfBrand, allBrands, byDate, dateLabels, platforms, "FIRST"));

        charts.add(createMetricChart("top3_rate_trend", "前三率趋势", "BAR", "前三率(%)",
                validResults, selfBrand, allBrands, byDate, dateLabels, platforms, "TOP3"));

        charts.add(createMetricChart("top5_rate_trend", "前五率趋势", "LINE", "前五率(%)",
                validResults, selfBrand, allBrands, byDate, dateLabels, platforms, "TOP5"));

        return charts;
    }

    private ChartWidget createMetricChart(String id, String title, String type, String yAxisLabel,
                                          List<TaskResult> validResults,
                                          String selfBrand,
                                          List<String> allBrands,
                                          Map<String, List<TaskResult>> byDate,
                                          List<String> dateLabels,
                                          Set<String> platforms,
                                          String metricType) {
        ChartWidget chart = new ChartWidget();
        chart.setId(id);
        chart.setTitle(title);
        chart.setType(type);
        chart.setYAxisLabel(yAxisLabel);
        chart.setXAxis(dateLabels);

        List<ChartSeries> seriesList = new ArrayList<>();
        for (String platform : platforms) {
            ChartSeries series = new ChartSeries();
            series.setName(platform);
            series.setColor(pickColor(platform));

            List<Double> data = new ArrayList<>();
            for (String dateLabel : dateLabels) {
                List<TaskResult> dayResults = byDate.getOrDefault(dateLabel, Collections.emptyList());
                List<TaskResult> platformResults = dayResults.stream()
                        .filter(r -> platform.equals(r.getAiPlatform()))
                        .collect(Collectors.toList());
                double rate = computeBrandMetric(platformResults, selfBrand, allBrands, metricType);
                data.add(Math.round(rate * 10.0) / 10.0);
            }
            series.setData(data);
            seriesList.add(series);
        }
        chart.setSeries(seriesList);
        return chart;
    }

    private double computeBrandMetric(List<TaskResult> results, String brand,
                                      List<String> allBrands, String metricType) {
        if (results == null || results.isEmpty() || brand == null || brand.isEmpty()) {
            return 0.0;
        }
        int total = results.size();
        int count = 0;
        for (TaskResult result : results) {
            String answerText = result.getAnswerText() != null ? result.getAnswerText() : "";
            String thinkingContent = result.getThinkingContent() != null ? result.getThinkingContent() : "";
            String combinedText = answerText + "\n" + thinkingContent;

            Map<String, Integer> brandPositions = extractBrandPositions(combinedText, allBrands);
            Integer position = brandPositions.get(brand);

            boolean matched = false;
            if (position != null) {
                matched = true;
                switch (metricType) {
                    case "FIRST":
                        if (position != 1) matched = false;
                        break;
                    case "TOP3":
                        if (position > 3) matched = false;
                        break;
                    case "TOP5":
                        if (position > 5) matched = false;
                        break;
                    default:
                        break;
                }
            } else {
                if ("MENTION".equals(metricType) && containsBrandName(combinedText, brand)) {
                    matched = true;
                }
            }
            if (matched) {
                count++;
            }
        }
        return total > 0 ? (count * 100.0) / total : 0.0;
    }

    private List<String> buildDateLabels(List<TaskResult> validResults) {
        return validResults.stream()
                .map(r -> {
                    LocalDateTime t = r.getCompletedAt() != null ? r.getCompletedAt() : r.getCreatedAt();
                    if (t != null) {
                        return t.format(DateTimeFormatter.ofPattern("MM-dd"));
                    }
                    return "--";
                })
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    private Map<String, List<TaskResult>> groupByDate(List<TaskResult> validResults) {
        Map<String, List<TaskResult>> result = new LinkedHashMap<>();
        for (TaskResult r : validResults) {
            LocalDateTime t = r.getCompletedAt() != null ? r.getCompletedAt() : r.getCreatedAt();
            String label = t != null ? t.format(DateTimeFormatter.ofPattern("MM-dd")) : "--";
            result.computeIfAbsent(label, k -> new ArrayList<>()).add(r);
        }
        return result;
    }

    private List<RankingWidget> buildRankings(Map<String, BrandMetrics> metricsMap,
                                              List<TaskResult> validResults) {
        List<RankingWidget> rankings = new ArrayList<>();

        List<Map.Entry<String, BrandMetrics>> sortedByMention = metricsMap.entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue().getMentionRate(), a.getValue().getMentionRate()))
                .collect(Collectors.toList());

        RankingWidget mentionRanking = new RankingWidget();
        mentionRanking.setId("mention_ranking");
        mentionRanking.setTitle("品牌提及率排行");
        mentionRanking.setHeaders(Arrays.asList("排名", "品牌", "提及率", "趋势"));
        List<RankingItem> mentionItems = new ArrayList<>();
        int rank = 1;
        for (Map.Entry<String, BrandMetrics> entry : sortedByMention) {
            RankingItem item = new RankingItem();
            item.setRank(rank++);
            item.setName(entry.getKey());
            item.setValue(String.format("%.2f%%", entry.getValue().getMentionRate()));
            item.setTrend("—");
            mentionItems.add(item);
        }
        mentionRanking.setItems(mentionItems);
        rankings.add(mentionRanking);

        rankings.add(buildSourceRanking(validResults));

        return rankings;
    }

    private RankingWidget buildSourceRanking(List<TaskResult> validResults) {
        RankingWidget sourceRanking = new RankingWidget();
        sourceRanking.setId("source_platform_ranking");
        sourceRanking.setTitle("引用源平台TOP10");
        sourceRanking.setHeaders(Arrays.asList("排名", "网站名称", "引用次数", "趋势"));

        Map<String, Integer> sourceCountMap = new HashMap<>();
        for (TaskResult result : validResults) {
            if (result.getSourceInfo() == null || result.getSourceInfo().isEmpty()) {
                continue;
            }
            try {
                List<List<String>> sourceData = objectMapper.readValue(
                        result.getSourceInfo(), new TypeReference<List<List<String>>>() {});
                if (sourceData == null) {
                    continue;
                }
                for (List<String> item : sourceData) {
                    if (item == null || item.size() < 2) {
                        continue;
                    }
                    String url = item.get(1);
                    String siteName = extractSiteName(url);
                    if (siteName == null || siteName.isEmpty()) {
                        continue;
                    }
                    sourceCountMap.merge(siteName, 1, Integer::sum);
                }
            } catch (Exception e) {
                log.debug("解析sourceInfo失败: {}", e.getMessage());
            }
        }

        List<Map.Entry<String, Integer>> sorted = sourceCountMap.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(10)
                .collect(Collectors.toList());

        List<RankingItem> items = new ArrayList<>();
        int rank = 1;
        for (Map.Entry<String, Integer> entry : sorted) {
            RankingItem item = new RankingItem();
            item.setRank(rank++);
            item.setName(entry.getKey());
            item.setValue(String.valueOf(entry.getValue()));
            item.setTrend("—");
            items.add(item);
        }
        sourceRanking.setItems(items);
        return sourceRanking;
    }

    private String extractSiteName(String url) {
        if (url == null || url.trim().isEmpty()) {
            return null;
        }
        try {
            String hostname = new java.net.URI(url.trim()).getHost();
            if (hostname == null || hostname.isEmpty()) {
                return null;
            }
            if (hostname.startsWith("www.")) {
                hostname = hostname.substring(4);
            }
            return hostname;
        } catch (Exception e) {
            log.debug("URL解析失败: {}", e.getMessage());
            return null;
        }
    }

    private AiSummary buildAiSummary(Task task, List<TaskResult> results,
                                     Map<String, BrandMetrics> metricsMap,
                                     String selfBrand, List<String> competitorBrands,
                                     int validCount) {
        AiSummary summary = new AiSummary();

        if (aiEnabled && aiApiKey != null && !aiApiKey.isEmpty() && !"your-api-key-here".equals(aiApiKey)) {
            try {
                String aiContent = callAiForSummary(task, results, metricsMap, selfBrand, competitorBrands, validCount);
                summary.setContent(aiContent);
                summary.setHighlights(extractHighlightsFromContent(aiContent, metricsMap, selfBrand));
                summary.setSuggestions(extractSuggestionsFromContent(aiContent, metricsMap, selfBrand));
            } catch (Exception e) {
                log.error("AI总结生成失败，使用默认总结", e);
                summary.setContent(buildFallbackSummary(metricsMap, selfBrand, validCount));
                summary.setHighlights(Collections.emptyList());
                summary.setSuggestions(Collections.emptyList());
            }
        } else {
            summary.setContent(buildFallbackSummary(metricsMap, selfBrand, validCount));
            summary.setHighlights(Collections.emptyList());
            summary.setSuggestions(Collections.emptyList());
        }

        return summary;
    }

    private String buildFallbackSummary(Map<String, BrandMetrics> metricsMap, String selfBrand, int validCount) {
        StringBuilder sb = new StringBuilder();
        BrandMetrics selfMetrics = metricsMap.get(selfBrand);

        if (selfMetrics != null && validCount > 0) {
            sb.append("本次监测共收集 ").append(validCount).append(" 条有效回答。");
            sb.append("品牌「").append(selfBrand != null ? selfBrand : "自主品牌").append("」");
            sb.append("在AI平台的覆盖率为 ").append(String.format("%.1f%%", selfMetrics.getMentionRate())).append("。");
            sb.append("首位率 ").append(String.format("%.1f%%", selfMetrics.getFirstRate())).append("，");
            sb.append("前三率 ").append(String.format("%.1f%%", selfMetrics.getTop3Rate())).append("，");
            sb.append("前五率 ").append(String.format("%.1f%%", selfMetrics.getTop5Rate())).append("。");

            List<Map.Entry<String, BrandMetrics>> competitors = metricsMap.entrySet().stream()
                    .filter(e -> !e.getKey().equals(selfBrand))
                    .sorted((a, b) -> Double.compare(b.getValue().getMentionRate(), a.getValue().getMentionRate()))
                    .collect(Collectors.toList());

            if (!competitors.isEmpty()) {
                Map.Entry<String, BrandMetrics> top = competitors.get(0);
                double gap = top.getValue().getMentionRate() - selfMetrics.getMentionRate();
                if (gap > 0) {
                    sb.append("在品牌覆盖率方面，").append(top.getKey()).append(" 领先 ")
                            .append(String.format("%.1f%%", gap)).append("。");
                } else if (gap < 0) {
                    sb.append("品牌覆盖率领先竞品 ").append(top.getKey())
                            .append(" ").append(String.format("%.1f%%", Math.abs(gap))).append("。");
                }
            }
        } else {
            sb.append("暂无足够数据生成分析总结。");
        }

        return sb.toString();
    }

    private List<String> extractHighlightsFromContent(String content,
                                                      Map<String, BrandMetrics> metricsMap,
                                                      String selfBrand) {
        List<String> highlights = new ArrayList<>();
        BrandMetrics selfMetrics = metricsMap.get(selfBrand);
        if (selfMetrics != null) {
            highlights.add(String.format("品牌覆盖率 %.1f%%（%d/%d）",
                    selfMetrics.getMentionRate(), selfMetrics.getMentionCount(), selfMetrics.getTotalAnswers()));
            highlights.add(String.format("首位率 %.1f%%，前三率 %.1f%%，前五率 %.1f%%",
                    selfMetrics.getFirstRate(), selfMetrics.getTop3Rate(), selfMetrics.getTop5Rate()));
        }
        return highlights;
    }

    private List<String> extractSuggestionsFromContent(String content,
                                                      Map<String, BrandMetrics> metricsMap,
                                                      String selfBrand) {
        List<String> suggestions = new ArrayList<>();
        BrandMetrics selfMetrics = metricsMap.get(selfBrand);
        if (selfMetrics != null) {
            if (selfMetrics.getFirstRate() < 20) {
                suggestions.add("首位率偏低，建议优化品牌推荐内容的排序策略");
            }
            if (selfMetrics.getTop3Rate() < 40) {
                suggestions.add("前三率有提升空间，建议加强品牌核心卖点的表达");
            }
            if (suggestions.isEmpty()) {
                suggestions.add("当前指标表现良好，建议持续监测并优化");
            }
        }
        return suggestions;
    }

    private String callAiForSummary(Task task, List<TaskResult> results,
                                    Map<String, BrandMetrics> metricsMap,
                                    String selfBrand, List<String> competitorBrands,
                                    int validCount) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一名专业的品牌GEO分析专家。请根据以下数据生成一份品牌分析总结。\n\n");
        prompt.append("任务标题：").append(task.getTitle() != null ? task.getTitle() : "").append("\n");
        prompt.append("自主品牌：").append(selfBrand != null ? selfBrand : "").append("\n");
        prompt.append("竞对品牌：").append(String.join("、", competitorBrands)).append("\n");
        prompt.append("有效回答数：").append(validCount).append("\n\n");

        prompt.append("【GEO指标数据】\n");
        for (Map.Entry<String, BrandMetrics> entry : metricsMap.entrySet()) {
            BrandMetrics m = entry.getValue();
            prompt.append(String.format("%s: 提及率%.1f%%(%d/%d), 首位率%.1f%%, 前三率%.1f%%, 前五率%.1f%%\n",
                    entry.getKey(),
                    m.getMentionRate(), m.getMentionCount(), m.getTotalAnswers(),
                    m.getFirstRate(), m.getTop3Rate(), m.getTop5Rate()));
        }

        prompt.append("\n【AI回答原文摘要】\n");
        for (TaskResult r : results.stream().filter(r -> ResultStatus.SUCCESS.name().equals(r.getStatus())).limit(5).collect(Collectors.toList())) {
            prompt.append("\n--- 平台：").append(r.getAiPlatform())
                    .append(" | 问题：").append(r.getQuestionText()).append(" ---\n");
            if (r.getThinkingContent() != null && !r.getThinkingContent().isEmpty()) {
                String thinking = r.getThinkingContent().length() > 300
                        ? r.getThinkingContent().substring(0, 300) + "..."
                        : r.getThinkingContent();
                prompt.append("思考：").append(thinking).append("\n");
            }
            if (r.getAnswerText() != null && !r.getAnswerText().isEmpty()) {
                String answer = r.getAnswerText().length() > 300
                        ? r.getAnswerText().substring(0, 300) + "..."
                        : r.getAnswerText();
                prompt.append("回答：").append(answer).append("\n");
            }
        }

        prompt.append("\n请用中文生成品牌分析总结，包含：\n");
        prompt.append("1. 自主品牌在各AI平台的GEO表现概述（覆盖率、首位率、前三率、前五率）\n");
        prompt.append("2. 与竞对品牌的对比分析\n");
        prompt.append("3. 关键发现\n");
        prompt.append("4. 改进建议\n");
        prompt.append("\n请控制在500字以内。");

        try {
            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("model", aiModel);

            List<Map<String, String>> messages = new ArrayList<>();
            Map<String, String> systemMsg = new HashMap<>();
            systemMsg.put("role", "system");
            systemMsg.put("content", "你是一名专业的品牌GEO（生成式引擎优化）分析专家，擅长分析AI对品牌的推荐排序表现。");
            messages.add(systemMsg);

            Map<String, String> userMsg = new HashMap<>();
            userMsg.put("role", "user");
            userMsg.put("content", prompt.toString());
            messages.add(userMsg);

            requestBody.put("messages", messages);
            requestBody.put("max_tokens", 2000);
            requestBody.put("temperature", 0.7);

            String url = aiApiEndpoint + (aiApiEndpoint.endsWith("/") ? "" : "/") + "chat/completions";
            String body = objectMapper.writeValueAsString(requestBody);

            HttpResponse response = HttpRequest.post(url)
                    .header("Authorization", "Bearer " + aiApiKey)
                    .header("Content-Type", "application/json")
                    .body(body)
                    .timeout(aiTimeoutSeconds * 1000)
                    .execute();

            if (response.isOk()) {
                Map<String, Object> responseMap = objectMapper.readValue(response.body(), Map.class);
                List<Map<String, Object>> choices = (List<Map<String, Object>>) responseMap.get("choices");
                if (choices != null && !choices.isEmpty()) {
                    Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
                    return (String) message.get("content");
                }
            } else {
                log.error("AI API调用失败: status={}, body={}", response.getStatus(), response.body());
            }
        } catch (Exception e) {
            log.error("调用AI API异常", e);
        }

        return buildFallbackSummary(metricsMap, selfBrand, validCount);
    }

    private String buildPeriodLabel(Task task) {
        if (task.getCreatedAt() != null) {
            return task.getCreatedAt().format(DateTimeFormatter.ofPattern("yyyy年MM月"));
        }
        return "全部时间";
    }

    private String pickColor(String platform) {
        Map<String, String> colorMap = new HashMap<>();
        colorMap.put("doubao", "#EE6666");
        colorMap.put("doubao_app", "#F4A6A0");
        colorMap.put("deepseek", "#91CC75");
        colorMap.put("deepseek_app", "#B5E6A8");
        colorMap.put("qianwen", "#FC8452");
        colorMap.put("qianwen_app", "#FDB396");
        colorMap.put("tencent", "#EA7CCC");
        colorMap.put("tencent_app", "#F2BFE0");
        colorMap.put("kimi", "#3BA272");
        colorMap.put("kimi_app", "#7FCBA4");
        colorMap.put("wenxin", "#5470C6");
        colorMap.put("wenxin_app", "#8FA5D9");

        return colorMap.getOrDefault(platform, "#60A5FA");
    }
}