/*
 *  Copyright (c) 2026, WSO2 LLC. (https://www.wso2.com) All Rights Reserved.
 *
 *  WSO2 LLC. licenses this file to you under the Apache License,
 *  Version 2.0 (the "License"); you may not use this file except
 *  in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing,
 *  software distributed under the License is distributed on an
 *  "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 *  KIND, either express or implied. See the License for the
 *  specific language governing permissions and limitations
 *  under the License.
 */
package org.ballerinalang.langserver.performance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Generates performance benchmark report from collected metrics.
 * Outputs to langserver-core/build/reports/performance-report.md
 *
 * @since 1.7.0
 */
public final class PerformanceReportGenerator {

    private final Map<String, List<Long>> operationLatencies = new TreeMap<>();
    private final Map<String, String> operationNotes = new TreeMap<>();
    private final List<String> bottleneckFindings = new ArrayList<>();
    private final List<String> recommendations = new ArrayList<>();

    public void recordLatency(String operation, long latencyMicros) {
        operationLatencies.computeIfAbsent(operation, k -> new ArrayList<>()).add(latencyMicros);
    }

    public void addNote(String operation, String note) {
        operationNotes.put(operation, note);
    }

    public void addBottleneckFinding(String finding) {
        bottleneckFindings.add(finding);
    }

    public void addRecommendation(String recommendation) {
        recommendations.add(recommendation);
    }

    public PercentileStats calculatePercentiles(String operation) {
        List<Long> latencies = operationLatencies.get(operation);
        if (latencies == null || latencies.isEmpty()) {
            return new PercentileStats(0, 0, 0, 0, 0);
        }
        List<Long> sorted = latencies.stream().sorted().toList();
        int size = sorted.size();
        return new PercentileStats(
                sorted.get(size / 2),
                sorted.get((int) (size * 0.95)),
                sorted.get((int) (size * 0.99)),
                sorted.get(0),
                sorted.get(size - 1)
        );
    }

    public String generateReport() {
        StringBuilder sb = new StringBuilder();

        sb.append("# BallerinaWorkspaceManager Performance Report\n\n");
        sb.append("Generated: ").append(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)).append("\n\n");

        sb.append("---\n\n");

        sb.append("## Executive Summary\n\n");
        if (!bottleneckFindings.isEmpty()) {
            for (String finding : bottleneckFindings) {
                sb.append("- ").append(finding).append("\n");
            }
        } else {
            sb.append("No significant bottlenecks identified.\n");
        }
        sb.append("\n");

        sb.append("## Methodology\n\n");
        sb.append("- Benchmark iterations: 20 per operation\n");
        sb.append("- Warmup iterations: 5\n");
        sb.append("- JFR enabled for lock analysis\n");
        sb.append("- Test fixtures: myproject (build project), single-file, workspace-projects\n\n");

        sb.append("## Latency Percentiles\n\n");
        sb.append("| Operation | p50 (μs) | p95 (μs) | p99 (μs) | Min (μs) | Max (μs) | Notes |\n");
        sb.append("|-----------|----------|----------|----------|----------|----------|-------|\n");
        for (Map.Entry<String, List<Long>> entry : operationLatencies.entrySet()) {
            PercentileStats stats = calculatePercentiles(entry.getKey());
            String notes = operationNotes.getOrDefault(entry.getKey(), "");
            sb.append(String.format("| %s | %d | %d | %d | %d | %d | %s |\n",
                    entry.getKey(), stats.p50, stats.p95, stats.p99, stats.min, stats.max, notes));
        }
        sb.append("\n");

        sb.append("## Bottleneck Analysis\n\n");
        sb.append("### Lock Wait Time\n\n");
        sb.append("_To be filled from JFR analysis_\n\n");
        sb.append("### Compilation Time\n\n");
        sb.append("_To be filled from CompilationTimeEvent JFR_\n\n");
        sb.append("### BWM Logic Time\n\n");
        sb.append("_Derived: Total - Lock Wait - Compilation_\n\n");

        sb.append("## GC Correlation\n\n");
        sb.append("_JFR GC events to be analyzed for outliers_\n\n");

        sb.append("## Recommendations\n\n");
        sb.append("| Priority | Recommendation | Expected Impact |\n");
        sb.append("|----------|----------------|------------------|\n");
        if (recommendations.isEmpty()) {
            sb.append("| 1 | No optimizations identified | N/A |\n");
        } else {
            int priority = 1;
            for (String rec : recommendations) {
                sb.append("| ").append(priority++).append(" | ").append(rec).append(" | Analysis needed |\n");
            }
        }
        sb.append("\n");

        sb.append("---\n\n");
        sb.append("*Report generated by PerformanceReportGenerator*\n");

        return sb.toString();
    }

    public void writeReport(Path outputPath) throws IOException {
        Files.createDirectories(outputPath.getParent());
        Files.writeString(outputPath, generateReport());
    }

    public static class PercentileStats {
        public final long p50;
        public final long p95;
        public final long p99;
        public final long min;
        public final long max;

        public PercentileStats(long p50, long p95, long p99, long min, long max) {
            this.p50 = p50;
            this.p95 = p95;
            this.p99 = p99;
            this.min = min;
            this.max = max;
        }
    }
}
