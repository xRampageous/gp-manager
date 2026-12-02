package com.gpmanager;

import java.awt.Font;
import java.awt.FontMetrics;
import javax.swing.JLabel;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** The four documented differences between the label fitters stay exact. */
public class EllipsisFitTest
{
    private static final String ELLIPSIS = "\u2026";

    @Test
    public void kitKeepsFullTextAtNonPositiveBudgetsAndNull()
    {
        JLabel label = label();
        assertEquals("", Kit.fit(label, null, 100));
        assertEquals("abcdef", Kit.fit(label, "abcdef", 0));
        assertEquals("abcdef", Kit.fit(label, "abcdef", -20));
    }

    @Test
    public void hudShowsEllipsisAtNonPositiveRoomButKeepsEmptyText()
    {
        FontMetrics metrics = fixed(false);
        assertEquals(ELLIPSIS, HudOverlay.fit(metrics, "abcdef", 0));
        assertEquals("", HudOverlay.fit(metrics, "", 0));
        assertEquals(ELLIPSIS, HudOverlay.fit(metrics, "", -1));
    }

    @Test
    public void hudTrimsTheCutPrefixAndKitDoesNot()
    {
        JLabel label = label();
        FontMetrics metrics = label.getFontMetrics(label.getFont());
        int budget = metrics.stringWidth("ab ") + metrics.stringWidth(ELLIPSIS);
        assertEquals("ab " + ELLIPSIS, Kit.fit(label, "ab cd", budget));
        assertEquals("ab" + ELLIPSIS, HudOverlay.fit(metrics, "ab cd", budget));
    }

    @Test
    public void hudMeasuresTheMinusGlyphAsAHyphen()
    {
        FontMetrics metrics = fixed(true);
        // Raw width is 90; the normalized HUD width is 70, so only the normalization fits.
        String value = "\u2212" + "000000";
        assertEquals(value, HudOverlay.fit(metrics, value, 75));
    }

    private static JLabel label()
    {
        JLabel label = new JLabel();
        label.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return label;
    }

    private static FontMetrics fixed(boolean wideMinus)
    {
        return new FontMetrics(new Font(Font.MONOSPACED, Font.PLAIN, 12))
        {
            @Override public int stringWidth(String text)
            {
                if (text == null) return 0;
                int width = 0;
                for (int i = 0; i < text.length(); i++)
                    width += !wideMinus && text.charAt(i) == '\u2212' ? 30 : 10;
                return width;
            }

            @Override public int charWidth(char value) { return 10; }
            @Override public int getAscent() { return 8; }
            @Override public int getDescent() { return 2; }
            @Override public int getLeading() { return 0; }
            @Override public int getMaxAdvance() { return 10; }
            @Override public int getHeight() { return 12; }
        };
    }
}
