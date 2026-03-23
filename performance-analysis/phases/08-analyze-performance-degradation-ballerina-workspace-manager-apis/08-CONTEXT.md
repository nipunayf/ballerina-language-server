# Phase 8: Analyze Performance Degradation - Context

**Gathered:** 2026-03-23
**Status:** Ready for planning

<domain>
## Phase Boundary

Analyze the performance degradation in the `BallerinaWorkspaceManager` APIs (`module()`, `semanticModel()`, `syntaxTree()`, and `waitAndGetPackageCompilation()`) after recent refactoring. Identify bottlenecks and attribute latency to BWM logic, lock contention, or the Ballerina Compiler API. Provide empirical data and actionable recommendations for future optimizations.

</domain>

<decisions>
## Implementation Decisions

### Benchmarking Strategy
- **D-01:** Focus on **scenario-based benchmarks** to simulate realistic developer workflows (typing, large project loads, rapid navigation).
- **D-02:** Use **Mixed Request Loads** to simulate real LSP behavior, specifically 1 writer (`didChange`) and multiple concurrent readers (`hover`, `completion`) on the same project root.
- **D-03:** Verify **project isolation** by running simultaneous requests on different project roots to ensure no cross-project lock contention.
- **D-04:** Explicitly verify **fair locking** behavior to ensure writers are not starved by a constant stream of readers.

### Concurrency Analysis
- **D-05:** Prioritize **Lock Wait Time** as the primary metric for analyzing lock impact, as it directly translates to request latency.
- **D-06:** Use **Java Flight Recorder (JFR)** as the primary tool for profiling lock behavior and identifying blocked threads.
- **D-07:** Measure **lock hold time** as a secondary metric to identify specific code blocks that are the source of contention.

### Latency Attribution
- **D-08:** Explicitly track and attribute latency to three main components: **BWM management logic**, **Lock acquisition (wait time)**, and the **Ballerina Compiler API**.
- **D-09:** Use **custom JFR events** to mark the start and end of component-specific work for precise and visual attribution in JFR reports.
- **D-10:** Attribute latency to **specific Compiler API calls** (`getCompilation()`, `syntaxTree()`, `semanticModel()`) to identify which operations are the primary contributors to degradation.
- **D-11:** Correlate latency spikes with **JFR GC event data** to explain outliers and distinguish infrastructure costs from application bottlenecks.

### Reporting Output
- **D-12:** Produce a **detailed report** including latency percentiles (p50, p95, p99), bottleneck breakdowns per component, and prioritized recommendations for optimization.

### Claude's Discretion
- Choice of benchmarking tool/framework (e.g., JMH vs custom harness)
- Exact scenario-based test cases and project fixtures
- Visual presentation of results in the final report

</decisions>

<canonical_refs>
## Canonical References

**Downstream agents MUST read these before planning or implementing.**

### Target class
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/BallerinaWorkspaceManager.java` — God class facade.
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/DocumentManager.java` — Implementation of query and compilation APIs.
- `langserver-core/src/main/java/org/ballerinalang/langserver/workspace/ProjectContext.java` — Core synchronization primitives (`rwl`, `compilationLock`).

### Phase Contexts
- `.planning/phases/02-concurrency-foundations/02-CONTEXT.md` — Established the per-project lock model.
- `.planning/phases/06-compilation-gate/06-CONTEXT.md` — Established the compilation recovery ladder.
- `.planning/quick/260323-pq6-fix-performance-regression-in-documentma/260323-pq6-PLAN.md` — Separated compilation lock from read-write lock.

### Test Patterns
- `langserver-core/src/test/java/org/ballerinalang/langserver/workspace/CharacterizationTest.java` — Existing project loading and API query tests.
- `langserver-core/src/test/java/org/ballerinalang/langserver/performance/OpenDocumentPerformanceTest.java` — Existing (but possibly stale) performance test reference.

</canonical_refs>

<code_context>
## Existing Code Insights

### Reusable Assets
- `ProjectContext.withReadLock()`, `withWriteLock()`, `withCompilationLock()` — points of instrumentation for lock analysis.
- `CharacterizationTest` — existing infrastructure for loading test project fixtures.
- `LSClientLogger` — for logging performance metrics to the client during analysis.

### Established Patterns
- Per-project synchronization using `rwl` and `compilationLock`.
- Fair locking (`new ReentrantReadWriteLock(true)`) for writer starvation prevention.

### Integration Points
- `DocumentManager.syntaxTree()`, `semanticModel()`, `document()`, `module()` — reader API entry points.
- `DocumentManager.waitAndGetPackageCompilation()` — compilation entry point.
- `DocumentManager.didChange()` — writer entry point.

</code_context>

<specifics>
## Specific Ideas

- Use the existing `myproject` fixture (from Phase 3) as a base for scaling up to multi-module scenarios.
- The report should specifically explain why the recent refactor (e.g., God Class Decomposition, Compilation Gate) has impacted performance (either positively or negatively).

</specifics>

<deferred>
## Deferred Ideas

- Full JMH integration for all LS components — out of scope for Phase 8.
- Automatic performance regression monitoring in CI — out of scope.

</deferred>

---

*Phase: 08-analyze-performance-degradation-ballerina-workspace-manager-apis*
*Context gathered: 2026-03-23*
