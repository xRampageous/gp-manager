# GP Manager changelog

## 1.9.6 - 2026-12-26

### Fixed
- A save written by a newer GP Manager version stays untouched and opens read-only, even if its backup cannot be read.
- Closing the plugin while a profile backup is running still saves your latest changes without freezing RuneLite.

## 1.9.5 - 2026-12-20

### New
- Right-click any Ledger or Recent item row and choose **Correct…** (or use a receipt's **Correct** button) to correct it or edit its GP value; gains stay gains, costs stay costs, and Undo restores the original value. Corrected audit rows also offer **Correct…**.
- The Hidden items, Always show items, Hidden charges and Ignored items settings now explain exact names and * wildcards.

### Fixed
- Grand Exchange rows can now be ignored completely like item rows; the current row clears and future trades of that item are ignored until removed from Ignored items.
- Legacy Grand Exchange rows without a receipt no longer show a Remove action that did nothing; Ignore can hide them.

## 1.9.1 - 2026-12-17

### New
- Hover a Recent item to see its GP/h contribution to the current run.

### Fixed
- Grand Exchange tax item-sink sales (items bought by the tax sink without ever showing as an offer) now count as sales instead of landing in Review; the usual GE tax still applies.
- Collecting part of a Grand Exchange sale before the rest fills no longer leaves the coins in Review; the partial collections settle together as one sale.
- Removing a Grand Exchange sale Review entry now clears it from Recent and the Ledger.
- 2026 Christmas event items no longer book rows.

## 1.9.0 - 2026-12-11

### New
- Opening a receipt can now show where its price came from.
- Review rows are ordered by item name, newest first within each item.
- Live shows **Set goal** at the top-right of the hero while a run has no target, and the gear menu gains **Set target…**; both open the same target form.
- **End goal** returns Free play to its whole run, and on a named Grind it ends the Grind with Free play kept behind it. A Free play milestone set in the Milestone field now shows as the goal counting your whole run until you end it.
- The Ledger opens with only its focused table expanded (Gains unless a link focused another); the others stay folded until opened.
- A running Grind's card shows Running or Paused with its clock and rate and **End** there; the header **Stop** button is gone.

### Fixed
- Applying a verified ornament kit no longer books the swapped item as a gain or loss.
- Ornament dyes, crystal and graceful kits, LMS paints and Deadman toggles stay neutral for the base item, with only a counted kit's cost remaining.
- Oathplate slayer helmet creation, including the imbued versions, is now recognised.
- Graveyard quest junk such as captain's log variants and soul essence now stays neutral and books nothing, while stakes and ownership notes stay tracked items.
- Consumed Fremennik and Ghostly sail fabrics no longer book a made-up gain or cost.
- After sacrificing an item at Death's Coffer, selling the same item again now uses the correct cost instead of understating the sale result.
- More cooked foods now offer **Ate** when correcting an entry, including potato dishes, curry and cooked antelope, cod, mackerel, pike, haddock, halibut and paddlefish; crates and cargo no longer offer it.
- Hardcore Worlds prices now follow the Hardcore wiki price first, using your own GE trade prices only where the wiki has none.
- Ending a Free play session with **End** now also ends its Net or time goal, returning you to the whole run.
- Salt-crusted lamps now stay neutral and book nothing, like the other quest lamps.
- Sunken treasure no longer books a made-up 27gp gain.

## 1.8.5 - 2026-12-04
- **Discard** is unavailable during a raid, and **Delete Profile** keeps saved Grinds for reuse while deleting runs, the Ledger and totals.
- **Discard** stops the running Grind or session and deletes it; its receipts leave Net and All time, and nothing is saved in Grinds history.
- Bank withdrawals during a Grind no longer count as profit when the bank opens on a tag tab.
- The gear menu opens [Discord](https://discord.gg/sRV2AdBD9U) for bug reports and help, and the first side-panel visit offers a one-time **Join** or **Dismiss** invite.
- The Free play CURRENT row keeps its Session button on the right, aligned with Start and End.
- The Live hero no longer shows a redundant LIVE word; the green status still shows when a run is live.
- A Check that settles an automatic charge estimate now returns the tracked item value it over-counted, so later costs use the original price instead of a moved pool average.
- Uncharging Zorya's tome returns the stored runes without counting them as income, including a split return, a bank that closes first, or a charged tome the plugin has not seen since login.
- PvP kill groups and their opened entries show the Loot key icon instead of the first loot item's icon.
- A profile switch or Delete Profile forgets the old Blast Furnace coffer balance and pending drain; the new run starts from a fresh reading.
- All Time's Best/h, the reset notice and raid names stay visible at 213/225 px.
- A save written by a newer GP Manager stays read-only after a profile switch, so it is never edited or overwritten.
## 1.8.0 - 2026-12-02
- Grinds shows the current run under **CURRENT**, finished and saved runs under one **PREVIOUS** list, and **End** saves the free-play window as a read-only copy before folding it back into the run.
- Raids opens with one card per family, showing net, death fees, clears and the best drop; an abandoned mid-raid attempt is not a failed run.
- HUD+ shows one compact tray for the current run: per-NPC kills survive target switches, deaths keep a Lost row, and closing the tray clears old loot.
- Zorya's tome casts book 3 astral and 2 nature runes per attack, with special and faster follow-up casts in their own rows.
- Finished runs opened from Grinds can be corrected in the Ledger with the same preview, refusal reasons and Undo as the live run; saved copies and raid receipts stay read-only.
- Long sessions keep every booking within the 365-day default detail window instead of stopping at 30,000, and item rows and totals stay indefinitely; large histories save and load faster.
- A save from a newer GP Manager opens read-only and is never changed; update GP Manager to use it, and back up before switching back to an older build.
- Review entries can be corrected as **Gain**, **Loss**, **Neutral**, **Remove entry** or **Ate**, and a resolved gain reads Received.
- Recent is one newest-first list again, and a gain can be hidden from Recent and HUD+ without changing the Ledger or totals.
## 1.7.1 - 2026-11-18
- Ring of endurance charges count the doses used, and Hardcore Worlds use RuneLite prices and pay no Grand Exchange tax.
- Grand Exchange buys, change and collections settle exactly and group by item; bank-funded change no longer goes to Review.
- All 129 item sets pack and unpack as one row, quest-only and audited event items stay neutral, and activity currencies never book on their own.
- HUD rows hide names by default with exact small values, and Review rows can be removed from Recent with Undo.
## 1.7.0 - 2026-11-08
- Remove one entry or a grouped row after previewing its Net change, with one Undo.
- Raids tracks CoX, ToB, ToA and The Fractured Archive loot and death fees; KILLS and DEATHS cover PK loot and PvP losses.
- Bonds count their real cost when redeemed or gifted, sell like any item, and buying one on the Grand Exchange is neutral.
- Cooking, fletching, potion-making, smelting and crafting show measured outputs beside their ingredient costs, and charged items count what they use.
## 1.6.0 - 2026-10-20
- Live filters entries by Gains, Supply, Loss or Trade; Recent stays a 15-row list by default, up to 30.
- Save an optional session copy in Grinds without counting bookings twice, and reopen it with its real start date.
- Click ACTIVE to restart the session clock and GP/h from zero while the run keeps its total.
- Recent hides items, supplies or spells separately, with a note that totals stay unchanged.
## 1.5.2 - 2026-10-17
- Click ACTIVE to start a new session at zero while Free play or the Grind keeps its whole total; the Ledger keeps every row.
- Setting a target starts a new session too; Done clears the target and Again starts a new session with the same one.
- Reset free-play moves the current run to a FREE PLAY list and starts at zero; Delete Profile offers a backup first or deletes without one.
## 1.5.1 - 2026-10-17
- Clicking ACTIVE restarts GP/h and the clock from that moment while the run keeps its total.
- AFK pause is on by default at 3 minutes and leaves AFK time out of GP/h; set it to 0 to turn it off.
- Bank-funded Grand Exchange change no longer goes to Review, and Risk sits beside Grind with your looting bag included.
## 1.5.0 - 2026-10-16
- One Start Grind sheet lists saved Grinds and takes a new name with targets; every Grind is remembered.
- A shorter Targets form offers one-click picks and a Done button, and Start fresh moves Free play into Recent grinds at zero.
- AFK pause is available; Leagues, Deadman, beta and tournament worlds pause tracking, and Blast Furnace coffer drain counts as a cost.
## 1.4.1 - 2026-10-15
- Automatic tracking starts on login, while a manual pause or stop holds.
- The HUD+ aim gauge shows the remaining Net or time target, and Net aims count only what the run earns after the aim is set.
- Charge rows cover more items, loot keys show their chest's exact worth, and the sidebar uses Inter and JetBrains Mono.
## 1.3.4 - 2026-10-13
- History is started fresh one last time; updates preserve data from here on.
- Charge loads book their cost, and right-clicking a charge row hides its family or the whole item from Recent.
- Minigame loaners and Guardians of the Rift runes book cleanly, and imbuing swaps an item for its imbued form with no loss or gain.
## 1.3.3 - 2026-10-11
- Picking up something you dropped, or ammo you fired, shrinks the original row instead of adding a gain.
- Dwarf multicannon set-up and pick-up book nothing; only fired balls count.
- Checks count loads since the last Check, and PvP keeps kills, deaths, streaks and best kill per Grind in a smaller save.
## 1.3.2 - 2026-10-10
- New pixel-art icon: a coin sack marked GP.
## 1.3.1 - 2026-10-10
- Report a bug opens GitHub's bug and suggestion forms.
- Uncharging Bryophyta's staff reads as a measured spend, and Ground Items changes update the loot filter immediately.
- Backups in the same second keep the newer, and amounts cut off like the game.
## 1.3.0 - 2026-10-09
- Barrows gear and the Amulet of the damned wear down without Review; repairs count their fee.
- Bryophyta's staff charging is neutral, NPC purchases count, and house servant trips are neutral while wages and sawmill fees count.
- Ironmen can value items at high alch, and a Grand Exchange sale collected in parts shows as one sale.
## 1.2.1 - 2026-10-09
- Grand Exchange offers collected straight to the bank settle exactly, with sales tax never overstated.
- Review entries that can now be booked from their items are rechecked once when your profile loads.
## 1.2.0 - 2026-10-09
- Loot that goes straight into a looting bag, herb sack, gem bag, seed box or log basket counts.
- Death reclaim and instance fees paid from the coffer or bank count, and combining or decanting potions books nothing.
- Reverting or dismantling keeps an item's worth, and revenant weapons count one ether per attack.
## 1.1.2 - 2026-10-02
- Plugin Hub listing tidy-ups; removed unused code.
## 1.1.1 - 2026-10-02
- No thread is interrupted when saving.
- One tray streak per skilling run, starting with its first XP, and one ore row per smelting run.
- Deaths read Lost, production receipts name their skill, and removing worn gear is not Construction.
## 1.1.0 - 2026-10-02
- No save stutter: unchanged finished Grinds save from their stored form.
- HUD+ gets a cleaner header and centred item icons, and picked-up ammo lowers Supplies instead of counting as loot.
- Smaller for the Plugin Hub size limit: CSV export, the HUD+ hover panel, end cards and vs-average moments are removed.
## 1.0.3 - 2026-10-02
- Source size trims for the Plugin Hub limit; no behaviour change.
## 1.0.2 - 2026-10-02
- Source layout trims for the Plugin Hub limit; no behaviour change.
## 1.0.1 - 2026-10-01
- One GP/h everywhere; the Rate window and last 10m/15m lines are gone.
- Charging stays neutral either way round you load, and uncharging survives the confirm prompt.
- Cancelled Grand Exchange offers leave Pending, and menu text matches any language.
## 1.0.0 - 2026-10-01
- Live, Ledger and Grinds: tracking, a correctable ledger and saved activities with targets, favourites and recaps.
- HUD+ shows Net, GP/h, target progress and a loot tray; observed loot and supplies keep receipts and unknown prices stay unknown.
- Grand Exchange trades, PvP and deaths count from measured receipts; local profiles use safe saves and backups, and GP Manager makes no network calls.
