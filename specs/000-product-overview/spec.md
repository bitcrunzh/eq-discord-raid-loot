# 000 Product overview and architecture: Spec

Status: Approved
Owner: Brian
Last updated: 2026-11-29

## Summary
Move the guild's raid loot process (tiered `/random 100` rolls) out of the game and into
Discord, feed it automatically with data picked up from the EverQuest client, let guild
members register their characters on a website, and keep a permanent history of who
received which item.

## Goals
1. Loot rolls and awards happen in Discord, following the guild's tier rules (spec 001).
2. Game data (loot drops, raid members, rolls, other triggerable output) is picked up from
   EQ log files without manual typing.
3. Every guild member claims or creates their characters (name, class, and whether each is
   a main, box or alt) on the website, so the bot knows each roller's tier.
4. Every loot award is recorded and can be browsed historically.

## Architecture
- **EQ client agent**: a small program on the machine running EverQuest. It watches EQ log
  files and other triggerable outputs, parses relevant events and sends them to the server.
  Any guild member may run it, and several may run it at once. It is meant to grow into a
  general raid tool (for example a DPS parser and reports, and GINA-style triggered voice
  and chat warnings), so it is built to be extended with new features.
- **Server**: one Docker container that holds
  - the Discord bot (roll windows, awards, announcements),
  - the website (Discord login, character registration, loot history),
  - the API that the client agent and the website use,
  - a connection to the database (which may be a second container).

## Glossary
- **Member**: a guild member, identified by their Discord account.
- **Character**: an EQ character a member owns, with a name, class and race. Its type is one of:
  - **Main**: the member's primary character. Exactly one per member.
  - **Alt**: any other character the member owns.
  - **Persona**: a character with the same name as one of the member's mains or alts but a
    different class (EQ personas). A persona may also have a different race.
- **Box**: any of a member's characters, other than the main, that is attending the raid.
  Box is a raid status, not a registration type.
- **Tier**: a round of rolling. Tier 1 is mains, tier 2 is attending boxes, tier 3 is alts
  and personas (including characters not attending).
- **Loot permission**: the right to run loot rolls, given by a Discord role.
- **Raid loot master**: the member with loot permission who creates and runs the loot
  session for a raid.
- **Loot dump**: the list of items the loot master posts to a dedicated in-game chat
  channel after a kill, so the log reader can pick them up.
- **Item stats**: an item's details, including which classes and races can use it.
- **Drop**: a group of items offered for rolling together (the guild also calls it an
  auction). Its source is a boss kill, or donated for items given away or passed on.
- **Roll**: the process of handing out one item (with N copies) through the tiers.
- **Award**: the assignment of one copy of an item to a character, recorded in history.

## Out of scope (for now)
- DKP, EPGP or any points system.
- Automatically handing items over in game. Officers still trade or loot the item by hand.
- DPS parsing and triggered warnings in the client (planned for later, not specified yet).

## Decisions
- The bot can serve several Discord servers. Characters, settings and loot are kept
  separately per server. Roles (officer, loot permission) and channels are configured
  per server.
- Server: EverQuest TLP **Frostreaver** (Daybreak live servers' log format and item data).

- Hosting (answers Q2): the server runs as Docker containers on the owner's Synology NAS.
  HTTPS is configurable: either an existing reverse proxy in front of the server handles
  the certificate (for example the NAS's own reverse proxy with Let's Encrypt), or the
  deployment handles HTTPS and Let's Encrypt itself.

- Client inputs (answers Q5): by default the client watches the EQ log file and the
  `/outputfile raidlist`, `/outputfile guild` and `/outputfile inventory` files. The user
  on the PC running the client can choose which of these it watches and where it looks
  for them (the EQ folder and log folder).

- Client and PCs: a member plays on one or more PCs, and two members never share a PC. A
  member can run several EQ instances on one PC, from one installation folder or from
  several. So one client runs per PC, serves one member, and watches every configured EQ
  installation folder on that PC. The client lists the character names it finds from the
  log file names (`eqlog_<Character>_<server>.txt`) in those folders, and the user chooses
  which characters it monitors. It picks up the logs and output files of the chosen
  characters only.

## Open questions
Answered in the approved plan: Q3 (PostgreSQL) and Q4 (a per-member token issued on the
website).
