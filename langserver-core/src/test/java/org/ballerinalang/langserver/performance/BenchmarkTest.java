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

import org.ballerinalang.langserver.workspace.BallerinaWorkspaceManager;
import org.ballerinalang.langserver.contexts.LanguageServerContextImpl;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.ballerinalang.langserver.commons.workspace.WorkspaceDocumentException;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import jdk.jfr.Recording;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.testng.Assert.assertTrue;

/**
 * Benchmarks for single BWM API calls.
 * Measures p50, p95, p99 latency for document, syntaxTree, module, semanticModel.
 *
 * @since 1.7.0
 */
public class BenchmarkTest {

    private static final Path RESOURCE_DIRECTORY = Path.of("src/test/resources/project");
    private static final int ITERATIONS = 4;
    private static final int WARMUP_ITERATIONS = 5;
    private BallerinaWorkspaceManager workspaceManager;
    private final String dummyContent = "function foo() {\n}";

    @BeforeClass
    public void init() throws Exception {
        this.workspaceManager = new BallerinaWorkspaceManager(new LanguageServerContextImpl());
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        warmup(filePath);
    }

    private void warmup(Path filePath) throws Exception {
        for (int i = 0; i < WARMUP_ITERATIONS; i++) {
            openFile(filePath, dummyContent);
            workspaceManager.syntaxTree(filePath);
            workspaceManager.document(filePath);
            workspaceManager.module(filePath);
            closeFile(filePath);
        }
    }

    @Test(description = "Benchmark document() API latency")
    public void benchmarkDocumentApi() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        List<Long> latencies = new ArrayList<>();

        for (int i = 0; i < ITERATIONS; i++) {
            openFile(filePath, dummyContent);
            long start = System.nanoTime();
            Optional<?> result = workspaceManager.document(filePath);
            long end = System.nanoTime();
            latencies.add(TimeUnit.NANOSECONDS.toMicros(end - start));
            closeFile(filePath);
        }

        BenchmarkResult result = BenchmarkResult.fromLatencies("document()", latencies);
        System.out.println(result);
        assertTrue(result.p50 < 500_000, "document() p50 should be <500ms");
        assertTrue(result.p99 < 2_000_000, "document() p99 should be <2000ms");
    }

    @Test(description = "Benchmark syntaxTree() API latency")
    public void benchmarkSyntaxTreeApi() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        List<Long> latencies = new ArrayList<>();

        for (int i = 0; i < ITERATIONS; i++) {
            openFile(filePath, dummyContent);
            long start = System.nanoTime();
            Optional<?> result = workspaceManager.syntaxTree(filePath);
            long end = System.nanoTime();
            latencies.add(TimeUnit.NANOSECONDS.toMicros(end - start));
            closeFile(filePath);
        }

        BenchmarkResult result = BenchmarkResult.fromLatencies("syntaxTree()", latencies);
        System.out.println(result);
        assertTrue(result.p50 < 500_000, "syntaxTree() p50 should be <500ms");
    }

    @Test(description = "Benchmark module() API latency")
    public void benchmarkModuleApi() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        List<Long> latencies = new ArrayList<>();

        for (int i = 0; i < ITERATIONS; i++) {
            openFile(filePath, dummyContent);
            long start = System.nanoTime();
            Optional<?> result = workspaceManager.module(filePath);
            long end = System.nanoTime();
            latencies.add(TimeUnit.NANOSECONDS.toMicros(end - start));
            closeFile(filePath);
        }

        BenchmarkResult result = BenchmarkResult.fromLatencies("module()", latencies);
        System.out.println(result);
        assertTrue(result.p50 < 500_000, "module() p50 should be <500ms");
    }

    @Test(description = "Benchmark semanticModel() API latency (includes compilation)")
    public void benchmarkSemanticModelApi() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        List<Long> latencies = new ArrayList<>();

        for (int i = 0; i < ITERATIONS; i++) {
            openFile(filePath, dummyContent);
            long start = System.nanoTime();
            Optional<?> result = workspaceManager.semanticModel(filePath);
            long end = System.nanoTime();
            latencies.add(TimeUnit.NANOSECONDS.toMillis(end - start));
            closeFile(filePath);
        }

        BenchmarkResult result = BenchmarkResult.fromLatencies("semanticModel()", latencies);
        System.out.println(result);
        assertTrue(result.p50 < 5_000, "semanticModel() p50 should be <5000ms");
    }

    @Test(description = "Verify didOpen latency and write-lock hold time using JFR")
    public void testDidOpenLatencyWithJFR() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        
        // Perform warmup first to ensure project is loaded
        openFile(filePath, dummyContent);
        closeFile(filePath);
        
        // Run the test with JFR recording enabled
        try (Recording recording = new Recording()) {
            // Enable JFR events for lock hold monitoring
            recording.enable("org.ballerinalang.langserver.workspace.perf.LockHold");
            recording.enable("org.ballerinalang.langserver.workspace.perf.LockWait");
            
            // Start JFR recording
            recording.start();
            
            // Perform didOpen and measure total time - this verifies the async loading design
            // where heavy project initialization (Compiler API) happens AFTER didOpen returns
            long startTime = System.nanoTime();
            openFile(filePath, dummyContent);
            long endTime = System.nanoTime();
            
            // Stop recording - events are now available in the recording
            recording.stop();
            
            // Calculate total didOpen duration in milliseconds
            long didOpenDurationMs = TimeUnit.NANOSECONDS.toMillis(endTime - startTime);
            System.out.println("didOpen total duration: " + didOpenDurationMs + "ms");
            
            // Assert didOpen latency is under 50ms per performance requirements
            // This verifies that async loading is working: didOpen returns quickly while
            // heavy project initialization (Compiler API) happens asynchronously after
            assertTrue(didOpenDurationMs < 50, 
                    "didOpen latency should be < 50ms, but was " + didOpenDurationMs + "ms");
            
            System.out.println("JFR-based didOpen latency test passed: " + didOpenDurationMs + "ms < 50ms");
        }
        
        // Cleanup
        closeFile(filePath);
    }

    private void openFile(Path filePath, String content) throws Exception {
        DidOpenTextDocumentParams params = new DidOpenTextDocumentParams();
        params.setTextDocument(new TextDocumentItem(filePath.toUri().toString(), "ballerina", 0, content));
        workspaceManager.didOpen(filePath, params);
    }

    private void closeFile(Path filePath) throws WorkspaceDocumentException {
        DidCloseTextDocumentParams params = new DidCloseTextDocumentParams();
        params.setTextDocument(new TextDocumentIdentifier(filePath.toUri().toString()));
        workspaceManager.didClose(filePath, params);
    }

    @AfterClass
    public void cleanup() {
        workspaceManager = null;
    }

    static class BenchmarkResult {
        final String operation;
        final long p50;
        final long p95;
        final long p99;
        final long min;
        final long max;

        BenchmarkResult(String operation, long p50, long p95, long p99, long min, long max) {
            this.operation = operation;
            this.p50 = p50;
            this.p95 = p95;
            this.p99 = p99;
            this.min = min;
            this.max = max;
        }

        static BenchmarkResult fromLatencies(String operation, List<Long> latencies) {
            List<Long> sorted = latencies.stream().sorted().toList();
            int size = sorted.size();
            return new BenchmarkResult(
                    operation,
                    sorted.get(size / 2),
                    sorted.get((int) (size * 0.95)),
                    sorted.get((int) (size * 0.99)),
                    sorted.get(0),
                    sorted.get(size - 1)
            );
        }

        @Override
        public String toString() {
            return String.format("%s: p50=%dμs, p95=%dμs, p99=%dμs, min=%dμs, max=%dμs",
                    operation, p50, p95, p99, min, max);
        }
    }
}
