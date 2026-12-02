package com.gpmanager;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.LongSupplier;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.eventbus.EventBus;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static com.gpmanager.GpManagerPluginProbe.set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Issue xRampageous/gp-manager#3 (Zulrah): a manual right-click deposit at a bank books the loot
 * as a loss. The bank's own item panel can be resident but hidden while the BANKMAIN interface is
 * genuinely open, so {@link Widgets#isBankOpen(Client)} is false at the deposit click. The click
 * gate then misses its TRANSFER marker and the first BANK sight after the plugin's tick closes the
 * engine's bank early-settles the pending inventory decrease as CONSUMPTION.
 *
 * <p>Pinned here through the real plugin path: {@link GpManagerPluginProbe}, Client/Widget proxies,
 * RuneLite's EventBus for the BANKMAIN/BANK_DEPOSITBOX widget lifecycle, and
 * {@link GpManagerPlugin#onMenuOptionClicked(MenuOptionClicked)}. Explicit times and
 * {@code stabilizationTicks() == 0} keep the window deterministic.
 *
 * <p>Mechanics sources (checked 2026-12-01): OSRS Wiki API, "Bank" and "Bank Deposit Box" pages
 * (deposit menu 1/5/10/n/All/X; deposit boxes deposit only); RuneLite API WidgetLoaded/WidgetClosed
 * sources (a loaded interface vs. an interface about to close, with an unload flag);
 * RuneLite API {@code Widget.isHidden()} ("this widget or any of its parents are hidden");
 * Plugin Hub review and forbidden-API guidance. Plugin Hub precedent: PR #15173 (bank-skill-sorting,
 * merged 2026-08-21) gates bank-open state on WidgetLoaded(BANKMAIN), and PR #18864 (Codex
 * Quartermaster, merged 2026-10-18) reads bank open/close from WidgetLoaded/WidgetClosed.
 */
public class BankDepositClickTest
{
    private static final int LOGS = 1511;
    private static final int BONES = 526;
    private static final long BASE = 1_000_000L;

    private long now;
    private LongSupplier previousClock;

    @Before
    public void fixedClock()
    {
        previousClock = SafeMath.clock;
        SafeMath.clock = () -> now;
    }

    @After
    public void restoreClock()
    {
        SafeMath.clock = previousClock;
    }

    /**
     * The reported state: BANKMAIN is loaded, but its item panel is resident and hidden, so the
     * current {@code Widgets.isBankOpen} returns false. The deposit click must still arm.
     */
    @Test
    public void bankLoadedDepositClickSettlesAsTransfer() throws Exception
    {
        Fixture f = start(LOGS, 3, 10, bankLoadedHiddenClient());
        assertFalse("fixture: the resident bank item panel reads as closed",
            Widgets.isBankOpen(f.client));

        // The interface loads; the first BANK sight baselines this opening and arms its own
        // short transfer window, which must age out before the click under test.
        f.bus.post(loaded(InterfaceID.BANKMAIN));
        f.bank(0);
        for (int i = 0; i < 6; i++) tick(f, f.baseline);
        assertFalse("fixture: the opening's own transfer window has aged out",
            f.engine.hasHardTransfer());
        // The plugin tick still sees Widgets.isBankOpen false in this state and closes the
        // engine's bank view, even though the game's bank interface is genuinely open.
        f.plugin.closeHiddenBank();

        f.depositClick();
        boolean armed = f.engine.hasHardTransfer();
        depositAndSettle(f);

        Transaction row = last(f);
        assertNotNull("the deposit movement settles", row);
        assertEquals("a deposit at a loaded bank interface is ownership movement",
            TransactionType.TRANSFER, row.type());
        assertEquals(Context.TRANSFER, row.context());
        assertFalse("a deposit is never counted", row.counts());
        assertEquals("no cost", 0L, f.engine.metrics(now).cost);
        assertEquals("Net is retained", 30L, f.engine.metrics(now).net);
        assertEquals("quantity is retained", 3L, EngineProbe.availableQty(f.engine, LOGS));
        assertEquals("basis is retained", 30L, EngineProbe.availableBasisGp(f.engine, LOGS));
        assertTrue("the deposit click must arm hard transfer while the bank interface is loaded",
            armed);
    }

    /** Control 1: the same menu text with no bank interface open must not arm. */
    @Test
    public void depositMenuTextWithoutBankInterfaceStaysACost() throws Exception
    {
        Fixture f = start(LOGS, 3, 10, noBankClient());

        f.depositClick();
        assertFalse("menu vocabulary without a live bank interface is not evidence",
            f.engine.hasHardTransfer());
        depositAndSettle(f);

        Transaction row = last(f);
        assertNotNull("the removal still settles", row);
        assertEquals("a deposit menu click without the bank is a cost",
            TransactionType.CONSUMPTION, row.type());
        assertEquals(30L, f.engine.metrics(now).cost);
        assertEquals(0L, f.engine.metrics(now).net);
    }

    /**
     * Control 2a: the deposit-box interface keeps its own neutral path (the Zul-Andra chest case
     * the report contrasts with the broken bank).
     */
    @Test
    public void depositBoxInterfaceDepositStaysNeutral() throws Exception
    {
        Fixture f = start(LOGS, 3, 10, depositBoxVisibleClient());

        assertTrue("fixture: the deposit box interface is open",
            Widgets.isBankOpen(f.client));
        f.depositClick();
        assertTrue("the deposit-box interface arms the transfer", f.engine.hasHardTransfer());
        depositAndSettle(f);

        Transaction row = last(f);
        assertNotNull("the deposit-box movement settles", row);
        assertEquals(TransactionType.TRANSFER, row.type());
        assertEquals(0L, f.engine.metrics(now).cost);
        assertEquals(30L, f.engine.metrics(now).net);
        assertEquals(3L, EngineProbe.availableQty(f.engine, LOGS));
    }

    /**
     * Control 2b: the deposit-box menu wording is neutral through {@link NeutralTransfers} even
     * when no bank widget is visible.
     */
    @Test
    public void depositBoxMenuTextStaysNeutralThroughNeutralTransfers() throws Exception
    {
        Fixture f = start(LOGS, 3, 10, noBankClient());

        assertEquals("Deposit box transfer", NeutralTransfers.storage("Deposit Bank deposit box"));
        f.plugin.onMenuOptionClicked(menu("Deposit", "Bank deposit box", LOGS));
        assertTrue("the deposit-box wording arms the transfer", f.engine.hasHardTransfer());
        depositAndSettle(f);

        Transaction row = last(f);
        assertNotNull("the deposit-box movement settles", row);
        assertEquals(TransactionType.TRANSFER, row.type());
        assertEquals(0L, f.engine.metrics(now).cost);
        assertEquals(30L, f.engine.metrics(now).net);
    }

    /**
     * Control 3: a genuine burial after the bank interface closes stays a cost. It also proves the
     * closed lifecycle door cannot leave the deposit gate armed for the next click.
     */
    @Test
    public void burialAfterTheBankInterfaceClosesStaysACost() throws Exception
    {
        Fixture f = start(BONES, 1, 35, bankLoadedHiddenClient());
        f.bus.post(loaded(InterfaceID.BANKMAIN));
        f.bank(0);
        for (int i = 0; i < 6; i++) tick(f, f.baseline);
        f.plugin.closeHiddenBank();
        f.bus.post(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));

        // The same deposit wording must not arm after the interface closed.
        f.depositClick();
        assertFalse("a closed bank interface must not arm the deposit gate",
            f.engine.hasHardTransfer());

        f.plugin.onMenuOptionClicked(menu("Bury", "Bones", BONES));
        f.plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, null));
        tick(f, empty());
        Transaction row = tick(f, empty());

        assertNotNull("the burial settles", row);
        assertEquals("a burial after bank close is a cost", TransactionType.CONSUMPTION, row.type());
        assertEquals(35L, f.engine.metrics(now).cost);
        assertEquals(0L, EngineProbe.availableQty(f.engine, BONES));
    }

    // ── production-path fixture ───────────────────────────────────────────────────────────────

    private Fixture start(int item, long quantity, long unit, Client client) throws Exception
    {
        now = BASE;
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 0; }
            @Override public boolean keepTransferAuditRows() { return true; }
        };
        String name = item == LOGS ? "Logs" : item == BONES ? "Bones" : "Item " + item;
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, qty) -> {
                long price = id == item ? unit : 10L;
                flows.add(new Flow(id, id == item ? name : "Item " + id, qty, price, qty * price,
                    PriceSource.GRAND_EXCHANGE));
            });
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(now);
        Snapshot baseline = new Snapshot(Map.of(item, quantity));
        engine.setBaseline(baseline);
        engine.session().addTransaction(Tx.of(now, TransactionType.GAIN, Context.GENERIC,
            "Initial loot", true,
            List.of(new Flow(item, name, quantity, unit, quantity * unit,
                PriceSource.GRAND_EXCHANGE))), 2_000, false);

        GpManagerPlugin plugin = new GpManagerPluginProbe();
        set(plugin, "engine", engine);
        set(plugin, "config", config);
        set(plugin, "client", client);
        set(plugin, "activity", new ActivityDetector(config, engine));
        set(plugin, "targets", GpManagerPluginProbe.tracker(client, engine, config));
        set(plugin, "charges", new ChargeIntake(client, null, config, engine, null));
        set(plugin, "containers", new SnapshotFactory(client, null));
        EventBus bus = new EventBus();
        bus.register(plugin);
        return new Fixture(client, engine, plugin, bus, baseline, item, quantity);
    }

    /** Pack falls to empty, the BANK container grows by the loot, ticks settle it. */
    private void depositAndSettle(Fixture f)
    {
        f.plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, null));
        tick(f, empty());
        f.bank(f.quantity);
        tick(f, empty());
    }

    private Transaction tick(Fixture f, Snapshot snapshot)
    {
        return f.engine.processIfDirty(snapshot, now += 600, null);
    }

    private static Snapshot empty()
    {
        return new Snapshot(Map.of());
    }

    private static Transaction last(Fixture f)
    {
        List<Transaction> rows = f.engine.session().transactions();
        return rows.isEmpty() ? null : rows.get(rows.size() - 1);
    }

    private static WidgetLoaded loaded(int group)
    {
        WidgetLoaded event = new WidgetLoaded();
        event.setGroupId(group);
        return event;
    }

    private static MenuOptionClicked menu(String option, String target, int itemId)
    {
        MenuEntry entry = (MenuEntry) Proxy.newProxyInstance(MenuEntry.class.getClassLoader(),
            new Class<?>[] {MenuEntry.class}, (proxy, method, args) ->
            {
                switch (method.getName())
                {
                    case "getOption": return option;
                    case "getTarget": return target;
                    case "getItemId": return itemId;
                    case "getType": return MenuAction.ITEM_FIRST_OPTION;
                    default: return primitive(method.getReturnType());
                }
            });
        return new MenuOptionClicked(entry);
    }

    private static Client bankLoadedHiddenClient()
    {
        Widget resident = widget(true);
        return client((name, args) ->
            isWidget(args, InterfaceID.Bankmain.ITEMS_CONTAINER) ? resident : null);
    }

    private static Client depositBoxVisibleClient()
    {
        Widget visible = widget(false);
        return client((name, args) ->
            isWidget(args, InterfaceID.BankDepositbox.INVENTORY) ? visible : null);
    }

    private static Client noBankClient()
    {
        return client((name, args) -> null);
    }

    private static boolean isWidget(Object[] args, int id)
    {
        return args != null && args.length == 1 && Integer.valueOf(id).equals(args[0]);
    }

    private static Client client(BiFunction<String, Object[], Object> values)
    {
        return (Client) Proxy.newProxyInstance(Client.class.getClassLoader(),
            new Class<?>[] {Client.class}, (proxy, method, args) ->
            {
                if ("getGameState".equals(method.getName())) return GameState.LOGGED_IN;
                if ("getTickCount".equals(method.getName())) return 100;
                Object value = values.apply(method.getName(), args);
                return value == null ? primitive(method.getReturnType()) : value;
            });
    }

    private static Widget widget(boolean hidden)
    {
        return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(),
            new Class<?>[] {Widget.class}, (proxy, method, args) ->
                "isHidden".equals(method.getName()) ? hidden : primitive(method.getReturnType()));
    }

    private static ItemContainer container(int id, int item, long quantity)
    {
        Item[] items = quantity <= 0 ? new Item[0]
            : new Item[] {new Item(item, (int) quantity)};
        return (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),
            new Class<?>[] {ItemContainer.class}, (proxy, method, args) ->
            {
                if ("getItems".equals(method.getName())) return items;
                if ("getId".equals(method.getName())) return id;
                return primitive(method.getReturnType());
            });
    }

    private static Object primitive(Class<?> type)
    {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        return null;
    }

    private static final class Fixture
    {
        final Client client;
        final Engine engine;
        final GpManagerPlugin plugin;
        final EventBus bus;
        final Snapshot baseline;
        final int item;
        final long quantity;

        Fixture(Client client, Engine engine, GpManagerPlugin plugin, EventBus bus, Snapshot baseline,
            int item, long quantity)
        {
            this.client = client;
            this.engine = engine;
            this.plugin = plugin;
            this.bus = bus;
            this.baseline = baseline;
            this.item = item;
            this.quantity = quantity;
        }

        void depositClick()
        {
            plugin.onMenuOptionClicked(menu("Deposit-All", item == BONES ? "Bones" : "Logs", item));
        }

        void bank(long quantity)
        {
            plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.BANK,
                container(InventoryID.BANK, item, quantity)));
        }
    }
}
