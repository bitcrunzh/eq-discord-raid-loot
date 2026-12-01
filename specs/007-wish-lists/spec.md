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
- R2: A character can't wish for an item it can't use by class and race. Items with
  unknown or ambiguous stats can be wished for.
- R3: When a wished item is shown in a loot session, and the character is present in the
  raid (R7), the bot requests a roll for the character in its tier. A main requests in
  tier 1, a box in tier 2, and an alt or persona in tier 3, following the eligibility rules
  of spec 001.
- R4: If several of a member's characters wish for the same item in the same tier, the
  bot uses the one the member ranked highest. Each wish list entry has a priority, set by
  the member.
- R5: The bot marks automatic requests as "from wish list" in the roll message. The member
  can withdraw or change them like any other request until the window closes.
- R6: When a character is awarded an item on its wish list, the entry is removed. The
  member can mark an entry to keep after an award (for items they need more than one of).
- R7: A character counts as present when it is attending the raid. Until attendance is
  read from game data (spec 005), it counts as present when the member has marked it as
  attending for the raid.
- R8: The loot master can turn off wish list requests for a loot session, or for one item.
- R9: A wish list is private by default: no one but its owner sees it, officers included.
  The member can make a character's wish list public, so that every member of the Discord
  server can see it.

## Acceptance criteria
- [ ] AC1: Given Aryn (main, Cleric) wishes for a cleric item and is present, when the item
  is shown, then a tier 1 request for Aryn appears, marked "from wish list".
- [ ] AC2: Given the same, but Aryn is not present, then no request is made.
- [ ] AC3: Given a member's box and alt both wish for an item in tier 3, then only the
  higher-priority character is requested.
- [ ] AC4: Given an automatic request, when the member withdraws it before the window
  closes, then they are not rolled for.
- [ ] AC5: Given Aryn wins a wished item, then the entry is removed from the wish list,
  unless it was marked to keep.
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
- Q2: Should presence mean the character itself is in the raid, or that the member has any
  character in the raid? This matters for tier 3 alts, which are often not logged in.
- Q3: Is there a limit on wish list length?
