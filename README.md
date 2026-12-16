# Paylens backend

The API of Paylens, a payroll app for Tunisia that explains every line of a payslip in English, French and Arabic. The interface lives in [paylens-frontend](https://github.com/MolkaGhammam/paylens-frontend).

**Status: Phase 2 done.** The January 2027 payroll runs on real data, with a leaver, a joiner, monthly inputs (bonus, overtime, unpaid absence, expense reimbursement, salary advance) and rule version 2027.1. Phase 1 (v0.1.0) built sign-in, employees, the run (check, calculate, approve, history) and payslips with "Why?". See the [3-minute demo](docs/DEMO.md), the [Phase 2 report](docs/PHASE_2_REPORT.md) and the [Phase 1 report](docs/PHASE_1_REPORT.md).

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
- `employee/`: employees, their leaving date and their salary history (a raise can start on any day), addressed by employee number.
- `inputs/`: the pay item catalogue and HR's monthly inputs (`/api/periods/{period}/inputs`). A change sends a calculated run back to draft.
- `payroll/run/`: payroll runs (one per month), the readiness check, the calculation and the approval. Any employee change sends a calculated run back to draft; an approved run is final. Calculation is all or nothing: a negative net refuses the whole run (`NEGATIVE_NET`). `/api/runs/{period}/changes` explains why the total moved. In the dev profile, startup replays the demo story through the real services: October, November and December 2026 approved at their story dates (`paylens.demo.approved-until`; the tests stop at November so December stays open).
- Run history: every open, calculation, back-to-draft and approval is stored in `run_event` with who and when, and read at `/api/runs/{period}/events`.
- `payslip/`: payslips and their lines with the inputs each line came from (exact decimal strings), written when a run is calculated and never recalculated. Employees read their own at `/api/me/payslips`, only once the month is approved; HR and payroll read any at `/api/employees/{number}/payslips/{period}`. `Comparisons` sets each payslip and each calculated run against the month before (difference and reason), from stored payslips only.
- `auth/`: login, JWT (8 hours), role rules; five failed attempts lock a username for 15 minutes.
- `payroll/engine/`: the pure payroll engine (no Spring, no database): base salary by segments of days ([ADR 0010](docs/adr/0010-proration-by-segments.md)), pay items and one-off tax ([ADR 0009](docs/adr/0009-pay-items-and-one-off-tax.md)). `rules/` loads the rule version in force from the database and serves the versions at `/api/rule-versions`.
- `api/`: errors as problem details with a `code`.
- Flyway migrations in `src/main/resources/db/migration/`.

## Tests and checks

- `./mvnw verify` runs the tests (needs Docker) and checks formatting; `./mvnw spotless:apply` formats the code.
- `pre-commit install` once, then every commit runs a secret scan and the formatting check.
- CI runs the same on every push.

## Read more

- [Demo script](docs/DEMO.md), [Phase 2 plan](docs/PHASE_2_PLAN.md), [Phase 2 report](docs/PHASE_2_REPORT.md) and [Phase 1 report](docs/PHASE_1_REPORT.md)
- [Architecture decisions](docs/adr/)
- [Product plan](https://github.com/MolkaGhammam/paylens/blob/feature/us-01-sign-in/docs/PRODUCT_PLAN.md) and [Phase 1 plan](https://github.com/MolkaGhammam/paylens/blob/feature/us-01-sign-in/docs/PHASE_1_PLAN.md), in the original monorepo

Paylens is a portfolio project. All people, companies and amounts are fictional.
