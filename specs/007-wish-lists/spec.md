# 007 Wish lists with automatic roll requests: Spec

Status: Draft
Owner: Brian
Last updated: 2026-12-01

## Summary
Members put the items each of their characters wants on a wish list. When a wished item
is shown in a loot session and the character is in the raid, the bot requests the roll
for that character in its tier automatically. Members don't have to watch every drop, and
the loot master doesn't wait for people to react. This builds on the one roll window from
spec 001 (amendment of 2026-12-01).

## User stories
- As a guild member, I want to keep a wish list per character, so that I don't miss an
  item I need while I'm busy in the raid.
- As a guild member, I want the bot to request a roll for me when a wished item comes up,
  so that I'm included even if I don't react in time.
- As the raid loot master, I want wish list requests to be visible, so that everyone can
  see why a member was rolled for.

## Rules and behaviour
- R1: A member can add items to, and remove items from, the wish list of any character
  they own, on the website and in Discord. Items are found with the item search (spec 004).
- R2: A character can only wish for items it can use by class and race (spec 004). An
  item whose stats are unknown or ambiguous can't be added, because its use can't be
  checked. There is no limit on the number of items on a wish list.
- R3: When a wished item is shown in a loot session, and the character is present in the
  raid (R7), the bot requests a roll for the character in its tier: a main in tier 1, and
  a box (a present alt, or a present persona of an alt) in tier 2, following the
  eligibility rules of spec 001. Wish lists never make tier 3 requests, so characters that
  aren't in the raid don't roll from their wish list.
- R4: If several of a member's characters wish for the same item in the same tier, the
  bot uses the one the member ranked highest. Each wish list entry has a priority, set by
  the member.
- R5: The bot marks automatic requests as "from wish list" in the roll message. The member
  can withdraw or change them like any other request until the window closes.
- R6: When a character loots an item on its wish list, the entry is removed
  automatically. Looting is detected from the EQ log (spec 003), or from an award to the
  character if the log hasn't shown it yet.
- R10: If the character still has other wishes for the same slot or slots as the looted
  item, the bot sends the member a Discord message asking them to review those wishes.
  For each one, it shows how it compares with the item just looted (the stat differences,
  as in spec 008), with a button to remove it and one to keep it.
- R7: A character counts as present when it is detected in the raid from game data: its
  name appears in the EQ log during the raid (for example in raid or group messages), or
  in a raid attendance dump (`/outputfile raidlist`) picked up by the client. Presence
  detection is shared with spec 005 (raid attendance).
- R8: The loot master can turn off wish list requests for a loot session, or for one item.
- R9: A wish list is private by default: no one but its owner sees it, officers included.
  The member can make a character's wish list public, so that every member of the Discord
  server can see it.

## Acceptance criteria
- [ ] AC1: Given Aryn (main, Cleric) wishes for a cleric item and is present, when the item
  is shown, then a tier 1 request for Aryn appears, marked "from wish list".
- [ ] AC2: Given the same, but Aryn is not present, then no request is made.
- [ ] AC3: Given two of a member's boxes are present and both wish for an item, then only
  the higher-priority one is requested in tier 2.
- [ ] AC9: Given an alt wishes for an item but isn't present, then no request is made for
  it in any tier.
- [ ] AC10: Given Bolt appears in the latest raid attendance dump, then Bolt counts as
  present.
- [ ] AC4: Given an automatic request, when the member withdraws it before the window
  closes, then they are not rolled for.
- [ ] AC5: Given Aryn loots a wished item, then the entry is removed from the wish list.
- [ ] AC11: Given Aryn loots a wished chest item and also wishes for two other chest items,
  then the member gets a Discord message comparing both with the looted item, and pressing
  Remove on one removes it from the wish list.
- [ ] AC12: Given an item whose stats lookup failed, when the member adds it to a wish
  list, then it is refused with a reason.
- [ ] AC6: Given a warrior, when the member adds a cleric-only item to its wish list, then
  it is refused.
- [ ] AC7: Given the loot master turned off wish lists for the session, then no automatic
  requests are made.
- [ ] AC8: Given a private wish list, then other members and officers can't see it. Given
  the member makes it public, then every member of the server can.

## Out of scope
- Priority or point systems (DKP and similar). A wish list only requests a roll.
- Reading attendance from game data (spec 005).

## Open questions
None at the moment.
