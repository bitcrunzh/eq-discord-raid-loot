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
| Item looted by the log's own character | probably `--You have looted a … from …'s corpse.--` | Needs a sample |
| In-game random | `**A Magic Die is rolled by Ilvar. It could have been any number from 0 to 100, but this time it turned up a 63.` | Confirmed |
| Boss killed | `Thall Va Kelun was slain by Brenna!` | Confirmed |
| Chat channel message | `Arvel tells General:1, '…'` (own: `You tell <channel>:<n>, '…'`) | Confirmed for others |
| Loot dump in the loot channel | expected `You tell <lootchannel>:<n>, '<item>, <item>, …'` (item links are written as plain names) | Needs a sample |

Notes:
- The article before the item name (`a`, `an`) is not part of the name, and names may
  contain apostrophes and commas, so the parser matches up to ` from ` … `'s corpse.--`.
- Some attackers in the log are pets, so names seen in combat lines are not all
  characters.
- The in-game `/random 100` range is 0 to 100. Rolls in Discord are generated by the bot
  (spec 001, same default range of 0 to 100), so in-game randoms are not used for awards.

## Open questions
- Q1: Still needed: a sample of a loot dump in the loot channel, and of the log's own
  character looting (`You have looted …`). Looting by others is confirmed (see the
  reference section).
