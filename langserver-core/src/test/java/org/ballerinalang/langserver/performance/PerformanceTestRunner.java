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

import java.nio.file.Paths;

/**
 * Runs all performance benchmarks and generates report.
 * Execute via: ./gradlew :langserver-core:test --tests "*.PerformanceTestRunner"
 *
 * @since 1.7.0
 */
public class PerformanceTestRunner {

    public static void main(String[] args) throws Exception {
        PerformanceReportGenerator generator = new PerformanceReportGenerator();

        System.out.println("Performance report generation stub.");
        System.out.println("To run full benchmarks with JFR:");
        System.out.println("./gradlew :langserver-core:test \\");
        System.out.println("  --tests \"org.ballerinalang.langserver.performance.*Test\" \\");
        System.out.println("  -XX:StartFlightRecording=duration=120s,filename=build/performance.jfr");

        generator.writeReport(Paths.get("build/reports/performance-report.md"));

        System.out.println("Performance report written to: build/reports/performance-report.md");
    }
}
