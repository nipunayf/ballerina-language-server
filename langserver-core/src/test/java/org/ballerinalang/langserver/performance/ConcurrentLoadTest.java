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
import org.ballerinalang.langserver.commons.workspace.WorkspaceDocumentException;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.testng.Assert.assertTrue;

/**
 * Concurrent load tests simulating realistic LSP workload.
 * Tests mixed reader/writer scenarios per D-02.
 *
 * @since 1.7.0
 */
public class ConcurrentLoadTest {

    private static final Path RESOURCE_DIRECTORY = Path.of("src/test/resources/project");
    private static final int READER_COUNT = 10;
    private static final int ITERATIONS = 100;
    private BallerinaWorkspaceManager workspaceManager;

    @BeforeClass
    public void init() {
        this.workspaceManager = new BallerinaWorkspaceManager(new LanguageServerContextImpl());
    }

    @Test(description = "Test concurrent reads with single writer (mixed load per D-02)")
    public void testMixedReaderWriterLoad() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        String initialContent = "function foo() {\n}";
        openFile(filePath, initialContent);

        ExecutorService executor = Executors.newFixedThreadPool(READER_COUNT + 1);
        CyclicBarrier barrier = new CyclicBarrier(READER_COUNT + 1);
        CountDownLatch writersDone = new CountDownLatch(ITERATIONS);

        List<Future<Long>> readerFutures = new ArrayList<>();
        AtomicLong totalReadLatency = new AtomicLong(0);
        AtomicLong readCount = new AtomicLong(0);
        AtomicLong totalWriteLatency = new AtomicLong(0);
        AtomicLong writeCount = new AtomicLong(0);

        for (int i = 0; i < READER_COUNT; i++) {
            readerFutures.add(executor.submit(() -> {
                try {
                    barrier.await();
                    long localLatency = 0;
                    for (int j = 0; j < ITERATIONS; j++) {
                        long start = System.nanoTime();
                        workspaceManager.syntaxTree(filePath);
                        localLatency += System.nanoTime() - start;
                        readCount.incrementAndGet();
                        barrier.await();
                    }
                    totalReadLatency.addAndGet(localLatency);
                    return localLatency;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }

        executor.submit(() -> {
            try {
                for (int i = 0; i < ITERATIONS; i++) {
                    barrier.await();
                    long start = System.nanoTime();
                    didChange(filePath, "function foo" + i + "() {\n}");
                    totalWriteLatency.addAndGet(System.nanoTime() - start);
                    writeCount.incrementAndGet();
                    writersDone.countDown();
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        writersDone.await(60, TimeUnit.SECONDS);

        double avgReadLatencyMs = totalReadLatency.get() / (double) readCount.get() / 1_000_000;
        System.out.printf("Avg read latency: %.2fms%n", avgReadLatencyMs);
        assertTrue(avgReadLatencyMs < 500, "Read latency under mixed load should be <500ms");

        executor.shutdown();
    }

    @Test(description = "Test concurrent semanticModel calls (compilation contention)")
    public void testConcurrentSemanticModelCalls() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        openFile(filePath, "function foo() {\n}");

        ExecutorService executor = Executors.newFixedThreadPool(READER_COUNT);
        CyclicBarrier barrier = new CyclicBarrier(READER_COUNT);
        List<Future<Long>> futures = new ArrayList<>();

        for (int i = 0; i < READER_COUNT; i++) {
            futures.add(executor.submit(() -> {
                try {
                    barrier.await();
                    long start = System.nanoTime();
                    workspaceManager.semanticModel(filePath);
                    return System.nanoTime() - start;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }

        for (Future<Long> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }

        executor.shutdown();
    }

    private void openFile(Path filePath, String content) throws Exception {
        DidOpenTextDocumentParams params = new DidOpenTextDocumentParams();
        params.setTextDocument(new TextDocumentItem(filePath.toUri().toString(), "ballerina", 0, content));
        workspaceManager.didOpen(filePath, params);
    }

    private void didChange(Path filePath, String newContent) throws WorkspaceDocumentException {
        DidChangeTextDocumentParams params = new DidChangeTextDocumentParams();
        params.setTextDocument(new VersionedTextDocumentIdentifier(filePath.toUri().toString(), 1));
        params.getContentChanges().add(new TextDocumentContentChangeEvent(newContent));
        workspaceManager.didChange(filePath, params);
    }

    @AfterClass
    public void cleanup() {
        workspaceManager = null;
    }
}
