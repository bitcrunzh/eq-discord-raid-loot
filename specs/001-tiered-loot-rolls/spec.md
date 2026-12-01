# 001 Tiered loot rolls in Discord: Spec

Status: Review (amendment of 2026-12-01; the previously approved version is in git history)
Owner: Brian
Last updated: 2026-12-01

> **Amendment under review (2026-12-01).** Brian asked for these changes:
> - Members request rolls for every tier (main, box, alt or persona) during **one roll
>   window**. When the window closes, the bot resolves all tiers in order at once.
> - Several items started together get a longer default window, so that people have time
>   to work out which items they need.
> - Tier 3 can be rolled with an alt or persona that isn't registered yet, in a quick way.
>
> Changed rules: R4, R5, R7, R8, R13, R14 and R23. New rules: R29–R33. Changed acceptance
> criteria: AC10, AC12 and AC13. New ones: AC25–AC32. The plan and tasks are updated after this amendment is approved.

## Summary
When items drop in a raid, the raid loot master opens rolls for them in Discord. Members ask
to roll during one roll window, for any tier they want. When the window closes, the bot runs
the guild's tiered process: mains first, then attending boxes, then alts and personas. The bot generates every roll and announces the winners in Discord. An item stops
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
- As the raid loot master, I want every tier settled in one roll window, so that loot is
  handed out quickly without opening a round per tier.
- As a guild member, I want to ask for my main, box and alt rolls at once, so that I don't
  have to wait for each tier to open.
- As a guild member, I want to roll in tier 3 with an alt or persona I haven't registered,
  without leaving Discord, so that a missing registration never costs me an item.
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
  offers them as the defaults next time. Each loot master also keeps saved countdown
  preferences (R29).
- R3: A roll is for one item with a quantity N ≥ 1. Copies of the same item that drop
  together are rolled together as one roll with quantity N.
- R4: Items come from a drop (spec 003): either a boss drop picked up from the loot
  channel, or a donated or passed-on item that the loot master links in the loot channel
  or finds with the item search in Discord or on the website (spec 004). The loot master **shows** an item in
  Discord, together with its stats view (spec 004). From that moment members
  can sign up to roll on it, before rolling starts. The loot master then **starts** the roll, which
  starts the **roll window**.
- R5: From the moment an item is shown until its roll window closes, a member can **request
  to roll** in any of the three tiers: tier 1 with their main, tier 2 with a box, and tier 3
  with an alt or persona. A member can request in more than one tier for the same item.
  They can withdraw or change a request until the window closes.
- R6: Several rolls (different items) can be shown or open at the same time. Each one runs
  its own tiers independently.
- R7: When starting a roll, the loot master chooses a timing mode:
  - **Automatic countdown** (default): the roll window closes after a countdown. The bot
    shows the countdown. The bot suggests a length from the loot master's preferences
    (R29), and the loot master can change it before starting.
  - **Manual**: the loot master closes the window when they choose.
- R8: In automatic mode the loot master can still pause and resume the countdown, reset
  it to its starting length, change the time left, close the window early, or cancel the
  roll.
- R9: There is no explicit pass. A member who does not request a roll in a tier has passed
  in that tier.
- R29: The loot master can show several items together in one roll window and share it
  in the channel before starting the countdown, so members can request rolls early. The
  suggested countdown is a base time plus extra time for each item after the first. The
  defaults are 10 seconds base and 5 seconds per extra item. Each loot master can save
  their own base and per-item time as a preference.
- R30: When the window closes, the bot resolves the tiers in order, at once: tier 1 among
  the tier 1 requests, then any copies left among the tier 2 requests, then tier 3. Rolls
  are generated only for the tiers that are reached. Requests in tiers that are never
  reached are kept in history as not needed.
- R34: The loot master chooses whether requests are **open** or **closed** while the
  window is open. Open (default): the roll message shows who has requested which tier,
  with which character. Closed: only the number of requests per tier is shown. The choice
  is remembered as the loot master's preference. When the window closes, all participants,
  their tiers, characters and rolls are always shown.

### Eligibility
- R10: A member can roll only if they have registered their characters (spec 002) and have
  exactly one main.
- R11: Tier 1 (mains): the member's main is selected automatically. A member without a main
  cannot roll in tier 1.
- R12: Tier 2 (boxes): the member picks one of their non-main characters that is attending
  the raid. Mains cannot roll in tier 2.
- R13: Tier 3 (alts and personas): the member picks any character they own, attending or not,
  or an unregistered character (R31).
- R14: A member can roll with only one character per tier for a given item. The member picks
  the character for tiers 2 and 3 when they make the request.
- R31: In tier 3 a member can request with a character that isn't registered, by giving its
  name, class and race in the same Discord step as the request. The bot remembers what the
  member entered and offers it next time. The usual name rules apply: a name that belongs
  to another member is refused (spec 002 R7), and a name the member already owns with
  another class counts as a persona of it.
- R32: After an award to an unregistered character, the bot offers the member a one-click
  "add to my characters". The server's approval setting applies (spec 002). The award
  records the name, class and race as given, and links to the character once it is
  registered.
- R33: Unregistered characters can only roll in tier 3, and only for a member who has a
  registered main (R10). Tier 1 needs a registered main,
  and tier 2 needs a registered character that is attending.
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
- R23: The loot master can reroll an item at any time, for any reason. A reroll voids
  the item's results and opens a new roll window. The earlier requests carry over and can
  be changed. Voided rolls are kept in history, marked as voided.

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
- [ ] AC10: Given an item is shown but not started, when a member requests a roll, then
  the request counts in the roll window when the item starts.
- [ ] AC11: Given two items are open at once, then rolls, timers and winners of one do not
  affect the other.
- [ ] AC12: Given the loot master starts a single item without choosing a mode, then
  the roll window closes automatically after 10 seconds.
- [ ] AC13: Given manual mode, then the roll window stays open until the loot master
  closes it.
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
- [ ] AC25: Given 1 copy, and requests from a main in tier 1 and a box in tier 2, when the
  window closes, then the main wins and no tier 2 roll is generated.
- [ ] AC26: Given 2 copies, one tier 1 request, and requests in tiers 2 and 3, when the
  window closes, then the main wins one copy and tier 2 is resolved for the other copy in
  the same step.
- [ ] AC27: Given a member requested in tiers 1 and 3 for an item with 2 copies, and their
  main wins in tier 1, then their tier 3 request still counts if a copy reaches tier 3.
- [ ] AC28: Given a loot master with default preferences shares three items in one
  window, then the suggested countdown is 20 seconds (10 plus 5 for each of the 2 extra
  items).
- [ ] AC33: Given a loot master saved a base of 15 seconds and 10 seconds per extra item,
  when they share two items, then the suggested countdown is 25 seconds.
- [ ] AC34: Given a running countdown, when the loot master pauses it, then the window
  stays open and the time left doesn't change until they resume it.
- [ ] AC35: Given a running countdown, when the loot master resets it, then it starts
  again from its starting length.
- [ ] AC29: Given a member requests tier 3 with the unregistered name Velorin, class Wizard
  and race Erudite, then the request is accepted, and if Velorin wins, the bot offers to
  add Velorin to the member's characters.
- [ ] AC30: Given the name Velorin belongs to another member, when a member requests tier 3
  with Velorin, then it is refused.
- [ ] AC31: Given a member tries to request tier 1 or tier 2 with an unregistered
  character, then it is refused.
- [ ] AC36: Given a member with no registered main requests tier 3 with an unregistered
  character, then it is refused and they are pointed to the website to register a main.
- [ ] AC32: Given a member withdraws a request before the window closes, then they are
  not rolled for in that tier.
- [ ] AC37: Given requests are open, when a member requests tier 2 with Bolt, then the
  roll message shows that member and Bolt under tier 2 before the window closes.
- [ ] AC38: Given requests are closed, then only the number of requests per tier is shown
  until the window closes, and then every participant and roll is shown.

## Out of scope
- Reading dropped items and the actual looter from logs (spec 003).
- Looking up item stats and building the Discord item view (spec 004).
- Character registration and the website (spec 002).
- Handing the item over in game. That stays manual.

## Open questions
None at the moment.
