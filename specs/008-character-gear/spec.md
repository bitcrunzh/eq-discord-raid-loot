# 008 Character gear, profiles and upgrade comparison: Spec

Status: Draft
Owner: Brian
Last updated: 2026-12-01

## Summary
Members upload what their characters wear, from the EQ inventory dump. They upload it on
the website, or the client agent sends it automatically. When an item is offered for
rolling, a member can see how it compares with what each of their characters wears now.
That makes it easy to see whether an item is an upgrade before requesting a roll.

## User stories
- As a guild member, I want my characters' gear uploaded automatically from the EQ client,
  so that it stays current without extra work.
- As a guild member, I want to upload an inventory dump on the website, so that I can add
  gear for a character I don't run the client on.
- As a guild member, I want to see the difference between my current gear and an item up
  for rolling, so that I know quickly whether it is an upgrade.
- As a guild member, I want to share a character profile that looks like the EQ inventory
  window, with estimated stats, so that guildmates can see my gear when I choose.

## Rules and behaviour
### Uploading gear
- R1: Gear comes from the EQ inventory dump (`/outputfile inventory`), which the EQ client
  writes as a file per character in the EQ folder.
- R2: A member can upload a dump on the website for any character they own.
- R3: The client agent notices when a dump file is written or changed, and sends it to the
  server for the character the file belongs to. It sends dumps only for characters
  registered to the member the client is set up for.
  One client serves one member and watches every EQ installation folder on that PC that
  the member configures (spec 000).
- R4: A new dump replaces the character's earlier gear. The upload time is stored and
  shown with the gear.
- R5: A dump for a name that has personas is ambiguous, because the file doesn't say the
  class. The member picks which persona it belongs to, and the website asks when the
  client has sent one.

### Character profile
- R11: Each character with uploaded gear has a profile. It shows the worn gear laid out
  like the EQ inventory window, with the character's estimated stats (armour class, hit
  points, mana, endurance, attributes and resists) added up from the gear.
- R12: The profile can show buffs: the viewer can toggle common buffs on, and the
  estimated stats then include their effects. Buffs are only a view and are not stored
  with the character.
- R13: The member sets each character profile's visibility: **private** (only the owner,
  the default), **guild** (members of the same Discord server) or **public** (anyone with
  the link). Gear comparisons (R6) are always private to the member.
- R14: The member can share a profile in Discord (the bot posts a summary with a link)
  and from the website (a link). Sharing follows the profile's visibility: a private
  profile can't be shared.

### Comparing with offered items
- R6: When an item is shown in a loot session, a member can ask for a comparison. They
  can do this in Discord, in a reply only they see, and on the website.
- R7: The comparison lists each of the member's characters that can use the item. For
  each one, it shows the item worn in the slot or slots the item fits, and the stat
  differences: armour class, hit points, mana, endurance, attributes, resists, and other
  stats when known.
- R8: For items that fit several slots (ears, fingers, wrists), the comparison is made
  against each worn item in those slots.
- R9: If the offered item's stats are unknown or ambiguous (spec 004), no comparison is
  shown, and the reply says why. If a worn item's stats are unknown, that row says so.
- R10: If a character has no gear uploaded, the comparison says so and links to the upload
  page. The comparison and the profile always show when the gear was last uploaded, without
  any warning about its age.

## Acceptance criteria
- [ ] AC1: Given a member uploads a valid inventory dump for Aryn on the website, then
  Aryn's gear is stored with the upload time.
- [ ] AC2: Given the client sees a new dump file for a character registered to its member,
  then the gear is uploaded without any action from the member.
- [ ] AC3: Given the client sees a dump for a character not registered to its member, then
  it is not uploaded.
- [ ] AC4: Given Aryn wears a chest item with 20 AC and 50 HP, when a chest item with 25 AC
  and 40 HP is shown, then Aryn's comparison shows +5 AC and −10 HP.
- [ ] AC5: Given a ring is shown, then the comparison lists both worn rings.
- [ ] AC6: Given the offered item's stats are unknown, then no comparison is shown, and the
  reply says why.
- [ ] AC7: Given a member asks for a comparison in Discord, then only that member sees it.
- [ ] AC8: Given Aryn has personas, when a dump for Aryn is uploaded, then the member is
  asked which persona it belongs to.
- [ ] AC9: Given Aryn's profile is private, then other members see nothing. Given it is set
  to guild, members of the server can open it, and people outside the server can't.
- [ ] AC10: Given Aryn's profile shows 3000 HP, when the viewer toggles on a buff that
  adds 200 HP, then the profile shows 3200 HP. Turning it off shows 3000 again.
- [ ] AC11: Given a guild-visible profile, when the member shares it in Discord, then the
  bot posts a summary with a link to the profile.

## Out of scope
- Bank and bag contents beyond worn gear. They may be stored, but are not compared.
- Scoring whether an item is an upgrade overall (stat weights per class).
- Exact in-game stat formulas. Profile stats are estimates added up from gear and buffs.

## Reference: inventory dump (Frostreaver)
`/outputfile inventory` writes `<Character>_<server>-Inventory.txt` in the EQ folder. It
starts with a header line, `Location	Name	ID	Count	Slots`. Each line after it has 5
tab-separated fields, and lines end with CRLF. A sample (excerpt):

```
Location	Name	ID	Count	Slots
Charm	Empty	0	0	0
Ear	Fused Mnemonic of Khati Sha	63170	1	6
Ear-Slot1	Empty	0	0	0
Head	Crown of Ambivalence	26763	1	6
...
General 1	Orange Hand Made Backpack	32002	1	10
General 1-Slot2	Shissar Blood	22915	18	6
...
Bank3	Trakanon Idol	20883	1	6
SharedBank2-Slot4	Wax Flower	24093	11	6

KeyRing	Name	ID
```

| Field | Meaning |
|-------|---------|
| Location | Slot. Worn slots come first: Charm, Ear, Head, Face, Ear, Neck, Shoulders, Arms, Back, Wrist, Wrist, Range, Hands, Primary, Secondary, Fingers, Fingers, Chest, Legs, Feet, Waist, Power Source, Ammo. Ear, Wrist and Fingers appear twice, in left/right order. `General 1`–`General 12` are inventory slots, `Held` is the cursor, and `Bank<n>` and `SharedBank<n>` are bank slots. `-Slot<n>` means a slot inside a bag, or an augment slot of a worn item; these can nest, as in `General 1-Slot7-Slot1`. |
| Name | Item name, or `Empty` |
| ID | The game's item id (0 when empty). It identifies the item exactly, so lookups (spec 004) can use it instead of the name. |
| Count | Stack size |
| Slots | Slot count or a slot-type code (6 for most items, 8 or 10 for bags). Not used. |

After the items, a blank line and a `KeyRing	Name	ID` section follow, with keys listed
below it (empty in the sample).

Worn gear is every row whose Location is a worn slot name with no `-Slot` suffix. Rows
for worn augment slots (`Ear-Slot1`) are augments in that item.

## Open questions
- Q2: Which buffs should the profile offer, and where do their stat effects come from?
  (To be researched in the plan, with the item data source in spec 004.)
