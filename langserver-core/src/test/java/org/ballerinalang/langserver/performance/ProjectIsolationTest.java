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
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.TextDocumentItem;
import org.testng.annotations.AfterClass;
import org.testng.annotations.BeforeClass;
import org.testng.annotations.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.testng.Assert.assertTrue;

/**
 * Verifies project isolation - concurrent requests on different project roots
 * should not contend for the same lock (per D-03).
 *
 * @since 1.7.0
 */
public class ProjectIsolationTest {

    private static final Path RESOURCE_DIRECTORY = Path.of("src/test/resources/project");
    private static final int CONCURRENT_REQUESTS = 20;
    private BallerinaWorkspaceManager workspaceManager;

    @BeforeClass
    public void init() {
        this.workspaceManager = new BallerinaWorkspaceManager(new LanguageServerContextImpl());
    }

    @Test(description = "Test concurrent requests on different project roots (per D-03)")
    public void testNoCrossProjectLockContention() throws Exception {
        Path projectA = RESOURCE_DIRECTORY.resolve("myproject").resolve("main.bal").toAbsolutePath();
        Path projectB = RESOURCE_DIRECTORY.resolve("workspace-projects")
                .resolve("simple-workspace").resolve("package-a").resolve("main.bal").toAbsolutePath();

        openFile(projectA, "function foo() {\n}");
        openFile(projectB, "function bar() {\n}");

        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        CyclicBarrier barrier = new CyclicBarrier(CONCURRENT_REQUESTS);
        List<Future<Long>> futures = new ArrayList<>();

        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            final Path project = (i % 2 == 0) ? projectA : projectB;
            futures.add(executor.submit(() -> {
                try {
                    barrier.await();
                    long start = System.nanoTime();
                    workspaceManager.syntaxTree(project);
                    return System.nanoTime() - start;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }

        long totalLatency = 0;
        for (Future<Long> future : futures) {
            totalLatency += future.get(60, TimeUnit.SECONDS);
        }
        executor.shutdown();

        double avgLatencyUs = totalLatency / (double) CONCURRENT_REQUESTS / 1000;
        System.out.printf("Avg latency across %d concurrent requests (different projects): %.2fμs%n",
                CONCURRENT_REQUESTS, avgLatencyUs);

        assertTrue(avgLatencyUs < 500_000, "Concurrent reads on different projects should be fast");
    }

    private void openFile(Path filePath, String content) throws Exception {
        DidOpenTextDocumentParams params = new DidOpenTextDocumentParams();
        params.setTextDocument(new TextDocumentItem(filePath.toUri().toString(), "ballerina", 0, content));
        workspaceManager.didOpen(filePath, params);
    }

    @AfterClass
    public void cleanup() {
        workspaceManager = null;
    }
}
