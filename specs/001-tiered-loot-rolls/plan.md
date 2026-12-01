# 001 Tiered loot rolls in Discord: Plan

Status: Approved
Spec: ./spec.md

## Approach
The roll process is a state machine in the server's core domain (`RollEngine`), with no
Discord or database types in it. The Discord layer turns button clicks and slash commands
into engine commands, and turns engine events into embeds and messages. Each command runs
in one database transaction. Countdown timers are scheduled in the server and rebuilt
from the database on startup, so a restart doesn't lose an open roll.

## Components touched
server-core (domain), server-bot (Discord), server-persistence (database). Uses the
character registry from spec 002 and the item usability from spec 004 through interfaces.

## Data model
- **LootSession**: id, discordServerId, discordChannelId, lootMasterMemberId, createdAt, closedAt.
- **LootMasterPreferences**: memberId, lastChannelId, lastTimingMode, lastCountdownSeconds.
- **Roll** (one item with N copies): id, sessionId, itemName, itemRef (nullable),
  usabilityStatus (KNOWN / NOT_FOUND / AMBIGUOUS), quantity, copiesLeft, state
  (SHOWN, TIER_OPEN, TIE_BREAK, DONE, CANCELLED), currentTier (1–3), timingMode
  (AUTO / MANUAL), countdownSeconds (default 10), rangeMin (default 0), rangeMax (default 100), tierClosesAt, discordMessageId.
- **SignUp**: rollId, memberId, tier, characterId. Made while the roll is SHOWN.
- **RollEntry**: id, rollId, tier, round (0 = normal, 1+ = tie break), memberId,
  characterId, value (within the roll's range), voided, createdAt.
- **Award**: id, rollId, copyNo, tier, winnerCharacterId, assignedCharacterId, override,
  rollValue, actualLooterName (nullable, set by spec 003), reversed, reversedBy, createdAt.

## Engine
- Commands: `show`, `signUp`, `start`, `roll`, `closeTier`, `reroll`, `cancel`,
  `overrideAward`, `reverseAward`. Each command checks loot permission where needed (R1)
  and returns events such as `TierOpened`, `RollMade`, `TieBreakStarted`, `CopiesWon`,
  `RollEnded`, `RollRejected(reason)`.
- `start` and each next tier: open the tier and immediately roll for all sign-ups of
  that tier (R5).
- `closeTier`: sort non-voided entries of the tier by value. If the cutoff for the
  remaining copies falls inside a tie, start a tie break: the bot immediately rolls again
  for the tied members only, repeating until resolved (R20). Then award the copies,
  carry the rest to the next tier, or end the roll (R21, R22).
- `reroll`: mark the current tier's entries voided and reopen the tier (R23).
- Eligibility (`EligibilityPolicy`): tier rules (R10–R17) plus the class and race check
  from `ItemUsability` (spec 004). NOT_FOUND or AMBIGUOUS skips the class and race check.
- Randomness comes from an injected `RandomSource` (backed by `SecureRandom`) and time from
  an injected `Clock`, so tests are deterministic.

## Tier 2 attendance
Tier 2 needs to know which characters are attending the raid, but attendance from game
data is a later spec (005). Until then, a member who picks a character in tier 2 is
trusted to have it in the raid, and the bot shows that the character was self-declared.
When spec 005 lands, the policy switches to real attendance.

## Discord interface
- `/loot session` creates a loot session in a channel. The channel and timing mode are
  prefilled from the loot master's last choices.
- `/loot item name:<item> quantity:<n>` shows an item by hand. Spec 003 adds the
  pick-from-drop menu later.
- Each roll has one message with an item embed (spec 004 later; name only for now), the
  current tier, a countdown, and the live list of rolls. It is edited as things change.
- Member buttons: **Sign up** (while shown) and **Roll** (while a tier is open). In tier 1
  the main is used automatically. In tiers 2 and 3 an ephemeral select menu lists only
  the member's eligible characters.
- Loot master buttons: **Start** (with timing mode), **Close tier**, **Reroll**, **Cancel**.
  Overrides and reversals use `/loot award override` and `/loot award reverse`.
- Winners are announced as a new message in the channel (R24).
- Loot permission is the loot role set in the Discord server's settings (spec 000 plan).

## Technology choices
JDA 6 interactions (slash commands, buttons, select menus, embeds). Spring `TaskScheduler`
for countdowns. Optimistic locking on `Roll` so two quick clicks can't double-award.

## Risks and alternatives
- **Discord rate limits** when many rolls edit messages at once: batch edits to at most
  one per roll message per second.
- **Spec 002 dependency**: the Discord layer needs registered characters. The engine and
  its tests can be built first with test data. Spec 002 should be specified and built
  before the Discord layer of this feature goes live.

## Test strategy
- Engine unit tests with a scripted `RandomSource` and fake `Clock`, one or more per
  acceptance criterion (AC1–AC22).
- Persistence integration tests with Testcontainers PostgreSQL: a restart rebuilds open
  countdowns, and concurrent closes award each copy once.
- A thin test of the Discord adapter: interaction in → engine command, event out → message.
