# 004 Item stats lookup and Discord embeds: Spec

Status: Approved
Owner: Brian
Last updated: 2026-11-29

## Summary
Every item shown in Discord comes with its stats, preferably as a Discord embed, or at
least a link. The stats include which classes and races can use the item, and the roll
process uses them to filter which characters may roll. If an item can't be found, or its
name matches more than one item, it is marked and nobody is filtered out.

## User stories
- As a guild member, I want to see an item's stats in Discord, so that I can decide whether
  to roll without leaving Discord.
- As the loot master, I want ineligible classes and races filtered out automatically, so
  that nobody wins an item they can't use.

## Rules and behaviour
- R1: The server looks up each item in an item data source: by the game's item id when
  it is known (as in inventory dumps, spec 008), otherwise by name.
- R2: A successful lookup gives at least: name, the usable classes, the usable races, and
  a link to a full item page. Other stats (slot, AC, stats, effects) are shown when known.
- R3: Items are shown in Discord as an embed with the stats. If an embed can't be built,
  a link is shown instead.
- R4: If the name matches no item, the item is marked **not found**.
- R5: If the name matches more than one item, it is marked **ambiguous**. The loot master
  may pick the right one from the matches, which clears the mark.
- R6: For not found or ambiguous items, class and race filtering is skipped (spec 001).
- R7: Lookup results are cached so that the same item is not fetched again for every raid.
- R8: The loot master can search for items by name, with suggestions as they type, in
  Discord and on the website. A chosen item can start a new donated drop or be added to an
  open drop (spec 003).

## Acceptance criteria
- [ ] AC1: Given a known item, when it is shown, then Discord displays an embed with its
  classes, races and a link to the item page.
- [ ] AC2: Given an unknown item name, then it is marked not found and anyone may roll.
- [ ] AC3: Given a name that matches two items, then it is marked ambiguous and anyone may
  roll, unless the loot master picks the right match.
- [ ] AC4: Given an item looked up before, then the cached result is used.
- [ ] AC5: Given the loot master types "Sanguine" in the item search, then matching items
  such as Sanguine Eyepatch are suggested, and choosing one adds it with its stats view.

## Out of scope
- Editing item data by hand (could be a later feature).

## Open questions
- Q1: Which item data source for TLP Frostreaver? Candidates are Allakhazam, EQResource
  or Lucy-style item databases. A downloadable data set is preferable to scraping, which
  may break or be against a site's terms. To be researched in the plan.
