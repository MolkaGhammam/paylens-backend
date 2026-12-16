# Paylens: the 3-minute demo

The demo shows the January 2027 payroll of a fictional company, Medina Co., on real data. January has a leaver, a joiner, five monthly inputs and a new rule version. Three people take part:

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

- Seven employees. Mehdi Karoui joins on 1 January 2027.
- October, November and December 2026 approved. December's total net is 11,419.432.
- January 2027 not opened yet.

To start again from the beginning, run `docker compose down -v` (this deletes the demo database), then `docker compose up -d` and restart the backend.

On the Sign in screen, the buttons sign in as each person. The password is `password`, and the buttons exist only in the development build.

## The demo

**1. Karim records a leaver (20 seconds).**

1. Sign in as **Karim**, open **Employees**, then **Walid Chaabane**.
2. Under **Leaving date**, enter **15 January 2027** and save.

**2. Karim enters January's inputs (40 seconds).**

1. Open **Monthly inputs**. It opens on January 2027.
2. Add: Amira Ben Salah a **bonus of 500.000**, Youssef Gharbi **10 overtime hours**, Sarra Mejri **2 days of unpaid absence**, Hichem Jaziri an **expense reimbursement of 120.000**, Walid Chaabane a **salary advance of 200.000**. The big number reads **5 inputs**.

**3. Leila opens and calculates January (1 minute).**

1. Sign in as **Leila**, open **Payroll runs**, click **Open January 2027**.
2. Step 1 says **7 of 7 ready, 5 inputs**, rules **2027.1**. Walid shows "Leaves 15 Jan", Mehdi "Joined 1 Jan".
3. **Next: calculate**, then **Calculate**. Total net **12,760.198 TND**, **+1,340.766 compared with December**.
4. "What changed" lists, biggest first: Mehdi joined, Walid left on 15 January with his advance, Amira's bonus, Youssef's overtime, Sarra's absence, Hichem's reimbursement, then **CSS 0.5% → 1% (rules 2027.1)**. The lines add up to the difference.
5. **Next: approve**, then **Approve and lock**.

**4. Amira reads her payslip (1 minute).**

1. Sign in as **Amira** and open **January 2027**: net **2,447.226**.
2. On taxes withheld, open **Why?**: IRPP is **535.001 on her salary plus 149.028 on her bonus**, the bonus taxed once as a one-off. CSS shows rule **2027.1, 1%**.
3. Switch to **FR** or **ع** (Arabic, right to left): the same explanation.

Optional: as Leila, **Payroll rules** shows 2026.1 and 2027.1 side by side, with the CSS row marked.

## What to say while it runs

- **A month is cut into segments.** Walid is paid 15 of 31 days; a raise can start on any day ([ADR 0010](adr/0010-proration-by-segments.md)).
- **One-off pay is taxed once.** A bonus is not multiplied by 12 ([ADR 0009](adr/0009-pay-items-and-one-off-tax.md)).
- **Rules are dated data.** January uses 2027.1; December stays on 2026.1 forever.
- **Nothing is half-saved.** If one person's net would be negative, the whole calculation is refused and names them.
- **Money is never a float.** Every line is rounded once, half up, to the millime ([ADR 0008](adr/0008-rounding.md)).
