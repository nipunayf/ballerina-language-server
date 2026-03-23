# Phase 8: Analyze Performance Degradation - Discussion Log

> **Audit trail only.** Do not use as input to planning, research, or execution agents.
> Decisions are captured in CONTEXT.md — this log preserves the alternatives considered.

**Date:** 2026-03-23
**Phase:** 08-analyze-performance-degradation-ballerina-workspace-manager-apis
**Areas discussed:** Concurrency Analysis, Latency Attribution

---

## Concurrency Analysis

| Option | Description | Selected |
|--------|-------------|----------|
| Lock Wait Time | Focus on wait time (direct impact on request latency). | ✓ |
| Lock Hold Time | Focus on hold time (identifies source of contention). | |
| Concurrency Level | Measure throughput (requests per second under load). | |

**User's choice:** Lock Wait Time (Recommended)

---

## Simulation Type

| Option | Description | Selected |
|--------|-------------|----------|
| Mixed Request Load | Simulate real behavior (1 writer + multiple readers). | ✓ |
| Parallel Constant Load | Blast a single API with multiple threads. | |
| Cross-project Load | Verify project isolation. | |

**User's choice:** Mixed Request Load (Recommended)

---

## Profiling Tool

| Option | Description | Selected |
|--------|-------------|----------|
| JFR | Low-overhead, native Java lock visualization and profiling. | ✓ |
| Async Profiler | Wall-clock profiling for Compiler API bottlenecks. | |
| Internal BWM Metrics | Custom nano-timing around lock blocks in BWM. | |

**User's choice:** JFR (Recommended)

---

## Writer Starvation

| Option | Description | Selected |
|--------|-------------|----------|
| Verify Fair Locking | Explicitly test if fair locking handles readers correctly. | ✓ |
| Assume Sufficiency | Assume ReentrantReadWriteLock(true) works. | |

**User's choice:** Verify Fair Locking (Recommended)

---

## Latency Attribution

| Option | Description | Selected |
|--------|-------------|----------|
| Track All Three | Track BWM logic, lock wait, and Compiler API separately. | ✓ |
| Lock vs Compiler Only | Focus only on lock wait and Compiler API. | |
| Aggregate Only | Combine everything into a single API latency metric. | |

**User's choice:** Track All Three (Recommended)

---

## Attribution Method

| Option | Description | Selected |
|--------|-------------|----------|
| JFR Events | Use custom JFR events to mark start/end of work. | ✓ |
| Manual Internal Timing | Manual nanoTime() around key blocks. | |
| AOP-style Instrumentation | Use an AOP-style agent for automatic timing. | |

**User's choice:** JFR Events (Recommended)

---

## Compiler API Granularity

| Option | Description | Selected |
|--------|-------------|----------|
| Per-method Attribution | Attribute time to specific calls (getCompilation, etc.). | ✓ |
| Single Bucket | Treat all compiler calls as a single bucket. | |
| Internal Compiler Profiling | Profile inside the compiler itself. | |

**User's choice:** Per-method Attribution (Recommended)

---

## Hidden Costs

| Option | Description | Selected |
|--------|-------------|----------|
| Correlate with GC | Correlate spikes with JFR GC event data to explain outliers. | ✓ |
| Other Category | Bundle them into an "Other" category. | |
| Ignore Outliers | Assume they average out over multiple runs. | |

**User's choice:** Correlate with GC (Recommended)

---

## Claude's Discretion

- Choice of benchmarking tool/framework (e.g., JMH vs custom harness)
- Exact scenario-based test cases and project fixtures
- Visual presentation of results in the final report

---

## Deferred Ideas

- Full JMH integration for all LS components — out of scope for Phase 8.
- Automatic performance regression monitoring in CI — out of scope.
