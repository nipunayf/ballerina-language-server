---
gsd_state_version: 1.0
milestone: v1.0
milestone_name: milestone
status: unknown
stopped_at: Completed 09-01-PLAN.md
last_updated: "2026-03-23T21:33:49.816Z"
last_activity: 2026-03-23
progress:
  total_phases: 9
  completed_phases: 8
  total_plans: 28
  completed_plans: 26
---

# Project State

## Project Reference

See: .planning/PROJECT.md (updated 2026-03-22)

**Core value:** Every change must preserve existing behavior — no regressions, no user-visible differences.
**Current focus:** Phase 09 — optimize-workspace-manager-locking-and-project-initialization

## Current Position

Phase: 09 (optimize-workspace-manager-locking-and-project-initialization) — EXECUTING
Plan: 2 of 3

## Performance Metrics

**Velocity:**

- Total plans completed: 11
- Average duration: 14 min
- Total execution time: 98 min

**By Phase:**

| Phase | Plans | Total | Avg/Plan |
|-------|-------|-------|----------|
| 1. Characterization Tests | 3 | 3 | 6 min |
| 2. Concurrency Foundations | 1 | 38 min | 38 min |
| 4. TOML Consolidation | 1 | 25 min | 25 min |

**Recent Trend:**

- Last 5 plans: 02-01 (38 min), 03-02 (6 min), 03-03 (6 min), 04-01 (25 min)
- Trend: Higher due to production-code TOML handler implementation

*Updated after each plan completion*
| Phase 02-concurrency-foundations P02 | 14 min | 2 tasks | 1 files |
| Phase 02-concurrency-foundations P03 | 10 min | 2 tasks | 2 files |
| Phase 03-cache-invalidation P02 | 6 min | 6 tasks | 2 files |
| Phase 03-cache-invalidation P03 | 6 min | 6 tasks | 2 files |
| Phase 04-toml-consolidation P01 | 25 min | 3 tasks | 10 files |
| Phase 04-toml-consolidation P02 | 8 min | 3 tasks | 2 files |
| Phase 06 P01 | 6 | 2 tasks | 4 files |
| Phase 06 P02 | 8 | 2 tasks | 3 files |
| Phase 06 P02 | 10 | 2 tasks | 5 files |
| Phase 06 P03 | 5 min | 2 tasks | 2 files |
| Phase 06 P04 | 10 | 2 tasks | 2 files |
| Phase 07 P01 | 45 min | 2 tasks | 5 files |
| Phase 07 P02 | 17 min | 2 tasks | 6 files |
| Phase 07-god-class-decomposition P03 | 120 | 2 tasks | 6 files |
| Phase 07-god-class-decomposition P04 | 41 min | 2 tasks | 11 files |
| Phase 09-optimize-workspace-manager-locking-and-project-initialization P01 | 6 min | 2 tasks | 2 files |

## Accumulated Context

### Decisions

Decisions are logged in PROJECT.md Key Decisions table.
Recent decisions affecting current work:

- [Init]: Edit in place — no new wrapper classes or facades
- [Init]: Tests first — characterization tests before any production code changes
- [Init]: Targeted fixes — cherry-pick bottleneck fixes, not full architecture rewrite
- [Phase 02]: Kept sourceRootToProject private and exposed narrow mutation helpers for proxy subclasses.
- [Phase 02]: Used the repo's Gradle test entrypoint instead of the stale Maven command in the plan.
- [Phase 02-concurrency-foundations]: Split workspace project loading into a pure load result plus post-compute cache population to avoid ConcurrentHashMap recursive-update failures.
- [Phase 02-concurrency-foundations]: Used write-lock callbacks for all migrated lockAndGet sites because every existing call site mutates ProjectContext state or project-backed caches.
- [Phase 02-concurrency-foundations]: Closed replaced ProjectContext instances only after ConcurrentHashMap.compute(...) returns to avoid mixing map-segment locking with the ProjectContext write lock.
- [Phase 02-concurrency-foundations]: Verified concurrency guarantees against the real workspace manager and on-disk fixtures instead of mocks so the tests exercise actual compiler and reload paths.
- [Phase 03-cache-invalidation]: Applied workspace relationship metadata across all workspace load and reload paths so cache weighting and eviction stay consistent.
- [Phase 03-cache-invalidation]: Used temporary copies of the existing myproject fixture to verify real 8-slot LRU eviction and pinning behavior without adding permanent test fixtures.
- [Phase 03-cache-invalidation]: Unified new project creation behind getOrCreateProject(...) so same-root races converge on the cache loader.
- [Phase 03-cache-invalidation]: Kept explicit crash/replacement eviction paths and used the atomic loader only for fresh creation flows.
- [Phase 04-toml-consolidation]: Split GenericTomlHandler into 3 explicit handlers (CloudTomlHandler, CompilerPluginTomlHandler, BalToolTomlHandler) for code clarity and type safety.
- [Phase 04-toml-consolidation]: Used Optional<TomlHandler> for registry lookup to avoid null checks and make empty case explicit.
- [Phase 04-toml-consolidation]: Created TomlHandlerContextImpl as private inner class for narrow BWM access without exposing internals.
- [Phase 06]: Derived PackageLockingMode from Dependencies.toml presence before loading to preserve a single load path.
- [Phase 06]: Replaced the persisted BuildOptions field with a boolean experimental flag and rebuilt BuildOptions at load time.
- [Phase 06]: Retried missing-module compilations inline with an online reload before a SOFT-locking reload and marked other compiler failures as crashed immediately.
- [Phase 06]: Removed the compilation recovery subscriber because recovery now happens synchronously inside the workspace manager.
- [Phase 06]: Kept compilation recovery synchronous inside BallerinaWorkspaceManager under the existing per-project write lock.
- [Phase 06]: Recovery reloads reuse BuildOptions overrides for online and SOFT retries instead of delegating to event subscribers.
- [Phase 06]: Used a fake BallerinaCompilerApi in tests so locking mode assertions target the exact BuildOptions.lockingMode() values passed by the workspace manager.
- [Phase 06]: Reload optimized dependency projects with SOFT only when the initial load reports optimized dependency compilation and the chosen locking mode was not already SOFT.
- [Phase 06]: Wrapped document(), module(), syntaxTree(), and semanticModel() with ProjectContext.withReadLock() using .flatMap() to handle Optional correctly.
- [Phase 06]: Removed BAD_SAD_FROM_COMPILER from shouldCrashImmediately and added it to isModuleLoadingFailure to allow it to retry using the recovery ladder.
- [Phase 07]: Kept ProjectContext mutable and preserved its existing lock-based access model so later delegate extractions can move behavior without changing concurrency semantics. — Phase 7 needs a structural extraction first; preserving the concurrency model avoids hidden behavior changes during the facade split.
- [Phase 07]: Used org.ballerinalang.langserver.LSClientLogger as the WorkspaceContext logger contract to match the existing workspace manager implementation. — The initial interface used a non-existent LSP4J logger type, so aligning with the repository's LSClientLogger fixed compilation and kept the contract consistent.
- [Phase 07]: Moved process ownership from ProjectContext into ProjectExecutor keyed by project root. — This keeps run lifecycle cleanup with the execution delegate and removes execution state from the shared project model.
- [Phase 07]: Preserved the existing Ballerina.toml upgrade and downgrade watcher behavior while routing watched-file dispatch through FileWatchHandler. — The delegate extraction stays behaviorally neutral by keeping the same project selection logic behind a narrower context.
- [Phase 07-god-class-decomposition]: Extracted ProjectRegistry and DocumentManager as separate domain classes with narrow context interfaces, allowing BWM to delegate project and document management operations.
- [Phase 09-optimize-workspace-manager-locking-and-project-initialization]: Used AtomicReference<Project> instead of plain Project field for atomic swaps
- [Phase 09-optimize-workspace-manager-locking-and-project-initialization]: Used computeIfAbsent for non-blocking project registration with async loading

### Pending Todos

None yet.

### Blockers/Concerns

- [Phase 2]: Crash-recovery semantics in `createOrGetProjectPair` (the `isSourceChange` flag) must be fully characterized before lock unification — research flags this as non-obvious
- [Phase 6]: Ballerina compiler API thread-safety during concurrent reads is undocumented — empirical testing needed during Phase 6 planning
- [Phase 5]: `ProjectPaths.packageRoot()` failure modes under `didOpen` paths not yet written to disk need characterization before simplifying file-watch routing

### Quick Tasks Completed

| # | Description | Date | Commit | Directory |
|---|-------------|------|--------|-----------|
| 260323-nel | Fix Guava cache corruption: remove projectCache.put() call from inside RemovalListener in ProjectRegistry.java | 2026-03-23 | 35c37cd4df | [260323-nel-fix-guava-cache-corruption-remove-projec](./quick/260323-nel-fix-guava-cache-corruption-remove-projec/) |
| 260323-pq6 | Fix performance regression: replace write-lock compilation gating with separate compilationLock, eliminate nested read-lock acquisition in syntaxTree/module/document/semanticModel | 2026-03-23 | 121ce4c39d | [260323-pq6-fix-performance-regression-in-documentma](./quick/260323-pq6-fix-performance-regression-in-documentma/) |

### Roadmap Evolution

- Phase 7 added: god class decomposition
- Phase 8 added: analyze the performance degrdation in the @langserver-core/src/main/java/org/ballerinalang/langserver/workspace/BallerinaWorkspaceManager.java APIs
- Phase 9 added: Optimize Workspace Manager Locking and Project Initialization based on JFR analysis

## Session Continuity

Last session: 2026-03-23T21:33:49.814Z
Stopped at: Completed 09-01-PLAN.md
Resume file: None
Last activity: 2026-03-23
