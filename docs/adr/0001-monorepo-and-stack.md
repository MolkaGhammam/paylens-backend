# ADR 0001: One repository, and the stack

Status: accepted, 10 December 2026

## Context

Paylens is built by one person and shown to employers, so everything should be easy to find, run and review in one place. The old app on `main` already used Spring Boot and React; this rebuild keeps that stack so the work is a clean restart, not a change of technology.

## Decision

One repository with three folders:

- `backend/`: Java 21, Spring Boot 3.5, Maven (the wrapper from `main`, Maven 3.9.9), Spring Web, Spring Data JPA, Flyway, PostgreSQL 16, Actuator. Tests with JUnit 5 and Testcontainers.
- `frontend/`: React 19, TypeScript, Vite, React Router, i18next. Plain CSS with variables. Tests with Vitest and Testing Library.
- `docs/`: the plan, the interface spec and prototype, these ADRs.

Local setup is `docker-compose.yml` (PostgreSQL 16). GitHub Actions runs the backend tests, then the frontend lint, tests and build, on every push and pull request.

No UI kit, icon library or Tailwind: the interface is small and its shapes (the arch, the door) are custom, so plain CSS gives exact control and no dependency to explain.

## Consequences

- One issue tracker, one CI, one place for docs. A change that touches API and screen is one pull request.
- The frontend and backend deploy together or apart; nothing forces either.
- The old app stays untouched on `main`. This work lives on `rebuild/v2-foundation`, created as an orphan branch so it has no inherited files or history.

## Alternatives considered

- Separate repositories: more setup, and API changes would need two pull requests.
- Gradle: no reason to change from the Maven wrapper already in use.
- Tailwind or a component library: faster for generic screens, but works against a deliberately distinctive design.
