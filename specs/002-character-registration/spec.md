# 002 Character registration: Spec

Status: Approved
Owner: Brian
Last updated: 2026-12-01

## Summary
Guild members register the EQ characters they own, either on the website (logging in
with Discord) or with Discord commands: name, class, race, and whether each is their main,
an alt or a persona. Each Discord server can choose whether character changes need an
officer's approval. The loot rolls
(spec 001) use this to know each member's main, which characters they may pick in tiers 2
and 3, and which characters can use an item.

## User stories
- As a guild member, I want to log in with my Discord account, so that I don't need a
  separate password.
- As a guild member, I want to add, edit and remove my characters, so that I can roll with
  the right character.
- As a guild member, I want to mark exactly one character as my main, so that tier 1 rolls
  use it automatically.
- As a guild member, I want to manage my characters from Discord too, so that I don't have
  to leave Discord during a raid.
- As an officer, I want character names to belong to one member only, so that nobody can
  roll with someone else's character.
- As an officer, I want to choose whether character changes need approval in our Discord
  server, so that we can match how strict our guild wants to be.

## Rules and behaviour
- R1: Only members of a Discord server where the bot is installed can log in. Characters,
  settings and loot are kept separately per Discord server.
- R2: Members can add, edit and remove characters on the website and with Discord
  commands (`/char add`, `/char edit`, `/char remove`, `/char list`). Both follow the
  same rules.
- R3: A character has a name, class, race and type: main, alt or persona.
- R4: A member has at most one main. Making another character main turns the old main
  into an alt. A member with no main can roll only in tiers 2 and 3 (spec 001).
- R5: A persona has the same name as one of the member's own mains or alts, but a
  different class. Its race can differ from that character's, and is chosen per persona.
  Personas follow their main or alt: renaming it renames its personas, and removing it
  removes its personas. A main or alt can't change to the class of one of its personas,
  and one that has personas can't itself become a persona.
- R6: Race and class must be a valid EQ combination, for each character and each persona.
- R7: A character name (apart from personas of it) belongs to one member. If a member
  tries to add a name another member already owns, the website refuses and tells them to
  contact an officer.
- R8: Officers are members with the officer role configured for the Discord server. They
  can view all members' characters and move a character to another member, to settle
  disputes.
- R9: Each Discord server has an **approval required** setting, off by default, changed
  by officers. When it is on, these changes need an officer's approval: adding a
  character, changing a character between main and alt, and changing a character's class.
  Other edits and removals take effect at once.
- R10: A change waiting for approval is shown as pending to the member and to officers.
  Until it is approved, a new character cannot be used to roll, and a changed character
  keeps its old main/alt status and class.
- R11: Officers are notified of pending changes in a configured Discord channel, and can
  approve or reject them there or on the website. The member is told the outcome. A
  rejection may include a reason.
- R12: An officer can clean up the registry with a **guild roster dump** (the file the
  game writes with `/outputfile guild`), uploaded on the website or sent by the EQ client
  agent.
- R13: The server compares the dump with the registry by character name only. Class is
  ignored, because personas share a name with a different class.
- R14: Registered characters whose names are not in the dump are listed as **no longer in
  the guild**. The officer reviews the list and confirms removal, and can untick any
  character to keep it. Removed characters keep their past awards (R16).
- R15: Names in the dump that no member has registered are listed as **unclaimed**, so
  officers can remind members to register them. The list shows each name's class, public
  note and officer note from the dump, since guilds often write the main's name there.
- R16: Removing a character keeps its past awards in loot history, shown as a removed
  character.
- R17: Names are stored with EQ capitalisation (first letter upper case) and compared
  case-insensitively.

## Acceptance criteria
- [ ] AC1: Given a Discord user who is not in the guild's server, when they log in, then
  they are refused.
- [ ] AC2: Given a member adds a Cleric named Aryn as main, then Aryn appears as their main.
- [ ] AC3: Given a member with main Aryn makes their alt Bolt main, then Bolt is main and
  Aryn becomes an alt.
- [ ] AC4: Given a member owns Aryn (Human Cleric), when they add persona Aryn as a
  Gnome Wizard, then it is saved as a Gnome Wizard.
- [ ] AC5: Given a member owns Aryn (Cleric), when they add persona Aryn as a Cleric,
  then it is refused because a persona needs a different class.
- [ ] AC6: Given a persona with a name the member doesn't own, then it is refused.
- [ ] AC7: Given an invalid race and class (for example an Ogre Wizard), then it is refused.
- [ ] AC8: Given Aryn belongs to another member, when someone else adds Aryn, then it is
  refused with a message to contact an officer.
- [ ] AC9: Given an officer moves Aryn to another member, then Aryn and its personas belong
  to the new member and past awards are unchanged.
- [ ] AC10: Given a member removes a character with past awards, then history still shows
  the awards.
- [ ] AC11: Given a member adds a character with `/char add` in Discord, then it appears on
  the website too, and the other way round.
- [ ] AC12: Given approval required is off, when a member adds a character, then it can
  be used to roll at once.
- [ ] AC13: Given approval required is on, when a member adds a character, then it is
  pending, cannot roll, and officers are notified.
- [ ] AC14: Given approval required is on, when a member changes their main's class, then
  the old class stays in use until an officer approves.
- [ ] AC15: Given a pending change, when an officer rejects it with a reason, then the
  member sees the reason and nothing changes.
- [ ] AC16: Given two Discord servers use the bot, then each has its own characters,
  settings and loot.

- [ ] AC17: Given a roster dump without Bolt, when an officer runs the cleanup, then Bolt
  is listed as no longer in the guild, and is removed only after the officer confirms.
- [ ] AC18: Given a roster dump with Cyra, whom no member has registered, then Cyra is
  listed as unclaimed.
- [ ] AC19: Given a registered persona Aryn (Wizard) and a dump listing Aryn as a Cleric,
  then Aryn is not listed as missing.
- [ ] AC20: Given a member without the officer role, then they cannot run the cleanup.

## Out of scope
- Removing characters automatically without an officer confirming.
- Character levels, gear or spells.

## Reference: guild roster dump (Frostreaver)
`/outputfile guild` writes `<Guild name>_<server>-<yyyymmdd>-<hhmmss>.txt` in the EQ
folder. The guild name may be shortened in the file name (for example
`The Last Merry Wander_frostreaver-20261203-070210.txt` for "The Last Merry Wanderers").
There is one line per guild character. Fields are tab-separated (15 per line) and lines end
with CRLF. Sample, with made-up names:

```
Aryn	60	Druid	Wanderer		12/03/26	ANONYMOUS	Bolt		off	off	0		Bolt	
Cyra	60	Shaman	Wanderer		12/03/26	The Bazaar			off	off	0			
```

| Field | Meaning |
|-------|---------|
| 1 | Character name |
| 2 | Level |
| 3 | Class (full name) |
| 4 | Guild rank |
| 5 | Alt flag (empty in the sample; not yet confirmed) |
| 6 | Last on (MM/DD/YY) |
| 7 | Zone, or `ANONYMOUS` |
| 8 | Public note. In this guild it often holds the main's name |
| 9 | Personal note (likely; empty in the sample) |
| 10–11 | Tribute and trophy tribute (`on`/`off`) |
| 12 | Tribute donated |
| 13 | Last donation (likely; empty in the sample) |
| 14 | Officer note (likely; matches the public note in the sample) |
| 15 | Empty |

The dump shows each character's current class. A persona appears under the same name
with whichever class is logged in, so class is still not used for matching (R13).

## Open questions
None at the moment.
