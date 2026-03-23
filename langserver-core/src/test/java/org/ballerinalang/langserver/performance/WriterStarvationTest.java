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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.testng.Assert.assertTrue;

/**
 * Verifies fair locking behavior (writers not starved by continuous readers) per D-04.
 * ProjectContext uses new ReentrantReadWriteLock(true) for fairness.
 *
 * @since 1.7.0
 */
public class WriterStarvationTest {

    private static final Path RESOURCE_DIRECTORY = Path.of("src/test/resources/project");
    private static final int CONTINUOUS_READER_COUNT = 20;
    private static final int WRITE_ATTEMPTS = 10;
    private BallerinaWorkspaceManager workspaceManager;

    @BeforeClass
    public void init() {
        this.workspaceManager = new BallerinaWorkspaceManager(new LanguageServerContextImpl());
    }

    @Test(description = "Verify writers are not starved by continuous readers (fair lock per D-04)")
    public void testWriterNotStarvedByReaders() throws Exception {
        Path filePath = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        openFile(filePath, "function foo() {\n}");
        AtomicBoolean keepReading = new AtomicBoolean(true);
        AtomicInteger writerCompletions = new AtomicInteger(0);
        CountDownLatch writersDone = new CountDownLatch(WRITE_ATTEMPTS);

        ExecutorService executor = Executors.newFixedThreadPool(CONTINUOUS_READER_COUNT + 1);

        for (int i = 0; i < CONTINUOUS_READER_COUNT; i++) {
            executor.submit(() -> {
                while (keepReading.get()) {
                    try {
                        workspaceManager.syntaxTree(filePath);
                        Thread.sleep(1);
                    } catch (Exception e) {
                        // Ignore
                    }
                }
                return null;
            });
        }

        long writerStart = System.nanoTime();
        executor.submit(() -> {
            for (int i = 0; i < WRITE_ATTEMPTS; i++) {
                try {
                    didChange(filePath, "function foo" + i + "() {\n}");
                    writerCompletions.incrementAndGet();
                    writersDone.countDown();
                } catch (Exception e) {
                    // Ignore
                }
            }
            return null;
        });

        writersDone.await(30, TimeUnit.SECONDS);
        long writerDuration = System.nanoTime() - writerStart;
        keepReading.set(false);

        executor.shutdown();

        double avgWriteTimeMs = writerDuration / (double) WRITE_ATTEMPTS / 1_000_000;
        System.out.printf("Writer completed %d writes in %.0fms (avg %.2fms/write)%n",
                WRITE_ATTEMPTS, writerDuration / 1_000_000.0, avgWriteTimeMs);

        assertTrue(avgWriteTimeMs < 1000, "Average write time should be <1 seconds with fair locking");
        assertTrue(writerCompletions.get() == WRITE_ATTEMPTS, "All writes should complete");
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
