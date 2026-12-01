# 001 Tiered loot rolls in Discord: Spec

Status: Approved
Owner: Brian
Last updated: 2026-11-29

## Summary
When items drop in a raid, the raid loot master opens rolls for them in Discord. The bot
runs the guild's tiered process: mains roll first, then attending boxes, then alts and
personas. The bot generates every roll and announces the winners in Discord. An item stops
at the first tier that uses up all of its copies. Several items can roll at the same time.
Every award is recorded.

## Roles
- **Loot permission**: the right to run loot rolls. Held by members with a configured
  Discord role.
- **Raid loot master**: runs the loot process for a raid. Chosen per raid: the member with
  loot permission who creates the raid's loot session in a Discord channel. Chooses which
  items roll and when, and how each tier is timed.
- **Guild member**: a Discord user who has registered their characters (spec 002) and
  rolls for items.

## User stories
- As the raid loot master, I want to choose which items roll and when, so that I control
  the pace of the loot process.
- As the raid loot master, I want to choose per roll between manual tier control and an
  automatic countdown, so that I can run quick rolls hands-off or slow ones by hand.
- As the raid loot master, I want several items rolling at the same time, so that loot
  goes out faster after a big kill.
- As a guild member, I want the bot to roll for me and announce the result in Discord,
  so that the process is fair and visible to everyone.
- As a guild member, I want to pick which of my characters I roll for in the box and
  alt rounds, so that the item goes to the character who needs it.
- As a guild member, I want every award recorded, so that we can look back at loot history.

## Rules and behaviour

### Showing items and timing rolls
- R1: Only members with loot permission can show, start, close, reroll, cancel or override
  a roll. Normally that is the raid's loot master, but any other member with loot
  permission is allowed to step in.
- R2: The loot master creates a loot session by hand in a Discord channel of their
  choice. The bot remembers each loot master's last choices (channel and timing mode) and
  offers them as the defaults next time.
- R3: A roll is for one item with a quantity N ≥ 1. Copies of the same item that drop
  together are rolled together as one roll with quantity N.
- R4: Items come from a drop (spec 003): either a boss drop picked up from the loot
  channel, or a donated or passed-on item that the loot master links in the loot channel
  or finds with the item search in Discord or on the website (spec 004). The loot master **shows** an item in
  Discord, together with its stats view (spec 004). From that moment members
  can sign up to roll on it, before rolling starts. The loot master then **starts** the roll, which
  opens tier 1.
- R5: When a tier opens, the bot immediately rolls for every member who signed up for that
  tier. Members who did not sign up can still roll while the tier is open.
- R6: Several rolls (different items) can be shown or open at the same time. Each one runs
  its own tiers independently.
- R7: When starting a roll, the loot master chooses a timing mode:
  - **Automatic countdown** (default): each tier closes after a countdown, 10 seconds by
    default. The bot shows the countdown.
  - **Manual**: the loot master closes each tier when they choose.
- R8: In automatic mode the loot master can still close the current tier early or cancel
  the roll.
- R9: There is no explicit pass. A member who does not sign up or roll in a tier has passed.

### Eligibility
- R10: A member can roll only if they have registered their characters (spec 002) and have
  exactly one main.
- R11: Tier 1 (mains): the member's main is selected automatically. A member without a main
  cannot roll in tier 1.
- R12: Tier 2 (boxes): the member picks one of their non-main characters that is attending
  the raid. Mains cannot roll in tier 2.
- R13: Tier 3 (alts and personas): the member picks any character they own, attending or not.
- R14: A member can roll with only one character per tier for a given item. When signing up
  in advance, the member picks the character for tiers 2 and 3 at sign-up.
- R15: A character can roll only if the item is usable by its class and race, according to
  the item's stats (spec 004). Characters that cannot use the item are not offered as a
  choice, and their rolls are rejected.
- R16: If the item's stats could not be found, or the lookup was ambiguous, the item is
  marked as such in Discord and class and race filtering is skipped: every otherwise
  eligible character may roll.
- R17: Winning a copy in an earlier tier does not stop a member rolling for a remaining
  copy in a later tier with another eligible character (for example a tier 1 winner
  rolling with an alt in tier 3).

### Rolling and winning
- R18: The bot generates each roll as a random integer in the roll's range, both ends
  inclusive, and posts it in the roll's Discord message or thread. The default range is
  0 to 100, the same as the in-game `/random 100`. When starting a roll, the loot master
  can set another range, like the in-game `/random 50 200` (50 to 200). The range is shown
  on the roll message and applies to every tier and tie break of that roll.
- R19: When a tier closes, the highest rolls win, one copy each, up to the copies left.
  With 2 copies, the two highest rollers win.
- R20: Ties for the last copy are resolved by a reroll between the tied members only. The
  reroll repeats until there is a winner. A tie never leaves a copy unawarded.
- R21: Copies not won in a tier pass on to the next tier. When all copies are won, the roll
  ends and later tiers do not open.
- R22: Copies still unwon after tier 3 are recorded as unclaimed.
- R23: The loot master can reroll an item at any time, for any reason. A reroll voids the
  results of the current tier and opens that tier again for everyone eligible. Voided
  rolls are kept in history, marked as voided.

### Awarding and recording
- R24: The bot announces every winner in Discord: item, character, member, tier and roll.
- R25: Each winning copy creates an award in loot history, assigned to the roll winner
  by default.
- R26: The loot master can override who gets a copy, assigning it to any character. The
  award keeps both the roll winner and the assigned character, and is marked as an override.
- R27: The loot master can cancel a roll, or reverse an award. A reversal is kept in
  history and does not delete the original award.
- R28: The award has an **actual looter** field, filled in from the EQ log when the item is
  looted in game (spec 003). Until then it is empty. A mismatch between the assigned
  character and the actual looter is shown in history.

## Acceptance criteria
- [ ] AC1: Given 1 copy and two mains roll, when tier 1 closes, then the higher roller
  wins and tiers 2 and 3 never open.
- [ ] AC2: Given 2 copies and three mains roll, when tier 1 closes, then the two highest
  rollers each win one copy.
- [ ] AC3: Given 2 copies and only one main rolls, when tier 1 closes, then that main wins
  one copy and tier 2 opens for the remaining copy.
- [ ] AC4: Given a member rolls in tier 1, then the bot uses their main without asking.
- [ ] AC5: Given a member rolls in tier 2, then they can choose only among their non-main
  characters attending the raid. In tier 3 they can choose any character they own.
- [ ] AC6: Given a member has already rolled in the current tier, when they try to roll
  again (with any character), then the roll is rejected with a reason.
- [ ] AC7: Given a member has no registered main, when they try to roll in tier 1, then
  the roll is rejected and they are pointed to the website to register.
- [ ] AC8: Given an item usable only by clerics, when a member's main is a warrior, then
  the member cannot roll in tier 1, but can roll in tier 3 with a cleric alt.
- [ ] AC9: Given an item whose stats lookup failed or was ambiguous, then the item is
  marked in Discord and every otherwise eligible character can roll.
- [ ] AC10: Given an item is shown but not started, when a member signs up, then the bot
  rolls for them as soon as the tier they signed up for opens.
- [ ] AC11: Given two items are open at once, then rolls, timers and winners of one do not
  affect the other.
- [ ] AC12: Given the loot master starts a roll without choosing a mode, then each tier
  closes automatically after 10 seconds.
- [ ] AC13: Given manual mode, then the tier stays open until the loot master closes it.
- [ ] AC14: Given a tie for the last copy, then only the tied members reroll, and this
  repeats until one of them wins.
- [ ] AC15: Given a member's main won a copy in tier 1 and a copy is left, then the member
  can roll for it in tier 3 with an alt.
- [ ] AC16: Given a member tries to roll in tier 2 with their main, then it is rejected.
- [ ] AC17: Given the loot master rerolls an item, then the current tier's rolls are
  marked voided and the tier opens again.
- [ ] AC18: Given the loot master overrides an award, then history shows the roll winner,
  the assigned character and that it was an override.
- [ ] AC19: Given a member without loot permission tries to show, start, close, reroll or
  override a roll, then it is rejected. A member with loot permission who is not the
  raid's loot master is allowed.
- [ ] AC20: Given a loot master last used channel #loot with manual timing, when they
  create a new loot session, then #loot and manual timing are preselected.
- [ ] AC21: Given no one wins a copy in any tier, then that copy is recorded as unclaimed.
- [ ] AC22: Every award records item, roll winner, assigned character, member, tier, roll
  value, raid, time, and (once known) the actual looter.
- [ ] AC23: Given a roll started with the default range, then every roll value is between
  0 and 100 inclusive, and both 0 and 100 can occur.
- [ ] AC24: Given the loot master starts a roll with range 50 to 200, then every roll
  value, including tie breaks, is between 50 and 200 inclusive.

## Out of scope
- Reading dropped items and the actual looter from logs (spec 003).
- Looking up item stats and building the Discord item view (spec 004).
- Character registration and the website (spec 002).
- Handing the item over in game. That stays manual.

## Open questions
None at the moment.
