# GP Manager changelog

## 1.8.0 - 2026-12-02

- Raids opens with one card per raid family: Net, death fees, clears and the best drop. The list shows completed raids and runs with a paid death fee; an attempt you left mid-raid is not a failed run.
- Grinds is simpler: a run's row menu opens it in the Ledger, renames it, starts it again or deletes it. The old per-run detail card is gone.
- Grinds now shows only the **current** Activities under a **CURRENT · N** band: a live custom Grind shows its current Net and clock in a one-line Live/Paused header with Grind, menu and Stop; GP/h and the whole Grind total sit in its tooltip; a phase shows the phase Net and clock, the actions wrap only at the narrowest sidebar; Free play shows Live without a session window, Current with one, and Paused when it is set aside or manually paused; a manually paused custom Grind also reads Paused. The current run is never repeated in the list. One **PREVIOUS** table holds every finished and saved run across Activities, newest first. Runs sharing a Grind/session name are grouped under one collapsed row with the count, latest state/Net and the latest run's own Rename/Start again or Restore/Delete menu; click the group to show its individual `NAME · day` rows and their existing menus. Archived Activities stay out of PREVIOUS, but a current archived Activity keeps its header and Stop. It is hidden when empty. Named Grinds with no current run are managed from the Start sheet (Edit/Favourite/Delete on the saved name). A saved or history copy linked through its stable Grind id stays under that Grind even if the transient Grind flag is missing; a Free play session with no id stays Free play. A custom Grind's current header is one line. Grind opens one primary Reset plus Cancel: Reset zeros Net, GP/h and the clock and rebases the target while the Grind total stays in All Time, PREVIOUS and the tooltip. Stop ends the whole Grind; with no custom Grind, the CURRENT section starts with No Grind running and Start. A paused Free play does not duplicate Grind. Free play's Session offers one primary Reset with Target… and Cancel: Reset opens a window at zero and never saves a copy, so the End row stays the only save path. While that window is open, a 22 px Session row under the Free play header shows its clock and Net with a compact End; End saves a non-empty window as a read-only Saved copy in Grinds PREVIOUS, then closes the session into the whole live run with no history row; a running target closes too, keeping its progress. Fresh start remains the only history-row reset. Restore clears the old session window and keeps its targets. A repeated End under a running target adds no second Saved copy. Starting a Grind while a Free play session window is open is refused with Stop the Free play session first; general stays unpaused and the window stays. The Free play header and Live hero read Current during the window and Live otherwise. A target on a Grind no longer starts a new Live session. Live Net/ACTIVE and the target card are display-only now; Grind setup lives in Grind. Ledger History groups same-name finished runs into one submenu with a count and short dates, and pages by name. Start Grind lists favorites first. A saved Free play copy is named Session; saved Grind copies keep their name. All time and Start Grind stay; per-Activity bands, GRINDS/SESSIONS lists and the current-row duplication are gone. No Compare, per-Activity GP/h, run count or archive UI.
- The All Time Grinds card shows your best run and best GP/h; its title no longer carries a count. A live section's tooltip keeps the run's rate, active time, targets, pace and comparison with its last finished run.
- HUD+ shows one tray for the current run: per-NPC kill counts survive target switches, deaths keep their Lost row beside the loot, and the heading divides the run's whole Net by every kill.
- HUD+ item rows use the compact icon row with exact small values, the tray caps at four rows, and the former full-value, tray-keeps and streak-length settings are gone. Hide item names is back for showing names beside the icons.
- A HUD+ loot row shows its quantity once: when the name already carries it, the value no longer repeats it.
- The Ledger's KILL and DEATH views show unopened loot keys in Pending with the exact worth observed at the Loot Chest; the Live key icon opens KILLS, and RISK counts the keys you would lose on death.
- The saved-session and raid Ledger strip no longer says read-only; the missing Correct menu shows they cannot be changed. A finished run opened from Grinds keeps its Correct menu.
- Recent is one newest-first list again: the sort button and multi-row selection menus are gone. Each row keeps its single Open, Remove, Hide and Ignore actions.
- Grand Exchange settlements keep their typed detail so their result cannot drift. A very large trading history can make saving slower, so keep a backup.
- Long sessions keep every booking inside your detail-retention window (365 days by default) instead of stopping at 30,000, and item rows and totals stay forever; the separate archive file is gone. Large histories save and load faster and use less memory.
- Your save now records its format: a profile saved by a newer GP Manager opens read-only and is never changed, so update GP Manager to use it. Keep GP Manager up to date and back up before switching back to an older build, which may not read newer corrections the same way.
- Finished runs opened from Grinds can be corrected from their Ledger with the same preview, refusal reasons and Undo as the live run, including Review decisions, Gain, Loss, Neutral, Remove, Ate and Split. Saved session copies, raid receipts and the mixed Runs today view stay read-only.
- ⚙ Reset free-play is now ⚙ Fresh start: it still keeps Free play so far in Grinds and starts a new run at zero.
- The Runs today view no longer repeats "Current run + runs started today" above its table; the scope name and totals are unchanged.
- The Ledger keeps an item's name, quantity and total after its oldest bookings are summarized, so a long session no longer hides items that its summary still counts.
- The Always show items, Hidden charges, Hidden items and Ignored items settings show only their names now; the plugin keeps its place within RuneLite's size limit.
- The Ledger's ··· menu can copy the visible tables as CSV: each line carries the item name, quantity and signed value.
- Clicking an item in Recent opens its detail in place with a back link to Recent, instead of switching to the Ledger; Review and neutral rows keep the old path.
- A Review entry's **Correct** menu offers **Gain**, **Loss**, **Neutral**, **Remove entry** and **Ate** on a recognised food item. The Review row menu offers **Decide…** and **Report**; the decision panel keeps the four decisions. Report opens the public Review form; Remove entry asks for confirmation and supports Undo.
- The Review decision panel uses the same **Gain**, **Loss**, **Neutral** and **Remove entry** names; the net preview and confirmation say loss.
- A loss chosen as **Ate** reads Ate instead of Used on its row and opened receipt; it is offered on the food names the plugin recognises, applies at once as one Undoable change, and the Correct menu drops Ate once it is applied. It joins the food's normal **Ate** row, including when that row is in Supplies and the Review receipt sat in Losses; a normal Used row is never renamed or absorbed. Runes, ammunition, potions and other non-food Review rows keep Gain, Loss, Neutral and Remove entry. A corrected automatic gain that now counts as a Cost can be named Ate too. A food Loss with an Eat action also reads Ate. A resolved Gain reads Received; the receipt stays in Corrected. Neutral stays neutral and Remove stays audit-only.
- In an older mixed Blighted anglerfish award-and-bite entry, the award leg now reads **Received** (with “Counted automatically.”) and joins the normal Received Blighted anglerfish row, so an old +62 award and the usual award stack become one row; the bite stays **Ate**. New award-with-a-bite bookings still split into their own rows.
- Fixed a Grand Exchange settlement receipt that could list the same sale twice after a collect or relog, doubling its entry and inflating the result.
- Zorya's tome casts now book as you attack: each attack, whichever body animation your character uses, spends 3 astral and 2 nature runes and shows one row named after the tome. Opening that row names the runes it used. The special attack and the faster 2-tick casts that follow it each book their own row, and no Check or charging is needed.
- A Market receipt with no tracked purchase basis now says “Basis: Not tracked (bank or pre-tracking)” instead of “Previously counted: Unknown”.
- Ordinary item rows and charge rows in the Ledger and Live Recent share one menu: Open in Ledger, Remove entry… (Remove all N entries… for a grouped row) and Ignore this item completely. Removing affects only that booking, so later rows of the same item still count. Ignoring turns the selected rows into an audited Ignore and adds the item (or the weapon for a charge row) to Ignored items; later bookings of that item alone book as Ignored, a row mixed with other items still books normally, potion doses count as one family, and a weapon's future charges book as Ignored without ignoring its runes. Spells, fees, deaths, Market rows and Coins keep Remove only. Removing the name from Ignored items restores future rows.
- The Ignore menu names the row it acts on: “Ignore this supply completely” on supply rows and “Ignore this charge completely” on charge rows, while ordinary loot keeps “Ignore this item completely”. The action, confirmation and saved list are unchanged.
- The “Always show” list is now labelled “Always show items”, with a description explaining that it keeps those items visible below Minimum loot or on the Hidden items list.
- Right-click an item gain in Recent and choose Hide from Recent & HUD: the item leaves Recent and HUD+ but stays in the Ledger and every total. Restore it by removing its name from Loot display › Hidden items. Charge rows keep Hide this charge and Hidden charges. The old loot-filter modes and highlight colours are gone.
- The HUD+ tray starts a fresh lap at the Wilderness and Brimhaven agility dispensers and at each Agility Pyramid lap, so laps no longer pile up in the tray.
- The HUD+ tray now clears when it closes after Tray seconds, so old loot does not reappear; the newest-booking chip and the run's kill count stay.
- Grinds no longer has the Archived filter, saved-session list or copy-summary actions. Saved sessions, archived Grind flags and run history already on disk are preserved; only those management controls are gone.
- The Ironman high alch setting is gone: every account uses the same values, with alch only for items no market can quote. Hardcore Worlds keep their own learned prices and zero Grand Exchange tax.
- Fixed a Grand Exchange tax estimate for sales whose total exceeds 250M and whose fills had different prices; Hardcore and tax-exempt sales stay exact.
- Fixed a factory reset followed by a profile switch potentially starting a session on its own.
- Fixed a best-kill figure that could lose value when a kill's receipts were compacted together.
- Fixed a corrupt saved Market record being treated as a normal sell when explaining a movement.
- The clock and GP/h of a run with a target keep counting from the target's own session after loading a save, instead of reading the whole run.
- Starting a Grind says it started only when it really did.
- Fixed an Agility dispenser award that landed with a bite being sent to Review; the award and the bite now book as separate rows.
- The Raids overview now shows 15 runs like its table, and the Archived filter resets when the sidebar owner changes or reloads.
- A review row's tooltip names its state once, a disconnect clears the sidebar's logged-in state, and a session lookup with no id no longer fails.
- The gear menu's **Changelog** item is now **Discord**, opening the GP Manager Discord invite.

## 1.7.1 - 2026-11-18

- Ring of endurance loads count the potion doses actually used; charging, depletion and Uncharge keep the ring's value, and later potion drops still count as loot.
- Hardcore Worlds items use RuneLite's market estimate until your own Grand Exchange trades establish a price, with alch value as the fallback when no estimate exists.
- Hardcore Worlds Grand Exchange sales correctly pay no tax, including partial fills and collections after restarting.
- Reduced plugin size and unnecessary Ledger calculations while keeping all tracking features, displayed values and saved data unchanged.
- Quest items are recognised across the whole game, not just one quest: an ambiguous mixed change such as making a Stuffed dog becomes neutral instead of asking for Review. Normal Market, loot and production rows are unchanged.
- Review rows can now be removed directly from Recent with the same confirmation and Undo as other entries, without opening the Ledger first.
- During Death on the Isle, the Head Butler's held items and their return are treated as custody instead of a loss followed by fresh income.
- Grand Exchange purchases paid from the bank show their exact change as neutral immediately, even when the item goes to the bank, a completed buy is collected as items and notes in separate clicks, or the collection box's **Bank** action sends the item straight to your bank; the purchase row appears at that click, not only after reopening the exchange. Several offers' items and change collected in separate Collect actions remain supported.
- Settled Grand Exchange buys and sells are grouped by item and side in Recent and the Ledger, while every offer remains available in the row's receipts.
- All 129 current Grand Exchange item sets can be packed and unpacked from the Item Sets window as one production row without a Review, including metal, trimmed/gold, god, dragonhide, Barrows, Moon, mystic, treasure, potion, book-page and league sets.
- Dragonfire shield, dragonfire ward and ancient wyvern shield are tracked as one item in their charged and uncharged forms. Their charges are not GP-based, so charging or emptying them creates no gain, loss or Review.
- Remove entry from Recent now asks on Live with the item name and exact Net change instead of opening the Ledger. Select or deselect Recent rows from their menus, or choose Deselect N rows when several are selected, then choose Remove selected to remove them as one question and one Undo. Food and potion bites that settle together keep their own Ate/Drank rows, including the final one-dose sip.
- Depositing a bond in the bond pouch, or taking it back out, is storage instead of a loss and a fresh gain.
- Minnows use the Fishing Trawler's 40-to-one raw shark exchange, so they no longer show an unknown value.
- A fast Grand Exchange sale that clears before its inventory loss is settled still uses the item's known acquisition basis, so a real sale does not become a Review.
- Essence pouches now count the measured paid essence used when emptying and crafting happen together; empty-only and filling remain neutral.
- A coal bag's confirmed contents now join the carried snapshot. Check, fill and empty messages seed the count; furnace and Superheat smelting book the bag's coal share when loose coal runs out, and mining base coal into an open bag updates it. Unknown contents stay unknown rather than being guessed.
- Dizana's quiver ammo now uses its live varps and the pre-death snapshot, so a death no longer prices held arrows as fired or books the grave return as fresh loot.
- Switching the Imcando hammer, wearable saw or Wintumber torch between main-hand and off-hand is one owned item and books no row.
- Pay-dirt mined at the Motherlode Mine, or deposited at its hopper, no longer books; the cleaned ore and nuggets still count.
- Quest-only junk and audited event/cosmetic sets (Shells, instruments, Test kebabs, Butler props, Current duck, Heart of Darkness emissary gear, Red Reef diving gear, quest books, the Fallen From Grace sunstone cores/keys/notes and similar) are never booked; any batch containing them is treated as one neutral quest transaction, so leftover ordinary container swaps such as Scrambled's empty cup/bowl cannot become Review. Tradeable quest ingredients and real quest gear still count. Wasp stings and both wasp dart types from The Birds and the Wasps are also neutral; opening Bea's supplies counts its contents, while the unopened bag is worth nothing. Existing Review, neutral and quest-junk entries are cleaned up once when a profile loads and leave Recent and normal Ledger views, while the Corrected audit and Undo remain.
- HUD item rows now hide item names and show exact values under 10M by default; the HUD+ settings can switch both back, and the item tray streak now ends after 20 seconds by default.
- Wilderness agility tickets, Agility Arena tickets and Castle Wars tickets are non-GP activity tokens and never create a passive Ledger row; Castle Wars decorative reward gear is treated the same way, while ticket-paid exchanges for ordinary goods remain recognised and other loot still counts.
- Bank withdrawals stay neutral while the session is Idle-paused; a direct Withdraw-All no longer becomes counted income when the bank closes before settlement.
- Grand Exchange buys funded partly from the bank keep their change neutral instead of sending it to Review.
- Motherlode Mine sack claims now book the ores you actually received, using the game's own claim report, so using the bank deposit box between claims no longer under-counts them. Pay-dirt itself never books, and found gems keep their existing found and dropped rows.
- Grand Exchange offers that were placed in an earlier session show their item name when they settle, instead of a blank row.
- Stardust, unidentified minerals, golden nuggets, abyssal pearls and hallowed marks are activity currencies and no longer book on their own: mining or receiving them creates no row, and spending them books only the reward you bought. Charging a celestial ring or signet with stardust is neutral. Barronite shards and deposits from Camdozaal and daeyalt shards and essence from the daeyalt mine work the same way, while the barronite mace and runes crafted from daeyalt essence still count.
- Small internal cleanup; every total, row and saved value is unchanged.
- Removed the non-working keyboard activation layer and its focus-restoration styling; mouse behavior, selection and accessible names remain. The All Time Grinds card keeps Net, GP/h and Active; its hover detail and best line were removed in the size pass.

## 1.7.0 - 2026-11-08

- Preview the Net change before removing one entry or a whole grouped Recent row, with one Undo to restore the removal.
- Track CoX, ToB, ToA and The Fractured Archive loot and paid death fees in Raids; raid entry or retained raid receipts reveal the tab without opening it automatically.
- Open KILLS for recorded PK loot and DEATHS for PvP losses, including known looting-bag contents and the booked skull tier.
- Buying a bond on the Grand Exchange is neutral, like any purchase; converting it counts the conversion window's fee once, using inventory coins first.
- Bond rows that older versions left in Review stay there for you to decide.
- Redeeming a bond or gifting it to another player counts what you paid for it, or a bond's Grand Exchange price if GP Manager did not see you buy it; selling it shows its result like any other item. Neutral bond state rows stay in Ledger.
- Supported cooking, fletching, potion-making, smelting and crafting steps share an output item row with measured quantities and original ingredient prices in details.
- Grand Exchange refunds no longer hide supported dough or pizza preparation; blue GE amounts show the actual Result, including losses and large partial collections.
- Dropping two different items a tick apart now books one Dropped row, and picking them back up cancels it, even with a bank opened or closed in between. Before, the drop could count as a supply and the pickup as new loot, or one item went missing.
- Loot and supplies from before a bank opens still count, and pickups immediately after closing it do not become new loot.
- Blue Moon's Weapon Freeze keeps your weapon owned through the freeze, including changes to spare weapons or loose ammunition.
- Deep sea trawling counts net catches as they happen, including crew catches, cargo deposits and catches after partial emptying; separate pickups still count.
- Boat cargo deposits stay storage, and open gem bags count Wyrmscraig golem gifts; herbs, seeds, coal and Hunter-pouch catches sent into containers count normally.
- Plank sacks, master scroll books, bow string spools and ring of the elements retain stored contents; using their supplies counts, including flax spun straight into a spool.
- More charged items count their measured resources, including the Obligator, Zorya's tome, archivist's folio and Cowbell amulet; shared celestial stardust counts once.
- Charging and uncharging supported amulets, teleport items and other charged gear stays neutral; their used charges count as supplies.
- Reverting a crystal tool counts only its crystal shards, even when you take your time in its two confirmation dialogs; a Revert already left in Review is fixed once, on your first login.
- Crystal shards are valued at what growing them costs, about 11,000 each (the OSRS Wiki's figure), instead of the teleport seed exchange, so shard charges and Reverts no longer read about 70% high.
- Opening a casket, cache of runes, frozen cache, forgotten lockbox, mystery box, bounty crate or supply crate counts its contents without a Review.
- Wintertodt's bruma roots, kindling, herbs and rejuvenation potions, Zalcano's tephra and the Mage Training Arena's room items no longer book anything; their rewards still count.
- Seedlings take their sapling value; potting, watering and growth no longer create extra gains or Reviews.
- Reward packs and Spoils of War count their contents when opened; item-currency purchases and sales are recognised as trades.
- More currencies use their own alch value; merfolk tridents and Mermaid's tears use their correct identities, and active blood essence, blessed bone shards and blessed bone statuettes keep zero value.
- Trading a spare Dizana's quiver to Minimus counts one exchange; Death's coffer confirmations remain storage.
- Review hints, confirmations, splits and grouped Undo respect protected stock and keep accurate Net changes at very large values.
- Price recovery retains the right later sale profit; items awaiting prices stay out of Recent while remaining in Ledger.
- Large item values, Ledger details, potion costs, targets and Grind averages keep their correct signs and totals; platinum tokens count as cash.
- Grand Exchange collections, raid rewards, borrowed supplies, blighted doses and armour repairs retain their proper costs after hops or restarts.
- Recovered gear stays neutral and only the death fee counts; GP Manager no longer adds a gravestone icon or reclaim-pending display.
- Save sessions in Grinds and rename saved sessions or finished runs; the Getting started guide and View recap sheet have been removed.
- Open offers appear at the GE icon beside Recent, while settled results remain in Recent; Live tables share its row sizing and supplies use dose counts.
- Gear and rune-pouch moves always stay neutral, history is always kept locally, and player chat cannot trigger accounting.
- Save warnings, loading busy files, Ledger corrections and Undo are more reliable; undecided Reviews remain available until you decide.
- Cannonballs returned from a deployed cannon no longer count as fresh income, and using a teleport tablet as tracking starts counts its cost.
- Hardcore Worlds characters are tracked with their own economy: an item counts at its alch value until you trade it on the Hardcore Grand Exchange, then at the price your trade got; a death there counts the items its gravestone deletes, known looting-bag contents included. Leagues, Deadman and other special worlds stay paused.

## 1.6.0 - 2026-10-20

- Click Gains, Supply, Loss or Trade for that Live session's entries, 15 per page; click the same category again to return to Recent. Search is available only on Ledger. Recent stays a dark list with its count, total and row limit: 15 by default, up to 30.
- Long runs, activity titles, table headers and saves do less repeated work. Reduced plugin size while keeping features, booked values and saved data.
- Save an optional Live session copy in Grinds from the Free play/Grind line; bookings count once. Copies reopen safely with incomplete receipt details and retain their actual start date and captured clock.
- Click ACTIVE to restart Active Time and calculate GP/h from displayed Net after one active minute. Keep previous clock freezes a clock for Restore time; Save session and Continue without saving return to the full run clock. Net, Recent and targets stay intact.
- Copy the Live summary from the gear menu, or a run/saved session summary from its Grinds row menu. Supply tooltips show spending as a percentage of booked Gains when supported.
- Recent offers separate Hide item, Hide supply and spell hiding; acquisitions stay visible when hiding supplies. Confirmations explain that Net and the Ledger stay unchanged; remove a spell from Hidden Recent items to show it again.
- Matching pickups share one row across NPC-loot and inventory detection, retaining every receipt and its value.
- Spells, potion doses and ammunition keep their own supply rows during mixed actions. Autocasts keep their observed spell name when rune pickups obscure costs; later selections cannot rename earlier casts.
- HUD loot chips total bookings from the same game tick. Newest loot leads, with highlighted/high-value items first within that batch.
- Optional Compact item rows place shortened value and quantity beside the icon (200M ×1). Full values below 10M keeps smaller values exact when they fit; names remain on by default.
- GE status words such as Selling and Offering stay readable beside quantities. Exact negative totals retain one minus sign, including very large losses.
- Activity titles stay on one row with a right-hand status pill; generic Magic no longer titles Free play. Review and pending counts appear only when needed.
- Status colors: Away orange, Paused amber, Logged out red, Reconnecting blue, and Calibrating/Resuming/Complete green. Only left-clicking the status dot pauses or resumes.
- Reached Free play milestones show on the HUD for eight seconds, fading at the end, then clear. Targets is now Set a Target.
- Older complete mixed rune recipes become separate spell supplies without changing quantities, prices or Net; ambiguous history stays intact. Repaired spell names remain saved after temporary tooling is removed.
- Remembered looting-bag contents and dispenser additions remain part of Risk after relogging.
- Start and End live on Grinds, with a direct Archived filter and current Archive/Unarchive menus. Long Grind names and Ledger scopes keep nearby controls readable.
- Sidebar controls, tabs, row menus and dialogs support local keyboard access without focus outlines. Narrow dialogs keep every choice visible; session deletion uses Delete.
- Invalid targets retain typed Start/Edit/Set a Target fields for correction. Target cards resize, oversized time targets are rejected, and large Grind totals keep an accurate average GP/h.
- Account changes hide previous details until fresh data is ready; backup/reset results stay with their account when switching profiles or disabling the plugin.
- Dizana's quiver tracks ammunition from live state and Sunfire splinter use, with charge checks reconciling cost. Gems mined or stolen into gem containers count as gains; emptying stays neutral.

## 1.5.2 - 2026-10-17

**New**
- Click the ACTIVE clock for a new session: Net, Recent, GP/h and the clock start at zero. Free play or your Grind keeps its whole total, shown under your Net ("Free play +420M"; click it to show the whole run on Live again), and the Ledger keeps every row.
- Setting a target starts a new session too. Everything it makes still counts toward Free play or your Grind, reached or not. ✓ Done clears the target and the session keeps counting; ↻ Again starts a new session with the same target.
- ⚙ Reset free-play: your Free play so far moves to the new FREE PLAY list on the Grinds tab (nothing is deleted) and a new Free play starts at zero. Restore any past Free play from that list; the current one takes its place, so you can swap back.
- ⚙ Delete Profile (formerly Factory reset) deletes this account's data: "Back up & delete" saves a safety copy first, or "Delete without backup".
- Free play milestone: set a Net milestone (100m to 5b) in Targets. It counts all of Free play; its progress shows under Grinds › FREE PLAY and when you hover the Free play total, and a small notice tells you when you pass it.

**Changed**
- Risk moved from the top line to under your Net, and long NPC, activity and target names shrink to fit before they're cut.
- The NPC or activity name on Live stays for the Activity label timeout (15 s by default) between kills instead of dropping after 5 s.
- Nothing is said twice: a time target shows one line ("2h 50m left of 3h 00m · 6%") with no projected Net, a reached target adds no next-hour guess, the Grinds tab no longer repeats a Grind's last Net and average, and a Ledger group with one entry opens straight on it.

## 1.5.1 - 2026-10-17

**New**
- Clicking the ACTIVE clock now restarts GP/h and the clock from that moment, in a Grind too; Net, Recent and the Ledger keep the whole run. It replaces Start fresh, so a factory reset is the only full reset.
- AFK pause is now on by default at 3 minutes: standing still that long pauses tracking so GP/h leaves AFK time out. Skilling still counts as play. Set it to 0 in the plugin settings to turn it off.

**Fixed**
- A Grand Exchange buy paid from your bank no longer sends its change (the coins back when it fills below your price) to Review; earlier rows like this leave Review and Recent on login.
- Wilderness Agility dispenser rewards that go straight into an open looting bag now count as loot.
- Old items still showing "?" (half pies from before 1.5.0) take their price when you log in.
- Risk sits beside the Grind button instead of taking a row of its own, and it now includes what your looting bag holds (always lost on a death).

## 1.5.0 - 2026-10-16

**New**
- Simpler Grinds: one Start Grind sheet lists your Grinds (what you're doing now first) or takes a new name with targets. Every Grind you start is remembered, and the targets you change carry over to its next run. My Grinds shows each one's average GP/h, and starting a Grind opens Live.
- A shorter Targets form with one-click picks (5m, one bond, 20m to 1b; 30m to 6h; Clear). A running Net target has a ✓ Done button.
- Start fresh: click the ACTIVE clock on Live to move Free play's run so far into Recent grinds and start again at zero. Nothing is deleted.
- A short "Getting started" guide in the ⚙ menu, and a factory reset that says plainly what it deletes.
- AFK pause (off by default): after the chosen minutes without playing, tracking pauses so GP/h leaves AFK time out. Playing or moving resumes it; opening tabs like Friends or Skills does not.
- Leagues, Deadman, beta, tournament and other separate worlds pause tracking, so they never skew your regular GP/h.
- Blast Furnace: the coffer's drain counts as a cost; deposits and withdrawals stay neutral.
- Hiding one dose of a potion from Recent hides all its doses.
- An "Always show items" setting keeps the items you list on the tray and Live even when Ground Items hides them or they are under the minimum value, and drops on Ground Items' highlighted list show in its highlight colour.
- Your history updates itself on login: worthless items show "—", old tablet breaks and alchs show as their spell, and coins picked up near a Grand Exchange sale leave Review. Rows you corrected are never changed.

**Fixed**
- High Level Alchemy (including "Really cast?") and broken magic tablets show as their spell, one row at its net; something picked up in the same moment books as its own pickup.
- Items with no Grand Exchange price use their alch value on every account, or show "—" when they have neither; items with both keep the GE price unless an ironman turns on alch values.
- Half pies, half pizzas and cake slices are priced as their share of the whole one.
- Puzzle boxes and clue keys count as clue items worth nothing until the trail pays out.
- Coins picked up while a finished sale waits to be collected no longer go to Review as "Grand Exchange".
- The Live RECENT total counts a Grand Exchange trade by its Result, so a purchase no longer pulls it down by what you paid.
- A click no longer names an action it had no part in, and a quick second click no longer steals the first one's label.
- A Net target's "play left at this rate" counts only the time since you set it.
- Coin rows show only their value, without a quantity.
- A pending sell offer reads "Selling" instead of a clipped "Offering".
- Reading the Grand Exchange or a trade window no longer counts as idle, so Free play keeps its activity name.
- After resizing the client, the Ledger scrolls straight away.

## 1.4.1 - 2026-10-15

**New**
- Start tracking on login: with Automatic tracking on, tracking starts or resumes at your first login of a RuneLite session instead of waiting for the first action. A manual pause or stop always holds.
- HUD+ aim gauge: a Net aim's bar end counts down what is left while the bar fills. A time target keeps a live countdown; its final seconds turn the bar red and blink (unless Reduced motion), with a configurable warning window. The run's name lives on the sidebar now, and a kill streak's "KC" rides the header.
- Net aims count what the run earns after the aim is set, not the run's total.
- One-row aim actions: pause, reset, again, done and edit ride the target card as icon buttons with tooltips. Again on a reached Net asks to keep the net or start fresh; an ended timer re-arms in place.
- The sailors' amulet counts its charges: loading law and water runes is neutral, each teleport books one charge (a tenth of a law rune plus a water rune) as Supplies, and a Check measures the true count.
- Loot keys show their chest's worth: while a key chest is open, the Ledger and the Live key tooltip show the exact value of the loot inside (the game's own display rounds to the nearest million). Taking the loot settles it as usual.
- Charge rows for crystal tools, infernal tools, echo boots and the slayer's staff (e): loading their components books one Supplies spend and Checks book nothing. The bone staff books each cast; its chaos runes refund on Uncharge.
- The sidebar's gear menu offers a Changelog link that opens the changelog on GitHub.
- Offers and Recent on the Live page fold away with a click on their chevrons; their headers show a summary (the open offers' worth, the recent rows' net).

**Fixed**
- Fractional charge carries (a scythe's vial of blood, a tome's page, a blowpipe's scale) survive a logout or hop instead of resetting.
- Typing in the Ledger's search no longer drops focus after every character.
- A table header keeps its title when the page arrows appear (a long title shortens instead of vanishing).
- Sales with no tracked purchase carry no marker at all: the row shows as a plain trade (the coins received, like a buy shows its spend) and no profit is claimed — the same as how the big flip plugins treat unpaired sales. An open offer never marks Trade either.

**Changed**
- The sidebar uses Inter for labels and JetBrains Mono for numbers.
- Free play's hero names the activity it detects ("Trade"); a named Grind keeps its name.
- HUD+ and Live polish: the target rides the progress bar, a started time target shows its countdown, a time target counts from when it was set, and a reached aim keeps a pace line.
- Charge rows show what they spent, and a charge row that spends several component types wears the item's own icon.

## 1.3.4 - 2026-10-13

This update started your history fresh one last time; the old save is kept beside the new one. From here on, updates preserve your data.

**New**
- Right-click a charge row in Recent to hide that charge family (or the whole item) from Recent; restore either in Loot display.
- Charge loads book their cost: crystal shards onto crystal armour or the crystal shield, rings of recoil onto the ring of suffering, sunfire splinters into the Tonalztics of Ralos, soaked or soiled pages onto the tomes, and revenant ether onto the bracelet of ethereum. Checks book what they measured.
- Minigame loaners (Castle Wars, Soul Wars, Barbarian Assault, the Nightmare Zone, the Tithe Farm) never book; their real rewards still count.
- Guardians of the Rift books only the runes you craft; the deposit pool is a neutral bank move and rewards show as loot.
- Imbuing swaps an item for its imbued form with no loss or gain, and the imbued piece keeps its plain item's value.

**Fixed**
- Cannonballs count as Supplies for the dwarf multicannon and every ship cannon; set-up, load and empty reconcile with the balls that actually fire.
- Shop buys and sells count as "Bought"/"Sold" trades; tokkul and other-currency shops read "Exchanged".
- A drop with a harvest in the same moment books both.
- Pendant of Ates teleports book their frozen tear from the menu or the Rub interface, and a refused teleport removes its charge.
- Charged jewellery RuneLite cannot price counts one dose from the family's full price; a last charge that leaves a plain item books as one dose.
- Instance fees count whether paid from Death's coffer or the bank.
- Scythe of Vitur and Blade of Saeldor Checks count what they measured, including from the worn tab.
- A bite during a bank withdrawal of the same food still books, and a queued bite reads "Ate".
- Seed packs and Bounty supply crates count each Take; spirit flakes, Molch pearls and tokkul show values; Mastering Mixology counts cleanly.
- Sailing and Tempoross book cleanly: salvage, port-task cargo, charting drinks, unlock keys and schematics, harpoonfish and boat bottles never book as losses.
- Guardians of the Rift runes count at the craft, and its rewards show as loot in the HUD+ tray.

**Changed**
- Settings read in use order; Recent lists charge rows like any other row; the HUD+ tray drops the "claimed"/"pending" words and defaults to Small text.

## 1.3.3 - 2026-10-11

This update started your history fresh; the old save is kept beside the new one.

**New**
- Picking up something you recently dropped — or ammo you fired — shrinks the original row instead of adding a gain.
- Dwarf multicannon: set-up and pick-up book nothing; only fired balls count.
- Zulrah's scales used by the toxic staff of the dead and the serpentine, tanzanite and magma helms count from Checks.
- An abyssal tentacle that runs out or is dissolved books its whip as a loss.
- Herb boxes count each herb when you take it.

**Fixed**
- Checks count loads since the last Check; recharges, uncharges and Configure-Charges restart only that item's Checks.
- Leftover drop and ammo records expire once pickup is impossible, so later sales show the right profit.
- Losses list newest first; opening a gain shows All; private instance bank shares count.
- GE edges: compacted receipts read as unavailable, untrusted offers stay untrusted, and alch or shop coins are never booked as a waiting sale.

**Changed**
- PvP keeps kills, deaths, streaks and best kill per Grind in a smaller save.

**Removed**
- Bank · Carried wealth; Decide all in Review; HUD+ moments; the backup menu items; AFK pause and End Grind after AFK; the Ledger Deaths table; the GE reference and difference lines.

## 1.3.2 - 2026-10-10
- New pixel-art icon: a coin sack marked GP.

## 1.3.1 - 2026-10-10
- "Report a bug" in the ⚙ menu opens GitHub's bug and suggestion forms.
- Uncharging Bryophyta's staff reads as a measured spend.
- Toggling RuneLite's Ground Items updates the loot filter immediately.
- Two backups in the same second keep the newer; short amounts cut off like the game (999.6k → 999k); less work every game tick.

## 1.3.0 - 2026-10-09

**New**
- Barrows gear and the Amulet of the damned wear down without Review; repairs count their fee.
- Bryophyta's staff: charging is neutral, each alch or superheat costs a nature rune, uncharging counts the runes lost.
- The chugging barrel books one row per chug; filling is neutral.
- NPC purchases count, in coins or alternate currencies.
- House servant trips are neutral; wages and sawmill fees count.
- Loot sacks, courier bags and Hallowed sacks count what they hold when opened.
- Imp-in-a-box, the master scroll book and black-mask imbuing are neutral.
- Ironmen can value items at high alch (setting, off by default).

**Fixed**
- A Grand Exchange sale collected in parts shows as one sale.
- Gear reclaimed from Death's Office is not loot; an Eye of Ayak charged with runes no longer costs tears.
- Saves survive a brief antivirus lock; amounts format like the game (1.00M, never rounded up).

**HUD+**
- Clue drops show again; trades read "Traded"; combined rows show an icon.

## 1.2.1 - 2026-10-09
- Grand Exchange offers collected straight to the bank settle (purchases exactly; sales with their tax, never overstated).
- Review entries that can now be booked from their items are rechecked once when your profile loads.

## 1.2.0 - 2026-10-09
- Loot that goes straight into a looting bag, herb sack, gem bag, seed box or log basket counts; so do catches into an open fish barrel and logs into a basket.
- Death reclaim and instance fees paid from the coffer or bank count.
- Raid and minigame chest Bank-all loot counts.
- Ammo fired from Dizana's quiver and ash sanctifier runes count.
- Combining or decanting potions books nothing.
- Lit and unlit light sources (and open and closed containers) are the same item.
- Reverting or dismantling an item keeps its worth; a crystal tool's revert counts its 120 shards.
- Tackle box, seed box, forestry kit and huntsman's kit transfers are neutral.
- Fast Grand Exchange buys settle without Review.
- Revenant weapons count one ether per attack, measured by Checks.
- Charging never books a loss; Kharedst's memoirs and blood essence count what they use.
- HUD+ tray: newest loot on top, counts never cut off, hidden loot stays quiet.
- Plus many reconciliation fixes from code audits and reviews (pending actions per account, bag credit limits, reset safety copies, big multi-price GE sales).

## 1.1.2 - 2026-10-02
- Plugin Hub listing tidy-ups; removed unused code.

## 1.1.1 - 2026-10-02
- No thread is interrupted when saving.
- One tray streak per skilling run; gathering starts with its first XP.
- One ore row per smelting run ("Iron ore 16/28").
- Fixes: deaths read "Lost"; production receipts name their skill; removing worn gear is not Construction.

## 1.1.0 - 2026-10-02
- No save stutter: unchanged finished Grinds are saved from their stored form.
- Cleaner HUD+ header: the Grind's name or "KC", never an NPC's name.
- Icons: every item and spell icon cropped, fitted and centred; a setting turns them off.
- The loot tray names the fight and joins streaks for the same NPC.
- Wilderness risk line on Live; HUD+ stays short.
- Split previews Keep, Others and the Net before you confirm.
- Picked-up ammo lowers Supplies instead of counting as loot.
- Blowpipe darts count per shot (Ava's devices save theirs), and the blowpipe's charges read as Zulrah's scales.
- Smaller for the Plugin Hub's size limit: CSV export, the HUD+ hover panel, end cards and "vs average" moments removed.

## 1.0.3 - 2026-10-02
- Source size trims for the Plugin Hub limit; no behaviour change.

## 1.0.2 - 2026-10-02
- Source layout trims for the Plugin Hub limit; no behaviour change.

## 1.0.1 - 2026-10-01
- One GP/h everywhere; the Rate window and "last 10m/15m" lines are gone.
- Charging stays neutral whichever way round you load, and uncharging survives the confirm prompt.
- Cancelled Grand Exchange offers leave Pending; bottomless compost bucket charges are no longer tracked.
- Smoother saving; re-enabling while logged in reads the game on the right thread; menu text matches any language.

## 1.0.0 - 2026-10-01
- Live, Ledger and Grinds: current tracking, a correctable ledger (Gains, Losses, Market, Deaths, Pending, Review) and saved activities with targets, favourites and recaps.
- HUD+: Net, GP/h, target progress and a loot tray in the game window.
- Observed loot and supplies with receipts; unknown prices stay unknown and history is never repriced.
- Grand Exchange accounting: partial fills, collections, cancellations and slot reuse reconcile; verified proceeds, tax and basis count once.
- PvP and death accounting with their own receipts; loot keys and chests settle from measured contents.
- Local profiles with atomic saves, backups, restore and recovery.
- Data stays local; GP Manager makes no network calls and performs no in-game automation.
