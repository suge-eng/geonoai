package com.geo.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class AnalysisReportResponse {

    private String taskNo;
    private String title;
    private String brandName;
    String periodLabel;
    private LocalDateTime reportDate;
    private String status;
    private Integer totalQuestions;
    private Integer totalPlatforms;
    private Integer totalResults;
    private Integer completedResults;

    private MetricGroup topMetrics;
    private List<MetricGroup> sideMetrics;
    private List<ChartWidget> charts;
    private List<RankingWidget> rankings;
    private AiSummary aiSummary;
    private BrandComparisonTable brandComparison;
    private ExposureMetrics exposureMetrics;

    public String getTaskNo() { return taskNo; }
    public void setTaskNo(String taskNo) { this.taskNo = taskNo; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBrandName() { return brandName; }
    public void setBrandName(String brandName) { this.brandName = brandName; }
    public String getPeriodLabel() { return periodLabel; }
    public void setPeriodLabel(String periodLabel) { this.periodLabel = periodLabel; }
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    public LocalDateTime getReportDate() { return reportDate; }
    public void setReportDate(LocalDateTime reportDate) { this.reportDate = reportDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getTotalQuestions() { return totalQuestions; }
    public void setTotalQuestions(Integer totalQuestions) { this.totalQuestions = totalQuestions; }
    public Integer getTotalPlatforms() { return totalPlatforms; }
    public void setTotalPlatforms(Integer totalPlatforms) { this.totalPlatforms = totalPlatforms; }
    public Integer getTotalResults() { return totalResults; }
    public void setTotalResults(Integer totalResults) { this.totalResults = totalResults; }
    public Integer getCompletedResults() { return completedResults; }
    public void setCompletedResults(Integer completedResults) { this.completedResults = completedResults; }
    public MetricGroup getTopMetrics() { return topMetrics; }
    public void setTopMetrics(MetricGroup topMetrics) { this.topMetrics = topMetrics; }
    public List<MetricGroup> getSideMetrics() { return sideMetrics; }
    public void setSideMetrics(List<MetricGroup> sideMetrics) { this.sideMetrics = sideMetrics; }
    public List<ChartWidget> getCharts() { return charts; }
    public void setCharts(List<ChartWidget> charts) { this.charts = charts; }
    public List<RankingWidget> getRankings() { return rankings; }
    public void setRankings(List<RankingWidget> rankings) { this.rankings = rankings; }
    public AiSummary getAiSummary() { return aiSummary; }
    public void setAiSummary(AiSummary aiSummary) { this.aiSummary = aiSummary; }
    public BrandComparisonTable getBrandComparison() { return brandComparison; }
    public void setBrandComparison(BrandComparisonTable brandComparison) { this.brandComparison = brandComparison; }
    public ExposureMetrics getExposureMetrics() { return exposureMetrics; }
    public void setExposureMetrics(ExposureMetrics exposureMetrics) { this.exposureMetrics = exposureMetrics; }

    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private final AnalysisReportResponse resp = new AnalysisReportResponse();
        public Builder taskNo(String taskNo) { resp.taskNo = taskNo; return this; }
        public Builder title(String title) { resp.title = title; return this; }
        public Builder brandName(String brandName) { resp.brandName = brandName; return this; }
        public Builder periodLabel(String periodLabel) { resp.periodLabel = periodLabel; return this; }
        public Builder reportDate(LocalDateTime reportDate) { resp.reportDate = reportDate; return this; }
        public Builder status(String status) { resp.status = status; return this; }
        public Builder totalQuestions(Integer totalQuestions) { resp.totalQuestions = totalQuestions; return this; }
        public Builder totalPlatforms(Integer totalPlatforms) { resp.totalPlatforms = totalPlatforms; return this; }
        public Builder totalResults(Integer totalResults) { resp.totalResults = totalResults; return this; }
        public Builder completedResults(Integer completedResults) { resp.completedResults = completedResults; return this; }
        public Builder topMetrics(MetricGroup topMetrics) { resp.topMetrics = topMetrics; return this; }
        public Builder sideMetrics(List<MetricGroup> sideMetrics) { resp.sideMetrics = sideMetrics; return this; }
        public Builder charts(List<ChartWidget> charts) { resp.charts = charts; return this; }
        public Builder rankings(List<RankingWidget> rankings) { resp.rankings = rankings; return this; }
        public Builder aiSummary(AiSummary aiSummary) { resp.aiSummary = aiSummary; return this; }
        public Builder brandComparison(BrandComparisonTable brandComparison) { resp.brandComparison = brandComparison; return this; }
        public Builder exposureMetrics(ExposureMetrics exposureMetrics) { resp.exposureMetrics = exposureMetrics; return this; }
        public AnalysisReportResponse build() { return resp; }
    }

    public static class MetricGroup {
        private String title;
        private String value;
        private String subValue;
        private String unit;
        private String trend;
        private String trendDirection;
        private List<MetricSubItem> subItems;
        private Map<String, String> extra;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public String getSubValue() { return subValue; }
        public void setSubValue(String subValue) { this.subValue = subValue; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit = unit; }
        public String getTrend() { return trend; }
        public void setTrend(String trend) { this.trend = trend; }
        public String getTrendDirection() { return trendDirection; }
        public void setTrendDirection(String trendDirection) { this.trendDirection = trendDirection; }
        public List<MetricSubItem> getSubItems() { return subItems; }
        public void setSubItems(List<MetricSubItem> subItems) { this.subItems = subItems; }
        public Map<String, String> getExtra() { return extra; }
        public void setExtra(Map<String, String> extra) { this.extra = extra; }
    }

    public static class MetricSubItem {
        private String label;
        private String value;
        private String percentage;

        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public String getPercentage() { return percentage; }
        public void setPercentage(String percentage) { this.percentage = percentage; }
    }

    public static class ChartWidget {
        private String id;
        private String title;
        private String type;
        private String yAxisLabel;
        private List<String> xAxis;
        private List<ChartSeries> series;
        private Map<String, String> extraConfig;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getYAxisLabel() { return yAxisLabel; }
        public void setYAxisLabel(String yAxisLabel) { this.yAxisLabel = yAxisLabel; }
        public List<String> getXAxis() { return xAxis; }
        public void setXAxis(List<String> xAxis) { this.xAxis = xAxis; }
        public List<ChartSeries> getSeries() { return series; }
        public void setSeries(List<ChartSeries> series) { this.series = series; }
        public Map<String, String> getExtraConfig() { return extraConfig; }
        public void setExtraConfig(Map<String, String> extraConfig) { this.extraConfig = extraConfig; }
    }

    public static class ChartSeries {
        private String name;
        private String color;
        private List<Double> data;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getColor() { return color; }
        public void setColor(String color) { this.color = color; }
        public List<Double> getData() { return data; }
        public void setData(List<Double> data) { this.data = data; }
    }

    public static class RankingWidget {
        private String id;
        private String title;
        private List<String> headers;
        private List<RankingItem> items;

        public String getId() { return id; }
        public void setId(String id) { this.id = id; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public List<String> getHeaders() { return headers; }
        public void setHeaders(List<String> headers) { this.headers = headers; }
        public List<RankingItem> getItems() { return items; }
        public void setItems(List<RankingItem> items) { this.items = items; }
    }

    public static class RankingItem {
        private Integer rank;
        private String name;
        private String value;
        private String trend;
        private Map<String, String> columns;

        public Integer getRank() { return rank; }
        public void setRank(Integer rank) { this.rank = rank; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getValue() { return value; }
        public void setValue(String value) { this.value = value; }
        public String getTrend() { return trend; }
        public void setTrend(String trend) { this.trend = trend; }
        public Map<String, String> getColumns() { return columns; }
        public void setColumns(Map<String, String> columns) { this.columns = columns; }
    }

    public static class AiSummary {
        private String content;
        private List<String> highlights;
        private List<String> suggestions;

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
        public List<String> getHighlights() { return highlights; }
        public void setHighlights(List<String> highlights) { this.highlights = highlights; }
        public List<String> getSuggestions() { return suggestions; }
        public void setSuggestions(List<String> suggestions) { this.suggestions = suggestions; }
    }

    public static class BrandComparisonTable {
        private String title;
        private List<String> columns;
        private List<ComparisonRow> rows;
        private int totalValidAnswers;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public List<String> getColumns() { return columns; }
        public void setColumns(List<String> columns) { this.columns = columns; }
        public List<ComparisonRow> getRows() { return rows; }
        public void setRows(List<ComparisonRow> rows) { this.rows = rows; }
        public int getTotalValidAnswers() { return totalValidAnswers; }
        public void setTotalValidAnswers(int totalValidAnswers) { this.totalValidAnswers = totalValidAnswers; }
    }

    public static class ComparisonRow {
        private String metric;
        private List<String> values;
        private List<String> trends;

        public String getMetric() { return metric; }
        public void setMetric(String metric) { this.metric = metric; }
        public List<String> getValues() { return values; }
        public void setValues(List<String> values) { this.values = values; }
        public List<String> getTrends() { return trends; }
        public void setTrends(List<String> trends) { this.trends = trends; }
    }

    public static class ExposureMetrics {
        private String mentionCount;
        private double coverageRate;
        private double firstRate;
        private double top3Rate;
        private double top5Rate;

        public String getMentionCount() { return mentionCount; }
        public void setMentionCount(String mentionCount) { this.mentionCount = mentionCount; }
        public double getCoverageRate() { return coverageRate; }
        public void setCoverageRate(double coverageRate) { this.coverageRate = coverageRate; }
        public double getFirstRate() { return firstRate; }
        public void setFirstRate(double firstRate) { this.firstRate = firstRate; }
        public double getTop3Rate() { return top3Rate; }
        public void setTop3Rate(double top3Rate) { this.top3Rate = top3Rate; }
        public double getTop5Rate() { return top5Rate; }
        public void setTop5Rate(double top5Rate) { this.top5Rate = top5Rate; }

        public static Builder builder() { return new Builder(); }

        public static class Builder {
            private final ExposureMetrics metrics = new ExposureMetrics();
            public Builder mentionCount(String mentionCount) { metrics.mentionCount = mentionCount; return this; }
            public Builder coverageRate(double coverageRate) { metrics.coverageRate = coverageRate; return this; }
            public Builder firstRate(double firstRate) { metrics.firstRate = firstRate; return this; }
            public Builder top3Rate(double top3Rate) { metrics.top3Rate = top3Rate; return this; }
            public Builder top5Rate(double top5Rate) { metrics.top5Rate = top5Rate; return this; }
            public ExposureMetrics build() { return metrics; }
        }
    }
}