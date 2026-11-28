# Business primer: collateral risk at a Swiss bank

Read this before writing code. Every rule, event and workflow in CREIR comes from the story below.
Numbers marked *illustrative* are typical examples for learning — real banks set their own in credit policy.

---

## 1. The business: Lombard lending

Swiss private banks (think wealth management for rich clients) hold their clients' investment
portfolios in custody. A very common product on top of that is the **Lombard loan**:

> A client with a CHF 2 million portfolio of shares and bonds wants CHF 800,000 — to buy property,
> fund a business, or invest more — without selling the portfolio. The bank lends the money and the
> client **pledges the portfolio as collateral**.

The client keeps the investments (and their dividends); the bank holds a legal pledge over them.
If the client can't repay, the bank can sell the pledged assets to get its money back.

Lombard loans are low-risk for the bank **only while the collateral is worth enough**. Prices move
every day. That is the whole reason CREIR exists.

Other secured lending at Swiss banks follows the same pattern (mortgages secured by property,
derivatives secured by margin under a CSA). We start with Lombard because prices change daily and
the logic is clean. Mortgages can be a later extension.

---

## 2. Key idea: lending value, not market value

The bank does not lend 100% of what the portfolio is worth, because the price can fall before the
bank can sell. Each asset gets a **lending rate** (also called advance rate; the opposite of a haircut):

| Asset type | Lending rate (*illustrative*) | Why |
|---|---|---|
| Cash in loan currency | 95% | Almost no price risk |
| Investment-grade bonds | 80–90% | Stable prices |
| Blue-chip equities (e.g. SMI stocks) | 60–70% | Liquid but volatile |
| Small/mid-cap equities | 30–50% | Less liquid, more volatile |
| Structured products, hedge funds | 0–50% | Hard to value and sell |
| Crypto, private equity, unlisted | 0% | Usually not accepted |

```
Lending value of a position = market value × lending rate
Total lending value         = sum over all pledged positions
Haircut                     = 1 − lending rate
```

Example portfolio:

| Position | Market value (CHF) | Lending rate | Lending value (CHF) |
|---|---|---|---|
| Nestlé shares | 600,000 | 70% | 420,000 |
| Swiss govt bonds | 800,000 | 90% | 720,000 |
| Small-cap fund | 400,000 | 40% | 160,000 |
| Cash CHF | 200,000 | 95% | 190,000 |
| **Total** | **2,000,000** | | **1,490,000** |

The client could borrow up to CHF 1.49m. They borrowed CHF 800,000 (the **exposure**).

---

## 3. The number everyone watches: coverage

```
Coverage ratio = total lending value ÷ exposure
               = 1,490,000 ÷ 800,000 = 186%
```

| Coverage | Status | What the bank does (*illustrative levels*) |
|---|---|---|
| ≥ 110% | Healthy | Nothing |
| 100–110% | **Early warning** | Inform the relationship manager, watch closely |
| < 100% | **Shortfall** → margin call | Client must add collateral or repay within a deadline (often 2–5 business days) |
| < 90% (or deadline missed) | **Close-out level** | Bank may sell pledged assets — needs credit officer approval |

The same thing seen the other way is **LTV (loan-to-value)** = exposure ÷ lending value. Coverage 125% ⇔ LTV 80%.
We use coverage because Swiss Lombard teams usually talk that way.

**Shortfall amount** = exposure − total lending value. This is what the margin call asks for.

---

## 4. What can go wrong — the risk events

These become the rules in `risk-detection-service`.

| Risk event | What happened in real life | Rule |
|---|---|---|
| **Coverage shortfall** | Markets fell, lending value dropped below the loan | `CoverageShortfallRule` |
| **Early warning** | Coverage getting close to 100% | `EarlyWarningRule` |
| **Concentration** | 60% of the portfolio is one stock — if it crashes, everything goes | `ConcentrationRule` (policy: reduce lending rate above e.g. 20% single-issuer weight) |
| **Eligibility change** | A bond was downgraded to junk, or a stock delisted → its lending rate falls, maybe to 0% | `EligibilityChangeRule` |
| **Stale valuation** | No price received for an illiquid position for days → the bank doesn't know what it's worth | `StaleValuationRule` |
| **Currency mismatch** | Loan in CHF, collateral in USD. If USD falls against CHF, coverage drops even if share prices don't | Handled by converting to loan currency + an extra FX haircut |

### Why this matters — a real failure
In 2021 the family office **Archegos** collapsed. It had huge, concentrated positions in a few stocks,
financed by several banks. When those stocks fell, the banks that sold collateral fastest lost the least.
**Credit Suisse** was slow to act and lost about USD 5.5 billion; investigations pointed to weak concentration
controls, margin not called in time, and warnings not escalated. That is exactly what CREIR's rules,
deadlines and escalations are designed to prevent.

---

## 5. Who is involved

| Role | Responsibility | In CREIR |
|---|---|---|
| **Client** | Owns the portfolio, owes the loan | External |
| **Relationship manager (RM)** | Owns the client relationship; contacts the client about margin calls | Notified of events |
| **Credit officer** | Approves loans, decides on remediation, approves liquidation | `RISK_MANAGER` role (checker) |
| **Risk analyst / collateral management** | Monitors events daily, triages, prepares actions | `RISK_ANALYST` role (maker) |
| **Risk control (2nd line)** | Independently checks the process works | Reads audit trail |
| **Internal audit / FINMA** | Audit and regulator; want proof of every decision | Audit trail must be complete and unchangeable |

**FINMA** is the Swiss financial regulator. Banks must show they control credit risk, value collateral
properly and act on shortfalls. Two control principles follow directly:

- **Four-eyes (maker-checker):** the analyst who proposes a big action (margin call above a materiality
  threshold, any liquidation) cannot also approve it.
- **Audit trail:** every state change records who, what, when and why — never edited, never deleted.

---

## 6. A day in the life (the end-to-end flow)

```
06:00  Overnight prices arrive (SIX exchange, Bloomberg/Refinitiv feeds, FX rates)
         │                                              ── collateral-service
         ▼
       Each portfolio revalued: market value → lending value → coverage
         │  publishes "snapshot updated"
         ▼
       Rules run on every snapshot                       ── risk-detection-service
         │  raises an event ONLY when a rule flips from OK → breached
         │  (and "cleared" when it flips back)
         ▼
08:30  Analyst sees new events, triages them             ── remediation-service
         │   - real shortfall? data error (bad price)? already being handled?
         ▼
       Analyst proposes action: margin call CHF 120,000, deadline 3 business days
         │
       Credit officer approves (four-eyes, because above materiality)
         │
       RM contacts client
         ▼
Day +1..+3  Client tops up collateral / repays part  → coverage back ≥ 100% → event RESOLVED
            Client does nothing → deadline missed     → ESCALATED
                                                      → liquidation proposed → approved → executed
```

Intraday: if markets crash (e.g. March 2020, or a single stock −30%), the same flow runs during the
day on intraday prices — speed matters.

---

## 7. Remediation actions

| Action | When |
|---|---|
| `MARGIN_CALL` | Shortfall: ask client to add collateral or repay, with a deadline |
| `REQUEST_COLLATERAL_SUBSTITUTION` | Swap a risky/ineligible position for a better one |
| `REDUCE_CREDIT_LIMIT` | Stop further drawdowns |
| `FORCED_LIQUIDATION` | Close-out level reached or deadline missed — always four-eyes |
| `REQUEST_REVALUATION` | Stale or suspicious price — get a fresh valuation |
| `ESCALATE_TO_CREDIT_COMMITTEE` | Large or unusual cases |
| `DISMISS` | False alarm (e.g. bad price tick) — reason required |

---

## 8. Glossary

- **Pledge agreement** – legal contract giving the bank rights over the portfolio.
- **Exposure** – amount the client currently owes (loan drawn + accrued interest).
- **Credit limit** – maximum the client may borrow; exposure can be below it.
- **Lending rate / advance rate** – % of market value the bank lends against.
- **Haircut** – 1 − lending rate.
- **Lending value** – market value × lending rate.
- **Coverage ratio** – total lending value ÷ exposure.
- **Shortfall** – exposure − total lending value, when positive.
- **Margin call** – demand to cover the shortfall by a deadline.
- **Close-out / liquidation** – bank sells pledged assets.
- **Materiality threshold** – size above which four-eyes approval is mandatory.
- **Business day** – Swiss banking calendar (no weekends or Swiss public holidays).
- **bp (basis point)** – 0.01%.