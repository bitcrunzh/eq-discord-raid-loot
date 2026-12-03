# 003 Loot intake from the EQ log: Spec

Status: Approved
Owner: Brian
Last updated: 2026-11-29

## Summary
After a raid boss dies, the loot master uses in-game functionality to dump all the dropped
items into a dedicated chat channel. The EQ client agent reads those lines from the log
and sends them to the server. In Discord, the loot master sees the dropped items and picks
which ones to include for rolling. Later, when an item is looted in game, the agent reports
who looted it so the award's actual looter can be filled in.

## User stories
- As the loot master, I want the items I dump in game to appear in Discord automatically,
  so that I don't have to type item names.
- As the loot master, I want to pick which of the dropped items to include, so that
  trash or items nobody needs aren't rolled.
- As a guild member, I want history to show who actually looted each item, so that we can
  see when the item went to someone other than the winner.

## Rules and behaviour
- R1: The EQ client agent watches the EQ log file of the character it is set up for.
  Several members may run the agent in the same raid.
- R2: Lines posted to the configured loot channel are parsed into item names. Each item
  name (and count, if the same item is listed more than once) becomes a dropped item.
  The log writes item links as plain names with nothing between them, and item names can
  contain commas, so the text can't be split on separators. Instead the message is
  matched against known item names (spec 004), longest name first, ignoring commas and
  spaces between names. Any text that matches no known item is shown to the loot master
  as unrecognised, so they can find the item with the item search (R12) or leave it out.
- R3: Items from one dump are grouped as one **drop**, with the time and its source:
  **boss** when the dump follows a boss kill (`<boss> was slain by …`), or **donated**
  otherwise, for items that are given away or passed on rather than dropped. The drop belongs to the loot session that the loot master created by hand in
  Discord (spec 001). If no loot session is open, the drop is held until one is created.
- R4: The server posts the drop in Discord to the raid's loot master, listing each item
  with its stats view (spec 004).
- R5: The loot master selects which items to include. Included items become shown items
  ready to roll (spec 001). Excluded items are recorded as not rolled.
- R6: Multiple copies of the same item in one drop become one item with quantity N.
- R7: The agent also parses in-game loot messages (a character looting an item) and sends
  them to the server. The server matches them to open awards for that item in the same
  raid and fills in the actual looter.
- R8: Log lines the agent does not recognise are ignored. Lines are never sent twice
  (for example after an agent restart).
- R9: The agent authenticates to the server as a member.
- R10: A drop is accepted only from the agent of the character who posted the dump (the
  log shows it as sent by "You"), and only if that member has loot permission. Other
  agents in the raid see the same lines but do not submit them, so drops are never
  duplicated. Normally the poster is the loot master, but any member with loot permission
  may post one.
- R11: The loot master can also start a donated drop without the log, by searching for
  items by name in Discord or on the website (spec 004).
- R12: The loot master can add items to an existing drop that is still open, either by
  linking them in the loot channel or with the item search.

## Acceptance criteria
- [ ] AC1: Given the loot master posts three items to the loot channel, then a drop with
  three items appears in Discord for the loot master within a few seconds.
- [ ] AC2: Given the same item is listed twice in one dump, then it appears once with
  quantity 2.
- [ ] AC3: Given the loot master includes two of three items, then only those two become
  rollable and the third is recorded as not rolled.
- [ ] AC4: Given an award for an item and a log line showing a character looting that item,
  then the award's actual looter is filled in.
- [ ] AC5: Given the agent restarts, then lines it already sent are not sent again.
- [ ] AC6: Given a request from an unknown agent, then the server rejects it.
- [ ] AC7: Given three members run the agent and the loot master posts a dump, then
  exactly one drop is created.
- [ ] AC8: Given a member without loot permission posts a dump, then no drop is created.
- [ ] AC9: Given a boss kill line followed by a loot dump, then the drop's source is boss
  and it names the boss. Given a loot dump with no recent boss kill, the source is donated.
- [ ] AC10: Given an open drop, when the loot master searches for an item and adds it,
  then it appears in that drop ready to include.
- [ ] AC11: Given the log line `You tell Test1234:4, 'Porous Mineral Block , Porous
  Mineral Block Porous Mineral Block'` in the loot channel, then the drop has one item,
  Porous Mineral Block, with quantity 3.
- [ ] AC12: Given a loot dump with text that matches no known item, then the known items
  are added to the drop and the leftover text is shown to the loot master as
  unrecognised.

## Out of scope
- Item stats lookup (spec 004).
- Raid attendance from `/who` or `/output raidlist` (a later spec).

## Reference: EQ log line formats (Frostreaver)

Confirmed from a real log of the Thall Va Kelun fight (30 Nov 2026). Fixtures are in
`client/src/test/resources/eqlog/`, with character names replaced by made-up ones. Every line starts with a timestamp in local time:
`[Mon Nov 30 23:16:25 2026] `.

| Event | Example (after the timestamp) | Status |
|---|---|---|
| Item looted by another character | `--Ilvar has looted a Sanguine Eyepatch from Thall Va Kelun's corpse.--` | Confirmed |
| Item looted by the log's own character | `--You have looted 2 Porous Mineral Block from a Netherbian Drone.--` | Confirmed |
| In-game random | `**A Magic Die is rolled by Ilvar. It could have been any number from 0 to 100, but this time it turned up a 63.` | Confirmed |
| Boss killed | `Thall Va Kelun was slain by Brenna!` | Confirmed |
| Chat channel message | `Arvel tells General:1, '…'` (own: `You tell <channel>:<n>, '…'`) | Confirmed for others |
| Loot dump in the loot channel | `You tell Test1234:4, 'Porous Mineral Block , Porous Mineral Block Porous Mineral Block'` (three links: one, a typed comma, then two in a row) | Confirmed |

Notes:
- Item links are written to the log as plain names, with no marker where one link ends
  and the next begins (see the loot dump sample). Only the item name list can split them.
- Before the item name comes an article (`a`, `an`) or a count (`2`). Neither is part of
  the name, and the count becomes the quantity looted. Names may contain apostrophes and
  commas, so the parser takes the name up to the last ` from ` before the closing `.--`.
- The source after ` from ` varies: `Thall Va Kelun's corpse` for others' loot, and
  `a Netherbian Drone` (no "corpse") in the own-loot sample.
- Some attackers in the log are pets, so names seen in combat lines are not all
  characters.
- The in-game `/random 100` range is 0 to 100. Rolls in Discord are generated by the bot
  (spec 001, same default range of 0 to 100), so in-game randoms are not used for awards.

## Reference: raid roster dump (Frostreaver)
`/outputfile raidlist` writes `RaidRoster_<server>-<yyyymmdd>-<hhmmss>.txt` in the EQ
folder, for example `RaidRoster_frostreaver-20261203-065121.txt`. There is one line per
raid member. Fields are tab-separated (9 per line) and lines end with CRLF. Sample, with
made-up names:

```
0	Aryn	60	Monk		X	X		
0	Bolt	60	Shaman	Raid Leader				
```

| Field | Meaning |
|-------|---------|
| 1 | Group number (0 in the sample, where neither character is in a group) |
| 2 | Character name |
| 3 | Level |
| 4 | Class (full name) |
| 5 | Role: `Raid Leader`, `Group Leader` or empty |
| 6–9 | Flags, `X` when set. Meaning not yet confirmed (see Q2) |

This file is used for presence (spec 007 R7) and raid attendance (spec 005).

## Open questions
- Q2: What do flag fields 6 to 9 in the raid roster dump mean? In the sample, one
  character has fields 6 and 7 set. They may be raid window settings such as master
  looter, main assist or puller.
