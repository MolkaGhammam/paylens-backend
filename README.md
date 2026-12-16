# Paylens backend

The API of Paylens, a payroll app for Tunisia that explains every line of a payslip in English, French and Arabic. The interface lives in [paylens-frontend](https://github.com/MolkaGhammam/paylens-frontend).

**Status: Phase 1 done (v0.1.0).** The December 2026 payroll runs on real data: sign-in, employees, the run (check, calculate, approve, history) and payslips with "Why?" and the comparison with last month. See the [3-minute demo](docs/DEMO.md) and the [Phase 1 report](docs/PHASE_1_REPORT.md).

Stack: Java 21, Spring Boot 3.5, PostgreSQL 16, Flyway, Spring Security with JWT, JUnit 5 and Testcontainers.

## Run it

You need Docker and JDK 21.

```
cp .env.example .env        # then edit the values; .env is never committed
docker compose up -d
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run
```

The API listens on http://localhost:8080 (health: `/actuator/health`). In the `dev` profile four fictional people can sign in with the password `password`: amira@medina-co.tn (employee), karim@ (HR), leila@ (payroll), sami@ (admin).

## Layout

- `money/Money`: three decimals, the only class that rounds: each payslip line once, half up, to the millime ([ADR 0008](docs/adr/0008-rounding.md)).
- `period/PayPeriod`, `period/LockedPeriods` (nothing dated may change inside an approved month), `company/`.
- `employee/`: employees and their salary history, addressed by employee number.
- `payroll/run/`: payroll runs (one per month), the readiness check, the calculation and the approval. Any employee change sends a calculated run back to draft; an approved run is final. In the dev profile, startup replays the demo story through the real services: October and November 2026 approved at their story dates, December opened as a draft.
- Run history: every open, calculation, back-to-draft and approval is stored in `run_event` with who and when, and read at `/api/runs/{period}/events`.
- `payslip/`: payslips and their lines with the inputs each line came from (exact decimal strings), written when a run is calculated and never recalculated. Employees read their own at `/api/me/payslips`, only once the month is approved; HR and payroll read any at `/api/employees/{number}/payslips/{period}`. `Comparisons` sets each payslip and each calculated run against the month before (difference and reason), from stored payslips only.
- `auth/`: login, JWT (8 hours), role rules; five failed attempts lock a username for 15 minutes.
- `payroll/engine/`: the pure payroll engine (no Spring, no database). `rules/` loads the rule version in force from the database.
- `api/`: errors as problem details with a `code`.
- Flyway migrations in `src/main/resources/db/migration/`.

## Tests and checks

- `./mvnw verify` runs the tests (needs Docker) and checks formatting; `./mvnw spotless:apply` formats the code.
- `pre-commit install` once, then every commit runs a secret scan and the formatting check.
- CI runs the same on every push.

## Read more

- [Demo script](docs/DEMO.md) and [Phase 1 report](docs/PHASE_1_REPORT.md)
- [Architecture decisions](docs/adr/)
- [Product plan](https://github.com/MolkaGhammam/paylens/blob/feature/us-01-sign-in/docs/PRODUCT_PLAN.md) and [Phase 1 plan](https://github.com/MolkaGhammam/paylens/blob/feature/us-01-sign-in/docs/PHASE_1_PLAN.md), in the original monorepo

Paylens is a portfolio project. All people, companies and amounts are fictional.
