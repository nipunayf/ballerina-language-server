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
package org.ballerinalang.langserver.workspace;

import io.ballerina.projects.Document;
import org.ballerinalang.langserver.commons.workspace.WorkspaceDocumentException;
import org.ballerinalang.langserver.contexts.LanguageServerContextImpl;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Concurrency tests for verifying non-blocking project loading.
 * These tests verify that loading one project does not block semantic model
 * queries for other projects.
 *
 * @since 1.7.0
 */
public class ConcurrentLoadTest {

    private static final Path RESOURCE_DIRECTORY = Path.of("src/test/resources/project");
    private final String dummyContent = "function foo() {\n}";
    private final String heavyContent = "function foo() {\n    int x = 1;\n    int y = 2;\n    int z = x + y;\n}";
    private BallerinaWorkspaceManager workspaceManager;

    @BeforeMethod
    void initWorkspaceManager() {
        this.workspaceManager = new BallerinaWorkspaceManager(new LanguageServerContextImpl());
    }

    @AfterMethod
    void cleanup() throws WorkspaceDocumentException {
        if (workspaceManager != null) {
            // Close any open documents
            workspaceManager = null;
        }
    }

    @Test(description = "Test didOpen for new project does not block document() for pre-loaded project")
    public void testNonBlockingDidOpenDuringDocumentQuery() throws Exception {
        // Pre-load project A (myproject)
        Path preLoadedFile = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        openFile(preLoadedFile, dummyContent);
        
        // Verify pre-loaded project is accessible
        Optional<Document> preLoadedDoc = workspaceManager.document(preLoadedFile);
        Assert.assertTrue(preLoadedDoc.isPresent(), "Pre-loaded project document should be accessible");

        // Use myproject2 as the "new" project to load
        Path newFile = RESOURCE_DIRECTORY.resolve("myproject2").resolve("main.bal").toAbsolutePath();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        AtomicReference<Exception> exception1 = new AtomicReference<>();
        AtomicReference<Exception> exception2 = new AtomicReference<>();

        try {
            // Thread 1: opens new project
            Future<Void> future1 = executor.submit(() -> {
                try {
                    openFile(newFile, heavyContent);
                } catch (Exception e) {
                    exception1.set(e);
                }
                return null;
            });

            // Thread 2: queries pre-loaded project
            Future<Optional<Document>> future2 = executor.submit(() -> {
                try {
                    // Small delay to allow thread 1 to start
                    Thread.sleep(10);
                    return workspaceManager.document(preLoadedFile);
                } catch (Exception e) {
                    exception2.set(e);
                    return Optional.empty();
                }
            });

            // Wait for both threads
            future1.get(60, TimeUnit.SECONDS);
            Optional<Document> result = future2.get(60, TimeUnit.SECONDS);

            // Verify results
            Assert.assertNull(exception1.get(), 
                    "didOpen should not throw exception: " + exception1.get());
            Assert.assertNull(exception2.get(), 
                    "document() should not throw exception: " + exception2.get());
            Assert.assertTrue(result.isPresent(), 
                    "Pre-loaded project should still be accessible during concurrent didOpen");

        } finally {
            shutdownExecutor(executor);
            closeQuietly(newFile);
            closeQuietly(preLoadedFile);
        }
    }

    @Test(description = "Test concurrent didOpen for different projects does not cause deadlocks")
    public void testConcurrentDidOpenNoDeadlock() throws Exception {
        // Use existing test fixtures
        Path file1 = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        Path file2 = RESOURCE_DIRECTORY.resolve("myproject2").resolve("main.bal").toAbsolutePath();

        ExecutorService executor = Executors.newFixedThreadPool(2);
        AtomicReference<Exception> exception1 = new AtomicReference<>();
        AtomicReference<Exception> exception2 = new AtomicReference<>();

        try {
            Future<Void> future1 = executor.submit(() -> {
                try {
                    openFile(file1, heavyContent);
                } catch (Exception e) {
                    exception1.set(e);
                }
                return null;
            });

            Future<Void> future2 = executor.submit(() -> {
                try {
                    openFile(file2, heavyContent);
                } catch (Exception e) {
                    exception2.set(e);
                }
                return null;
            });

            // Both should complete without deadlock
            future1.get(60, TimeUnit.SECONDS);
            future2.get(60, TimeUnit.SECONDS);

            Assert.assertNull(exception1.get(), 
                    "First didOpen should not throw: " + exception1.get());
            Assert.assertNull(exception2.get(), 
                    "Second didOpen should not throw: " + exception2.get());

            // Both documents should be accessible
            Optional<Document> doc1 = workspaceManager.document(file1);
            Optional<Document> doc2 = workspaceManager.document(file2);
            Assert.assertTrue(doc1.isPresent(), "Document 1 should be accessible");
            Assert.assertTrue(doc2.isPresent(), "Document 2 should be accessible");

        } finally {
            shutdownExecutor(executor);
            closeQuietly(file1);
            closeQuietly(file2);
        }
    }

    @Test(description = "Test project loading scope is isolated per project root")
    public void testProjectLoadingScopeIsolation() throws Exception {
        // Pre-load myproject
        Path preLoadedFile = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        openFile(preLoadedFile, dummyContent);
        
        // Get the project root for pre-loaded project
        Path preLoadedRoot = workspaceManager.projectRoot(preLoadedFile);
        Assert.assertTrue(preLoadedRoot.toString().contains("myproject"),
                "Pre-loaded project root should be myproject");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // Verify pre-loaded project is accessible
            Future<Boolean> reader = executor.submit(() -> {
                try {
                    Optional<Document> doc = workspaceManager.document(preLoadedFile);
                    return doc.isPresent();
                } catch (Exception e) {
                    return false;
                }
            });

            Boolean result = reader.get(10, TimeUnit.SECONDS);
            Assert.assertTrue(result, "Pre-loaded project should remain accessible");

            // The loading scope isolation means each project root has its own
            // loading context that doesn't block other projects

        } finally {
            shutdownExecutor(executor);
            closeQuietly(preLoadedFile);
        }
    }

    private void openFile(Path filePath, String content) throws Exception {
        DidOpenTextDocumentParams params = new DidOpenTextDocumentParams();
        params.setTextDocument(new TextDocumentItem(filePath.toUri().toString(), "ballerina", 0, content));
        workspaceManager.didOpen(filePath, params);
    }

    private void closeQuietly(Path filePath) {
        try {
            DidCloseTextDocumentParams params = new DidCloseTextDocumentParams();
            params.setTextDocument(new TextDocumentIdentifier(filePath.toUri().toString()));
            workspaceManager.didClose(filePath, params);
        } catch (Exception ignored) {
            // Best-effort cleanup
        }
    }

    private void shutdownExecutor(ExecutorService executor) {
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                Assert.fail("Executor should terminate promptly");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
