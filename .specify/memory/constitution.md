<!--
SYNC IMPACT REPORT
==================
Version change: [none] → 1.0.0
Bump rationale: MAJOR — first ratification of this project's constitution.
  Written fresh for the Java GenAI Web Application; no prior version existed.

Added sections:
  - Core Principles: I. Responsible AI Design, II. Provider Abstraction,
    III. Observability & Cost Governance, IV. Security & Data Privacy,
    V. Testing & Reliability
  - Technology Standards
  - Development Workflow
  - Governance

Templates reviewed:
  ✅ .specify/templates/plan-template.md — Constitution Check section is generic;
     Technical Context fields suit a Java/Spring Boot web service. No changes required.
  ✅ .specify/templates/spec-template.md — Acceptance Scenarios and Success Criteria
     align with Principles III and V. No changes required.
  ✅ .specify/templates/tasks-template.md — Test-first task ordering aligns with
     Principle V; Polish phase covers security and logging (Principles III, IV).
     No changes required.
  ⚠  .specify/templates/commands/*.md — Directory not present in repo; N/A.

Follow-up TODOs: None. All placeholders resolved.
-->

# Java GenAI Web Application Constitution

## Core Principles

### I. Responsible AI Design

All AI-generated content MUST be clearly identified as AI-generated at every point of
presentation to end users. Every AI interaction MUST include input validation to prevent
prompt injection and output validation before any AI response is surfaced to users or
downstream systems. High-risk AI actions — those that modify persistent state or trigger
external side effects — MUST include a human confirmation or approval step. Safety
guardrails MUST NOT be configurable at runtime; changes to guardrail logic MUST go
through the full amendment and code review process.

**Rationale**: GenAI systems can produce harmful, biased, or manipulated outputs.
Labelling, validation, and human oversight at decision points limit the blast radius of
model failures and maintain user trust from day one.

### II. Provider Abstraction

All LLM and AI provider SDK calls MUST be encapsulated behind a single provider-agnostic
interface (e.g., an `AiProvider` port in a dedicated adapter package). No AI
provider-specific SDK imports MUST appear outside that adapter package. Switching AI
providers MUST require only configuration changes, not application code changes. New
provider adapters MUST implement the full provider interface contract and pass a shared
adapter test suite before any production use.

**Rationale**: Provider lock-in creates risk when pricing, availability, or capability
changes. A clean adapter boundary also makes deterministic, stub-based testing practical
without hitting live APIs in CI.

### III. Observability & Cost Governance

Every AI API call MUST be instrumented with structured logs capturing: model ID, token
counts (input and output), wall-clock latency, and estimated cost. Prompt templates MUST
be version-controlled and stored outside compiled application source in a dedicated
`prompts/` directory or configuration store. Per-request and daily token budget limits
MUST be enforced in code — breaching the daily limit MUST halt non-critical AI features
and emit an alert. Cost and usage dashboards MUST be accessible to all team members, not
just operations.

**Rationale**: LLM API costs can spike unexpectedly. Without structured observability,
debugging regressions in AI quality or cost is guesswork. Prompt versioning keeps changes
auditable and reversible.

### IV. Security & Data Privacy

Personally Identifiable Information (PII) and sensitive business data MUST NOT be
included in prompts sent to external AI providers unless a data governance review has
explicitly approved the specific data category and transfer. All AI-facing HTTP endpoints
MUST enforce authentication and authorisation checks before processing any request. Rate
limiting MUST be applied to every AI endpoint. AI responses MUST be sanitised before
rendering to prevent XSS and injection vulnerabilities in the client.

**Rationale**: External AI providers process data on third-party infrastructure. Leaking
PII or confidential data constitutes a data breach. AI endpoints are high-value abuse
targets given their compute cost and access to model capabilities.

### V. Testing & Reliability

AI-dependent features MUST have two test tiers: (a) unit and integration tests using
deterministic, pre-recorded LLM response stubs that run in every CI build, and (b) smoke
tests against real providers in an isolated environment on every release candidate. Every
AI call MUST define and test explicit fallback behaviour for provider failures, timeouts,
and malformed responses — the system MUST degrade gracefully and never silently. LLM
outputs MUST be parsed against a defined schema with validation; no code path MUST assume
a specific free-form response format without parsing guards.

**Rationale**: LLM responses are non-deterministic and providers experience outages.
Stub-based tests ensure CI determinism; smoke tests catch provider API drift. Schema
validation prevents runtime crashes from unexpected model outputs.

## Technology Standards

- Java (current LTS release) MUST be the backend language; Spring Boot MUST be the web
  framework. Deviating from either requires a constitution amendment.
- All AI provider interactions MUST route through the adapter layer defined by Principle
  II. Direct provider SDK usage outside the adapter package MUST be rejected in code
  review.
- Secrets (API keys, credentials) MUST be stored in a secrets manager — never in source
  code, committed environment files, or application logs.
- CI MUST run on every PR: compilation, linting, unit tests, integration tests (using LLM
  stubs), SAST scanning, and dependency vulnerability scanning. Manual CI bypasses are
  prohibited except in documented hotfix procedures.
- Prompt templates MUST be stored under a version-controlled `prompts/` directory and
  reviewed as a separate artefact from code changes.

## Development Workflow

- New AI features MUST begin with a spec defining: the AI task, expected input/output
  schema, acceptable latency budget, and estimated cost per call. No implementation task
  MAY start before the spec is approved.
- Prompt template changes MUST be reviewed and approved independently of their surrounding
  code change and MUST include before/after sample outputs demonstrating the change.
- Any change to a provider adapter MUST be accompanied by an updated stub for use in unit
  and integration tests.
- Breaking changes to AI output schemas MUST include a migration plan covering all
  consumers of the old schema and MUST be versioned in the prompt template store.
- Code review MUST verify: (a) no SDK calls outside the adapter package (Principle II),
  (b) structured logging present on every AI call (Principle III), (c) no PII in prompt
  construction without governance approval (Principle IV), and (d) fallback behaviour is
  tested (Principle V).

## Governance

This constitution supersedes all other project practices and informal agreements.
Amendments MUST be submitted as a PR updating this file, incrementing the version per
the policy below, and approved by at least one other project contributor.

**Versioning policy**:
- MAJOR: A principle is removed, fundamentally redefined, or a mandatory constraint is
  relaxed in a backward-incompatible way.
- MINOR: A new principle or section is added, or existing guidance is materially expanded
  with new mandatory rules.
- PATCH: Clarifications, wording improvements, or typo fixes with no semantic change.

**Compliance**: All PRs and planning sessions MUST reference this constitution.
Deviations from any principle MUST be justified in the plan's Complexity Tracking table.
The constitution MUST be reviewed at the start of each major milestone.

**Version**: 1.0.0 | **Ratified**: 2026-06-07 | **Last Amended**: 2026-06-07
