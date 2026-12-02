package com.gpmanager;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.Test;

import static com.gpmanager.HudBuilderTest.NOW;
import static com.gpmanager.HudTrayTest.flow;
import static com.gpmanager.HudTrayTest.receipt;
import static org.junit.Assert.*;

/** Owner 1.8.0: small figures always read exact, with the compact form as the narrow fallback. */
public class HudSemiCompactTest
{
    @Test public void valuesBelowTenMillionAreExactAndBothSignsUseTheSameBoundary()
    {
        long[] amounts = {31_799L, 9_999_999L, 10_000_000L, 200_000_000L};
        String[] expected = {"31,799", "9,999,999", "10.0M", "200M"};
        for (int i = 0; i < amounts.length; i++)
            for (int sign : new int[]{1, -1})
            {
                var fixture = fixture(true, 225);
                Transaction transaction = sign > 0 ? receipt(NOW, TransactionType.LOOT,
                    flow(1201, "Rune kiteshield", 1, (int) amounts[i]))
                    : new Transaction(NOW, TransactionType.CONSUMPTION, Context.GENERIC, "Dropped", "General", true,
                        List.of(flow(1201, "Rune kiteshield", -1, (int) amounts[i])), Confidence.CONFIRMED, "fixture", null);
                fixture.plugin.transactionBooked(transaction, NOW);
                HudFrame.Row row = fixture.frame(NOW + 1000).rows.get(0);
                assertEquals((sign < 0 ? "−" : "") + expected[i] + " ×1", row.value);
                assertEquals("", row.name);
                assertNotNull(row.icon);
                if (sign < 0) assertEquals(Kit.Tone.LOSS.color, row.color);
            }
    }

    @Test public void unknownAndValuelessItemsStayDistinct()
    {
        var unknown = fixture(true, 225);
        unknown.book(41, NOW, 100, "Unpriced item", 2, 0);
        assertEquals("Pending ×2", unknown.frame(NOW + 1000).rows.get(0).value);
        var worthless = fixture(true, 225);
        worthless.plugin.transactionBooked(receipt(NOW, TransactionType.LOOT,
            new Flow(101, "Valueless ticket", 2, 0, 0, PriceSource.NO_VALUE)), NOW);
        assertEquals("×2", worthless.frame(NOW + 1000).rows.get(0).value);
    }

    @Test public void rowsWithoutAnIconKeepTheirNamedPresentation()
    {
        var fixture = fixture(false, 225);
        fixture.book(41, NOW, 1201, "Rune kiteshield", 1, 31_799);
        HudFrame.Row row = fixture.frame(NOW + 1000).rows.get(0);
        assertEquals("an iconless row keeps its name", "Rune kiteshield ×1", row.name);
        assertEquals("and its signed value", "+31.7k", row.value);
    }

    @Test public void pendingPriceAndQuantityFitTheMinimumHudWidth() {
        var fixture = fixture(true, 120);
        fixture.book(41, NOW, 100, "Unpriced item", 2, 0);
        var frame = fixture.frame(NOW + 1000);
        var image = new BufferedImage(640, 300, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        try {
            var overlay = new HudOverlay(fixture.builder, fixture.config);
            var size = overlay.render(graphics);
            int valueWidth = graphics.getFontMetrics(overlay.body).stringWidth(frame.rows.get(0).value);
            assertTrue("pending value and count fit beside the icon", overlay.indent + valueWidth + HudOverlay.PAD * 2 <= size.width);
            assertEquals("Pending ×2", frame.rows.get(0).value);
        } finally { graphics.dispose(); }
    }

    @Test public void narrowHudFallsBackToTheCompactFigureInsteadOfClipping()
    {
        var fixture = fixture(true, 120);
        fixture.book(41, NOW, 1201, "Stacked loot", 20_000, 499);
        HudFrame.Row row = fixture.frame(NOW + 1000).rows.get(0);
        assertEquals("9,980,000 ×20.0k", row.value);
        assertEquals("the narrow form keeps the row inside the tight width", "9.98M ×20.0k", row.narrow);
        render(fixture);
    }

    static HudBatchPresentationTest.Fixture fixture(boolean icons, int width)
    {
        return new HudBatchPresentationTest.Fixture(icons, width);
    }

    static BufferedImage render(HudBatchPresentationTest.Fixture fixture)
    {
        fixture.frame(NOW + 1000);
        var image = new BufferedImage(640, 300, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try
        {
            Dimension size = new HudOverlay(fixture.builder, fixture.config).render(graphics);
            assertTrue(size.width <= fixture.config.hudMaxWidth());
        }
        finally { graphics.dispose(); }
        return image;
    }
}
