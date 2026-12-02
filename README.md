# GP Manager

See what you make after costs. GP Manager tracks your loot, supplies, losses and Grand Exchange trades as you play. Keep everything in Free play, or start a Grind for an activity you want to follow.

Works on normal, Ironman and Hardcore Ironman accounts, and on Hardcore Worlds characters. Ultimate Ironman isn't supported. Every account uses the same values; there is no ironman-specific pricing mode.

## Getting started

1. Install **GP Manager** from RuneLite's Plugin Hub.
2. Open its icon on the right sidebar and start playing. Tracking starts automatically.
3. To track an activity separately, open **Grinds → Start Grind**.

Settings are behind the wrench beside GP Manager in RuneLite's plugin list.

## Screenshots

Screenshots use illustrative sample data.

| Live | Grinds |
|:--:|:--:|
| ![Live](docs/screenshots/live.png) | ![Grinds](docs/screenshots/grinds.png) |
| Net, GP/h, supplies and recent receipts | Named activities, previous runs and All time |

| Raids | PvP ledger |
|:--:|:--:|
| ![All Time Raids totals and saved loot](docs/screenshots/raids.png) | ![PK loot and a pending loot key](docs/screenshots/pvp-ledger.png) |
| Raid family cards, collected loot and paid fees | A PK kill's loot and an unopened key's chest worth in Pending |

| PvP deaths | Ledger detail |
|:--:|:--:|
| ![PvP stats and death losses](docs/screenshots/pvp.png) | ![A loot key's ledger entry](docs/screenshots/ledger-key.png) |
| PvP death losses, separate from PvE and raid fees | Items and booked values inside a receipt |

## What you can track

- **Live:** Net after costs, GP/h and recent receipts. Right-click a Recent booking and choose **Remove entry…** to preview and confirm a correction. Grouped rows offer **Remove all N entries…**, which removes the whole row in one step that **Undo last removal** reverses. Click GAINS, SUPPLY, LOSS or TRADE to inspect that session's entries. Click Net to set a target; ACTIVE opens the session controls. Restarting a session keeps the full run's totals recorded.
- **Ledger:** see why an entry counted and open its retained receipts. Uncertain entries wait in Review; the row menu offers **Decide…** and **Report**, and the decision panel offers **Gain**, **Loss**, **Neutral** and **Remove entry**. A **Correct** menu on a used supply row also offers **Ate**. In the current run, **Correct → Remove entry** removes a booking from tables and totals, even if you later used or sold the item. After a removal, **⚙ → Undo last removal** restores it at its original prices; the separate Corrected audit keeps the receipt. Other corrections can be refused when an item's value is tied to other entries; the panel explains why. A finished run opened from Grinds can be corrected from its Ledger with the same preview and Undo; saved-session copies stay read-only. Receipts folded by retention stay summarized in their item rows and totals, so nothing leaves the totals.
- **Grinds:** name an activity, set targets, and see what is current. The page shows the current run header (Live or Paused; a Free play session window reads Current) under a **CURRENT · N** band and one **PREVIOUS** list of finished and saved runs across Activities, newest first. Same-name runs collapse under a group row with the count and latest state/Net and the latest run's own Rename/Start again or Restore/Delete menu; click to show the individual `NAME · day` rows and menus. Archived Activities stay out of PREVIOUS, but a current archived Activity keeps its header and Stop. The current run is never repeated. Saved Grinds without a current run stay manageable from **Start Grind** (right-click a saved name for Edit, Favourite or Delete). A custom Grind's current header is one line: state, name, Net, clock, **Grind**, the Activity menu and **Stop**, the single End; The actions wrap to a second line only at the narrowest sidebar. GP/h and the whole Grind Net/Active Time live in its tooltip. A phase shows the phase Net and clock while the tooltip keeps the whole Grind total. **Grind** opens one primary **Reset** plus Cancel: Reset zeros Net, GP/h and the clock and rebases the target, while the Grind total stays in All Time, PREVIOUS and the tooltip. Stop ends the whole Grind; with no custom Grind, the CURRENT section starts with **No Grind running** and **Start**. Free play's **Session** offers one primary **Reset** with Target… and Cancel: Reset opens a window at zero and never saves a copy; the End row remains the only save path. While that window is open, a 22 px **Session** row sits under the Free play header with its clock and Net and a compact **End**; End saves a non-empty window as a read-only **Saved** copy in Grinds PREVIOUS, then closes the session into the whole live run with no history row; a running target closes too, keeping its progress. The whole-run total stays on the line under Net, and **Fresh start** remains the only reset that moves the old run to Grinds. Restore clears the old session window and keeps its targets. A repeated End cannot duplicate its Saved copy, and starting a Grind while a session window is open asks you to End it first. The Free play header reads **Current** during the window and **Live** otherwise (Paused wins); the Live hero reads Current for the window and Live otherwise. The Live page is display-only for Net, ACTIVE and target setup. A saved Free play copy is named Session. Start Grind keeps its new-Grind target picks. Session orders Reset, Target…, Cancel; Grind orders Reset, Cancel. Ledger History groups same-name finished runs into one submenu with a count and short dates; paging counts names. Start Grind lists favorites first. All time brings your runs together with your best run and best GP/h.
- **Free play:** tracks activity outside Grinds. Set an optional milestone, or use **⚙ → Fresh start** to start again and keep the previous run in Grinds.
- **Raids:** entering CoX, ToB, ToA or The Fractured Archive unlocks the account's tab; you always open it manually. One card per raid family shows Net, death fees, clears and the best drop. The list holds completed raids and runs with a paid death fee; an attempt you left mid-raid is not a failed run. Saved loot from every raid sits in one collapsible table, and rewards count when collected or sent to the bank, once. RuneLite's Loot Tracker can provide an unclaimed reward preview.
- **PvP:** KILLS opens retained PK loot; DEATHS opens PvP death losses and looting-bag details. Both focus unopened loot keys in Pending, priced from the chest the game last showed you, and the Live key icon opens KILLS. PvE death records stay in Ledger, and raid fees also appear in Raids. BEST is a read-only figure. Choose **Loot display → PvP view → Always** to see the stats anywhere. Estimated RISK appears only in dangerous PvP areas, counts the keys you carry (always lost on death), and excludes stored charges, including bracelet ether and Fractured Archive item contents.

## HUD+

An optional in-game overlay shows Net, GP/h, targets and the current run's loot. Item rows stay compact: icon, exact value and quantity.

| With a target | On a raid run |
|:--:|:--:|
| ![HUD+ with a target](docs/screenshots/hud-grind.png) | ![HUD+ on a raid run](docs/screenshots/hud-raid.png) |
| Progress towards your target and recent loot | Per-run loot and per-NPC kill counts |

## What it counts

- **Supplies used:** food, potion doses, runes, ammunition, cannonballs and supported item charges.
- **Loot collected:** chest, key, casket and clue previews do not book their contents just by opening.
- **Grand Exchange:** observed collections, partly filled offers, tax and platinum payments above max cash.
- **Death and repair costs:** reclaimed gear stays neutral; observed fees and repairs count as costs. Barrows wear alone is not a loss.

Banking, storage and gear swaps stay neutral. Prices use RuneLite's G.E. prices, your overrides or an alch fallback; every account uses the same values. Hardcore Worlds characters use alch values until they trade an item on the Hardcore G.E., then that trade's price. Leagues, Deadman, beta and tournament worlds pause regular tracking.

When a change needs your decision, the Ledger explains it in Review.

## Your data

Data stays on your computer, separately for each account. Use **⚙** to back up your profile, find its location or **Delete Profile**. Restore a backup while RuneLite is closed. Saves upgrade in place: item rows, totals and your run history stay, and the newest 365 days of individual receipts stay by default (30, 90, 180 or 365 days in Settings). Older receipts fold into their item rows and totals, which are kept forever; there is no separate archive file, and an old `receipts.jsonl` is ignored. Grand Exchange settlements keep their detail at every age, so a very large trading history can save slower; keep a backup. Review rows, Grand Exchange settlements and saved-session copies stay in `sessions.json`, which is not part of the profile backup.

Keep GP Manager up to date. A save written by a newer GP Manager opens read-only and is never changed, so update GP Manager to use it. A save from an older version may not read newer corrections the same way, so back up before switching back. GP Manager makes no network calls of its own and never plays the game for you.

## Feedback

Found a bug or have an idea? Use **⚙ → Report a bug**, open an [issue](https://github.com/xRampageous/gp-manager/issues), ask in [Discussions](https://github.com/xRampageous/gp-manager/discussions), or join the [Discord](https://discord.gg/sRV2AdBD9U). A screenshot of the relevant Ledger entry helps. A Review row's **Report** menu opens the Review form; the decision panel's **Remove entry** stays audit-only.
