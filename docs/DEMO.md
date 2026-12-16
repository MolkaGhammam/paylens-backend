# Paylens: the 3-minute demo

The demo shows the December 2026 payroll of a fictional company, Medina Co., on real data. Four people take part:

- Leila, who runs payroll.
- Karim, in HR.
- Amira, an employee.
- Sami, an admin. He is not needed here.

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

On a fresh database, the first start sets up the whole story through the real services. You end up with:

- Six employees in the company.
- October and November 2026 approved. November includes Karim raising Amira from 2,800.000 to 3,000.000, which sent the run back to draft.
- December 2026 open as a draft.

To start the demo again from the beginning, run `docker compose down -v` (this deletes the demo database), then `docker compose up -d` and restart the backend.

On the Sign in screen, the buttons sign in as each person. The password is `password`, and the buttons exist only in the development build.

## The demo

**1. Leila opens December (30 seconds).**

1. Sign in as **Leila**, then open **Payroll runs**, then **December 2026**.
2. Step 1 says **5 of 6 ready**: Sarra Mejri has no family situation, so payroll cannot calculate her pay yet.
3. Point out the runs list: October and November are approved, with their totals.

**2. Karim fixes Sarra's record (30 seconds).**

1. Sign out, sign in as **Karim**, then open **Employees**, then **Sarra Mejri**.
2. Her raise from 1,700.000 to 1,850.000 on 1 December is already recorded. Edit her family situation and set it to **Single**.

**3. Leila calculates and approves (1 minute).**

1. Sign in as **Leila** and open December again.
2. Click **Check again**: **6 of 6 ready**. Then **Next: calculate**, then **Calculate**.
3. Step 2 shows total net **11,419.432 TND**, **+104.279 compared with November**, why (**Sarra Mejri's raise, 1,700.000 to 1,850.000**), and the employer cost **18,614.130**.
4. Click **Next: approve**, then **Approve and lock**. The run is locked; "See history" lists who opened, calculated and approved it, and when.

**4. Amira reads her payslip (1 minute).**

1. Sign in as **Amira**. December is now in **My payslips**: 2,161.884, "same as November". November shows "+124.256 vs October".
2. Open December. Switch to **FR** or **ع** (Arabic, right to left).
3. Click step **3, taxes withheld**, then **Show the calculation**.
4. You see rule version **2026.1** and its valid-from date, then every input stored at calculation time: yearly income after CNSS, professional expenses, taxable income, each tax bracket, the yearly tax. The formula is written in words. Nothing is recalculated: the page reads what the engine saved.

## What to say while it runs

- **Money is never a float.** Every line is rounded once, half up, to the millime ([ADR 0008](adr/0008-rounding.md)).
- **Rates and brackets are data.** They live in an effective-dated rule version, not in code.
- **An approved month is final.** A dated change that would land in it is refused.
- **The interface explains every amount.** The same explanation exists in English, French and Arabic.
