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

import io.ballerina.projects.Project;
import org.ballerinalang.langserver.workspace.perf.CompilationTimeEvent;
import org.ballerinalang.langserver.workspace.perf.LockHoldEvent;
import org.ballerinalang.langserver.workspace.perf.LockWaitEvent;

import java.nio.file.Path;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Mutable workspace project state guarded by a per-project read-write lock.
 *
 * @since 1.7.0
 */
public class ProjectContext {

    private final ReentrantReadWriteLock rwl = new ReentrantReadWriteLock(true);
    private final ReentrantLock compilationLock = new ReentrantLock(true);
    private final AtomicReference<Project> projectRef;
    private final CompletableFuture<Project> loadingFuture;

    private volatile boolean compilationCrashed;

    private volatile boolean projectCrashed;
    private final Queue<Consumer<ProjectContext>> pendingUpdates = new ConcurrentLinkedQueue<>();
    private volatile boolean closed = false;
    private final boolean workspaceChild;
    private final Path workspaceRoot;

    private ProjectContext(Project project) {
        this(project, false, null);
    }

    private ProjectContext(Project project, boolean workspaceChild, Path workspaceRoot) {
        this.projectRef = new AtomicReference<>(project);
        this.loadingFuture = new CompletableFuture<>();
        if (project != null) {
            this.loadingFuture.complete(project);
        }
        this.compilationCrashed = false;
        this.workspaceChild = workspaceChild;
        this.workspaceRoot = workspaceRoot;
    }

    /**
     * Create an uninitialized project context for async loading.
     *
     * @param workspaceChild whether the project belongs to a workspace root
     * @param workspaceRoot workspace root path for workspace children
     * @return uninitialized project context
     */
    public static ProjectContext uninitialized(boolean workspaceChild, Path workspaceRoot) {
        ProjectContext ctx = new ProjectContext((Project) null, workspaceChild, workspaceRoot);
        return ctx;
    }

    /**
     * Create a project context for a standalone project root.
     *
     * @param project loaded project instance
     * @return project context
     */
    public static ProjectContext from(Project project) {
        return new ProjectContext(project);
    }

    /**
     * Create a project context for a workspace root or workspace child.
     *
     * @param project loaded project instance
     * @param workspaceChild whether the project belongs to a workspace root
     * @param workspaceRoot workspace root path for workspace children
     * @return project context
     */
    public static ProjectContext from(Project project, boolean workspaceChild, Path workspaceRoot) {
        return new ProjectContext(project, workspaceChild, workspaceRoot);
    }

    /**
     * Returns whether this context represents a workspace child project.
     *
     * @return {@code true} when this project belongs to a workspace root
     */
    public boolean isWorkspaceChild() {
        return workspaceChild;
    }

    /**
     * Returns the workspace root for workspace child projects.
     *
     * @return workspace root path or {@code null} for standalone roots
     */
    public Path workspaceRoot() {
        return workspaceRoot;
    }

    /**
     * Enqueue an update to be applied after the project finishes loading.
     * Updates are applied in order when the loading future completes.
     *
     * @param update the update action to apply
     */
    public void enqueueUpdate(Consumer<ProjectContext> update) {
        pendingUpdates.offer(update);
    }

    /**
     * Drain all pending updates and apply them under the write lock.
     * Called after loading future completes.
     */
    public void drainPendingUpdates() {
        rwl.writeLock().lock();
        try {
            Consumer<ProjectContext> update;
            while ((update = pendingUpdates.poll()) != null) {
                update.accept(this);
            }
        } finally {
            rwl.writeLock().unlock();
        }
    }

    /**
     * Execute an action under the read lock. Returns null if the context is closed.
     *
     * @param action the function to execute under read lock
     * @param <T> the return type
     * @return the result of the action, or null if closed
     */
    public <T> T withReadLock(Function<ProjectContext, T> action) {
        // Wait for initial project load before acquiring read lock
        loadingFuture.join();
        
        LockWaitEvent waitEvent = new LockWaitEvent();
        waitEvent.lockType = "read";
        waitEvent.projectRoot = projectRef.get() != null ? projectRef.get().sourceRoot().toString() : "unknown";
        waitEvent.begin();
        rwl.readLock().lock();
        waitEvent.commit();

        LockHoldEvent holdEvent = new LockHoldEvent();
        holdEvent.lockType = "read";
        holdEvent.projectRoot = projectRef.get() != null ? projectRef.get().sourceRoot().toString() : "unknown";
        holdEvent.begin();
        try {
            if (closed) {
                return null;
            }
            return action.apply(this);
        } finally {
            holdEvent.commit();
            rwl.readLock().unlock();
        }
    }

    /**
     * Execute an action under the write lock.
     *
     * @param action the consumer to execute under write lock
     */
    public void withWriteLock(Consumer<ProjectContext> action) {
        // Wait for initial project load before acquiring write lock
        loadingFuture.join();

        LockWaitEvent waitEvent = new LockWaitEvent();
        waitEvent.lockType = "write";
        waitEvent.projectRoot = projectRef.get() != null ? projectRef.get().sourceRoot().toString() : "unknown";
        waitEvent.begin();
        rwl.writeLock().lock();
        waitEvent.commit();

        LockHoldEvent holdEvent = new LockHoldEvent();
        holdEvent.lockType = "write";
        holdEvent.projectRoot = projectRef.get() != null ? projectRef.get().sourceRoot().toString() : "unknown";
        holdEvent.begin();
        try {
            if (closed) {
                return;
            }
            action.accept(this);
        } finally {
            holdEvent.commit();
            rwl.writeLock().unlock();
        }
    }

    /**
     * Execute a compilation action under the compilation lock.
     * This lock is independent of the read-write lock, allowing concurrent reads
     * while compilation is in progress.
     *
     * @param action the callable to execute under compilation lock
     * @param <T> the return type
     * @return the result of the action
     * @throws Exception if the action throws
     */
    public <T> T withCompilationLock(Callable<T> action) throws Exception {
        LockWaitEvent waitEvent = new LockWaitEvent();
        waitEvent.lockType = "compilation";
        waitEvent.projectRoot = projectRef.get() != null ? projectRef.get().sourceRoot().toString() : "unknown";
        waitEvent.begin();
        compilationLock.lock();
        waitEvent.commit();

        CompilationTimeEvent compEvent = new CompilationTimeEvent();
        compEvent.projectRoot = projectRef.get() != null ? projectRef.get().sourceRoot().toString() : "unknown";
        compEvent.lockingMode = "COMPILATION";
        compEvent.recoveryAttempt = 0;
        compEvent.begin();
        try {
            return action.call();
        } finally {
            compEvent.commit();
            compilationLock.unlock();
        }
    }

    /**
     * Returns the loaded project.
     *
     * @return current project
     */
    public Project project() {
        return this.projectRef.get();
    }

    /**
     * Replace the loaded project.
     *
     * @param project project to store
     */
    public void setProject(Project project) {
        this.projectRef.set(project);
    }

    /**
     * Returns the loading future for async project loading.
     *
     * @return loading future
     */
    public CompletableFuture<Project> loadingFuture() {
        return loadingFuture;
    }

    /**
     * Returns whether the last compilation failed irrecoverably.
     *
     * @return compilation crash flag
     */
    public boolean compilationCrashed() {
        return this.compilationCrashed;
    }

    /**
     * Update the compilation crash flag.
     *
     * @param compilationCrashed compilation crash state
     */
    public void setCompilationCrashed(boolean compilationCrashed) {
        this.compilationCrashed = compilationCrashed;
    }

    /**
     * Update the project crash flag.
     *
     * @param projectCrashed project crash state
     */
    public void setProjectCrashed(boolean projectCrashed) {
        this.projectCrashed = projectCrashed;
    }

    /**
     * Returns whether the project is in a crashed state.
     *
     * @return project crash flag
     */
    public boolean isProjectCrashed() {
        return projectCrashed;
    }

    /**
     * Close this project context and release resources.
     */
    public void close() {
        rwl.writeLock().lock();
        try {
            if (!closed) {
                closed = true;
                if (!loadingFuture.isDone()) {
                    loadingFuture.cancel(true);
                }
                Project p = projectRef.get();
                if (p != null) {
                    p.clearCaches();
                    projectRef.set(null);
                }
            }
        } finally {
            rwl.writeLock().unlock();
        }
    }

    /**
     * Returns whether this context has been closed.
     *
     * @return {@code true} if closed
     */
    public boolean isClosed() {
        return closed;
    }
}
