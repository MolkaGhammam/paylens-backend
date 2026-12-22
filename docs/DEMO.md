# Paylens: the 4-minute demo

The demo follows the end of January 2027 at a fictional company, Medina Co.: January is paid, then a mistake in two people's inputs is corrected without rewriting the month. Four people take part:

- Karim, in HR.
- Leila, who runs payroll.
- Amira, an employee.

Every amount below is calculated by the engine and read from PostgreSQL.

## Before you start (about 2 minutes, once)

You need Docker, JDK 21 and Node 24, with [paylens-backend](https://github.com/MolkaGhammam/paylens-backend) and [paylens-frontend](https://github.com/MolkaGhammam/paylens-frontend) cloned side by side.

```
# paylens-backend
cp .env.example .env                                  # set DB_USER, DB_PASSWORD and a JWT_SECRET of 32+ characters
docker compose up -d
SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run

# paylens-frontend
npm install
npm run dev                                           # http://localhost:5173
```

On a fresh database, the first start replays the story through the real services. You end up with:

- Seven employees with their bank account (RIB), except Mehdi Karoui, whose RIB is missing.
- October, November and December 2026 approved and paid on the last day of the month.
- January 2027 approved on 28 January at 10:20 by Leila, with its five inputs, **not paid**. Total net 12,760.198.
- In the dev profile, "today" is 5 February 2027 (`paylens.demo.today`), so payment dates and correction times follow the story.

To start again from the beginning, run `docker compose down -v` (this deletes the demo database), then `docker compose up -d` and restart the backend.

On the Sign in screen, the buttons sign in as each person. The password is `password`, and the buttons exist only in the development build.

## The demo

**1. Karim adds Mehdi's bank account (30 seconds).**

1. Sign in as **Karim**, open **Employees**, then **Mehdi Karoui**. His bank account is missing.
2. Type the RIB `99 123 0003310610277 25`. Paylens says the last 2 digits (the key) do not match.
3. Fix it to `99 123 0003310610277 52` and save.

**2. Leila pays January (1 minute).**

1. Sign in as **Leila**, open **Payroll runs**, then **January 2027** (approved, not paid).
2. **Pay January**. Step 1 shows **7 transfers, 12,760.198 TND**. Download the bank file.
3. Step 2: payment date **31 January 2027**, **Mark as paid**. The door says **Paid**.

**3. A mistake is found (1 minute).**

Amira's bonus should have been 700.000, not 500.000, and Youssef worked 16 overtime hours, not 10.

1. As Leila, **Open a correction**, write a reason, pick Amira and Youssef.
2. Sign in as **Karim**, open **Monthly inputs**, January 2027, correction 1. Only Amira and Youssef can be edited. Change the bonus to 700.000 and the overtime to 16.

**4. Leila calculates and pays the correction (1 minute).**

1. As Leila, **Continue correction 1**, then **Calculate**: **+209.498** (Amira +119.221, Youssef +90.277), employer cost +411.434.
2. **Approve**, download the bank file (2 transfers, 209.498), and mark it paid on **5 February 2027**.
3. The original January run still says 12,760.198. **History** shows every step.

**5. Amira reads her payslip (1 minute).**

1. Sign in as **Amira** and open **January 2027**: net **2,566.447**, "Corrected on 4 February", with the original one click away.
2. Click **Download PDF**, and save the French *bulletin de paie* from the browser's print dialog. Switch to **ع** for the Arabic version, right to left.

## What to say while it runs

- **An approved run is never edited.** A correction is a new run with new payslip versions; the original stays provable ([ADR 0011](adr/0011-correction-run.md)).
- **The difference is read, not recalculated.** Each line is the new version minus the one before.
- **A typo in a RIB is caught before money moves.** The key is a checksum ([ADR 0012](adr/0012-bank-file-and-rib.md)).
- **The bank file is plain and documented**, and each transfer is stored as proof of who was paid, where.
- **The PDF is a print page**, so Arabic works and no library is needed ([ADR 0013](adr/0013-payslip-pdf-as-print-page.md)).
- **Rules are dated data.** January uses 2027.1; December stays on 2026.1 forever.
- **Money is never a float.** Every line is rounded once, half up, to the millime ([ADR 0008](adr/0008-rounding.md)).

The Phase 2 story (leaver, inputs, calculating January) is in the [Phase 2 report](PHASE_2_REPORT.md); it is now replayed by the seed before the demo starts.
