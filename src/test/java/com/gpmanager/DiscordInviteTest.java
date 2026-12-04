package com.gpmanager;

import java.awt.Component;
import java.awt.event.ActionEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.LinkBrowser;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * One-time in-panel Discord invite (owner 2026-12-04).
 *
 * <p>The spec this class pins:
 * <ul>
 *   <li>Hidden config key {@code gpmanager/discordInviteSeen}, default {@code false}, no settings
 *       row and no saved-state/schema change.</li>
 *   <li>The first real panel display, {@link SidebarPanel#addNotify()}, shows the existing
 *       {@code Shell.sheet} under the toolbar while the flag is false. A panel that is built but
 *       never displayed does not consume the invite.</li>
 *   <li>Showing does not write the flag. Only an explicit Join, Dismiss or ESC writes it exactly
 *       once; a page switch or login keeps the invite visible and writes nothing. A sticky save
 *       notice neither blocks the sheet nor consumes the flag.</li>
 *   <li>Join calls {@link LinkBrowser#browse(String)} with the existing {@code discord} URL,
 *       exactly like the gear-menu Discord item. The test feeds both the same non-http URL, which
 *       throws before any browser thread starts.</li>
 *   <li>The copy lives in {@code text.tsv}; {@code GameDataTablesTest} keeps every row used.</li>
 * </ul>
 *
 * <p>{@code SidebarPanel.markInviteSeen} is the only production seam because the panel does not
 * own the config writer; the plugin binds the real {@code setConfiguration} write. The tests bind
 * it before the first display.
 */
public class DiscordInviteTest
{
    private static final String KEY = "discordInviteSeen";
    private static final String GROUP = GpManagerConfig.GROUP;
    private static final String INVITE = "Join the GP Manager Discord";

    @Test
    public void theHiddenInviteFlagDefaultsFalseAndRoundTripsWithoutASettingsRow() throws Exception
    {
        Method getter = inviteSeenGetter();
        ConfigItem item = getter.getAnnotation(ConfigItem.class);
        assertNotNull("discordInviteSeen needs a ConfigItem descriptor", item);
        assertEquals(KEY, item.keyName());
        assertTrue("the invite flag must stay out of the settings panel", item.hidden());
        assertTrue("the default must come from the interface method", getter.isDefault());

        assertFalse("the invite starts unseen", inviteSeen(new GpManagerConfig() {}));

        ConfigManager manager = IsolatedConfigManager.create(null);
        GpManagerConfig config = manager.getConfig(GpManagerConfig.class);
        assertFalse(inviteSeen(config));
        manager.setConfiguration(GROUP, KEY, "true");
        assertEquals("true", manager.getConfiguration(GROUP, KEY));
        assertTrue("a stored true reads back through RuneLite's proxy", inviteSeen(config));
        manager.unsetConfiguration(GROUP, KEY);
        assertFalse(inviteSeen(manager.getConfig(GpManagerConfig.class)));

        Set<String> visibleKeys = new HashSet<>();
        for (Method method : GpManagerConfig.class.getDeclaredMethods())
        {
            ConfigItem candidate = method.getAnnotation(ConfigItem.class);
            if (candidate != null && !candidate.hidden())
            {
                visibleKeys.add(candidate.keyName());
            }
        }
        assertFalse("discordInviteSeen must not add a settings row", visibleKeys.contains(KEY));
    }

    @Test
    public void theInviteAddsNoDurableStateOrSchemaBump()
    {
        assertEquals("schema 110 is unchanged", 110, SavedState.CURRENT_SCHEMA_VERSION);
        assertEquals("formatVersion 1 is unchanged", 1, SavedState.CURRENT_FORMAT_VERSION);
        for (Field field : SavedState.class.getDeclaredFields())
        {
            String name = field.getName().toLowerCase(Locale.ROOT);
            assertFalse("no durable invite field: " + field.getName(),
                name.contains("discord") || name.contains("invite"));
        }
    }

    @Test
    public void theInviteFlagWriteIsDispatchedThroughTheClientThread() throws Exception
    {
        GpManagerPlugin plugin = new GpManagerPlugin();
        ConfigManager manager = IsolatedConfigManager.create(null);
        List<Runnable> queued = new ArrayList<>();
        plugin.configManager = manager;
        plugin.clientThread = new ClientThread()
        {
            @Override
            public void invokeLater(Runnable task)
            {
                queued.add(task);
            }
        };

        plugin.markInviteSeen();
        assertNull("the write waits for the client thread", manager.getConfiguration(GROUP, KEY));
        assertEquals("the write is queued once", 1, queued.size());
        queued.get(0).run();
        assertEquals("true", manager.getConfiguration(GROUP, KEY));
    }

    @Test
    public void theInviteCopyIsStoredInTheTextTable()
    {
        assertTrue("the invite copy must live in text.tsv, not Java",
            GameData.TEXT.values().stream().anyMatch(value -> value.contains(INVITE)));
    }

    @Test
    public void theFirstPanelDisplayShowsTheInviteAndDoesNotConsumeIt() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.addNotify();
                assertTrue("the invite sheet must appear on the first panel display",
                    fixture.panel.shell.sheet.isVisible());
                String sheetText = String.join(" ", ShellProbe.sheetLabelTexts(fixture.panel.shell));
                assertTrue("the sheet must carry the evergreen invitation: " + sheetText,
                    sheetText.contains(INVITE));
                assertTrue("Join is a choice", ShellProbe.sheetButtonTexts(fixture.panel.shell).contains("Join"));
                assertTrue("Dismiss is a choice", ShellProbe.sheetButtonTexts(fixture.panel.shell).contains("Dismiss"));
                assertTrue("the existing sheet sits in the toolbar band",
                    northOf(fixture.panel.shell).isAncestorOf(fixture.panel.shell.sheet));
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                assertEquals("showing the invite must not write the flag", 0, fixture.writes.get());
                assertNull("showing the invite must not write the flag",
                    fixture.manager.getConfiguration(GROUP, KEY));
                assertFalse("showing the invite must not consume it", inviteSeen(fixture.config));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void anAlreadySeenFlagShowsNoSheet() throws Exception
    {
        Fixture fixture = fixture(true);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                assertTrue("fixture flag is stored", inviteSeen(fixture.config));
                fixture.panel.addNotify();
                assertFalse("a seen invite never shows again", fixture.panel.shell.sheet.isVisible());
                assertEquals("", ShellProbe.sheetTitle(fixture.panel.shell));
                assertTrue("no sheet choices appear", ShellProbe.sheetButtonTexts(fixture.panel.shell).isEmpty());
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                assertEquals("a seen invite writes nothing", 0, fixture.writes.get());
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void aBuiltButNeverDisplayedPanelDoesNotConsumeTheInvite() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                assertFalse("construction alone does not show the invite",
                    fixture.panel.shell.sheet.isVisible());
                assertNull("construction alone does not write the flag",
                    fixture.manager.getConfiguration(GROUP, KEY));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void aStickySaveNoticeDoesNotBlockTheInvite() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.shell.notifySticky("Data not saved", "test detail", null, null);
                assertTrue("the sticky notice is visible", ShellProbe.noticeText(fixture.panel.shell).contains("Data not saved"));
                fixture.panel.addNotify();
                assertTrue("a sticky save notice must not hide the invite",
                    fixture.panel.shell.sheet.isVisible());
                assertTrue("the sticky notice stays visible",
                    ShellProbe.noticeText(fixture.panel.shell).contains("Data not saved"));
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                assertEquals("the sticky notice must not write the flag", 0, fixture.writes.get());
                assertNull("the sticky notice must not consume the invite",
                    fixture.manager.getConfiguration(GROUP, KEY));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void dismissingTheInviteWritesTheFlagOnce() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.addNotify();
                assertTrue("the invite must show before it can close", fixture.panel.shell.sheet.isVisible());
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                ShellProbe.pressSheet(fixture.panel.shell, "Dismiss");
                assertFalse("Dismiss closes the sheet", fixture.panel.shell.sheet.isVisible());
                assertEquals("Dismiss writes the flag once", 1, fixture.writes.get());
                assertEquals("true", fixture.manager.getConfiguration(GROUP, KEY));
                assertTrue(inviteSeen(fixture.config));

                fixture.panel.addNotify();
                assertFalse("the written flag keeps the invite closed", fixture.panel.shell.sheet.isVisible());
                assertEquals("the flag is written once", 1, fixture.writes.get());
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void cancelIsNotAnInviteChoiceAndDoesNotWriteTheFlag() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.addNotify();
                assertTrue("the invite must show before checking its choices", fixture.panel.shell.sheet.isVisible());
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                List<String> choices = ShellProbe.sheetButtonTexts(fixture.panel.shell);
                assertTrue("Join is a choice", choices.contains("Join"));
                assertTrue("Dismiss is a choice", choices.contains("Dismiss"));
                assertFalse("Cancel is not an invite choice", choices.contains("Cancel"));
                assertEquals("no choice writes the flag on show", 0, fixture.writes.get());
                assertNull("no choice writes the flag on show", fixture.manager.getConfiguration(GROUP, KEY));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void escapeWritesTheFlag() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.addNotify();
                assertTrue("the invite must show before it can close", fixture.panel.shell.sheet.isVisible());
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                Object key = fixture.panel.shell.sheet.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                    .get(KeyStroke.getKeyStroke("ESCAPE"));
                assertEquals("ESC is bound to close", "close", key);
                Action close = fixture.panel.shell.sheet.getActionMap().get("close");
                assertNotNull("ESC has a close action", close);
                close.actionPerformed(new ActionEvent(fixture.panel.shell.sheet, ActionEvent.ACTION_PERFORMED, "close"));
                assertFalse("ESC closes the sheet", fixture.panel.shell.sheet.isVisible());
                assertEquals("ESC writes the flag", 1, fixture.writes.get());
                assertEquals("true", fixture.manager.getConfiguration(GROUP, KEY));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void switchingPagesKeepsTheInviteAndDoesNotWriteTheFlag() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.addNotify();
                assertTrue("the invite must show before a page switch", fixture.panel.shell.sheet.isVisible());
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                fixture.panel.shell.show(Shell.LEDGER);
                assertEquals(Shell.LEDGER, fixture.panel.shell.current);
                assertTrue("a page switch keeps the invite visible", fixture.panel.shell.sheet.isVisible());
                assertTrue("the invite copy survives the switch",
                    String.join(" ", ShellProbe.sheetLabelTexts(fixture.panel.shell)).contains(INVITE));
                assertEquals("a page switch writes nothing", 0, fixture.writes.get());
                assertNull("a page switch does not mark the invite seen",
                    fixture.manager.getConfiguration(GROUP, KEY));

                fixture.panel.shell.show(Shell.LIVE);
                assertTrue("switching back keeps the invite visible", fixture.panel.shell.sheet.isVisible());
                assertEquals("switching back writes nothing", 0, fixture.writes.get());

                ShellProbe.pressSheet(fixture.panel.shell, "Dismiss");
                assertFalse("Dismiss closes the sheet", fixture.panel.shell.sheet.isVisible());
                assertEquals("the explicit Dismiss writes the flag once", 1, fixture.writes.get());
                assertEquals("true", fixture.manager.getConfiguration(GROUP, KEY));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    @Test
    public void loginKeepsTheInviteAndDoesNotWriteTheFlag() throws Exception
    {
        Fixture fixture = fixture(false);
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                fixture.panel.addNotify();
                assertTrue("the invite must show before login", fixture.panel.shell.sheet.isVisible());
                assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                fixture.panel.shell.show(Shell.GRINDS);
                fixture.panel.resume();
                assertEquals("login keeps the invite visible", true, fixture.panel.shell.sheet.isVisible());
                assertTrue("the invite copy survives login",
                    String.join(" ", ShellProbe.sheetLabelTexts(fixture.panel.shell)).contains(INVITE));
                assertEquals("login writes nothing", 0, fixture.writes.get());
                assertNull("login does not mark the invite seen",
                    fixture.manager.getConfiguration(GROUP, KEY));

                ShellProbe.pressSheet(fixture.panel.shell, "Dismiss");
                assertFalse("Dismiss closes the sheet after login", fixture.panel.shell.sheet.isVisible());
                assertEquals("the explicit Dismiss writes the flag once", 1, fixture.writes.get());
                assertEquals("true", fixture.manager.getConfiguration(GROUP, KEY));
                return null;
            });
        }
        finally
        {
            dispose(fixture.panel);
        }
    }

    /**
     * Join must take the same direct LinkBrowser route as the gear-menu Discord item; there is no
     * opener seam. The row is temporarily non-http, which LinkBrowser rejects before opening.
     */
    @Test
    public void joinUsesTheGearMenuDiscordPath() throws Exception
    {
        Fixture fixture = fixture(false);
        String original = GameData.msg("discord");
        try
        {
            SwingTestSupport.onEdt(() ->
            {
                boolean seam = bindMarkSeen(fixture);
                GameData.TEXT.put("discord", "ftp://example.invalid");
                try
                {
                    IllegalArgumentException gear = assertThrows(IllegalArgumentException.class,
                        () -> gearDiscord(fixture.panel).doClick());
                    fixture.panel.addNotify();
                    assertTrue("the invite must show before Join can be pressed",
                        fixture.panel.shell.sheet.isVisible());
                    assertTrue("SidebarPanel.markInviteSeen is missing", seam);
                    IllegalArgumentException join = assertThrows(IllegalArgumentException.class,
                        () -> ShellProbe.pressSheet(fixture.panel.shell, "Join"));
                    assertEquals("Join must use the gear menu's direct LinkBrowser path",
                        gear.getMessage(), join.getMessage());
                    assertTrue("Join must pass msg(\"discord\") to LinkBrowser: " + join.getMessage(),
                        join.getMessage().contains("ftp"));
                    assertEquals("Join writes the flag before opening", 1, fixture.writes.get());
                    assertFalse("Join closes the sheet even when the browser rejects the URL",
                        fixture.panel.shell.sheet.isVisible());
                    return null;
                }
                finally
                {
                    GameData.TEXT.put("discord", original);
                }
            });
        }
        finally
        {
            GameData.TEXT.put("discord", original);
            dispose(fixture.panel);
        }
    }

    private static javax.swing.JMenuItem gearDiscord(SidebarPanel panel)
    {
        for (Component component : SidebarPanelProbe.dataMenu(panel).getComponents())
        {
            if (component instanceof javax.swing.JMenuItem
                && "Discord".equals(((javax.swing.JMenuItem) component).getText()))
            {
                return (javax.swing.JMenuItem) component;
            }
        }
        throw new AssertionError("no gear Discord item");
    }

    @Test
    public void theInviteFitsTheNarrowSidebarWidths() throws Exception
    {
        for (int width : new int[]{213, 225})
        {
            Fixture fixture = fixture(false);
            try
            {
                SwingTestSupport.onEdt(() ->
                {
                    fixture.panel.addNotify();
                    assertTrue("the invite must show before measuring it",
                        fixture.panel.shell.sheet.isVisible());
                    JPanel sheet = fixture.panel.shell.sheet;
                    fixture.panel.shell.sheetHolder.setSize(width, 400);
                    layout(fixture.panel.shell.sheetHolder);
                    assertTrue("the sheet fits " + width + " px", sheet.getWidth() <= width - 2 * Kit.GAP);
                    for (Component child : sheet.getComponents())
                    {
                        if (child instanceof JLabel && !((JLabel) child).getText().startsWith("<html>"))
                        {
                            JLabel label = (JLabel) child;
                            assertTrue(label.getText() + " must fit at " + width + " px",
                                label.getFontMetrics(label.getFont()).stringWidth(label.getText())
                                    <= label.getWidth());
                        }
                    }
                    for (JButton button : ShellProbe.sheetButtons(fixture.panel.shell))
                    {
                        assertTrue(button.getText() + " must fit at " + width + " px",
                            button.getPreferredSize().width <= sheet.getWidth());
                    }
                    return null;
                });
            }
            finally
            {
                dispose(fixture.panel);
            }
        }
    }

    private static Method inviteSeenGetter()
    {
        try
        {
            Method getter = GpManagerConfig.class.getMethod(KEY);
            assertEquals("discordInviteSeen must be a boolean", boolean.class, getter.getReturnType());
            return getter;
        }
        catch (NoSuchMethodException ex)
        {
            throw new AssertionError("GpManagerConfig." + KEY + " is missing", ex);
        }
    }

    private static boolean inviteSeen(GpManagerConfig config)
    {
        try
        {
            return (Boolean) inviteSeenGetter().invoke(config);
        }
        catch (ReflectiveOperationException ex)
        {
            throw new AssertionError("could not read GpManagerConfig." + KEY, ex);
        }
    }

    private static Fixture fixture(boolean seen) throws Exception
    {
        return SwingTestSupport.onEdt(() ->
        {
            ConfigManager manager = IsolatedConfigManager.create(null);
            if (seen)
            {
                manager.setConfiguration(GROUP, KEY, "true");
            }
            GpManagerConfig config = manager.getConfig(GpManagerConfig.class);
            Engine engine = new Engine(deltas -> Collections.emptyList(), new TransactionClassifier(), config);
            SidebarPanel panel = new SidebarPanel(engine, config, null, null, null);
            return new Fixture(manager, config, panel);
        });
    }

    private static boolean bindMarkSeen(Fixture fixture)
    {
        return bind(fixture.panel, "markInviteSeen", Runnable.class, (Runnable) () ->
        {
            fixture.writes.incrementAndGet();
            fixture.manager.setConfiguration(GROUP, KEY, "true");
        });
    }

    /** Returns false only when the production seam is absent; a present seam of the wrong type fails. */
    private static boolean bind(SidebarPanel panel, String name, Class<?> type, Object value)
    {
        try
        {
            Field field = SidebarPanel.class.getDeclaredField(name);
            field.setAccessible(true);
            if (!field.getType().equals(type))
            {
                throw new AssertionError("SidebarPanel." + name + " must be " + type.getName()
                    + ", not " + field.getType().getName());
            }
            field.set(panel, value);
            return true;
        }
        catch (NoSuchFieldException ex)
        {
            return false;
        }
        catch (IllegalAccessException ex)
        {
            throw new AssertionError(ex);
        }
    }

    private static JComponent northOf(Shell shell)
    {
        return (JComponent) ((java.awt.BorderLayout) shell.getLayout()).getLayoutComponent(java.awt.BorderLayout.NORTH);
    }

    private static void layout(java.awt.Container parent)
    {
        parent.doLayout();
        for (Component child : parent.getComponents())
        {
            if (child instanceof java.awt.Container)
            {
                layout((java.awt.Container) child);
            }
        }
    }

    private static void dispose(SidebarPanel panel) throws Exception
    {
        SwingTestSupport.onEdt(() ->
        {
            panel.shell.timer.stop();
            panel.shell.clearSticky();
            if (panel.isDisplayable())
            {
                panel.removeNotify();
            }
            return null;
        });
    }

    private static final class Fixture
    {
        final ConfigManager manager;
        final GpManagerConfig config;
        final SidebarPanel panel;
        final AtomicInteger writes = new AtomicInteger();

        Fixture(ConfigManager manager, GpManagerConfig config, SidebarPanel panel)
        {
            this.manager = manager;
            this.config = config;
            this.panel = panel;
        }
    }
}

