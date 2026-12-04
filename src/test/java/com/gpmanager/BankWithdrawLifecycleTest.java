package com.gpmanager;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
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
 * Owner ticket 2026-12-02 (@mish): during a live Grind a bank withdrawal booked as profit (Divine
 * bastion potion(4) +19.8k, Anglerfish +1.4k) while a deposit correctly stayed neutral. The bank
 * tag tab shows {@code BANKTAGS_DISPLAY_ITEMS} and keeps {@code Bankmain.ITEMS_CONTAINER} hidden,
 * so {@link Widgets#isBankOpen(Client)} is false on every tick. The plugin then told the engine the
 * bank had closed, {@code bankContents} early-settled the pending inventory gain as GENERIC before
 * arming TRANSFER, and Withdraw-X was already excluded by the click gate.
 *
 * <p>Pinned through the real plugin path ({@link GpManagerPluginProbe}, Client/Widget proxies,
 * RuneLite's EventBus for the BANKMAIN lifecycle, the BANK/INV container callbacks). Explicit times
 * and {@code stabilizationTicks() == 2} keep the window deterministic. A withdrawal is neutral
 * only when the loaded bank interface survives the tick, not only when its item panel is visible.
 *
 * <p>Mechanics sources (checked 2026-12-01/02): OSRS Wiki API "Bank" (withdraw 1/5/10/n/All/X;
 * Withdraw-X opens a quantity prompt); RuneLite API WidgetLoaded/WidgetClosed and
 * {@code Widget.isHidden()}; Plugin Hub PR #15173 (bank-skill-sorting, merged 2026-08-21) and
 * #18864 (Codex Quartermaster, merged 2026-10-18) both gate bank-open state on the BANKMAIN
 * lifecycle.
 */
public class BankWithdrawLifecycleTest
{
    private static final int DIVINE = 28307;
    private static final int ANGLER = 13441;
    private static final long DIVINE_UNIT = 19_800L;
    private static final long ANGLER_UNIT = 1_400L;
    private static final long WITHDRAWAL = DIVINE_UNIT + ANGLER_UNIT;
    private static final long BASE = 1_000_000L;

    private long now;
    private java.util.function.LongSupplier previousClock;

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
     * Withdraw-X: the click gate excludes the quantity prompt, so the BANK container's own change
     * is the evidence. At HEAD the tick has already closed the bank and the gain books as income.
     */
    @Test
    public void withdrawXAtALoadedBankWithAHiddenItemPanelStaysNeutral() throws Exception
    {
        Fixture f = start(tagTabClient());

        f.bus.post(loaded(InterfaceID.BANKMAIN));
        assertTrue("fixture: the tag tab's items are visible",
            Widgets.visible(f.client, InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS));
        assertFalse("fixture: the ordinary bank item panel is hidden",
            Widgets.isBankOpen(f.client));
        f.bank(1, 1);
        ageOutOpening(f);

        // Withdraw-X only opens a quantity prompt: the click gate must not arm it.
        f.click("Withdraw-X", "Divine bastion potion(4)");
        assertFalse("Withdraw-X is not hard evidence by itself", f.engine.hasHardTransfer());

        f.inventory(1, 1);
        f.tick(held(1, 1));
        // The bank's counts prove the movement; at HEAD this early-settles the pending gain.
        f.bank(0, 0);
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        assertNeutralWithdrawal(f);
    }

    /**
     * Direct withdraw: the same tag-tab state without a Withdraw-X prompt. The BANK change alone
     * must settle as neutral ownership movement.
     */
    @Test
    public void withdrawAtALoadedBankWithAHiddenItemPanelStaysNeutral() throws Exception
    {
        Fixture f = start(tagTabClient());

        f.bus.post(loaded(InterfaceID.BANKMAIN));
        assertFalse("fixture: the ordinary bank item panel is hidden",
            Widgets.isBankOpen(f.client));
        f.bank(1, 1);
        ageOutOpening(f);

        f.inventory(1, 1);
        f.tick(held(1, 1));
        f.bank(0, 0);
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        assertNeutralWithdrawal(f);
    }

    /**
     * The direct check: the tag tab's own widget is visible even when no WidgetLoaded(BANKMAIN)
     * arrives. A tag-tab withdrawal must stay neutral on that evidence alone.
     */
    @Test
    public void withdrawAtATagTabWithoutALoadedEventStaysNeutral() throws Exception
    {
        Fixture f = start(tagTabClient());

        assertTrue("fixture: the tag tab's items are visible",
            Widgets.visible(f.client, InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS));
        assertFalse("fixture: the ordinary bank item panel is hidden",
            Widgets.isBankOpen(f.client));
        assertTrue("the visible tag tab alone marks the bank open", f.plugin.banking());

        f.bank(1, 1);
        ageOutOpening(f);

        f.inventory(1, 1);
        f.tick(held(1, 1));
        f.bank(0, 0);
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        assertNeutralWithdrawal(f);
    }

    /** Control: a direct withdraw click with the bank item panel visible stays neutral. */
    @Test
    public void withdrawClickAtAVisibleBankStaysNeutral() throws Exception
    {
        Fixture f = start(visibleBankClient());

        f.bus.post(loaded(InterfaceID.BANKMAIN));
        assertTrue("fixture: the bank item panel is visible", Widgets.isBankOpen(f.client));
        f.bank(1, 1);
        ageOutOpening(f);

        f.click("Withdraw-1", "Divine bastion potion(4)");
        assertTrue("a direct withdraw click arms the transfer", f.engine.hasHardTransfer());
        f.inventory(1, 1);
        f.tick(held(1, 1));
        f.bank(0, 0);
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        assertNeutralWithdrawal(f);
    }

    /** Control: an inventory gain with no bank interface and no bank counts is still income. */
    @Test
    public void withdrawalWithNoBankEvidenceIsStillIncome() throws Exception
    {
        Fixture f = start(noBankClient());

        f.inventory(1, 1);
        f.tick(held(1, 1));
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        Transaction row = last(f);
        assertNotNull("the gain settles", row);
        assertEquals("no bank evidence is ordinary loot", TransactionType.GAIN, row.type());
        assertTrue("ordinary loot counts", row.counts());
        assertEquals("income", WITHDRAWAL, f.engine.metrics(now).income);
        assertEquals("net", WITHDRAWAL, f.engine.metrics(now).net);
    }

    /** Control: a harvest after the bank interface closed is still a counted gain. */
    @Test
    public void harvestAfterTheBankInterfaceClosesIsStillAGain() throws Exception
    {
        Fixture f = start(tagTabClient());

        f.bus.post(loaded(InterfaceID.BANKMAIN));
        f.bank(1, 1);
        ageOutOpening(f);
        f.bus.post(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
        f.plugin.closeHiddenBank();

        f.inventory(1, 1);
        f.tick(held(1, 1));
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        Transaction row = last(f);
        assertNotNull("the post-close gain settles", row);
        assertEquals("loot after bank close is a gain", TransactionType.GAIN, row.type());
        assertTrue("the gain counts", row.counts());
        assertEquals("income", WITHDRAWAL, f.engine.metrics(now).income);
        assertEquals("net", WITHDRAWAL, f.engine.metrics(now).net);
    }

    /**
     * The tag tab belongs to the interface: once it closes, the plugin and the engine must agree
     * the bank is gone before the next inventory gain, which then counts as an ordinary harvest.
     */
    @Test
    public void closingTheTagTabReleasesTheBankBeforeTheNextGain() throws Exception
    {
        TagTab tag = new TagTab();
        Fixture f = start(tagTabClient(tag));

        f.bus.post(loaded(InterfaceID.BANKMAIN));
        assertTrue("fixture: the bank interface is open", f.plugin.banking());
        f.bank(1, 1);
        ageOutOpening(f);
        // The bank tick that saw the interface open armed the engine's soft bank state.
        f.engine.bankOpened(2);
        assertTrue("fixture: the engine saw the open bank", f.engine.bankOpen());

        f.bus.post(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
        tag.hide();
        f.plugin.closeHiddenBank();

        assertFalse("the tag tab closed with its interface", f.plugin.banking());
        assertFalse("the engine was told the bank closed", f.engine.bankOpen());

        f.inventory(1, 1);
        f.tick(held(1, 1));
        f.tick(held(1, 1));
        f.tick(held(1, 1));

        Transaction row = last(f);
        assertNotNull("the post-close gain settles", row);
        assertEquals("loot after bank close is a gain", TransactionType.GAIN, row.type());
        assertTrue("the gain counts", row.counts());
        assertEquals("income", WITHDRAWAL, f.engine.metrics(now).income);
        assertEquals("net", WITHDRAWAL, f.engine.metrics(now).net);
    }

    private void assertNeutralWithdrawal(Fixture f)
    {
        Transaction row = last(f);
        assertNotNull("the withdrawal settles", row);
        assertEquals("income", 0L, f.engine.metrics(now).income);
        assertEquals("cost", 0L, f.engine.metrics(now).cost);
        assertEquals("net", 0L, f.engine.metrics(now).net);
        assertEquals("a withdrawal is ownership movement", TransactionType.TRANSFER, row.type());
        assertFalse("a withdrawal is never counted", row.counts());
        assertEquals("quantity is retained", 1L, row.quantity(DIVINE, true));
        assertEquals("quantity is retained", 1L, row.quantity(ANGLER, true));
    }

    // ── production-path fixture ───────────────────────────────────────────────────────────────

    private Fixture start(Client client) throws Exception
    {
        now = BASE;
        GpManagerConfig config = new GpManagerConfig()
        {
            @Override public int stabilizationTicks() { return 2; }
            @Override public boolean keepTransferAuditRows() { return true; }
        };
        Engine engine = new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) ->
            {
                long unit = id == DIVINE ? DIVINE_UNIT : id == ANGLER ? ANGLER_UNIT : 10L;
                String name = id == DIVINE ? "Divine bastion potion(4)"
                    : id == ANGLER ? "Anglerfish" : "Item " + id;
                flows.add(new Flow(id, name, quantity, unit, quantity * unit,
                    PriceSource.GRAND_EXCHANGE));
            });
            return flows;
        }, new TransactionClassifier(), config);
        engine.ensureSession(now);
        assertTrue("the named Grind starts", engine.startGrind("Zulrah", null, null, null, now));
        engine.setBaseline(empty());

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
        return new Fixture(client, engine, plugin, bus);
    }

    /** The opening's own soft transfer window ages out before the withdrawal under test. */
    private void ageOutOpening(Fixture f)
    {
        for (int i = 0; i < 8; i++)
        {
            f.plugin.closeHiddenBank();
            f.tick(empty());
        }
        assertFalse("fixture: the opening's window aged out", f.engine.hasHardTransfer());
    }

    private static Snapshot empty()
    {
        return new Snapshot(Map.of());
    }

    private static Snapshot held(long divine, long angler)
    {
        if (divine <= 0 && angler <= 0) return empty();
        if (divine <= 0) return new Snapshot(Map.of(ANGLER, angler));
        if (angler <= 0) return new Snapshot(Map.of(DIVINE, divine));
        return new Snapshot(Map.of(DIVINE, divine, ANGLER, angler));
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

    private static MenuOptionClicked menu(String option, String target)
    {
        MenuEntry entry = (MenuEntry) Proxy.newProxyInstance(MenuEntry.class.getClassLoader(),
            new Class<?>[] {MenuEntry.class}, (proxy, method, args) ->
            {
                switch (method.getName())
                {
                    case "getOption": return option;
                    case "getTarget": return target;
                    case "getItemId": return DIVINE;
                    case "getType": return MenuAction.CC_OP;
                    default: return primitive(method.getReturnType());
                }
            });
        return new MenuOptionClicked(entry);
    }

    private static Client tagTabClient()
    {
        return tagTabClient(new TagTab());
    }

    /** @param tag the tag tab whose visibility follows the bank interface */
    private static Client tagTabClient(TagTab tag)
    {
        Widget hidden = widget(true);
        return client((name, args) ->
        {
            if (isWidget(args, InterfaceID.Bankmain.ITEMS_CONTAINER)) return hidden;
            if (isWidget(args, InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS)) return tag.widget();
            return null;
        });
    }

    /** A bank-tag tab whose visibility can change with the interface lifecycle. */
    private static final class TagTab
    {
        private boolean hidden;

        Widget widget()
        {
            return (Widget) Proxy.newProxyInstance(Widget.class.getClassLoader(),
                new Class<?>[] {Widget.class}, (proxy, method, args) ->
                    "isHidden".equals(method.getName()) ? hidden : primitive(method.getReturnType()));
        }

        void hide()
        {
            hidden = true;
        }
    }

    private static Client visibleBankClient()
    {
        Widget visible = widget(false);
        return client((name, args) ->
            isWidget(args, InterfaceID.Bankmain.ITEMS_CONTAINER) ? visible : null);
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

    private static ItemContainer inventory(int divine, int angler)
    {
        List<Item> items = new ArrayList<>();
        if (divine > 0) items.add(new Item(DIVINE, divine));
        if (angler > 0) items.add(new Item(ANGLER, angler));
        return (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),
            new Class<?>[] {ItemContainer.class}, (proxy, method, args) ->
            {
                if ("getItems".equals(method.getName())) return items.toArray(new Item[0]);
                if ("getId".equals(method.getName())) return InventoryID.INV;
                return primitive(method.getReturnType());
            });
    }

    private static ItemContainer bankContainer(long divine, long angler)
    {
        List<Item> items = new ArrayList<>();
        if (divine > 0) items.add(new Item(DIVINE, (int) divine));
        if (angler > 0) items.add(new Item(ANGLER, (int) angler));
        return (ItemContainer) Proxy.newProxyInstance(ItemContainer.class.getClassLoader(),
            new Class<?>[] {ItemContainer.class}, (proxy, method, args) ->
            {
                if ("getItems".equals(method.getName())) return items.toArray(new Item[0]);
                if ("getId".equals(method.getName())) return InventoryID.BANK;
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

    private final class Fixture
    {
        final Client client;
        final Engine engine;
        final GpManagerPlugin plugin;
        final EventBus bus;

        Fixture(Client client, Engine engine, GpManagerPlugin plugin, EventBus bus)
        {
            this.client = client;
            this.engine = engine;
            this.plugin = plugin;
            this.bus = bus;
        }

        void click(String option, String target)
        {
            plugin.onMenuOptionClicked(menu(option, target));
        }

        void inventory(int divine, int angler)
        {
            plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV,
                BankWithdrawLifecycleTest.inventory(divine, angler)));
        }

        void bank(long divine, long angler)
        {
            plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.BANK,
                bankContainer(divine, angler)));
        }

        Transaction tick(Snapshot snapshot)
        {
            return engine.processIfDirty(snapshot, now += 600, null);
        }
    }
}
