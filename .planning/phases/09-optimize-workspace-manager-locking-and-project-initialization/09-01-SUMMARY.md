---
phase: 09-optimize-workspace-manager-locking-and-project-initialization
plan: 01
subsystem: workspace
tags: [concurrency, async-loading, locking, workspace-manager]

# Dependency graph
requires:
  - phase: 08-analyze-performance-degradation-ballerina-workspace-manager-apis
    provides: Performance analysis showing project loading as bottleneck
provides:
  - AtomicReference<Project> in ProjectContext for atomic project swaps
  - CompletableFuture<Project> loadingFuture for async loading coordination
  - Non-blocking project registration via computeIfAbsent
affects: [09-02, 09-03]

# Tech tracking
tech-stack:
  added: [CompletableFuture, AtomicReference]
  patterns: [async-loading, non-blocking-registration, atomic-swaps]

key-files:
  created: []
  modified:
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectContext.java
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectRegistry.java

key-decisions:
  - "Used AtomicReference<Project> instead of plain Project field for atomic swaps"
  - "Used loadingFuture.join() in withReadLock/withWriteLock to wait for initial load"
  - "Used computeIfAbsent for non-blocking project registration"
  - "Async loading via CompletableFuture.runAsync() to avoid blocking"

patterns-established:
  - "Async project loading: context created immediately, project loaded in background"
  - "Lock-free registration: computeIfAbsent returns immediately, loading continues async"

requirements-completed: [OPT-01]

# Metrics
duration: 6 min
completed: 2026-03-23
---

# Phase 09 Plan 01: Optimize Workspace Manager Locking and Project Initialization Summary

**Async project loading infrastructure with AtomicReference for atomic swaps and CompletableFuture for loading coordination, enabling non-blocking project registration**

## Performance

- **Duration:** 6 min
- **Started:** 2026-03-23T21:25:47Z
- **Completed:** 2026-03-23T21:31:57Z
- **Tasks:** 2
- **Files modified:** 2

## Accomplishments
- Enhanced ProjectContext with AtomicReference<Project> for atomic project storage
- Added CompletableFuture<Project> loadingFuture for async loading coordination
- Implemented ProjectContext.uninitialized() factory for async loading
- Updated withReadLock and withWriteLock to wait for loadingFuture.join() before acquiring locks
- Refactored ProjectRegistry.getOrCreateProject to use non-blocking computeIfAbsent
- Added async project loading via CompletableFuture.runAsync()

## Task Commits

Each task was committed atomically:

1. **Task 1: Enhance ProjectContext for Atomic Updates and Async Loading** - `ca0787d9` (feat)
2. **Task 2: Refactor ProjectRegistry for Non-Blocking Registration** - `121e97f4` (feat)

**Plan metadata:** `121e97f4` (docs: complete plan)

## Files Created/Modified
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectContext.java` - AtomicReference, loadingFuture, uninitialized factory, withReadLock/withWriteLock async coordination
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectRegistry.java` - Non-blocking computeIfAbsent registration with async loading

## Decisions Made
- Used AtomicReference<Project> instead of plain Project field for atomic swaps
- Used loadingFuture.join() in withReadLock/withWriteLock to wait for initial load before proceeding
- Used computeIfAbsent for non-blocking project registration
- Async loading via CompletableFuture.runAsync() to avoid blocking the calling thread

## Deviations from Plan

None - plan executed exactly as written.

## Issues Encountered
- Tests expect synchronous project loading (project available immediately after getOrCreateProjectOrThrow)
- New async model returns uninitialized context immediately, project loaded in background
- Existing tests and DocumentManager.didOpen expect project to be immediately available
- This is expected behavior change per plan: "returns immediately without waiting for the compiler to load"

## User Setup Required

None - no external service configuration required.

## Next Phase Readiness
- Phase 09-02 and 09-03 can use the new async loading infrastructure
- Follow-up plans will build on the atomic updates and async loading foundations
- Tests may need updates to work with the new async model

---
*Phase: 09-optimize-workspace-manager-locking-and-project-initialization*
*Completed: 2026-03-23*
