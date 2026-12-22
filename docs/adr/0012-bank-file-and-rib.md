# ADR 0012: A neutral bank file and a checked RIB

Status: accepted.

## Context

After approval, payroll must send the bank the list of transfers. Each Tunisian bank has its own bulk-transfer format, and a typo in a RIB sends money to the wrong account.

## Decision

- **The RIB has 20 digits**: bank 2, branch 3, account 13, key 2. The key is `97 − ((first 18 digits × 100) mod 97)`, on 2 digits. It is checked when HR saves (`RIB_FORMAT_INVALID` or `RIB_KEY_INVALID`, 400). The worked example `07 040 0058101111296 53` comes from [TNRIB](https://cdn.jsdelivr.net/gh/mczen-technologies/tnrib@master/README.md); its IBAN `TN59 0704 0005 8101 1112 9653` checks out.
- **The bank file is a plain CSV**: `;` separator, UTF-8 without BOM, CRLF, a header line `H` (company RIB, count, total), one `D` line per transfer (number, name in plain capitals, RIB, amount, label), a trailer `T` with the count and the total. Only positive amounts. It is named `paylens-2027-01-transfers.csv` (`-c1` for a correction).
- **Every included employee needs a valid RIB**, else `RIB_MISSING` lists them; `PAYMENT_FILE_REQUIRED` and `PAYMENT_DATE_INVALID` guard the payment step.
- **Writing the file stores one `payment_transfer` row per line** (employee, RIB used, amount). Writing it again before payment replaces them, so the proof stays right even if a RIB changes later.
- **Marking paid** needs a file written first and a date that is not before the approval and not after today. Today comes from the server.
- **A RIB change does not send a run back to draft**: it is not part of the calculation.
- **The company has a legal name, address, CNSS employer number, tax ID and RIB** (migration V19), needed by the file and the payslip.

## Why

A neutral, documented file is honest and easy to map to one bank later. The key check catches typos before money moves.

## Consequences

- Paylens does not talk to a bank; the payroll admin sends the file.
- Only the last 4 digits of a RIB appear on the payslip document.
