---
phase: 08-analyze-performance-degradation-ballerina-workspace-manager-apis
plan: "01"
subsystem: performance
tags: [jfr, flight-recorder, instrumentation, profiling]

# Dependency graph
requires: []
provides:
  - JFR event classes for lock wait, lock hold, operation timing, compilation timing
  - Instrumented ProjectContext lock methods
  - OperationTimer utility for benchmark tests
affects:
  - Phase 08-02 (benchmark tests use OperationTimer)
  - Phase 08-03 (performance report generation)

# Tech tracking
tech-stack:
  added: [jdk.jfr (Java Flight Recorder)]
  patterns: [JFR event emission for profiling]

key-files:
  created:
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/LockWaitEvent.java
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/LockHoldEvent.java
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/BWMOperationEvent.java
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/CompilationTimeEvent.java
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/OperationTimer.java
  modified:
    - langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectContext.java
    - langserver-core/src/main/java/module-info.java

key-decisions:
  - "Added requires jdk.jfr; to module-info.java to enable JFR API access"
  - "JFR events are best-effort - require --add-opens JVM args for actual recording"

patterns-established:
  - "JFR event emission at lock acquire/wait boundaries"
  - "OperationTimer wrapper pattern for non-invasive benchmark timing"

requirements-completed: [PERF-01]

# Metrics
duration: 5min
completed: 2026-03-23
---

# Phase 08: Plan 01 Summary

**JFR event classes for lock and compilation instrumentation with instrumented ProjectContext**

## Performance

- **Duration:** 5 min
- **Started:** 2026-03-23T06:30:00Z
- **Completed:** 2026-03-23T06:35:00Z
- **Tasks:** 3
- **Files modified:** 7

## Accomplishments
- Created 4 JFR event classes for performance profiling
- Added `requires jdk.jfr;` to module-info.java
- Instrumented ProjectContext lock methods (withReadLock, withWriteLock, withCompilationLock)
- Created OperationTimer utility for benchmark tests

## Task Commits

Each task was committed atomically:

1. **Task 1: Create JFR event classes** - `91c0df648a` (perf)
2. **Task 2: Instrument ProjectContext lock methods** - `ae1b6d1817` (perf)
3. **Task 3: Add operation timing infrastructure** - `ee1bda6415` (perf)

## Files Created/Modified

- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/LockWaitEvent.java` - JFR event for lock wait timing
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/LockHoldEvent.java` - JFR event for lock hold timing
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/BWMOperationEvent.java` - JFR event for operation timing
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/CompilationTimeEvent.java` - JFR event for compilation timing
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/perf/OperationTimer.java` - Utility for benchmark timing
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectContext.java` - Instrumented lock methods
- `langserver-core/src/main/java/module-info.java` - Added `requires jdk.jfr;`

## Decisions Made

- Added `requires jdk.jfr;` to module-info.java to enable Java Flight Recorder API access
- JFR events use best-effort approach - actual JFR recording requires specific JVM arguments (`--add-opens jdk.jfr/jdk.jfr.event=jdk.jfr`)

## Deviations from Plan

None - plan executed exactly as written.

## Issues Encountered

- **JFR module not accessible:** The `jdk.jfr` module was not accessible due to module system restrictions. Fixed by adding `requires jdk.jfr;` to module-info.java.

## Next Phase Readiness

- JFR infrastructure ready for benchmark tests in plan 08-02
- OperationTimer available for benchmark test timing
- CompilationTimeEvent available for waitAndGetPackageCompilation timing in plan 08-03

---
*Phase: 08-analyze-performance-degradation-ballerina-workspace-manager-apis*
*Completed: 2026-03-23*
