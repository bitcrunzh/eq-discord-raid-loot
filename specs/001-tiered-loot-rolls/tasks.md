# 001 Tiered loot rolls in Discord: Tasks

Status: Approved
Plan: ./plan.md

Depends on 000 tasks T1–T6. The Discord tasks (T11 onward) also depend on spec 002 being
built. Each task is done when its tests pass.

### Domain engine (server, no framework)
- [ ] T1 (#19): Domain types: `LootSession`, `Roll`, `SignUp`, `RollEntry`, `Award`, `Tier`,
  `TimingMode`, `UsabilityStatus`. Ports: `RandomSource`, `Clock`, `CharacterDirectory`
  (from 002), `ItemUsability` (from 004). (R3, R7)
- [ ] T2 (#20): `EligibilityPolicy`: tier 1 main only, tier 2 attending non-mains (self-declared
  for now), tier 3 any character, one character per member per tier, earlier winners may
  roll in later tiers, class and race filter skipped for NOT_FOUND and AMBIGUOUS.
  (R10–R17; AC4–AC9, AC15, AC16)
- [ ] T3 (#21): `RollEngine.show`, `signUp`, `start`: sign-ups roll as soon as their tier opens.
  (R4, R5; AC10)
- [ ] T4 (#22): `RollEngine.roll` and `closeTier`: highest values win, copies carry to the next
  tier, the roll ends early when all copies are won, unwon copies after tier 3 are
  unclaimed. (R18, R19, R21, R22; AC1–AC3, AC21, AC23, AC24)
- [ ] T5 (#23): Tie breaks between tied members only, repeated until resolved. (R20; AC14)
- [ ] T6 (#24): `reroll` voids the current tier and reopens it. `cancel`. (R23, R27; AC17)
- [ ] T7 (#25): `overrideAward` and `reverseAward`, keeping the winner, the assigned character
  and the reversal in history. (R25–R27; AC18)
- [ ] T8 (#26): Permission checks: loot role required for loot master commands, any holder of
  the role may act. (R1; AC19)
- [ ] T9 (#27): Timing: automatic countdown (default 10 s) and manual mode, early close in
  automatic mode. (R7, R8; AC12, AC13)

### Persistence
- [ ] T10 (#28): Flyway migration and JPA repositories for sessions, loot master preferences,
  rolls, sign-ups, entries and awards. Optimistic locking on `Roll`. Integration tests:
  a concurrent double close awards each copy once.
- [ ] T11 (#29): Scheduler that closes tiers when their countdown ends, rebuilt from the database
  on startup. (AC12)

### Discord
- [ ] T12 (#30): `/loot session`, prefilled with the loot master's last channel and timing mode.
  (R2; AC20)
- [ ] T13 (#31): `/loot item name quantity` posts the roll message with Sign up and loot master
  buttons. Several rolls can be open at once. (R4, R6; AC11)
- [ ] T14 (#32): Roll button: main used automatically in tier 1; ephemeral select menu of
  eligible characters in tiers 2 and 3; rejection messages with reasons. (AC4–AC7)
- [ ] T15 (#33): Live message updates (tier, countdown, rolls), throttled to one edit per second
  per roll message.
- [ ] T16 (#34): Winner announcements as new messages. (R24)
- [ ] T17 (#35): `/loot award override` and `/loot award reverse`. (R26, R27)
- [ ] T18 (#36): Award records hold every field in AC22, with actual looter left empty until 003.
  (R28; AC22)
