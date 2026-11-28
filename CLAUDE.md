# CREIR – Collateral Risk Event Identification & Remediation

## What this system does
CREIR monitors **Lombard loans** at a Swiss private bank: loans secured by a client's pledged
securities portfolio. It revalues collateral, detects risk events (coverage shortfall, concentration,
stale prices, eligibility changes) and drives each event through a controlled remediation workflow
(margin call, liquidation) with four-eyes approval and a full audit trail.

Business background: `docs/business-primer.md` — read it when a task needs domain understanding.
Key formula: coverage ratio = total lending value ÷ exposure; lending value = market value × lending rate.

## Services (monorepo, one folder per service)
| Service | Owns | Status |
|---|---|---|
| `collateral-service` | Portfolios, positions, prices, lending rates; publishes snapshots | planned |
| `risk-detection-service` | Risk rules, rule config, breach state; publishes risk events | **in progress** |
| `remediation-service` | Event lifecycle, remediation actions, approvals, audit trail | planned |

Do not create code for "planned" services unless asked.

## Repo conventions
- Each service is an independent Maven project. Run `./mvnw` from inside that service's folder.
- Services communicate only via Kafka events and REST. Never import another service's Java classes.
- Each service has its own PostgreSQL database. Never read another service's tables.
- Each service has its own `CLAUDE.md` with service-specific rules — read it before working there.

## Tech stack
Java 21, Spring Boot 4.x, Maven, PostgreSQL, Flyway, Spring Data JPA, Spring Kafka (later),
JUnit 5, AssertJ, Testcontainers. No Lombok.

## Non-negotiable rules
1. Money, prices, rates and ratios use `BigDecimal` with an explicit `RoundingMode.HALF_EVEN`. Never `double` or `float`.
2. Amounts always carry a currency. Never add amounts in different currencies without FX conversion.
3. Timestamps are `Instant` (UTC). Business dates are `LocalDate` on the Swiss business calendar.
4. Never edit a Flyway migration that is already committed. Add a new one.
5. No real client data anywhere: no names, account numbers or IBANs in code, logs or tests. Use synthetic IDs like `PF-0001`.
6. Thresholds (lending rates, coverage levels) come from configuration, never hard-coded in rules.

## How to work with me
- For changes touching more than 3 files or the domain model: use Plan Mode and show the plan first.
- Write or update tests in the same change, and run them before saying you are done.
- If a business rule or threshold is unclear, ask. Do not invent numbers.
- Keep changes small: one rule or one feature per change.