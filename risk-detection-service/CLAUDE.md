# risk-detection-service

## Purpose
Receives collateral snapshots (one portfolio + its loan at a point in time), runs risk rules on them,
and publishes a risk event when a rule changes from OK to BREACHED (and a "cleared" event when it changes back).
It does NOT manage the event lifecycle or remediation — that is `remediation-service`.

## Commands (run from this folder)
- Compile:        `./mvnw -q compile`
- All tests:      `./mvnw -q test`
- One test class: `./mvnw -q test -Dtest=CoverageShortfallRuleTest`
- Run locally:    `./mvnw spring-boot:run`   (Docker must be running for Postgres)

## Package layout: `com.bank.creir.riskdetection`
| Package | Contains | May import |
|---|---|---|
| `domain` | Snapshot, Position, Money, RuleConfig, Breach, RiskRule + rule classes | Java standard library only. No Spring, no JPA |
| `application` | Use cases: `EvaluateSnapshotService`, breach-state handling | `domain`, Spring `@Service`/`@Transactional` |
| `adapter.in.web` | REST controllers, request/response DTOs (records) | `application`, Spring Web, Validation |
| `adapter.out.persistence` | JPA entities, repositories, mappers | `application` ports, Spring Data JPA |
| `config` | Spring `@Configuration`, `@ConfigurationProperties` | anything |

Domain objects are never JPA entities. Map between them in `adapter.out.persistence`.

## Rule contract
```java
public interface RiskRule {
    RuleType type();
    RuleResult evaluate(CollateralSnapshot snapshot, RuleConfig config);
}
```
- A rule is a pure function: same input → same output, no I/O, no clock calls (time comes from the snapshot).
- `RuleResult` is either OK or BREACHED with evidence (the numbers used, e.g. coverage, threshold, shortfall).
- Thresholds come from `RuleConfig`, never constants inside the rule.

## Rules (build in this order)
1. `CoverageShortfallRule` – coverage < 100% → BREACHED, evidence includes shortfall amount
2. `EarlyWarningRule` – 100% ≤ coverage < warning level (configurable, e.g. 110%)
3. `ConcentrationRule` – single issuer weight > configured limit
4. `StaleValuationRule` – position price older than allowed age (runs on a schedule, not only on new snapshots)
5. `EligibilityChangeRule` – position's lending rate dropped (downgrade/delisting)

## Breach state (why we store state)
Snapshots arrive many times a day. Raise an event only on a state CHANGE per (portfolio, rule):
- OK → BREACHED: publish `RiskEventDetected`
- BREACHED → BREACHED: do nothing (no duplicate events)
- BREACHED → OK: publish `RiskEventCleared`

## Testing
- Rules: plain JUnit, no Spring context. Use `@ParameterizedTest` table-driven cases:
  well above threshold, exactly at threshold, 1 bp below/above, zero exposure, empty portfolio, multi-currency.
- Compare `BigDecimal` with `isEqualByComparingTo`.
- Persistence/integration tests: `@SpringBootTest` + Testcontainers Postgres, class names end in `IT`.