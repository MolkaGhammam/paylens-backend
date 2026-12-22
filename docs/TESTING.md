# Testing

## Backend

```
JAVA_HOME=<JDK 21> ./mvnw verify
```

Needs Docker: the tests start PostgreSQL 16 with Testcontainers and run every Flyway migration. `verify` also checks formatting; `./mvnw spotless:apply` fixes it.

- **Engine tests** are pure and need no database (`payroll/engine`).
- **API tests** call the real controllers with MockMvc under the `dev` profile, each in a transaction that is rolled back. Reads that use JDBC need the entity manager flushed first.
- **Story tests** (`StorySeedTest`, `JanuaryStory`) pin the reference numbers to the millime.
- **Phase 3 tests** cover the RIB key, the bank file byte for byte (`BankFileTest`), payment (`PaymentApiTest`), opening, editing and calculating a correction, the corrected payslip and the payslip document.
- In tests "today" is 5 February 2027 and the approved months stop at November, so December is open for Phase 1 tests.

## Frontend

```
npm test
npm run lint
npm run build
```

Vitest and Testing Library run each screen against a stubbed API (`src/test/`). `designRules.test.ts` enforces the design rules (no green, logical CSS, every string in en, fr and ar).

## By hand

Follow the [demo script](DEMO.md) on a fresh database. Check Arabic (right to left) and French on the corrected payslip and the print page.
