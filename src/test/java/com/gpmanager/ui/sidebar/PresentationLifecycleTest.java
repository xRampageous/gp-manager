package com.gpmanager;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.runelite.client.ui.NavigationButton;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** One NavigationButton owner: no duplicates across disable/enable, and never a silent missing icon. */
public class PresentationLifecycleTest
{
    private final RecordingNavigation navigation = new RecordingNavigation();
    private final SidebarPanel panel = new SidebarPanel(engine(), config(), null, null, null);
    private final BufferedImage icon = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

    @Test
    public void realSidebarIconLoadsAndIsCarriedByTheButton()
    {
        BufferedImage loaded = NavButton.loadIcon();
        assertNotNull(loaded);
        assertTrue("the real bundled icon must load, not the placeholder",
            loaded.getWidth() > 16 && loaded.getHeight() > 16);

        NavButton lifecycle = new NavButton();
        assertTrue(lifecycle.install(navigation, panel, loaded));
        NavigationButton button = FixtureReads.button(lifecycle);
        assertNotNull(button);
        assertNotNull("the button must carry the icon", button.getIcon());
        assertNotNull("the button must carry the panel", button.getPanel());
        assertEquals("GP Manager", button.getTooltip());
        assertEquals(5, button.getPriority());
    }

    @Test
    public void installIsIdempotentWhileInstalled()
    {
        NavButton lifecycle = new NavButton();
        assertTrue(lifecycle.install(navigation, panel, icon));
        assertNotNull(FixtureReads.button(lifecycle));
        assertFalse("second install must not register a duplicate",
            lifecycle.install(navigation, panel, icon));
        assertEquals(1, navigation.adds.size());
    }

    @Test
    public void disableAndReenableNeverDuplicatesTheButton()
    {
        NavButton lifecycle = new NavButton();
        assertTrue(lifecycle.install(navigation, panel, icon));
        NavigationButton first = FixtureReads.button(lifecycle);

        lifecycle.uninstall(navigation);
        assertNull(FixtureReads.button(lifecycle));
        assertEquals(first, navigation.removes.get(0));

        assertTrue("re-enable installs exactly one fresh button",
            lifecycle.install(navigation, panel, icon));
        assertNotNull(FixtureReads.button(lifecycle));
        assertEquals(2, navigation.adds.size());
        assertEquals(1, navigation.removes.size());
        lifecycle.uninstall(navigation);
        assertEquals(2, navigation.removes.size());
        assertNull(FixtureReads.button(lifecycle));
    }

    @Test
    public void missingHostPanelOrIconDegradeWithoutRegistering()
    {
        NavButton lifecycle = new NavButton();
        assertFalse(lifecycle.install(null, panel, icon));
        assertFalse(lifecycle.install(navigation, null, icon));
        assertFalse(lifecycle.install(navigation, panel, null));
        assertNull(FixtureReads.button(lifecycle));
        assertEquals(0, navigation.adds.size());
    }

    @Test
    public void toolbarAdapterIsNullSafe()
    {
        assertNull(NavButton.toolbarHost(null));
    }

    static GpManagerConfig config()
    {
        return new GpManagerConfig()
        {
            @Override
            public int stabilizationTicks()
            {
                return 1;
            }

            @Override
            public boolean discordInviteSeen()
            {
                return true;
            }
        };
    }

    static Engine engine()
    {
        return new Engine(deltas ->
        {
            List<Flow> flows = new ArrayList<>();
            deltas.forEach((id, quantity) -> flows.add(new Flow(id, "Item " + id, quantity, 50, quantity * 50)));
            return flows;
        }, new TransactionClassifier(), config());
    }

    static final class RecordingNavigation implements NavButton.NavigationHost
    {
        final List<NavigationButton> adds = new ArrayList<>();
        final List<NavigationButton> removes = new ArrayList<>();

        @Override
        public void add(NavigationButton button)
        {
            adds.add(button);
        }

        @Override
        public void remove(NavigationButton button)
        {
            removes.add(button);
        }
    }

    static List<Flow> flow(int itemId, String name, long quantity, int unitPrice, long value)
    {
        return Collections.singletonList(new Flow(itemId, name, quantity, unitPrice, value));
    }
}
