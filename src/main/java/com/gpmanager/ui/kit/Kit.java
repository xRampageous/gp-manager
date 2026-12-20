package com.gpmanager;

import static java.awt.RenderingHints.*;
import static com.gpmanager.Hero.*;
import static com.gpmanager.Copy.*;

import static com.gpmanager.Meaning.Table.*;
import static com.gpmanager.Kit.Tone.MARKET;
import static com.gpmanager.Kit.SELECTED;
import static com.gpmanager.Shell.*;
import static java.lang.String.valueOf;

import static javax.swing.SwingUtilities.*;

import com.gpmanager.Table.Row;
import static com.gpmanager.Kit.TEXT;
import static java.awt.BorderLayout.CENTER;
import static java.awt.BorderLayout.EAST;
import static java.awt.BorderLayout.NORTH;
import static java.awt.BorderLayout.SOUTH;
import static java.awt.BorderLayout.WEST;
import static java.awt.FlowLayout.LEFT;
import static java.awt.FlowLayout.RIGHT;
import static javax.swing.BorderFactory.*;
import static net.runelite.client.ui.ColorScheme.*;
import static java.lang.String.*;
import static java.awt.Cursor.*;
import static javax.swing.KeyStroke.*;
import javax.swing.border.*;
import java.math.BigDecimal;
import static com.gpmanager.Phrases.*;
import static java.lang.Math.*;
import static java.util.Collections.*;
import static java.util.Arrays.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import static java.util.Comparator.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.Timer;
import lombok.*;
import lombok.experimental.UtilityClass;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.materialtabs.*;
import net.runelite.client.ui.components.*;
import static java.util.Locale.*;
import java.time.*;
import static com.gpmanager.Tray.State.*;
import static java.awt.Color.*;
import static com.gpmanager.GameData.*;
import static com.gpmanager.Fmt.*;
import static com.gpmanager.Kit.Tone.*;
import static com.gpmanager.Kit.*;
import static com.gpmanager.Safe.*;
import com.gpmanager.Frame.*;
import com.gpmanager.Settings.*;
import net.runelite.client.ui.overlay.*;
import static com.gpmanager.Kind.*;
import static com.gpmanager.Kit.Tone.GAIN;
import static com.gpmanager.Session.hourly;
import static java.lang.Math.abs;
import static com.gpmanager.FlowFilters.*;
import static com.gpmanager.MarketText.*;
import com.gpmanager.Ledger.*;
import com.gpmanager.Meaning.*;
import com.gpmanager.Table.Menu;
import javax.swing.event.*;
import static com.gpmanager.Ledger.Scope.*;
import com.gpmanager.LedgerPage.CorrectionOutcome;
import com.gpmanager.Live.Recent;
import net.runelite.api.gameval.ItemID;
import java.io.*;
import java.util.concurrent.*;
import net.runelite.client.game.*;
import org.slf4j.*;
import net.runelite.client.util.*;
import java.awt.datatransfer.StringSelection;
import com.gpmanager.Runs.*;
import com.gpmanager.Ledger.Entry;
import com.gpmanager.Save.*;
import net.runelite.api.*;

/**
 * Palette, fonts and small builders shared by the sidebar and HUD+. Colour always means a category,
 * never a sign.
 */
@UtilityClass
class Kit {
    static final Color PANEL = DARK_GRAY_COLOR, CARD = DARKER_GRAY_COLOR, LINE = BORDER_COLOR,
        SELECTED = DARKER_GRAY_HOVER_COLOR, TEXT = TEXT_COLOR, LABEL = LIGHT_GRAY_COLOR,
        OFF = MEDIUM_GRAY_COLOR, ACCENT = BRAND_ORANGE;
    final int ROW = 20;


    /** Icon rows: every sprite is cropped and fitted into one ICON_BOX square (owner 1.1). */
    final int ICON_ROW = 28,

        ICON_WIDTH = 24, ICON_BOX = 24, HEADER = 22, GAP = 6;

    /** Text width inside a sheet, which sits inside the panel's own padding. */
    final int VALUE_WIDTH = 46;

    /** What a value is, which decides its colour. */
    @AllArgsConstructor
    enum Tone {
        GAIN(GRAND_EXCHANGE_PRICE), SUPPLY(GRAND_EXCHANGE_ALCH), LOSS(new Color(0xff7a6b)),
        MARKET(new Color(0x5ab4ff)), REVIEW(PROGRESS_INPROGRESS_COLOR), PLAIN(WHITE),
        DIM(LIGHT_GRAY_COLOR); final Color color;

        /** Gain above zero, loss below it. */
        static Tone sign(long value) {
            return value > 0 ? GAIN : value < 0 ? LOSS : PLAIN;
        }

        /** A booked category's tone; fees read as losses, audit-only rows as dim. */
        static Tone of(Part.Category category) {
            return category == null || category == Part.Category.AUDIT ? DIM : valueOf(category.name());
        }
    }

    /** Recompute layout, then repaint the same component. */
    void relayout(JComponent component) {
        component.revalidate(); component.repaint();
    }

    void fit(JComponent component, int height) {
        component.setPreferredSize(new Dimension(0, height));
    }

    JMenuItem item(String text, Runnable action) {
        return item(text, true, action);
    }

    JMenuItem item(String text, boolean enabled, Runnable action) {
        var item = new JMenuItem(text); item.setEnabled(enabled); item.addActionListener(e -> action.run());
        return item;
    }

    /** A transparent panel with the caller's unchanged layout. */
    JPanel transparent(LayoutManager layout) {
        var panel = new JPanel(layout); panel.setOpaque(false); return panel;
    }

    /** A left-aligned transparent row of controls. */
    JPanel row(Component... components) {
        var row = transparent(new FlowLayout(LEFT, 2, 0)); for (var component : components) row.add(component);
        return row;
    }

    /** Text is Inter; the bundled OFL files fall back to RuneLite's fonts. */



    final Font bodyFont =
            loaded("Inter-Regular", 12.5f, FontManager.getRunescapeFont()),
        smallFont = bodyFont.deriveFont(11f),
        boldFont = loaded("Inter-SemiBold", 12.5f,
                    FontManager.getRunescapeBoldFont());

    /** A bundled resource face when the build ships it; else the RuneLite font. */
    private Font loaded(String resource, float size, Font fallback) {
        try (InputStream in = Kit.class.getResourceAsStream("/com/gpmanager/fonts/" + resource + ".ttf")) {
            if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(size);
        } catch (Exception unavailable) {
            // A build without the font bundle keeps RuneLite's own fonts.
        }
        return fallback;
    }

    /** Refit bounded text when its allocated width changes, without rebuilding the page. */
    void onResize(JComponent component, Runnable resized) {
        component.addComponentListener(new ComponentAdapter() {
                    public void componentResized(ComponentEvent event) { resized.run(); }
                });
    }

    /** Table and sheet page count; retain the original integer boundary behavior. */
    int pageCount(int count, int perPage) {
        return max(1, (count + perPage - 1) / perPage);
    }

    /** Clamp a requested table/sheet page to the existing nonempty page range. */
    int clampPage(int page, int pages) {
        return max(0, min(page, pages - 1));
    }

    /** Apply pager text and navigation state; callers retain their different text formats. */
    void applyPager(JLabel label, JButton previous, JButton next, int page, int pages, String text) {
        label.setText(text); previous.setEnabled(page > 0); next.setEnabled(page < pages - 1);
    }

    /** The same ordered row/Grind menu: labels, listeners and Swing defaults remain intact. */
    JPopupMenu menuOf(List<Menu> items) {
        var menu = new JPopupMenu(); for (var item : items) menu.add(item(item.label, () -> item.action.run()));
        return menu;
    }

    /**
     * The text shortened with "…" to fit a pixel budget; the full text belongs in the tooltip.
     */
    int fittingPrefix(String text, int budget, ToIntFunction<String> width) {
        int low = 0, high = text.length();
        while (low < high) {
            int middle = low + high + 1 >>> 1; if (width.applyAsInt(text.substring(0, middle)) <= budget) low = middle;
            else high = middle - 1;
        }
        return low;
    }

    String fit(JComponent label, String text, int budget) {
        return text == null || budget <= 0 ? string(text) : Hud.fit(label.getFontMetrics(label.getFont()), text, budget);
    }

    /**
     * Fits text by shrinking its font, down to 10 pt, before cutting it with an ellipsis, so a
     * long name stays readable (owner 1.5.2); the caller keeps the full text in a tooltip.
     */
    String shrink(JLabel label, String text, Font font, int budget) {
        Font size = font;
        while (budget > 0 && size.getSize2D() > 10f && label.getFontMetrics(size).stringWidth(string(text)) > budget)
            size = size.deriveFont(size.getSize2D() - 0.5f);
        label.setFont(size); return fit(label, text, budget);
    }

    /** A small label in the dim label colour. */
    JLabel dim(String text) {
        return label(text, smallFont, LABEL);
    }

    JLabel label(String text, Font font, Color color) {
        var label = new JLabel(string(text));
        // Symbols the RuneScape font cannot draw fall back to the platform face at the same size.
        label.setFont(label.getText().isEmpty() || font.canDisplayUpTo(label.getText()) < 0 ? font
                        : new Font(Font.DIALOG, font.getStyle(), font.getSize()));
        label.setForeground(color); return label;
    }

    JLabel column(String text, Font font, Color color, int width, int height) {
        var label = label(text, font, color); label.setHorizontalAlignment(SwingConstants.RIGHT);
        var size = new Dimension(width, height); label.setPreferredSize(size);
        label.setMinimumSize(size); label.setMaximumSize(size); return label;
    }

    /**
     * Full-width children at their preferred heights, {@code gap} apart; hidden ones take no room.
     */
    JPanel stack(Color background, int gap) {
        var panel = new JPanel(stackLayout(gap)); panel.setBackground(background); return panel;
    }

    LayoutManager stackLayout(int gap) {
        return new LayoutManager() {
            public void addLayoutComponent(String name, Component comp) {}

            public void removeLayoutComponent(Component comp) {}

            public Dimension preferredLayoutSize(Container parent) {
                var in = parent.getInsets(); int width = 0, height = 0;
                for (var child : parent.getComponents())
                    if (child.isVisible()) {
                        var size = child.getPreferredSize(); width = max(width, size.width); height += (height == 0 ? 0 : gap) + size.height;
                    }

                return new Dimension(width + in.left + in.right, height + in.top + in.bottom);
            }

            public Dimension minimumLayoutSize(Container parent) {
                return preferredLayoutSize(parent);
            }

            public void layoutContainer(Container parent) {
                var in = parent.getInsets(); int y = in.top, width = parent.getWidth() - in.left - in.right;
                for (var child : parent.getComponents())
                    if (child.isVisible()) {
                        int height = child.getPreferredSize().height; child.setBounds(in.left, y, width, height); y += height + gap;
                    }

            }
        };
    }

    /** A dim note that wraps to the sidebar width. */
    JLabel note(String text, Color color) {
        return note(text, color, 190);
    }

    /** Wrapped small text; a sheet's narrower box uses a smaller width so nothing is cut. */
    JLabel note(String text, Color color, int width) {
        var label = label(wrappedText(string(text), width), smallFont, color); pad(label, 0, GAP, 0, GAP);
        return label;
    }

    /** Same escaped HTML and fixed wrapping width for notes and status messages. */
    String wrappedText(String text, int width) {
        return msg("divStyle") + width + "px'>" + text.replace("&", "&amp;")
                .replace("<", "&lt;") + "</div></html>";
    }

    void focus(JComponent component, String name) {
        component.setName(name); named(component, name);
    }

    /** Close only this panel's popup menus at an owner boundary. */
    void cancelMenus(JComponent root) {
        var manager = MenuSelectionManager.defaultManager();
        for (var element : manager.getSelectedPath()) if (element instanceof JPopupMenu) {
            var invoker = ((JPopupMenu) element).getInvoker();
            if (invoker != null && (isDescendingFrom(invoker, root)
                    || invoker instanceof JComponent && ((JComponent) invoker).getClientProperty("gp-shell") == root)) {
                manager.clearSelectedPath(); break;
            }
        }
    }

    JButton button(String text, Runnable action) {
        return button(text, false, action);
    }

    /** A flat text button; {@code primary} draws the brand-orange border. */
    JButton button(String text, boolean primary, Runnable action) {
        var button = new JButton(text); button.setFont(smallFont); button.setForeground(TEXT); button.setBackground(CARD);
        button.setBorder(createCompoundBorder(createLineBorder(primary ? ACCENT : LINE),
                        createEmptyBorder(3, 8, 3, 8)));
        button.addActionListener(e -> action.run()); return button;
    }

    /** A flat button that opens {@code menu} below itself. */
    JButton menuButton(String text, Supplier<JPopupMenu> menu) {
        var button = button(text, () -> {}); button.addActionListener(e -> menu.get().show(button, 0, button.getHeight()));
        return button;
    }

    /** The name assistive technology reads for this component. */
    void named(JComponent component, String name) {
        component.getAccessibleContext().setAccessibleName(name);
    }

    /** Shared header underline and padding; retain each header's right inset. */
    Border headerBorder(int right) {
        return createCompoundBorder(createMatteBorder(0, 0, 1, 0, LINE), createEmptyBorder(0, 6, 0, right));
    }

    /** Padding of {@code top, left, bottom, right}. */
    void pad(JComponent component, int top, int left, int bottom, int right) {
        component.setBorder(createEmptyBorder(top, left, bottom, right));
    }

    /** The sprite's visible pixels: transparent margins cut away. */
    Rectangle visible(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight(); int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        int left = w, top = h, right = -1, bottom = -1;
        for (int i = 0; i < argb.length; i++)
            if (argb[i] >>> 24 != 0) {
                left = min(left, i % w); right = max(right, i % w); top = min(top, i / w); bottom = i / w;
            }

        return right < 0 ? new Rectangle(w, h) : new Rectangle(left, top, right - left + 1, bottom - top + 1);
    }

    /**
     * A sprite cropped to its visible pixels, scaled down (never up, so pixel art stays sharp) to
     * fit a {@code box} square, and centred: every icon sits the same way in every row.
     */
    BufferedImage fitIcon(BufferedImage image, int box) {
        var crop = visible(image); double scale = min(1d, box / (double) max(crop.width, crop.height));
        int w = max(1, (int) round(crop.width * scale)), h = max(1, (int) round(crop.height * scale));
        var out = new BufferedImage(box, box, BufferedImage.TYPE_INT_ARGB); var g = out.createGraphics();
        g.setRenderingHint(KEY_INTERPOLATION, scale < 1d ? VALUE_INTERPOLATION_BILINEAR
                        : VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int x = (box - w) / 2, y = (box - h) / 2;
        g.drawImage(image, x, y, x + w, y + h, crop.x, crop.y, crop.x + crop.width, crop.y + crop.height, null); g.dispose();
        return out;
    }

    /** JetBrains Mono for every number; the resource falls back to the platform face. */
    Font numbers(float size) {
        return NUMBERS.deriveFont(size);
    }

    /**
     * The Settings-key policy Live and the Ledger share: the Ignore label for a row kind, or null
     * when the row has no Settings name to keep. A coin, a composite activity, a Market trade or
     * an action group has none; a charge hides by weapon, and an action group is named by its
     * spell.
     */
    String ignoreLabel(boolean charge, boolean supply, int item, boolean composite, boolean market) {
        if (charge) return msg("ignoreChargeMenu");
        if (item <= 0 || item == 995 || composite && !market) return null;
        return supply && !market ? msg("ignoreSupplyMenu") : msg("ignoreItemMenu");
    }

    private final Font NUMBERS = loaded("JetBrainsMono-Regular", 12f,
                    new Font(Font.MONOSPACED, Font.PLAIN, 12));

}

/**
 * The key-value table (SIDEBAR_SPEC.md §2): an optional 22 px header, then 20 px lines with the key
 * on the left and the value right-aligned in its tone. Hovering a value shows its exact form.
 */
class KeyValue extends JPanel {
    JPanel body = stack(CARD, 0);

    KeyValue(String title) {
        super(new BorderLayout()); setBackground(CARD);
        if (title != null) {
            var header = dim(title);
            header.setBorder(headerBorder(6));
            fit(header, HEADER); add(header, NORTH);
        }
        add(body, CENTER);
    }



    KeyValue put(String key, String value, Tone tone) {
        return put(key, value, tone, null);
    }

    /** Adds a line; {@code exact} is the value's hover text, such as "−184,612 gp". */
    KeyValue put(String key, String value, Tone tone, String exact) {
        var line = transparent(new BorderLayout(GAP, 0)); pad(line, 0, 6, 0, 6);
        fit(line, ROW); line.setMaximumSize(new Dimension(Integer.MAX_VALUE, ROW));
        // The key keeps its width; a value too long for the rest ends in "…" and hovers in full.
        line.add(dim(key), WEST); char first = value.isEmpty() ? ' ' : value.charAt(0);
        boolean numeral = Character.isDigit(first) || first == '−' || first == '-' || first == '+';
        var shown = label(value, numeral ? numbers(11.5f) : bodyFont, (or(tone, PLAIN)).color);
        shown.setHorizontalAlignment(SwingConstants.RIGHT);
        shown.setToolTipText(or(exact, value)); line.add(shown, CENTER);
        body.add(line); fit(body, body.getComponentCount() * ROW); revalidate();
        return this;
    }

    int lines() {
        return body.getComponentCount();
    }
}

/**
 * The hero band (SIDEBAR_SPEC.md §2): a 28 px status line (dot, name, status word, quiet count
 * icons, controls), the big line (Net left, rate and clock right) and one or two strips of cells.
 * Values update in place each tick; components are rebuilt only when the shape changes, so hover
 * and open menus survive.
 */
class Hero extends JPanel {
    /** One strip cell or status icon. Equality covers what is drawn. */
    @EqualsAndHashCode(exclude = "open")
    static class Cell {
        String label, value; Tone tone;
        String tip; Runnable open;

        Cell(String label, String value, Tone tone, String tip, Runnable open) {
            this.label = string(label); this.value = string(value); this.tone = or(tone, PLAIN); this.tip = string(tip);
            this.open = open;
        }


    }

    JLabel dot = label("●", bodyFont, OFF), name = label("", boldFont, WHITE), word = dim("");
    JPanel icons = transparent(new FlowLayout(RIGHT, 0, 0));

    /** Net in the GP/h face at its own size: RuneLite's pixel fonts blur when scaled. */
    JLabel net = label("", boldFont, TEXT),

        rate = label("", boldFont, TEXT), clock = dim("");

    /**
     * A slim line under the Net: the run's whole total while Live counts fresh, and Risk where you
     * can be attacked (owner 1.5.2: out of the header). Hidden when it has nothing to say.
     */
    JPanel under = transparent(new FlowLayout(LEFT, 6, 0)),

        strips = stack(CARD, 0), statusRight = transparent(new GridBagLayout()),
        big = transparent(new BorderLayout(GAP, 0));
    List<Cell> drawnIcons = emptyList(); List<List<Cell>> drawn = emptyList();
    Runnable onDot;

    Hero() {
        super(new BorderLayout()); setBackground(CARD); net.setFont(numbers(16f)); rate.setFont(numbers(12f));
        var status = transparent(new BorderLayout(2, 0)); fit(status, 28); pad(status, 0, 4, 0, 4);
        var left = transparent(new BorderLayout(2, 0)); left.add(dot, WEST); left.add(name, CENTER); status.add(left, CENTER);
        word.setFont(smallFont.deriveFont(10f));
        word.setBorder(createCompoundBorder(createLineBorder(LINE), createEmptyBorder(2, 3, 2, 3)));
        statusRight.add(icons); statusRight.add(word); status.add(statusRight, EAST);
        clickable(dot, "Pause or resume", () -> {
                    if (onDot != null) onDot.run();
                });
        pad(big, 0, 6, 4, 6); big.add(net, CENTER);
        var pace = new JPanel(); pace.setLayout(new BoxLayout(pace, BoxLayout.Y_AXIS));
        pace.setOpaque(false); rate.setAlignmentX(RIGHT_ALIGNMENT); clock.setAlignmentX(RIGHT_ALIGNMENT); pace.add(rate);
        pace.add(clock); big.add(pace, EAST); var top = transparent(new BorderLayout()); top.add(status, NORTH);
        top.add(big, CENTER); pad(under, 0, 0, 4, 0); under.setVisible(false); top.add(under, SOUTH);
        add(top, NORTH); add(strips, CENTER);
    }

    /**
     * The dot's colour says the state; clicking it runs {@code toggle} (pause / resume) when set.
     */
    Hero status(Color dotColor, String dotTip, String title, String statusWord, Runnable toggle) {
        dot.setForeground(dotColor); dot.setToolTipText(dotTip);
        dot.setCursor(toggle == null ? getDefaultCursor() : getPredefinedCursor(HAND_CURSOR));
        onDot = toggle; dot.setFocusable(toggle != null);
        String state = string(statusWord); word.setForeground(statusColor(state));
        word.setText(state.isEmpty() ? "" : state.substring(0, 1) + lower(state.substring(1), false));
        word.setVisible(!state.isEmpty()); String text = string(title);
        int width = getWidth(); if (width <= 0 && getParent() != null) width = getParent().getWidth();
        if (width <= 0) width = 225;
        name.setText(shrink(name, text, boldFont,
                max(40, width - 12 - dot.getPreferredSize().width - statusRight.getPreferredSize().width)));
        name.setToolTipText(text.isEmpty() ? null : text);
        return this;
    }

    static Color statusColor(String state) {
        switch (state) {
            case "AWAY": return ACCENT;
            case "PAUSED": return REVIEW.color;
            case "LOGGED OUT": return LOSS.color;
            case "RECONNECTING": return MARKET.color;
            case "CALIBRATING":
            case "COMPLETE": return GAIN.color;
            default: return state.startsWith("RESUMING") ? GAIN.color : LABEL;
        }
    }

    /** Quiet count icons; only those above zero should be passed. */
    Hero icons(List<Cell> value) {
        List<Cell> next = or(value, emptyList()); if (next.equals(drawnIcons)) return this;
        drawnIcons = copied(next); icons.removeAll();
        for (Cell cell : next) {
            var icon = label(cell.value, smallFont, cell.tone.color);
            // Keep the quiet status counts separated without widening the activity header.
            pad(icon, 0, 4, 0, 0); icon.setToolTipText(cell.tip); clickable(icon, "Open " + cell.label, cell.open); icons.add(icon);
        }
        icons.revalidate(); return this;
    }

    /** The big line: Net (tone by sign), its exact hover, the rate and the active clock. */
    Hero big(String netText, Tone tone, String exact, String rateText, boolean rateReady, String clockText) {
        big.setVisible(netText != null); if (netText == null) return this;
        // RuneLite's font has no true minus sign (U+2212); a hyphen reads the same.
        net.setText(netText.replace('−', '-')); net.setForeground(tone.color);
        net.setToolTipText(exact); rate.setText(rateText);
        rate.setForeground(rateReady ? TEXT : LABEL); clock.setText(clockText); return this;
    }

    /** One or two strips of 2-4 cells; a null or empty list hides the strips. */
    Hero strips(List<List<Cell>> value) {
        List<List<Cell>> next = or(value, emptyList()); if (next.equals(drawn)) return this;
        drawn = copied(next); strips.removeAll();
        for (var strip : next) strips.add(strip(strip)); strips.revalidate();
        return this;
    }

    /**
     * The money strip Live and a Grind's detail share: Gains, then Supply and Loss when the split
     * is known, else the truthful Costs total, never invented parts.
     */
    static List<Cell> money(long income, long supplies, long lost, long cost, boolean split, Runnable open) {
        var cells = new ArrayList<Cell>();
        cells.add(new Cell("GAINS", signed(income), GAIN, msg("lootOther") + exactGp(income),
                        open));
        if (split) {
            cells.add(new Cell("SUPPLY", signed(-supplies), SUPPLY,
                            msg("foodPotions") + exactGp(supplies)
                                    + (income > 0 && supplies >= 0 ? format(ROOT,
                                            msg("percentGains"), 100d * supplies / income) : ""), open));
            cells.add(new Cell("LOSS", signed(-lost), LOSS,
                            msg("deathsTax") + exactGp(lost), open));
        } else
            cells.add(new Cell("COSTS", signed(-cost), LOSS, msg("everythingSpent"), open));
        return cells;
    }

    /** One row of labelled cells, as the hero and the Grinds All time card show them. */
    static JPanel strip(List<Cell> cells) {
        var row = new JPanel(new GridLayout(1, max(1, cells.size()), 1, 0));
        row.setBackground(LINE); row.setBorder(createMatteBorder(1, 0, 0, 0, LINE));
        for (var cell : cells) {
            var box = box(cell); if (cells.size() == 4) pad(box, 2, 2, 3, 2); row.add(box);
        }
        return row;
    }

    /** One strip cell: the label over its value, on the card tone. */
    static JPanel box(Cell cell) {
        var box = new JPanel(new BorderLayout()); box.setBackground(CARD);
        pad(box, 2, 5, 3, 5); box.add(dim(cell.label), NORTH);
        box.add(label(cell.value, numbers(11f), cell.tone.color), CENTER);
        box.setToolTipText(cell.tip); clickable(box, "View " + cell.label, cell.open); return box;
    }

    static void clickable(JComponent component, String name, Runnable open) {
        if (open == null) return; focus(component, name); component.setCursor(getPredefinedCursor(HAND_CURSOR));
        component.addMouseListener(new MouseAdapter() {
                    public void mouseClicked(MouseEvent e) {
                        if (e.getButton() == MouseEvent.BUTTON1) open.run();
                    }
                });
    }
}

/**
 * The paged table every list is built from (SIDEBAR_SPEC.md §2): a 22 px header with an optional
 * fold chevron, "LABEL · COUNT", a total in its tone and {@code ‹ 1/4 ›}; 20 px rows with the
 * quantity and value in fixed right-aligned columns. A table keeps its page until {@link
 * #resetPage()} (a scope change).
 */
class Table extends JPanel {
    /** One row. Equality covers what is drawn, so an unchanged page is not rebuilt. */
    @EqualsAndHashCode(exclude = "open")
    static class Row {
        String key; Icon icon;
        String name, qty, value; Tone tone;
        String tip, exact; boolean selected;
        /** Grinds run rows ellipsize their long "name · day" label to the row width. */
        boolean fitName;
        Runnable open; List<Menu> menu;

        Row(String key, Icon icon, String name, String qty, String value, Tone tone, String tip, String exact,
                boolean selected, Runnable open, List<Menu> menu) {
            this.key = string(key); this.icon = icon; this.name = string(name); this.qty = string(qty);
            this.value = string(value); this.tone = or(tone, DIM); this.tip = string(tip); this.exact = string(exact);
            this.selected = selected; this.open = open; this.menu = or(menu, emptyList());
        }

    }

    /** A right-click menu entry. */
    @AllArgsConstructor
    @EqualsAndHashCode(exclude = "action")
    static class Menu {
        String label; Runnable action;
    }

    JPanel header = new JPanel(new BorderLayout(GAP, 0));
    JLabel arrow = dim("▾"), title = dim(""),
        total = label("", numbers(10.5f), LABEL);
    JButton previous = glyphButton("‹"), next = glyphButton("›"); JLabel counter = label("", numbers(10f), LABEL);

    /** One row, centred on the title's line so "‹ 1/2 ›" sits level with it. */
    JPanel right = transparent(new GridBagLayout()),

        body = stack(CARD, 0);

    /** A small control beside the title, such as the Losses view picker (owner 1.1). */
    JComponent picker;

    JPanel left = transparent(new BorderLayout(4, 0)); JComponent action;
    List<Row> rows = emptyList(), drawn = null; String emptyText = "No entries";
    int size = 15, minRows, page; boolean foldable;
    @Getter boolean folded;

    /** Rows per page follow the room left in the sidebar (3 to 15) instead of a fixed count. */
    boolean plain;

    Table(String title) {
        super(new BorderLayout()); setBackground(CARD); this.title.setText(title); header.setBackground(CARD);
        header.setBorder(headerBorder(2));
        fit(header, HEADER); left.add(arrow, WEST); left.add(this.title, CENTER); header.add(left, CENTER);
        header.add(right, EAST); arrow.setVisible(false); arrow.setCursor(getPredefinedCursor(HAND_CURSOR));
        focus(arrow, "Fold table");
        named(previous, "Previous page"); named(next, "Next page");
        arrow.addMouseListener(new MouseAdapter() {
                    public void mouseClicked(MouseEvent e) {
                        setFolded(!folded);
                    }
                });
        previous.addActionListener(e -> showPage(page - 1));
        next.addActionListener(e -> showPage(page + 1)); add(header, NORTH); add(body, CENTER);
    }

    Table setPicker(JComponent component) {
        if (picker != null) left.remove(picker); picker = component;
        if (component != null) left.add(component, EAST); left.revalidate();
        return this;
    }

    Table setTitle(String text) {
        title.setText(text); return this;
    }

    Table setTotal(String text, Tone tone) {
        total.setText(string(text)); total.setForeground(tone == null ? LABEL : tone.color); refreshHeader();
        return this;
    }

    Table setFoldable(boolean value) {
        foldable = value; arrow.setVisible(value); refreshHeader();
        return this;
    }

    Table setFolded(boolean value) {
        folded = foldable && value; arrow.setText(folded ? "▸" : "▾"); body.setVisible(!folded); refreshHeader();
        revalidate(); return this;
    }

    /** Recent is a collapsible plain list: no pager, at most thirty already-filtered rows. */
    Table plain() {
        plain = true; size = 30; header.setBorder(createEmptyBorder(0, 0, 0, 2));
        ((BorderLayout) header.getLayout()).setHgap(2); ((BorderLayout) left.getLayout()).setHgap(1);
        return setFoldable(true);
    }

    /** Category and Ledger pages keep a bounded page size, never below one or above fifteen. */
    Table setPageSize(int value) {
        size = max(1, min(15, value)); drawn = null; showPage(page);
        return this;
    }

    /** One height for every row of a table: icon rows when any row carries an icon. */
    int rowHeight() {
        for (Row row : rows)
            if (row.icon != null) return ICON_ROW;

        return ROW;
    }

    /** Keep the body at least this many rows tall so short lists do not shrink the page. */
    Table setMinRows(int value) {
        minRows = max(0, value); drawn = null; showPage(page);
        return this;
    }

    Table setEmpty(String text) {
        if (text.equals(emptyText)) return this; emptyText = text; drawn = null;
        return this;
    }

    /** A small control on the right of the header, such as "Decide…". It replaces the pager. */
    Table setAction(JComponent component) {
        action = component; refreshHeader(); return this;
    }

    Table setRows(List<Row> value) {
        rows = value == null ? emptyList() : copied(value); showPage(page);
        return this;
    }

    /** A counted page table title; empty lists keep the original bare title. */
    Table rowTitle(String title, List<Row> list) {
        return setTitle(list.isEmpty() ? title : title + DOT + list.size()).setRows(list);
    }

    void resetPage() {
        showPage(0);
    }

    int pages() {
        return pageCount(rows.size(), size);
    }

    void showPage(int requested) {
        page = clampPage(requested, pages()); int from = page * size;
        var visible = rows.subList(min(from, rows.size()), min(from + size, rows.size()));
        if (!visible.equals(drawn)) {
            drawn = copied(visible); body.removeAll();
            if (visible.isEmpty()) {
                var emptyRow = dim(emptyText); pad(emptyRow, 3, 6, 3, 6); body.add(emptyRow);
            }
            int rowHeight = rowHeight();
            // The quantity column hugs each row's own text, so one wide "×2 doses" row no longer
            // steals width from every name; right edges stay aligned against the value column.
            for (Row row : visible) body.add(rowComponent(row, rowHeight));
            int height = visible.isEmpty() ? max(1, minRows) * ROW : max(minRows, visible.size()) * rowHeight;
            fit(body, height);
        }
        refreshHeader(); relayout(this);
    }

    void refreshHeader() {
        named(arrow, (folded ? "Expand " : "Collapse ") + title.getText());
        var parts = new ArrayList<Component>(); if (!total.getText().isEmpty()) parts.add(total);
        if (action != null) parts.add(action);
        else if (!plain && !folded && !rows.isEmpty()) {
            applyPager(counter, previous, next, page, pages(), page + 1 + "/" + pages()); addAll(parts, previous, counter, next);
        }
        if (!parts.equals(asList(right.getComponents()))) {
            right.removeAll();
            for (Component part : parts) {
                var gap = new GridBagConstraints(); if (part == action) gap.insets = new Insets(0, 4, 0, 0);
                right.add(part, gap);
            }
            right.revalidate();
        }
    }

    static JComponent rowComponent(Row row, int height) {
        var line = new JPanel(new BorderLayout(4, 0)); line.setBackground(row.selected ? SELECTED : CARD);
        pad(line, 0, height == ICON_ROW ? 2 : 6, 0, 4); line.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        fit(line, height);
        if (height == ICON_ROW) {
            // Every row of an icon table keeps the icon slot, so names line up with or without one.
            var icon = row.icon == null ? new JLabel() : new JLabel(row.icon); icon.setHorizontalAlignment(SwingConstants.CENTER);
            icon.setPreferredSize(new Dimension(ICON_WIDTH, ICON_ROW)); line.add(icon, WEST);
        }
        var name = label(row.name, bodyFont.deriveFont(11.5f), TEXT);
        if (row.fitName) onResize(name, () -> name.setText(shrink(name, row.name,
                        bodyFont.deriveFont(11.5f), name.getWidth())));
        line.add(name, CENTER);
        var numbers = transparent(new BorderLayout(row.qty.isEmpty() ? 0 : 4, 0));
        if (!row.qty.isEmpty()) {
            int qty = min(70, line.getFontMetrics(numbers(10.5f)).stringWidth(row.qty) + 2);
            numbers.add(column(row.qty, numbers(10.5f), LABEL, qty, height), WEST);
        }
        var value = column(row.value, numbers(10.5f), row.tone.color, VALUE_WIDTH, height);
        value.setPreferredSize(new Dimension(max(VALUE_WIDTH,
                        value.getFontMetrics(value.getFont()).stringWidth(row.value) + 2), height));
        if (!row.exact.isEmpty()) value.setToolTipText(row.exact); numbers.add(value, EAST); line.add(numbers, EAST);
        if (!row.tip.isEmpty()) line.setToolTipText(row.tip);
        if (row.open != null) {
            clickable(line, "Open " + row.name, row.open);
            line.addMouseListener(new MouseAdapter() {
                        public void mouseEntered(MouseEvent e) {
                            line.setBackground(SELECTED);
                        }

                        public void mouseExited(MouseEvent e) {
                            line.setBackground(row.selected ? SELECTED : CARD);
                        }
                    });
        }
        if (!row.menu.isEmpty()) line.setComponentPopupMenu(menuOf(row.menu));
        line.setName(row.key);
        return line;
    }

    static JButton glyphButton(String glyph) {
        var button = new JButton(glyph); button.setFont(smallFont); button.setForeground(TEXT); pad(button, 0, 3, 0, 3);
        button.setContentAreaFilled(false);
        return button;
    }
}

/**
 * The sidebar frame (SIDEBAR_SPEC.md §1) on stock RuneLite parts: the Material tab strip, the shown
 * page's toolbar, the page body in a plain scroll pane (the RuneLite look styles it), then one
 * notification line at the bottom. Remembers each page's scroll.
 */
class Shell extends JPanel {
    /** A page contributes an optional toolbar and a scrolling body. */
    static abstract class Page {
        JPanel body = stack(PANEL, GAP); public abstract String id();
        Function<Integer, BufferedImage> sprites; Map<Integer, ImageIcon> icons = new HashMap<>();

        /** The item's sprite as an icon, cached per item until the sprite image changes. */
        ImageIcon icon(int id) {
            var image = sprites.apply(id); if (image == null) return null; var icon = icons.get(id);
            if (icon == null || icon.getImage() != image) {
                icon = new ImageIcon(image); icons.put(id, icon);
            }
            return icon;
        }

        /** The row under the tabs; null when the page has none. */
        public JComponent pageBar() { return null; }

        public JComponent body() { return body; }

        /** Account loading hides each page until its next snapshot is ready. */
        public void visible(boolean shown) {
            body().setVisible(shown); body().revalidate(); if (pageBar() != null) pageBar().setVisible(shown);
        }

        public void onShown() {}
    }

    /** One button on a sheet. */
    @AllArgsConstructor
    static class Choice {
        String label; boolean primary;
        Runnable action;
    }

    static final String LIVE = "live", LEDGER = "ledger", GRINDS = "grinds", RAIDS = "raids";
    static final List<String[]> TABS = rows("sidebar_tabs");
    static final Border SELECTED = createCompoundBorder(
                    createMatteBorder(0, 0, 1, 0, ACCENT), createEmptyBorder(5, 1, 4, 1)),
        UNSELECTED = createEmptyBorder(5, 1, 5, 1);
    MaterialTabGroup tabs = new MaterialTabGroup(); Map<String, MaterialTab> buttons = new LinkedHashMap<>();
    JPanel bar = transparent(new BorderLayout()), sheet = stack(CARD, GAP);

    /**
     * Holds the sheet with its margin; hidden with it, so no gap sits under the toolbar (owner
     * 1.1).
     */
    JPanel sheetHolder = transparent(new BorderLayout());

    CardLayout cards = new CardLayout();
    JPanel bodies = transparent(cards); Map<String, Page> pages = new LinkedHashMap<>();
    Map<String, JScrollPane> scrolls = new LinkedHashMap<>(); Map<String, Integer> scrollMemory = new LinkedHashMap<>();
    JPanel notice = new JPanel(new BorderLayout(GAP, 0)); JLabel message = label("", smallFont, TEXT);
    JPanel noticeAction = transparent(new BorderLayout());
    Timer timer = new Timer(4000, e -> dismiss());

    /** A data-status failure stays until clearSticky; it ignores the timer and text clicks. */
    boolean sticky, pinned;

    String current = LIVE;

    /**
     * True while show() moves the tab strip, whose select callback would call show() again.
     */
    boolean selecting;

    Shell() {
        super(new BorderLayout()); setBackground(PANEL);
        for (var tab : TABS) {
            var material = new MaterialTab(tab[1], tabs, null) {
                        public void setBorder(Border border) {
                            // Stock tabs pad 10 px a side; four need narrower sides at sidebar
                            // width.
                            super.setBorder(border instanceof CompoundBorder ? SELECTED : UNSELECTED);
                        }
                    };
            focus(material, tab[1]);
            material.setOnSelectEvent(() -> {
                        if (!selecting) show(tab[0]); return true;
                    });
            material.setHorizontalAlignment(SwingConstants.CENTER); material.setFont(bodyFont);
            buttons.put(tab[0], material); tabs.addTab(material);
        }
        // Four equal cells: the stock centred flow wraps the fourth tab at sidebar width.
        tabs.setLayout(new GridLayout(1, 0)); tabs.remove(buttons.get(RAIDS));
        // Owner 2026-10-01: the page toolbar attaches to the tab strip and shares one band shape;
        // owner 1.1: it sits close to the first table.
        pad(bar, 0, GAP, 2, GAP); var top = transparent(new BorderLayout());
        // The gear beside the tabs holds profile-wide data actions, reachable from any page.
        var strip = transparent(new BorderLayout()); strip.setBorder(createMatteBorder(0, 0, 1, 0, LINE));
        var gear = new JButton(new ImageIcon(ImageUtil.loadImageResource(net.runelite.client.plugins.config.ConfigPlugin.class, msg("configEdit"))));
        pad(gear, 0, 6, 0, 6); gear.setContentAreaFilled(false);
        gear.setToolTipText(msg("exportBackups"));
        named(gear, "GP Manager actions");
        gear.setName("GP Manager actions"); gear.addActionListener(e -> onGear.accept(gear));
        strip.add(tabs, CENTER); strip.add(gear, EAST); top.add(strip, NORTH); top.add(bar, CENTER);
        sheet.setVisible(false); sheetHolder.setVisible(false);
        pad(sheetHolder, GAP, GAP, 0, GAP); sheetHolder.add(sheet, CENTER); top.add(sheetHolder, SOUTH); add(top, NORTH);
        add(bodies, CENTER); notice.setBackground(CARD);
        notice.setVisible(false); message.setCursor(getPredefinedCursor(HAND_CURSOR));
        focus(message, "Dismiss message");
        sheet.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(getKeyStroke("ESCAPE"), "close");
        sheet.getActionMap().put("close", new AbstractAction() {
            public void actionPerformed(ActionEvent event) { close(); }
        });
        message.addMouseListener(new MouseAdapter() {
                    public void mouseClicked(MouseEvent e) {
                        noticeClicked();
                    }
                });
        notice.add(message, CENTER); notice.add(noticeAction, EAST); timer.setRepeats(false); add(notice, SOUTH);
    }

    /** Toggle a registered tab without retaining an empty layout cell. */
    void raidsAvailable(boolean available) {
        var tab = buttons.get(RAIDS); if (available == (tab.getParent() == tabs)) return; if (available) tabs.add(tab);
        else {
            if (RAIDS.equals(current)) show(LIVE); tabs.remove(tab);
        }
        relayout(tabs);
    }

    void addPage(Page page) {
        pages.put(page.id(), page); JPanel view = new Column(); view.setOpaque(false);
        pad(view, GAP, 0, 0, GAP); view.add(page.body(), NORTH);
        var scroll = new JScrollPane(view, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                        JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null); scroll.getViewport().setOpaque(false); scroll.setOpaque(false);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0)); scroll.getVerticalScrollBar().setUnitIncrement(24);
        // The client can resize the sidebar without laying this pane out again, leaving its bar
        // stuck until a click; Live and Grinds re-fit their tables on resize, so they never
        // showed it. Every page now lays out again after a resize (owner 1.5.0).
        onResize(scroll, () -> invokeLater(() -> {
                    view.revalidate(); relayout(scroll);
                }));
        scrolls.put(page.id(), scroll); bodies.add(scroll, page.id());
    }



    /** Opens the profile data menu (export, backups, reset) from the gear beside the tabs. */
    Consumer<JComponent> onGear = anchor -> {};

    /** Runs after a page is shown, so its owner can fill it at once instead of on the next tick. */
    Runnable onShow = () -> {};

    /** Runs whenever a visible sheet closes, whatever closed it. */
    Runnable sheetClosed = () -> {};

    void show(String id) {
        Page page = pages.get(id); if (page == null || RAIDS.equals(id) && buttons.get(RAIDS).getParent() != tabs) return;
        var leaving = scrolls.get(current);
        if (leaving != null) scrollMemory.put(current, leaving.getVerticalScrollBar().getValue());
        current = id; if (!pinned) close();
        var tab = buttons.get(id);
        if (tab != null && !tab.isSelected()) {
            selecting = true;
            try {
                tabs.select(tab);
            } finally {
                selecting = false;
            }
        }
        bar.removeAll(); JComponent pageBar = page.pageBar(); if (pageBar != null) bar.add(pageBar, CENTER);
        bar.setVisible(pageBar != null); bar.revalidate(); cards.show(bodies, id); page.onShown();
        onShow.run();
        Integer remembered = scrollMemory.get(id); var entering = scrolls.get(id);
        if (remembered != null && entering != null)
            invokeLater(() -> entering.getVerticalScrollBar().setValue(remembered));
        repaint();
    }


    /** A plain notification from any thread; it shows on the Swing thread. */
    void tell(String title, String detail, boolean warning) {
        if (isEventDispatchThread()) notify(title, detail, warning, null, null);
        else invokeLater(() -> notify(title, detail, warning, null, null));
    }

    /** "Export failed · reason" for a failed file action. */
    void failed(String title, Exception ex) {
        tell(title, or(ex.getMessage(), "see the log"), true);
    }

    /**
     * One notification at a time at the bottom of the sidebar: about 4 seconds, 8 when it offers an
     * action, and a click on the text dismisses it. A sticky data-status failure outranks routine
     * news and only clearSticky takes it down (owner 2026-10-01, F06).
     */
    void notify(String title, String detail, boolean warning, String action, Runnable onAction) {
        if (sticky) return; render(title, detail, warning, action, onAction, false);
    }

    /** Keeps a save failure visible until the backend recovers; no timer and no click dismiss. */
    void notifySticky(String title, String detail, String action, Runnable onAction) {
        String tip = title + (detail == null ? "" : DOT + detail);
        if (sticky && notice.isVisible() && tip.equals(message.getToolTipText())) return;
        sticky = true; render(title, detail, true, action, onAction, true);
    }

    /** A successful status transition takes the sticky failure down. */
    void clearSticky() {
        if (!sticky) return; sticky = false;
        if (notice.isVisible()) dismiss();
    }

    /** The text click dismisses routine news; a sticky failure stays. */
    void noticeClicked() {
        if (!sticky) dismiss();
    }

    void render(String title, String detail, boolean warning, String action, Runnable onAction, boolean sticky) {
        Color color = warning ? REVIEW.color : GAIN.color;
        notice.setBorder(createCompoundBorder(createMatteBorder(1, 3, 0, 0, color), createEmptyBorder(4, GAP, 4, GAP)));
        // HTML px renders ~1.3x, so 88 keeps the whole sentence beside "Copy path" at 213 (P7).
        message.setText(wrappedText(title + (empty(detail) ? "" : DOT + detail), action == null ? 190 : 88));
        message.setToolTipText(title + (detail == null ? "" : DOT + detail)); noticeAction.removeAll();
        if (action != null && onAction != null) {
            JButton button = button(action, true, () -> {
                                dismiss(); onAction.run();
                            });
            noticeAction.add(button, CENTER);
        }
        notice.setVisible(true);
        if (sticky) timer.stop();
        else {
            timer.setInitialDelay(action == null ? 4000 : 8000); timer.restart();
        }
        relayout(this);
    }

    /**
     * An in-sidebar form under the toolbar (SIDEBAR_SPEC.md §4), one at a time: a title, an
     * optional message and content, then the choices and Cancel. A choice closes the sheet first,
     * then runs; switching pages closes it. A pinned sheet offers no Cancel and stays through page
     * switches until a choice or ESC.
     */
    void sheet(String title, String message, JComponent content, boolean pin, Choice... choices) {
        pinned = pin;
        sheet.removeAll();
        sheet.setBorder(createCompoundBorder(createMatteBorder(1, 0, 0, 0, ACCENT),
                        createEmptyBorder(GAP, GAP, GAP, GAP)));
        sheet.add(label(title, boldFont, WHITE));
        if (!empty(message)) {
            var note = note(message, LABEL, 165); note.setBorder(null); sheet.add(note);
        }
        if (content != null) sheet.add(content);
        var buttons = transparent(choices.length > 1 ? new GridLayout(0, 1, 0, 4) : new FlowLayout(RIGHT, 4, 0));
        for (var choice : choices) buttons.add(button(choice.label, choice.primary, () -> {
                                close(); choice.action.run();
                            }));
        if (!pin) buttons.add(button(choices.length == 0 ? "Close" : "Cancel", this::close));
        sheet.add(buttons); sheet.setVisible(true); sheetHolder.setVisible(true); relayout(this);
    }

    /** A one-line text sheet; OK or Enter passes the trimmed text when it is not empty. */
    void prompt(String title, String label, String initial, Consumer<String> onOk) {
        var field = new JTextField(string(initial)); var content = stack(CARD, 2); content.add(dim(label));
        content.add(field);
        Runnable ok = () -> {
                    String value = field.getText().trim(); if (!value.isEmpty()) onOk.accept(value);
                };
        field.addActionListener(e -> {
                    close(); ok.run();
                });
        sheet(title, null, content, false, new Choice("OK", true, ok)); invokeLater(field::requestFocusInWindow);
    }

    /** Asks before an action; it runs only on the named button. */
    void confirm(String title, String message, String action, Runnable onConfirm) {
        sheet(title, message, null, false, new Choice(action, true, onConfirm));
    }

    void close() {
        if (sheet.isVisible()) {
            sheet.setVisible(false); sheetHolder.setVisible(false); sheet.removeAll();
            relayout(this); sheetClosed.run();
        }
    }

    void dismiss() {
        timer.stop(); notice.setVisible(false); revalidate();
    }

    /** Follows the viewport width, so nothing is ever clipped or scrolled sideways. */
    static class Column extends JPanel implements Scrollable {
        Column() {
            super(new BorderLayout());
        }

        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return 24;
        }

        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return max(24, visible.height - 24);
        }

        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}

/**
 * Number, time and label formatting shared by the sidebar (compact by default, exact on demand).
 */
@UtilityClass
class Fmt {
    final java.text.NumberFormat EXACT = java.text.NumberFormat.getIntegerInstance(UK); final String PRICE_PENDING = msg("pricePending");

    /** Curated short activity names (master plan, Activity presentation): exact names first. */
    final List<String[]> SHORT = rows("short_names");

    /**
     * Phrases shortened wherever they appear ("Theatre of Blood (Hard Mode)" becomes "ToB (HM)").
     */
    final List<String[]> PHRASES = rows("short_phrases");

    /**
     * The short activity name every surface shows: curated names (KBD, GE Clerk), raid names with
     * their mode (ToB (HM)), and any other trailing "(qualifier)" dropped.
     */
    String activity(String name) {
        String value = string(name).trim();
        for (var row : SHORT)
            if (row[0].equalsIgnoreCase(value)) return row[1];

        for (var row : PHRASES)
            value = value.replaceAll("(?i)" + java.util.regex.Pattern.quote(row[0]), row[1]);
        int open = value.lastIndexOf(" ("); boolean raid = Signals.rule("raid-name", value);
        return open > 0 && value.endsWith(")") && !raid ? value.substring(0, open) : value;
    }

    /**
     * Reads a GP amount with an optional k/m/b suffix; unreadable or negative amounts return 0.
     * Target inputs validate their whole-string syntax first; the display minimum is permissive.
     */
    long parseGp(String raw) {
        String text = lower(raw).replace(",", "").replace("_", ""); if (text.isEmpty()) return 0; long multiplier = 1;
        if (Signals.rule("gp-suffix", text)) {
            char suffix = text.charAt(text.length() - 1); multiplier = (long) pow(1000, "kmb".indexOf(suffix) + 1);
            text = text.substring(0, text.length() - 1).trim();
        }
        try {
            return positive(round(Double.parseDouble(text) * multiplier));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    /** {@code +1.2k}, {@code −36.0k}, {@code 0}. Uses a true minus sign. */
    String signed(long value) {
        return value == 0 ? "0" : (value > 0 ? "+" : "−") + compact(value);
    }

    /** An item row's worth: a dash when it is worth nothing (owner live 2026-10-16). */
    String worth(long value) {
        return value == 0 ? "—" : signed(value);
    }

    /**
     * Unsigned compact with fixed precision so columns line up: {@code 812} · {@code 1.2k} · {@code
     * 36.0k} · {@code 248k} · {@code 1.76M} · {@code 12.4M} · {@code 212M} · {@code 1.02B}.
     */
    String compact(long value) {
        long magnitude = Safe.abs(value);
        for (var row : cached("compact_values"))
            if (magnitude >= Long.parseLong(row[0])) {
                long cut = magnitude / Long.parseLong(row[1]);
                return row[2].equals("0") ? cut + row[3]
                                : format(ROOT, row[3], cut / Double.parseDouble(row[2]));
            }
        return Long.toString(magnitude);
    }

    /** Exact signed GP with its unit, the sidebar's standard money detail. */
    String gp(long value) {
        return exactSigned(value) + GP_UNIT;
    }

    /** Exact unsigned GP with its unit. */
    String exactGp(long value) {
        return exact(value) + GP_UNIT;
    }

    /** {@code +124,318} with grouping and a true minus sign. */
    String exactSigned(long value) {
        return (value > 0 ? "+" : "") + exact(value).replace('-', '−');
    }

    synchronized String exact(long value) {
        return EXACT.format(value);
    }

    /** Rates read like figures: {@code 248k}, or {@code −13.0k} when the hour is losing. */
    String rate(long perHour) {
        return (perHour < 0 ? "−" : "") + compact(perHour);
    }

    /** {@code h:mm:ss} for the session clock; {@code m:ss} under an hour. */
    String clock(long ms) {
        return clock(ms, false);
    }

    String clock(long ms, boolean compact) {
        long total = positive(ms) / 1000, h = total / 3600, m = total % 3600 / 60, s = total % 60;
        return h > 0 ? format(ROOT, compact ? "%dh%02dm" : "%d:%02d:%02d", h, m, s)
                        : format(ROOT, compact ? "%dm%02ds" : "%d:%02d", m, s);
    }

    /** Short duration for labels: {@code 8m 04s}, {@code 1h 12m}, {@code 2d 3h}. */
    String duration(long ms) {
        return duration(ms, true);
    }

    String dayLabel(LocalDate day, long now, ZoneId zone) {
        var effectiveZone = or(zone, ZoneId.systemDefault());
        var today = Instant.ofEpochMilli(now).atZone(effectiveZone).toLocalDate();
        long ago = java.time.temporal.ChronoUnit.DAYS.between(day, today); if (ago == 0) return "Today"; if (ago == 1) return "Yesterday";
        String pattern = day.getYear() == today.getYear() ? "EEE d MMM" : "d MMM yyyy";
        return day.format(java.time.format.DateTimeFormatter.ofPattern(pattern, ROOT));
    }

    /** Duration without seconds for tight cells: {@code 30m}, {@code 7h 40m}, {@code 2d 3h}. */
    String shortMs(long ms) {
        return duration(ms, false);
    }

    /** A counting timer value: {@code 12s} under a minute, then {@code 1m}, {@code 1h 02m}. */
    String durationCount(long ms) {
        return positive(ms) < 60000 ? positive(ms) / 1000 + "s" : shortMs(ms);
    }

    String duration(long ms, boolean seconds) {
        long total = positive(ms) / 1000, d = total / 86400, h = total % 86400 / 3600, m = total % 3600 / 60,
            s = total % 60;
        return d > 0 ? d + "d " + h + "h" : h > 0 ? h + "h " + format(ROOT, "%02d", m) + "m" : m + "m" + (seconds ? format(ROOT, " %02ds", s) : "");
    }

    /**
     * A target time in the form the Targets field reads back exactly: {@code 30m}, {@code 3h},
     * {@code 26h 30m}.
     */
    String targetTime(long ms) {
        long minutes = positive(ms) / 60000;
        return minutes < 60 ? minutes + "m" : minutes / 60 + "h" + (minutes % 60 > 0 ? " " + minutes % 60 + "m" : "");
    }

    /** A Net target the field reads back exactly: {@code 5m}, {@code 9.12m}, {@code 750k}. */
    String targetNet(long gp) {
        // "1b", not "1000m", so the 1b pick lights up (owner 1.5.2 milestone).
        if (gp >= 1_000_000_000 && gp % 10_000_000 == 0)
            return BigDecimal.valueOf(gp, 9).stripTrailingZeros().toPlainString() + "b";
        return gp >= 1_000_000 && gp % 10000 == 0 ? BigDecimal.valueOf(gp, 6).stripTrailingZeros().toPlainString() + "m" : gp < 1_000_000 && gp % 1000 == 0 ? gp / 1000 + "k" : exact(gp);
    }

    /** Malformed target input; never treated as a valid value or a deliberate clear. */
    static final long INVALID = -1;

    /**
     * Friendly Net-target parsing: 5m, 5M, 5000k, 5,000,000. Blank is 0 (no target); malformed is
     * {@link #INVALID}.
     */
    static long parseNet(String raw) {
        if (blank(raw)) return 0;
        // Strict whole-string form: digits with optional decimals and one k/m/b suffix. Anything
        // else is malformed and must never be treated as "clear".
        String text = lower(raw).replace(",", "").replace("_", "").replace(" ", "");
        if (!matches("target-net", text)) return INVALID; long value = parseGp(text);
        return value > 0 ? value : INVALID;
    }

    /**
     * Friendly Active-Time parsing: 90m, 3h, "3h 30m", plain minutes. Blank is 0 (no target);
     * malformed is {@link #INVALID}.
     */
    static long parseTime(String raw) {
        if (blank(raw)) return 0; String text = lower(raw).replace(",", "").replace("_", "").trim();
        try {
            if (matches("target-minutes", text)) {
                long minutes = round(Double.parseDouble(text)); return minutes > 0 ? multiplyExact(minutes, 60000) : INVALID;
            }
            // Strict whole-string form: optional "Nh" then optional "Mm" and nothing else.
            var matcher = matcher("target-time", text);
            if (!matcher.matches() || matcher.group(1) == null && matcher.group(2) == null)
                return INVALID;
            long total = 0;
            if (matcher.group(1) != null)
                total = addExact(total, round(Double.parseDouble(matcher.group(1)) * 3_600_000d));
            if (matcher.group(2) != null)
                total = addExact(total, round(Double.parseDouble(matcher.group(2)) * 60_000d));
            return total > 0 && total < Long.MAX_VALUE ? total : INVALID;
        } catch (ArithmeticException overflow) {
            return INVALID;
        }
    }

    /** Applies a Net input to an existing target: INVALID keeps the existing value untouched. */
    static Long applyNet(String raw, Long existing) {
        return applyTarget(parseNet(raw), existing);
    }

    /** Applies an Active-Time input to an existing target: INVALID keeps the existing value. */
    static Long applyTime(String raw, Long existing) {
        return applyTarget(parseTime(raw), existing);
    }

    static Long applyTarget(long parsed, Long existing) {
        return parsed == INVALID ? existing : parsed == 0 ? null : parsed;
    }

    /** True when both fields are safe to apply (valid or deliberately blank). */
    static boolean inputsValid(String netRaw, String timeRaw) {
        return parseNet(netRaw) != INVALID && parseTime(timeRaw) != INVALID;
    }

    /** Append an ordered resource summary, preserving empty-name delimiter behavior. */
    void appendItem(StringBuilder text, String name, long quantity) {
        if (text.length() > 0) text.append(DOT); text.append(name);
        if (quantity > 1) text.append(' ').append(times(quantity));
    }

    /** {@code ×27} quantity marker. */
    String times(long quantity) {
        return "×" + exact(abs(quantity));
    }

    /** {@code 62%} clamped. */
    String percent(double fraction) {
        return (int) round(max(0d, min(1d, fraction)) * 100d) + "%";
    }

    /** Relative age: {@code 3m ago}, {@code 2h ago}, {@code just now}. */
    String age(long ageMillis) {
        long s = positive(ageMillis) / 1000; if (s < 60) return "just now"; return s < 3600 ? s / 60 + "m ago" : s < 86400 ? s / 3600 + "h ago" : s / 86400 + "d ago";
    }
}

/**
 * Builds one {@link HudFrame} per game tick from the same Live snapshot the sidebar paints, plus
 * the tray and the moments. It reads, formats and publishes; it never books anything.
 */
@RequiredArgsConstructor
class Builder {

    /** Item sprites by id and stack size, so coins show their pile rather than one coin. */
    interface Icons {
        BufferedImage of(int id, int quantity);
    }

    /** Counts at which stack sprites (coins) change; bucketing keeps the sprite cache small. */
    static final int[] STACKS = intColumn("sprite_stacks", 0);

    final Settings config; final Icons icons;
    final Tray tray = new Tray(); String sessionOwner = "";
    Color color = DIM.color; long openedAt;

    /** The tray was showing visible loot on the previous update. */
    boolean trayOpen;

    volatile String interaction = ""; volatile Frame current = Frame.HIDDEN;


    /**
     * A factory reset replaced the bound profile: every presentation trace of the old run is
     * dropped, so HUD+ comes back exactly as on a new install. EDT only.
     */
    void resetPresentation() {
        tray.clear(); trayOpen = false; sessionOwner = ""; color = DIM.color; openedAt = 0;
        current = Frame.HIDDEN;
    }

    long stayMillis() {
        return config.hudTraySeconds() * 1000;
    }

    /** The NPC the player is fighting; empty when released or not a fight. */
    void interaction(String name, boolean combat) {
        interaction = name == null || !combat ? "" : name.trim();
    }

    /** The fight target; the shared activity label reads only whether there is one. */

    /**
     * @param visible the display loot filter; hidden rows stay unnamed, and only their count shows
     */
    Frame update(Live snapshot, Predicate<Flow> visible, long now) {
        String owner = snapshot.session;
        if (!owner.equals(sessionOwner)) {
            // Free play to a Grind (or back) starts a clean tray; the first sighting keeps what is
            // there.
            if (!sessionOwner.isEmpty()) tray.clear(); sessionOwner = owner;
            openedAt = 0;
        }
        boolean plan = snapshot.present && !snapshot.general;
        // Nothing booked yet reads as a dash, never a zero (the sidebar's first-run rule).
        boolean booked = snapshot.present && snapshot.booked();
        // "Hide when not tracking": nothing to track, logged out or paused hides HUD+; Free play
        // shows
        // once something is booked (observed, unbooked tray activity does not count).
        boolean live = snapshot.present && !snapshot.offline && !snapshot.paused && !snapshot.idle,
            shown = config.showHud() && (!config.hudHideWhenIdle() || live && (plan || booked || tray.hasBooked()));
        if (!shown) {
            tray.expireIfAny(); trayOpen = false; current = Frame.HIDDEN; return current;
        }
        boolean tracking = snapshot.present && !snapshot.offline;
        Gem gem = !tracking ? Gem.OFF : snapshot.paused && !snapshot.idle ? Gem.PAUSED : snapshot.idle ? Gem.AWAY
                                        : snapshot.possible ? Gem.PVP : Gem.LIVE;
        String target = ""; double progress = -1d;
        boolean targetWarning = false, targetDone = false;
        if (snapshot.goal != null) {
            var goal = snapshot.goal;
            // Owner live 2026-10-13: the target rides the progress bar's end, not the money row,
            // so "/ 200k" never stretches HUD+ wide. A time target shows its live countdown
            // there and warns in its final seconds. A Net aim's label counts down what is left
            // while the bar fills (owner live 2026-10-14); its own timer's countdown replaces the
            // label only in the final seconds it warns for, and a paused timer never warns.
            long left = positive(goal.target - goal.current), remaining = goal.time ? left : goal.remaining;
            int warnSeconds = config.hudTargetWarningSeconds();
            targetWarning = warnSeconds > 0 && !goal.timerPaused && remaining > 0 && remaining <= warnSeconds * 1000;
            target = goal.time || targetWarning ? durationCount(remaining) : compact(left);
            progress = !goal.time && goal.current <= 0 ? 0d : max(0d, min(1d, goal.fraction)); targetDone = goal.reached;
        }
        String rate = !snapshot.present ? "—" : LivePage.rateText(snapshot.ready, snapshot.rate);
        boolean always = config.hudTray() == Settings.Tray.ALWAYS_OPEN;
        // Owner 2026-10-03: hidden loot never opens or holds the tray open; an open tray's footer
        // counts it.
        var listed = new ArrayList<Tray.Entry>(); long shownAt = 0;
        int hidden = 0;
        for (var entry : tray.entries())
            if (visible.test(new Flow(entry.item, entry.name, entry.quantity, entry.unitPrice, entry.value))) {
                listed.add(entry); shownAt = max(shownAt, entry.seen);
            } else if (entry.state != TRADED) hidden++;

        boolean open = !listed.isEmpty() && (always || now - shownAt < stayMillis() + 300); // The tray slides open and shut over this long; the chip fades out over it.
        if (!open && trayOpen) tray.expireIfAny();
        trayOpen = open;
        openedAt = !open ? 0 : openedAt == 0 ? now : openedAt; var rows = new ArrayList<Frame.Row>();
        // The chip totals the newest booking tick; tray rows retain their running quantities.
        long lastDelta = tray.lastDeltaAt(), chipUntil = lastDelta == 0 ? 0 : lastDelta + 4000L,
            trip = now < chipUntil ? tray.lastDelta() : 0;
        listed.sort(comparingLong((Tray.Entry entry) -> entry.seen).reversed().thenComparing(entry -> !entry.gold)
                .thenComparing(comparingLong((Tray.Entry entry) -> Safe.abs(entry.value)).reversed()));
        // A big drop keeps its row however much cheaper loot follows it; "+N more" takes the rest.
        int plain = 4; for (var entry : listed) if (entry.gold) plain--; // Owner 1.8.0: the tray's fixed row cap; gold rows always keep theirs.
        for (var entry : listed)
            if (open && rows.size() < 4 && (entry.gold || plain-- > 0)) rows.add(row(entry));

        int more = open ? listed.size() - rows.size() : 0; String footer = more > 0 ? "+" + more + " more" : "";
        if (open && hidden > 0)
            footer = (footer.isEmpty() ? "" : footer + DOT) + "+" + hidden + " hidden";
        String context = contextLine(snapshot);
        if (snapshot.reviews == 0 && snapshot.targetUntil > 0 && snapshot.milestone != null) {
            long left = snapshot.targetUntil - now; if (left <= 0) context = "";
            else if (!config.reducedMotion() && left < 1000)
                color = new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (255 * left / 1000));
        }
        current = new Frame(true, gem, title(snapshot),
                        snapshot.present ? timer(snapshot.elapsed) : "", booked ? signed(snapshot.net) : "—",
                        booked ? tone(snapshot.net) : DIM.color, target, progress, targetWarning, targetDone,
                        trip != 0 ? signed(trip) : "", tone(trip), chipUntil, rate, context, color,
                        trayLabel(snapshot), rows, footer, tray.tripId(), always ? 0 : shownAt + stayMillis(),
                        openedAt, now);
        return current;
    }

    /**
     * The current target's run kill count; blank before its first loot event or with no target (the
     * run's name lives on the sidebar only, owner live 2026-10-14).
     */
    String title(Live snapshot) {
        int killed = tray.killsOf(interaction);
        return killed > 0 && snapshot.present && !interaction.isEmpty() ? "KC: " + killed : "";
    }

    /**
     * Needs review, else the current milestone state. Pace, PvP streak, skull and risk live in the
     * sidebar (owner 2026-09-28, 1.1); the PvP gem marks danger. Sets {@link #lineColor}.
     */
    String contextLine(Live snapshot) {
        color = DIM.color;
        if (snapshot.reviews > 0) {
            color = REVIEW.color;
            return "(!) " + snapshot.reviews
                    + (snapshot.reviews == 1 ? " item needs review" : " items need review");
        }
        if (snapshot.milestoneReached() || snapshot.milestone != null && snapshot.targetUntil > 0) {
            color = GAIN.color; return msg("milestoneReached") + compact(snapshot.milestone);
        }
        return snapshot.warming ? "Calibrating…" : "";
    }

    static boolean counted(Tray.Entry entry) {
        return entry.state != PENDING && entry.state != TRADED;
    }


    Frame.Row row(Tray.Entry entry) {
        // "(u)" is the game's own short form for uncharged, as in "Craw's bow (u)" (owner 1.2).
        var icon = icon(entry);
        String name = entry.name.replace(" (uncharged)", " (u)")
                + (entry.item == 995 ? "" : " " + times(entry.quantity)),
            value = value(entry), narrow = null;
        // Owner 1.8.0: the icon row's compact presentation is fixed (an itemless row keeps its
        // name); small figures read exact, with the compact form as the narrow-width fallback.
        if (icon != null) {
            if (config.hudCompactItems()) name = "";
            // Owner 2026-11-27: a row whose name already ends in "×N" never repeats the count
            // beside its value; a nameless or coin row keeps the only count it shows there.
            boolean inName = !name.isEmpty() && name.endsWith(" " + times(entry.quantity));
            String quantity = inName ? "" : "×" + compact(entry.quantity),
                    suffix = quantity.isEmpty() ? "" : value.isEmpty() ? quantity : " " + quantity;
            boolean priced = !value.isEmpty() && !value.equals("Pending");
            value = (priced ? rate(entry.value) : value) + suffix;
            if (priced && Safe.abs(entry.value) < 10_000_000) {
                narrow = value; value = (entry.value < 0 ? exactSigned(entry.value) : exact(entry.value)) + suffix;
            }
        }
        var row = new Frame.Row(icon, name, value, entry.gold ? new Color(0xffc828) : entry.state == LOST ? LOSS.color : entry.state == TRADED ? MARKET.color : counted(entry) ? GAIN.color : DIM.color,
                entry.gold, entry.born);
        row.narrow = narrow; return row;
    }

    static String value(Tray.Entry entry) {
        // A clue drop is worth nothing until its casket opens: no value, never "?" (owner
        // 2026-10-09).
        return entry.value == 0 && entry.unitPrice == 0
                ? entry.worthless || matches("clue", entry.name) ? "" : "Pending"
                : counted(entry) || entry.state == TRADED ? signed(entry.value) : compact(entry.value);
    }


    /**
     * The tray heading; the run adds its whole-Net per kill (owner 1.8.0: one numerator with the
     * Net line, never a streak-scoped base).
     */
    String trayLabel(Live snapshot) {
        long kills = tray.kills();
        return kills >= 2 && snapshot.present ? tray.label() + DOT
                        + signed(sum(snapshot.net, snapshot.netBase) / kills) + "/kill" : tray.label();
    }

    BufferedImage icon(Tray.Entry entry) {
        return icons == null || entry.item <= 0 || !config.showItemIcons() ? null
                : icons.of(entry.item, stack(entry.quantity));
    }

    static int stack(long quantity) {
        for (int stack : STACKS)
            if (quantity >= stack) return stack;

        return 1;
    }

    String timer(long ms) {
        return clock(ms, config.hudTimer() != Style.Full);
    }

    static Color tone(long value) {
        return sign(value).color;
    }
}

/**
 * Everything HUD+ paints, built once per game tick by {@link Builder}. Strings are already
 * formatted and colours already chosen, so painting only reads fields.
 */
@AllArgsConstructor
class Frame {
    static final Frame HIDDEN = new Frame(false, Gem.OFF, "", "", "", WHITE, "", -1d, false, false, "",
                    WHITE, 0, "", "", WHITE, "", emptyList(), "", 0, 0, 0, 0);

    /** Tracking state dot: live, paused, away, not tracking, PvP. */
    enum Gem {
        LIVE, PAUSED, AWAY, OFF, PVP
    }

    /** One tray row: sprite, "Copper ore ×1", value and its colour; gold for a big drop. */
    @RequiredArgsConstructor
    static class Row {
        final BufferedImage icon; final String name, value;
        /** Short form when optional full figures exceed the HUD width. */
        String narrow; final Color color;
        final boolean gold;

        /** When the row first appeared, for its fade-in. */
        final long born;
    }

    final boolean visible; final Gem gem;
    final String title, timer, net; final Color netColor;

    /**
     * What the aim has counted, what is left of it, or a time target's countdown, drawn at the
     * progress bar's end; empty with no target.
     */
    final String target;

    /** Target bar fill 0..1, or -1 with no target. Never negative for a losing Net. */
    final double progress;

    /** True in a time target's final warning seconds (owner live 2026-10-13). */
    final boolean warning;

    /**
     * True once the aim (or the time window) is reached: the bar's fill turns green then, whichever
     * way the gauge counts (owner live 2026-10-14).
     */
    final boolean targetDone;

    /**
     * The newest booking's change beside Net ("+23") for a few seconds, whether or not the tray
     * shows.
     */
    final String trip;

    final Color tripColor;

    /** When the chip is gone; it fades out just before. */
    final long chipUntil;

    /** "1.93M/h", "Calculating…" or "—". */
    final String rate,

        context;
    final Color contextColor;

    final String trayLabel; final List<Row> rows;

    /** "+3 more" past the visible rows, else empty. */
    final String more;

    /** Changes when a new trip starts; the tray width only grows within one trip. */
    final int tripId;

    /** When the tray began to fold; it slides shut over the next moment. 0 when always open. */
    final long foldAt;

    /** When the tray opened; it slides open over the next moment. */
    final long openedAt;

    /** The builder's clock when this snapshot was made; HUD+ animates on it. */
    final long builtAt;
}

/**
 * HUD+ (Pulse role, Trip layout): gem, title and timer; Net first with the target folded in, the
 * newest change and GP/h; one contextual line; the item tray. Width, "…" cuts and sprite crops are
 * worked out once per snapshot; only the tray's slide changes the height between snapshots. It has
 * no mouse listener and no menu entries, so stray clicks do nothing.
 */
class Hud extends Overlay {
    static final int PAD = 5;

    /** HUD+ fits its content between these; the Max width setting lowers the top. */
    static final int MIN_WIDTH = 72,

        MAX_WIDTH = 320, ICON = 20;
    int rowHeight = ICON, indent = ICON + 4;
    static final Color TEAL = new Color(0x00c8b4), CORAL = new Color(0xff7f50), GOLD_ROW = new Color(0x32ffc828, true);

    Builder builder;
    Settings config; Size fontSize;
    Font body, bold, big; int opacity = -1;
    Color background; int widthTrip = Integer.MIN_VALUE, grownWidth;

    /** The snapshot the layout below was measured for, and that layout. */
    Frame measured;

    int measuredKey; Dimension size;
    int restHeight, trayHeight; boolean compact;

    /**
     * No title: the timer and rate share the gem row, so no row is left half empty (owner
     * 2026-09-28).
     */
    boolean rising;

    int[] moneyX = new int[4], moneyY = new int[4]; int moneyHeight;

    /** Wall clock minus the snapshot's clock, fixed when a snapshot is first painted. */
    Frame clocked;

    long clockOffset; String title = "", context = "";
    String[] names = {}; BufferedImage[] sprites = {};

    Hud(Builder builder, Settings config) {
        this.builder = builder; this.config = config; setPosition(OverlayPosition.TOP_LEFT);
    }

    public Dimension render(Graphics2D g) {
        var frame = builder.current; if (!frame.visible) return null; fonts();
        var fb = g.getFontMetrics(body); var fh = g.getFontMetrics(bold);
        var fg = g.getFontMetrics(big); int key = fontSize.ordinal() * 1000 + config.hudMaxWidth();
        if (frame != measured || key != measuredKey) {
            measure(frame, fb, fh, fg); measured = frame; measuredKey = key;
        }
        long wall = now();
        if (frame != clocked) {
            clocked = frame; clockOffset = wall - frame.builtAt;
        }
        long now = wall - clockOffset; float open = trayOpen(frame, now, !config.reducedMotion());
        int height = restHeight + round(trayHeight * open); if (size.height != height) size = new Dimension(size.width, height);
        // Bitmap faces and item sprites stay sharp without smoothing; restored afterwards.
        Object textHint = g.getRenderingHint(KEY_TEXT_ANTIALIASING), imageHint = g.getRenderingHint(KEY_INTERPOLATION);
        var plain = g.getComposite(); Shape clip = g.getClip();
        g.setRenderingHint(KEY_TEXT_ANTIALIASING, VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(KEY_INTERPOLATION, VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        try {
            paint(g, frame, fb, fh, fg, plain, now, open);
        } finally {
            g.setComposite(plain); g.setClip(clip);
            if (textHint != null) g.setRenderingHint(KEY_TEXT_ANTIALIASING, textHint);
            if (imageHint != null) g.setRenderingHint(KEY_INTERPOLATION, imageHint);
        }
        return size;
    }

    /**
     * How far the tray is open, 0..1: it eases open when it appears and shut once it folds. Its
     * slide never waits on the chip beside Net.
     */
    static float trayOpen(Frame frame, long now, boolean motion) {
        if (frame.rows.isEmpty() && frame.more.isEmpty()) return 0f; if (!motion) return 1f;
        float opening = ease((now - frame.openedAt) / (float) 300);
        return frame.foldAt == 0 ? opening : min(opening, ease((frame.foldAt + 300 - now)
                                        / (float) 300));
    }

    static float ease(float t) {
        float x = max(0f, min(1f, t)); return x * x * (3f - 2f * x);
    }

    void paint(Graphics2D g, Frame frame, FontMetrics fb, FontMetrics fh, FontMetrics fg, Composite plain, long now,
            float open) {
        var ascent = fb.getAscent(); int width = size.width, right = width - PAD;
        boolean motion = !config.reducedMotion(); g.setColor(background); g.fillRect(0, 0, width, size.height);
        int y = PAD; g.setColor(gemColor(frame.gem, motion, now)); g.fillOval(PAD, y + fh.getHeight() / 2 - 3, 7, 7);
        Color rateColor = frame.rate.endsWith("/h") ? WHITE : LABEL;
        // The timer keeps the left; the kill count owns the right, with the rate under it on the
        // money row (owner live 2026-10-14) — the timer never jumps sides.
        String head = rising ? frame.rate : title; text(g, body, frame.timer, PAD + 11, y + fh.getAscent(), LABEL);
        text(g, body, head, right - width(fb, head), y + fh.getAscent(), rising ? rateColor : WHITE); if (compact) return;
        y += fh.getHeight() + 1;
        // The chip keeps its own few seconds and fades on its own, whatever the tray is doing.
        float chip = !motion ? 1f : ease((frame.chipUntil - now) / (float) 300);
        int baseline = y + fg.getAscent(); text(g, big, frame.net, PAD, baseline, frame.netColor); fade(g, plain, chip);
        text(g, body, frame.trip, PAD + moneyX[2], baseline + moneyY[2], frame.tripColor); g.setComposite(plain);
        if (!rising) text(g, body, frame.rate, right - width(fb, frame.rate), baseline + moneyY[3], rateColor);
        y += moneyHeight;
        if (frame.progress >= 0d) {
            // The target label rides the bar's end; the bar shortens to make room (owner live
            // 2026-10-13: "/ 200k" on the money row stretched HUD+ wide).
            int room = frame.target.isEmpty() ? 0 : 6 + width(fb, frame.target),
                barY = y + (room == 0 ? 0 : (fb.getHeight() - 3) / 2);
            g.setColor(LINE); g.fillRect(PAD, barY, width - PAD * 2 - room, 3);
            g.setColor(frame.targetDone ? GAIN.color : frame.warning ? LOSS.color : ACCENT);
            g.fillRect(PAD, barY, (int) round((width - PAD * 2 - room) * frame.progress), 3);
            if (room > 0) {
                // The final-seconds warning blinks unless reduced motion, then stays solid
                // (owner live 2026-10-13).
                Color targetColor = frame.warning && (config.reducedMotion()
                        || now / 500 % 2 == 1) ? LOSS.color : LABEL; // one blink per 500 ms
                text(g, body, frame.target, right - width(fb, frame.target), y + ascent, targetColor);
            }
            y += room == 0 ? 5 : fb.getHeight();
        }
        if (!context.isEmpty()) {
            text(g, body, context, PAD, y + ascent, frame.contextColor); y += fb.getHeight();
        }
        if (trayHeight == 0) return;
        // The tray slides: clipped to the height it has opened to, and fading with it.
        g.clipRect(0, 0, width, size.height); fade(g, plain, open);
        // The heading sits tight on its rows: no leading, no gap (owner 1.1).
        text(g, body, frame.trayLabel, PAD, y + ascent, LABEL); y += ascent + fb.getDescent();
        for (int i = 0; i < names.length; i++) {
            var row = frame.rows.get(i);
            fade(g, plain, motion ? min(open, (now - row.born) / (float) 350) : open);
            if (row.gold) {
                g.setColor(GOLD_ROW); g.fillRect(0, y, width, rowHeight);
            }
            // Sprites are fitted once per snapshot: shrunk smoothly, never blown up, centred.
            if (sprites[i] != null) g.drawImage(sprites[i], PAD, y, null); int textY = y + (rowHeight + ascent) / 2 - 1;
            String value = row.narrow != null && right(fb, row) > width - PAD * 2 - indent ? row.narrow : row.value;
            int valueX = row.name.isEmpty() ? PAD + indent : right - width(fb, value);
            text(g, body, names[i], PAD + indent, textY, WHITE);
            text(g, body, value, valueX, textY, row.color);
            y += rowHeight;
        }
        fade(g, plain, open); text(g, body, frame.more, PAD, y + ascent, LABEL);
    }

    static void fade(Graphics2D g, Composite plain, float alpha) {
        g.setComposite(alpha >= 1f ? plain : AlphaComposite.SrcOver.derive(max(0f, alpha)));
    }

    /**
     * Width, height, fitted text and sprite crops for one snapshot. While the tray is open the
     * width only grows, so arriving rows never jolt it; once it folds HUD+ settles back.
     */
    void measure(Frame frame, FontMetrics fb, FontMetrics fh, FontMetrics fg) {
        int rows = frame.rows.size(); boolean tray = !frame.rows.isEmpty() || !frame.more.isEmpty();
        compact = frame.title.isEmpty() && "—".equals(frame.net) && frame.target.isEmpty() && frame.trip.isEmpty()
                        && frame.context.isEmpty() && !tray;
        rising = frame.title.isEmpty();
        // Ticking figures are measured with their widest digits, so the width never wobbles per
        // second.
        int header = 11 + 8 + steady(fb, frame.timer) + (rising ? steady(fb, frame.rate) : 0),
            content = compact ? header : max(width(fb, frame.context), steady(fg, frame.net)
                                        + (frame.trip.isEmpty() ? 0 : 6 + steady(fb, frame.trip))
                                        + (rising ? 0 : 8 + steady(fb, frame.rate)));
        // The bar row needs room for its end label even when the money row is tiny.
        content = max(content, frame.target.isEmpty() ? 0 : 6 + steady(fb, frame.target));
        // Owner 1.1: with item icons off a row is text-high and starts at the edge.
        boolean icons = config.showItemIcons(); rowHeight = icons ? ICON : fb.getAscent() + fb.getDescent() + 2;
        indent = icons ? ICON + 4 : 0;
        for (var row : frame.rows) content = max(content, indent + 8 + width(fb, row.name) + right(fb, row));
        content = max(content, width(fb, frame.more));
        int ceiling = max(MIN_WIDTH, min(MAX_WIDTH, config.hudMaxWidth())),
            width = max(MIN_WIDTH, min(ceiling, max(content, width(fb, frame.title) + header) + PAD * 2));
        if (!tray || frame.tripId != widthTrip) {
            widthTrip = frame.tripId; grownWidth = 0;
        }
        grownWidth = !tray ? 0 : min(ceiling, max(grownWidth, width)); width = max(width, grownWidth);
        int inner = width - PAD * 2;
        // A short status stays on one line only when both figures fit the selected ceiling.
        compact &= content <= inner; moneyHeight = moneyLayout(frame, fb, fg, inner);
        title = fit(fb, frame.title, inner - header);
        if (!title.equals(frame.title) && frame.title.startsWith("KC: "))
            // The count survives tight widths: the prefix goes before the ellipsis does
            // (owner live 2026-10-14).
            title = fit(fb, frame.title.substring(4), inner - header);
        context = fit(fb, frame.context, inner); names = new String[rows]; sprites = new BufferedImage[rows];
        for (int i = 0; i < rows; i++) {
            var row = frame.rows.get(i);
            // Owner 1.2: a long name shortens before its count, so the "×2" always shows.
            String count = row.name.substring(max(0, row.name.lastIndexOf(" ×"))); if (!count.startsWith(" ×")) count = "";
            names[i] = row.name.isEmpty() ? "" : fit(fb, row.name.substring(0, row.name.length() - count.length()),
                                    inner - indent - 8 - right(fb, row) - width(fb, count)) + count;
            sprites[i] = row.icon == null ? null : fitIcon(row.icon, ICON);
        }
        restHeight = PAD * 2 + fh.getHeight() + (compact ? 0 : 1 + moneyHeight + (frame.progress >= 0d
                                                ? frame.target.isEmpty() ? 5 : fb.getHeight() : 0)
                                        + (context.isEmpty() ? 0 : fb.getHeight()));
        trayHeight = !tray ? 0 : fb.getAscent() + fb.getDescent() + rows * rowHeight
                                + (frame.more.isEmpty() ? 0 : fb.getHeight());
        size = new Dimension(width, restHeight + trayHeight);
    }

    /** Net leads; a new change or rate that cannot share its line wraps below it. */
    int moneyLayout(Frame frame, FontMetrics fb, FontMetrics fg, int inner) {
        String[] values = {frame.net, "", frame.trip, rising ? "" : frame.rate}; int x = steady(fg, frame.net), y = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i].isEmpty()) {
                moneyX[i] = x; moneyY[i] = y; continue;
            }
            int gap = i == 1 ? 0 : i == 2 ? 6 : 8, width = steady(fb, values[i]);
            if (x + gap + width > inner) {
                x = 0; y += fg.getHeight();
                gap = 0;
            }
            moneyX[i] = x + gap; moneyY[i] = y; x += gap + width;
        }
        return y + fg.getHeight();
    }

    /** Width of text with every digit counted as the font's widest digit. */
    static int steady(FontMetrics metrics, String value) {
        char widest = '0';
        for (char digit = '1'; digit <= '9'; digit++)
            widest = metrics.charWidth(digit) > metrics.charWidth(widest) ? digit : widest;
        return width(metrics, value.replaceAll("[0-9]", valueOf(widest)));
    }

    /** A row's value, the part that never shortens. */
    static int right(FontMetrics fb, Frame.Row row) {
        return width(fb, row.value);
    }

    /** The text, or its longest start that fits {@code room} pixels followed by "…". */
    static String fit(FontMetrics metrics, String value, int room) {
        return width(metrics, value) <= room ? value : value.substring(0, fittingPrefix(value, room - metrics.stringWidth("…"),
                        part -> width(metrics, part))).trim() + "…";
    }

    void fonts() {
        var wanted = config.hudTextSize();
        if (wanted != fontSize) {
            fontSize = wanted;
            Font small = FontManager.getRunescapeSmallFont(), regular = FontManager.getRunescapeFont(),
                heavy = FontManager.getRunescapeBoldFont();
            // RuneLite's pixel fonts only render cleanly at their own size, so sizes pick fonts
            // rather than scale them: Small, Normal, and Large (the bold face throughout).
            body = wanted == Size.Small ? small : wanted == Size.Large ? heavy : regular;
            bold = wanted == Size.Small ? regular : heavy; big = wanted == Size.Small ? regular : body;
        }
        int alpha = config.hudOpacity();
        if (alpha != opacity) {
            opacity = alpha;
            background = new Color(PANEL.getRed(), PANEL.getGreen(), PANEL.getBlue(),
                            max(0, min(255, alpha * 255 / 100)));
        }
    }





    static Color gemColor(Gem gem, boolean motion, long now) {
        switch (gem) {
            case LIVE:
                return TEAL;
            case PAUSED:
                return CORAL;
            case AWAY:
                return motion ? new Color(255, 127, 80, 110 + (int) (100 * abs(sin(now / 400d)))) : CORAL.darker();
            case PVP:
                return LOSS.color;
            default:
                return OFF;
        }
    }

    /** Width of text as {@link #text} draws it. */
    static int width(FontMetrics metrics, String value) {
        return value == null ? 0 : metrics.stringWidth(value.replace('−', '-'));
    }

    /** Text with the one-pixel shadow every RuneLite overlay uses. */
    static void text(Graphics2D g, Font font, String value, int x, int y, Color color) {
        if (empty(value)) return;
        // RuneLite's font has no true minus sign (U+2212); a hyphen reads the same.
        String shown = value.replace('−', '-'); g.setFont(font); g.setColor(BLACK); g.drawString(shown, x + 1, y + 1);
        g.setColor(color); g.drawString(shown, x, y);
    }
}

/**
 * The HUD+ item tray: what the current run received, claimed, lost or traded. The tray covers one
 * run from start to finish; counting is per NPC, so switching targets keeps every row and each
 * NPC's own kill count. Fed on the client thread by kills, bookings and reward sightings, read on
 * the EDT by {@link Builder}. Presentation only; nothing here books or values money, it only
 * mirrors the bookings.
 */
class Tray {
    static final String LOOTED = "Looted"; long big = 10_000_000L;

    enum State {
        // A tray row always reads icon, name ×count and value; the state stays internal
        // (owner 2026-10-13: no "claimed"/"pending"/"recovered" words on loot rows).
        RECEIVED, PENDING, CLAIMED, LOST, RECOVERED, TRADED;
    }

    /** One tray entry; quantities of the same item and state add up. */
    @RequiredArgsConstructor
    static class Entry {
        final int item; final String name;
        final State state; final long unitPrice;
        long quantity, value; boolean gold;
        long born;

        /**
         * The last time this entry grew; the tray opens and folds by its visible entries' times.
         */
        long seen;

        /** Untradeable with no alch value: the tray shows no value, never "?". */
        boolean worthless;
    }

    Map<String, Entry> entries = new LinkedHashMap<>();

    /** One run's loot events: the plain total and each NPC's own count; nothing resets mid-run. */
    int kills; Map<String, Integer> killsByNpc = new LinkedHashMap<>();

    /** Changes with every new run (and on clear); HUD+ rebases its width on it. */
    int tripId;

    String label = LOOTED;

    /** What the newest booking added (counted rows only): the chip beside Net. */
    long delta,

        deltaAt,

        lastBatch = Long.MIN_VALUE;

    /** A booking settled; mirror its visible item flows onto the tray. */
    synchronized void booked(Transaction transaction, long now, long batch) {
        if (transaction == null) return;
        // Agility Pyramid pays 1,000 coins per lap; the next lap starts a clean tray.
        if (transaction.activityName().equals("Agility Pyramid")
                && any(transaction.flows(), flow -> flow.item == 995 && flow.quantity > 0))
            clear();
        if (!transaction.counts() || transaction.isTransfer() || transaction.type() == UNCERTAIN
                // Owner 2026-09-28: eating and drinking stay off HUD+ (a sip's "(3)" is no drop).
                || transaction.action() == Verb.EAT || transaction.action() == Verb.DRINK
                || Verbs.doseStep(transaction.flows()))
            return;
        boolean market = transaction.context() == Context.MARKET || transaction.type() == TRADE,
            claimed = transaction.action() == Verb.DEFERRED_CLAIM || !transaction.claimId().isEmpty();
        boolean reclaim = (transaction.activityName() + " " + transaction.note()).toLowerCase(ROOT)
                        .contains("reclaim");
        // Only deaths, drops and destroys ride the tray as lost; other item use is routine.
        String drop = Phrases.has(transaction.note(), "Dropped", "Destroyed") ? transaction.note() : "";
        boolean lost = transaction.original() == PK_DEATH_LOSS || transaction.context() == Context.PK_DEATH
                        || !drop.isEmpty();
        // Owner 2026-10-09: opening caskets or impling jars is one row per container with its
        // total, so
        // a stack opened never floods the tray; a big drop still gets its own gold row.
        Flow container = opened(transaction.flows());
        if (container != null && !market && !lost) {
            label = "Opened"; beginBatch(batch, now); long net = 0, count = 0;
            for (Flow flow : transaction.flows()) {
                net = sum(net, flow.value); if (flow.quantity < 0 && flow.item == container.item) count -= flow.quantity;
                if (flow.gain() && flow.value >= big)
                    add(flow.item, flow.name, RECEIVED, flow.unitPrice, flow.quantity, flow.value,
                                            deltaAt, 0).gold = true;
            }
            add(container.item, container.name, RECEIVED, 0, count, net, deltaAt, 0); delta = sum(delta, net);
            return;
        }
        boolean any = false; long delta = 0;
        // Owner 2026-10-09: a trade rides the tray as its item, bought or sold, with the coins it
        // took
        // or brought when it is the one item; its coins never get a row of their own.
        long coins = 0; int items = 0;
        for (Flow flow : transaction.flows())
            if (flow.item == 995) coins += flow.value; else items++;

        for (Flow flow : transaction.flows()) {
            if (flow.quantity == 0 || market && flow.item == 995) continue; boolean gain = flow.quantity > 0;
            // Routine rune/ammo/charge use never rides the tray, but a pickup is a drop
            // like any other (owner 2026-09-29).
            if (!gain && !market && (routine(flow.name) || !lost)) continue;
            if (!any) {
                // A drop or a GE or player trade joins the run; on an empty tray it reads
                // "Dropped", "Traded" (owners 2026-09-28, 2026-10-09) or "Exchanged" for a shop.
                String kind = claimed ? "Claimed" : market || !drop.isEmpty() ? null
                                        : lost ? "Lost" : verb(transaction, flow.name, now);
                if (kind != null) label = kind;
                if ((market || !drop.isEmpty()) && entries.isEmpty())
                    label = market ? Meaning.shopExchange(transaction) ? "Exchanged" : "Traded" : drop;
                any = true; if (!market) beginBatch(batch, now);
            }
            int id = flow.item; long quantity = abs(flow.quantity);
            State state = market ? TRADED : !gain ? LOST : reclaim ? RECOVERED : claimed ? CLAIMED : RECEIVED;
            long born = 0;
            if (state == RECEIVED || state == CLAIMED) {
                // A claim turns its pending row into Claimed in place, keeping its first-seen
                // identity.
                Entry pending = entries.get(key(PENDING, id));
                if (pending != null && take(PENDING, id, quantity) > 0) {
                    state = CLAIMED; born = pending.born;
                }
            }
            Entry entry = add(id, flow.name, state, flow.unitPrice, quantity, !market ? flow.value
                                    : items == 1 && coins != 0 ? abs(coins) : abs(flow.value), market ? now : deltaAt, born);
            entry.worthless |= flow.source() == Quote.NO_VALUE; delta = sum(delta, state == TRADED ? 0 : flow.value);
            if (gain && state != TRADED && flow.value >= big) entry.gold = true;
        }
        if (any) this.delta = sum(this.delta, delta);
    }

    /** One tick is one chip, even when its receipts arrive at different milliseconds. */
    void beginBatch(long batch, long now) {
        if (batch == lastBatch) return; lastBatch = batch; delta = 0;
        deltaAt = now;
    }

    /**
     * A reward window reported loot it is holding; nothing is counted until it settles. Ground loot
     * never comes here: the tray lists what was received, so a pickup appears once, in place.
     */
    synchronized void observed(int id, String name, long quantity, long price, long now) {
        if (quantity <= 0) return;
        add(id, name, PENDING, price, quantity, price * quantity, now, 0);
    }

    /**
     * One NPC loot event is one kill of that NPC; counts never reset inside a run, so a target
     * revisited keeps its own total (owner 1.8.0: the per-run tray replaced merge-back streaks).
     */
    synchronized void kill(String npc) {
        String name = string(npc).trim(); if (name.isEmpty() || "NPC loot".equals(name)) return;
        label = LOOTED; killsByNpc.merge(name, 1, Integer::sum); kills++;
    }

    /** The run's kill total. */
    synchronized int kills() {
        return kills;
    }

    /** The run's kill count for one NPC; 0 before its first loot event. */
    synchronized int killsOf(String npc) {
        return killsByNpc.getOrDefault(string(npc).trim(), 0);
    }

    /** Owner or Grind changed: start clean. */
    /** Drops the shown loot but keeps the run's kills and the newest-booking chip. */
    synchronized void expire() {
        entries.clear(); tripId++;
    }

    synchronized void expireIfAny() {
        if (!entries.isEmpty()) expire();
    }

    synchronized void clear() {
        expire(); kills = 0; killsByNpc.clear(); delta = 0; deltaAt = 0;
        lastBatch = Long.MIN_VALUE; label = LOOTED;
    }

    /** Newest arrivals first; a row keeps its place while its quantity grows. */
    synchronized List<Entry> entries() {
        var list = copied(entries.values());
        // Owner 1.2: the row that last grew leads, so the newest loot is always on top.
        list.sort((a, b) -> a.seen != b.seen ? Long.compare(b.seen, a.seen) : Long.compare(b.born, a.born)); return list;
    }

    /** The newest game tick's counted tray changes; 0 before any. */
    synchronized long lastDelta() {
        return delta;
    }

    /** When the newest booking's chip was set; 0 before any. */
    synchronized long lastDeltaAt() {
        return deltaAt;
    }

    /** Something booked rides the tray; a reward window's held (pending) loot is not booked yet. */
    synchronized boolean hasBooked() {
        return any(entries.values(), entry -> entry.state != PENDING);
    }

    synchronized int tripId() {
        return tripId;
    }

    /**
     * The tray heading: what the run did last ("Looted", "Stole", "Claimed", "Mined" ...).
     */
    synchronized String label() {
        return label;
    }

    long take(State from, int id, long quantity) {
        Entry source = entries.get(key(from, id)); if (source == null) return 0;
        long moved = min(quantity, source.quantity); source.quantity -= moved;
        source.value = multiply(source.unitPrice, source.quantity); if (source.quantity <= 0) entries.remove(key(from, id));
        return moved;
    }

    Entry add(int id, String name, State state, long price, long quantity, long value, long now, long born) {
        Entry entry = entries.computeIfAbsent(key(state, id), ignored -> new Entry(id,
                                        or(name, "Unknown item"), state, price));
        if (entry.born == 0) entry.born = born != 0 ? born : now;
        entry.seen = now; entry.quantity = sum(entry.quantity, quantity); entry.value = sum(entry.value, value);
        return entry;
    }

    static String key(State state, int id) {
        return state.name() + ":" + id;
    }

    /**
     * The casket or impling jar a booking opened: every cost is one, and something came out of it.
     * A caught impling spends an empty "Impling jar", which is no opening.
     */
    static Flow opened(List<Flow> flows) {
        return Verbs.all(flows, -1, name -> matches("clue", name)
                                                || name.endsWith(" impling jar"))
                        && flows.stream().anyMatch(Flow::gain)
                ? flows.stream().filter(flow -> flow.quantity < 0).findFirst().get() : null;
    }

    /** Runes, ammunition and charges are routine use: they count in Net but never ride the tray. */
    static boolean routine(String name) {
        // Runes, arrows, bolts, darts, javelins, throwing weapons and Zulrah's scales (d18
        // "routine").
        return matches("routine", lower(name));
    }

    static final List<String[]> VERBS = rows("tray_verbs"); static final Set<String> MINIONS = new HashSet<>();

    static {
        rows("boss_spawns").forEach(row -> MINIONS.add(row[0]));
    }

    /**
     * A boss's spawn (Greater Nechryael's death spawns): no header, kill count or activity of its
     * own.
     */
    static boolean minion(String npc) {
        return MINIONS.contains(lower(npc));
    }

    /** The newest skilling XP's tray verb ("Mined") and when it arrived. */
    String xpVerb = LOOTED;

    long xpAt;

    /** Skill XP arrived: an item booked moments later is that skill's work. */
    synchronized void xp(String skill, long now) {
        String kind = labelFor(skill); if (LOOTED.equals(kind)) return; xpVerb = kind; xpAt = now;
    }

    /**
     * The tray verb for a receipt: a production run's own skill, else the skill whose XP came with
     * the item, else the activity. The activity names a skill only after its second XP drop, so it
     * can still be General, or the last skill, on a run's first item: the run keeps one verb.
     */
    String verb(Transaction transaction, String item, long now) {
        String kind = transaction.context() == Context.PRODUCTION ? labelFor(transaction.note()) : LOOTED;
        if (LOOTED.equals(kind) && (transaction.type() == Kind.GAIN || transaction.type() == PROCESSING)
                && now - xpAt < 6000)
            kind = xpVerb;
        if (LOOTED.equals(kind)) kind = labelFor(transaction.activityName());
        // Smithing XP makes bars at a furnace and items at an anvil.
        return "Smithed".equals(kind) && item != null && item.endsWith(" bar") ? "Smelted" : kind;
    }

    static String labelFor(String activity) {
        String lower = lower(activity);
        for (var row : VERBS)
            if (lower.contains(row[0])) return row[1];

        return LOOTED;
    }
}

/**
 * Ledger = why the numbers changed (SIDEBAR_SPEC.md §3). The toolbar holds the fitted scope,
 * search and ⋯; the overview is folding paged tables (Gains, Costs with Supply / Loss, Market,
 * Pending, Review, Corrected). Opening a row shows its receipts; the selected receipt opens under
 * them with its short facts and one Correct ▾ menu. Corrections always target one exact canonical
 * receipt id.
 */
class LedgerPage extends Page {
    enum CorrectionOutcome {
        APPLIED, REFUSED, STALE
    }

    interface Actions {
        void openScopeMenu(JComponent anchor);

        default void recent() {}

        void costViewChanged(Cost view);

        void searchChanged(String text);

        /** Selection is navigation state only; a correction still targets one transaction id. */
        default void select(String identifier, String id, String group) {}

        /**
         * The Corrected table's row open lands that audit section with the selection; every
         * ordinary selection passes null so a stale audit never follows a click.
         */
        default void select(String identifier, String id, String group, Audit focusAudit) {
            select(identifier, id, group);
        }

        Preview preview(String id, Correction decision);

        default Map<Decision, Long> reviewNets(String id) { return emptyMap(); }

        /** Null when the outcome reports back later, from the mutation owner. */
        CorrectionOutcome correct(String id, Correction decision, long revision);

        /** Asks how many to keep, then hands back {itemId, keep, total} and its Net preview. */
        void split(String id, BiConsumer<long[], Preview> previewed);

        default void applySplit(String id, long[] split, long revision) {}

        default void editValue(String id, String partId) {}

        default void showMenu(String title, Map<String, Runnable> choices) {}

        void undoEdit();

        /** The audited one-time removal; future bookings still count. */
        default void removeEntries(Group group, Set<String> receipts) {}

        /** Removes these receipts and persists the item for future all-ignored bookings. */
        default void ignoreEntries(Group group, Set<String> receipts) {}

        /** Pins an open mutation menu to the live session; empty when none can be mutated. */
        default String pinMenuTarget() {
            return "";
        }

        /** Undoes the latest booked change (moved here from the Live menu). */
        default void undoLast() {}

        default void restoreUndo() {}

        default void decide(String id, Decision decision) {}

        default void ate(String id) {}

        void refresh();
    }

    int noteWidth = 190;
    boolean raid;
    /** This page is the Live Recent detail, not a category table; back returns to the list. */
    boolean recent;
    JLabel note(String text, Color color) { return Kit.note(text, color, noteWidth); }
    Actions actions; Function<Runnable, Runnable> protect = Function.identity();
    JPanel bar = new JPanel(new BorderLayout(4, 0)); JButton scope, more;
    IconTextField search = new IconTextField();
    Table income = new Table("GAINS"), cost = new Table("LOSSES"), market = new Table("TRADE"),
        pending = new Table("PENDING"), review = new Table("REVIEW");

    /** The group-detail receipt list; persistent so its pager survives refreshes (F07). */
    Table receipts = new Table("ENTRIES");

    /** What a multi-item group used or received in all, item by item (owner 2026-10-03). */
    Table detailItems = new Table("USED");

    /** The scope/session/group the detail receipts belong to; a change restarts its pagers. */
    String entryOwner = "", bagDetail = "";

    /** Production Eat detection; null falls back to the name rule for previews and old fixtures. */
    Predicate<Integer> eatsItem;

    Table corrected = new Table("CORRECTED"); JPanel detail = stack(PANEL, GAP);

    /** The table focus-collapse last expanded; a focus change re-folds the rest. */
    Table focusedTable;
    Ledger data; boolean searching, quietSearch, corrections;
    String reviewSelected = "", anchored = ""; Correction pendingCorrection;
    String transaction; Preview preview;

    /** A split waiting for Confirm: {itemId, keep, total}; null for a correction. */
    long[] share;

    LedgerPage(Actions actions, Function<Integer, BufferedImage> sprites) {
        this.actions = actions; this.sprites = sprites == null ? id -> null : sprites;
        scope = button(msg("thisg"), () -> actions.openScopeMenu(scope)); fit(scope, scope.getPreferredSize().height);
        onResize(scope, this::scopeTitle);
        JButton find = button("Search", this::toggleSearch); named(find, "Search");
        find.setToolTipText("Search this scope"); more = menuButton("···", this::moreMenu); more.setToolTipText("Ledger actions");
        named(more, "Ledger actions");
        // Owner 2026-10-01: one toolbar band shared with the Grinds page; actions sit on the right.
        bar.setOpaque(false); pad(bar, 2, 4, 2, 2); bar.add(scope, CENTER); bar.add(row(find, more), EAST); search.setIcon(IconTextField.Icon.SEARCH);
        search.setBackground(CARD); search.setHoverBackgroundColor(SELECTED); fit(search, 26);
        search.getDocument().addDocumentListener(new DocumentListener() {
                            public void insertUpdate(DocumentEvent e) {
                                searched();
                            }

                            public void removeUpdate(DocumentEvent e) {
                                searched();
                            }

                            public void changedUpdate(DocumentEvent e) {
                                searched();
                            }
                        });
        for (var table : tables()) table.setFoldable(true).setPageSize(5);
        receipts.setPageSize(5); detailItems.setPageSize(5);
        cost.setPicker(costPicker(Cost.ALL, new int[4]));
        pending.setEmpty("Nothing waiting"); review.setEmpty(msg("nothingNeeds")); pad(body, 0, GAP, GAP, 0);
    }

    public String id() {
        return LEDGER;
    }

    /** Every Ledger table that pages and resets together. */
    Table[] tables() {
        return new Table[] {income, cost, market, pending, review, corrected};
    }

    public JComponent pageBar() {
        return bar;
    }


    /** Reset presentation-only state before another owner is shown. */
    void resetOwner() {
        prepareEntry(); corrections = false; searching = false; setSearch(""); focusedTable = null;
        for (var table : tables()) {
            table.setRows(emptyList()); table.resetPage();
        }
        entryOwner = ""; receipts.setRows(emptyList());
        detailItems.setRows(emptyList()); detail.removeAll();
    }

    /** A new deep link replaces any previous local selection and preview. */
    void prepareEntry() {
        bagDetail = ""; anchored = ""; clear(); reviewSelected = "";
        // A deep link owns its search state; never carry an empty open field into it.
        searching = false;
    }

    void apply(Ledger next) {
        boolean scopeChanged = data == null || data.entry.scope != next.entry.scope || !valueOf(data.entry.session)
                                .equals(valueOf(next.entry.session));
        data = next; more.setVisible(!isCat()); bar.setVisible(!isCat());
        int size = isCat() && !raid ? 15 : 5;
        for (var table : new Table[] {income, cost, market})
            if (table.size != size) table.setPageSize(size);
        String selection = String.join("|", next.entry.scope.name(), next.entry.group,
                        next.entry.highlightId, next.entry.transaction);
        if (!selection.equals(anchored)) {
            anchored = selection;
            // A review choice belongs to the row that showed it; navigation away closes it.
            reviewSelected = "";
            // A preview belongs to one receipt; opening another cancels it.
            if (transaction != null && !transaction.equals(next.entry.transaction)) clear();
        }
        scopeTitle();
        scope.setToolTipText(next.scopeName);
        if (scopeChanged) {
            // A review choice belongs to the scope that showed it.
            reviewSelected = "";
            for (var table : tables()) table.resetPage();
        }

        searching = !isCat() && (searching || !next.entry.search.isEmpty());
        for (var part : body.getComponents())
            if (part != search || !searching) body.remove(part);
        if (searching) {
            if (!search.getText().equals(next.entry.search)) setSearch(next.entry.search);
            if (search.getParent() != body) body.add(search, 0);
        }
        if (!isCat() && next.compacted && !next.detailed)
            body.add(note(msg("detailedEntries"), LABEL));
        if (next.detail != null) {
            buildDetail(next); body.add(detail);
        } else overview(next);
        relayout(body);
    }

    // ── overview ─────────────────────────────────────────────────────────────────────────────
    void overview(Ledger data) {
        var focus = data.entry.table;
        // Only the focused table (GAINS when unfocused) starts expanded.
        var shown = focus == Meaning.Table.MARKET ? market
                        : focus == COSTS_SUPPLIES || focus == COSTS_LOSS || focus == DEATH ? cost : income;
        if (shown != focusedTable) {
            focusedTable = shown;
            income.setFolded(shown != income); cost.setFolded(shown != cost);
            market.setFolded(shown != market);
        }
        if (focus == null || focus == GAINS || focus == KILL) {
            fill(income, raid ? "LOOT" : focus == KILL ? "KILLS" : "GAINS", data.income.groups, data.income.total, GAIN);
            body.add(income);
        }
        if (focus == null || focus == COSTS_SUPPLIES || focus == COSTS_LOSS || focus == DEATH) {
            cost.setPicker(focus == null && !raid ? costPicker(data.entry.view, data.costCounts) : null);
            fill(cost, raid ? msg("deathfees") : focus == null ? "LOSSES" : focus.label,
                    data.cost.groups, data.cost.total, focus == COSTS_LOSS || focus == DEATH || data.entry.view == Cost.LOSS ? LOSS : SUPPLY);
            body.add(cost);
        }
        if (raid || focus != null && focus != Meaning.Table.MARKET) {
            // Owner 1.8.0: the PvP focus shows keys whose worth settles only at the Loot Chest.
            if (focus == KILL || focus == DEATH) showPending(data, emptyList(), true);
            return;
        }
        var settled = new ArrayList<Group>();
        var open = new ArrayList<Group>(); var settledTotal = new Total();
        for (Group group : data.market.groups) {
            var row = data.marketRow(group.marketId);
            if (!group.market || settled(group, row)) {
                // A shop exchange is a MARKET group with no GE offer lifecycle: it is settled.
                settled.add(group); settledTotal.add(group);
                // An offer canceled before anything filled moved no money: it leaves Pending.
            } else if (row == null || row.lifecycle != MarketRows.Lifecycle.CANCELLED_RETURNED) open.add(group);
        }
        fill(market, "TRADE", settled, focus == null || !data.entry.search.isEmpty() ? settledTotal.value() : data.market.total, MARKET);
        body.add(market); if (focus != null) return;
        showPending(data, open, false);
        if (data.review.total > 0 || data.entry.focusAudit == Audit.REVIEW) buildReview(data);
        if (corrections || data.entry.focusAudit == Audit.CORRECTED) {
            var rows = list(data.corrected, this::receiptRow);
            corrected.setTitle(msg("correctedtag") + data.corrected.size()).setEmpty(msg("nothingCorrected"))
                    .setRows(rows);
            body.add(corrected);
        }
    }

    /**
     * Owner 1.8.0: the Pending table. A KILL/DEATH focus carries the keys' exact observed worth in
     * its total; the ordinary view keeps the plain title and no total.
     */
    void showPending(Ledger data, List<Group> open, boolean keysTotal) {
        if (open.isEmpty() && data.pendingItems.isEmpty()) return;
        var rows = list(open, group -> groupRow(group, DIM)); long worth = 0;
        for (var item : data.pendingItems) {
            boolean valued = item.value > 0; worth = sum(worth, item.value);
            rows.add(new Row("pending|" + item.name + "|" + item.item, icon(item.item), item.name,
                            "×" + exact(item.quantity), valued ? signed(item.value) : "", DIM, item.tip,
                            valued ? gp(item.value) : "", false, null, emptyList()));
        }
        pending.setTitle("PENDING · " + rows.size()).setTotal(keysTotal && worth > 0 ? signed(worth) : "", DIM)
                .setMinRows(rows.size() > 5 ? 5 : 0).setRows(rows);
        body.add(pending);
    }

    void fill(Table table, String title, List<Group> groups, long total, Tone tone) {
        // Under All, loss rows keep their own colour beside supplies.
        var rows = list(groups, group -> groupRow(group, tone == SUPPLY && group.table == COSTS_LOSS ? LOSS : tone));
        table.setTitle(title + DOT + groups.size())
                .setTotal(groups.isEmpty() && !isCat() || tone == DIM ? "" : signed(total), tone)
                .setMinRows(isCat() ? 0 : min(5, rows.size())).setRows(rows);
    }

    /**
     * Owner 1.1: the Losses view is a dropdown beside the header (All, Supplies, Items, Charges).
     */
    JButton costPicker(Cost selected, int[] counts) {
        var pick = new JButton(selected.label + " ⌄"); pick.setFont(smallFont);
        pick.setForeground(selected == Cost.ALL ? LABEL : ACCENT);
        pick.setBorder(createEmptyBorder()); pick.setContentAreaFilled(false);
        named(pick, msg("losses") + selected.label);
        pick.addActionListener(e -> menu(selected, counts).show(pick, 0, pick.getHeight())); return pick;
    }

    JPopupMenu menu(Cost selected, int[] counts) {
        var menu = new JPopupMenu();
        for (var view : Cost.values())
            menu.add(item((view == selected ? "✓ " : "") + view.label + (view == Cost.ALL ? ""
                                            : " " + exact(counts[view.ordinal()])), () -> {
                                if (view != selected) actions.costViewChanged(view);
                            }));
        return menu;
    }

    Row groupRow(Group group, Tone tone) {
        var failed = group.failedOf(); String value;
        Tone shown = tone;
        String meta = groupLead(group),
            tip = group.name + DOT + (group.count > 1 ? (meta.isEmpty() ? "" : meta + DOT)
                                        + group.count + " entries" : meta);
        if (group.review) {
            value = "Review"; shown = REVIEW;
        } else if (group.market) {
            var row = data.marketRow(group.marketId);
            if (isCat() && group.incomplete()) {
                value = PRICE_PENDING; shown = DIM;
            } else if (settled(group, row)) {
                value = signed(marketPrimary(data, group));
                tip = group.name + DOT + marketLead(data, group)
                                + msg("settlementProfit");
            } else {
                value = stateWord(row); shown = DIM; tip = group.name + DOT + group.context;
            }
        } else if (group.incomplete()) {
            value = PRICE_PENDING; shown = DIM; tip = group.name + msg("incompleteValue");
        } else value = worth(group.value);
        String qty = group.claim < 0 ? "−" + max(1, group.quantity) : !failed.isEmpty()
                                ? failed : group.quantity > 1 && group.item != 995
                                                && (!group.actionGroup() || group.charge) ? times(group.quantity)
                                        : "";
        if (isCat() && group.item != 995 && group.claim >= 0 && failed.isEmpty())
            if (group.dose) qty = Live.quantityText(group);
            else if (group.actionGroup() && !group.charge) qty = times(max(1, group.count));
            else if (group.quantity == 1) qty = times(1);

        if (group.failed > 0) tip = group.name + DOT + group.failedTip();
        // Owner 1.8.0: the row's honest unit economics - its captured average, exact.
        if (!group.market && !group.review && !group.incomplete() && group.item != 995
                        && group.quantity > 1 && group.value > 0)
            tip += DOT + "avg " + gp(group.value / group.quantity);
        Runnable open = protect.apply(() -> {
            clear(); actions.select(null, null, group.id);
        });
        // Owner 1.8.0 row actions; receipt-level corrections stay on the detail rows below.
        var menu = new ArrayList<Menu>(); menu.add(new Menu(msg("open"), open));
        var receipts = new LinkedHashSet<String>();
        for (var entry : group.entries) if (!empty(entry.transaction)) receipts.add(entry.transaction);
        if (data == null || !data.readonly) {
            if (!receipts.isEmpty())
                menu.add(new Menu(receipts.size() == 1 ? msg("removeThisMenu")
                                : format(msg("removeTheseMenu"), receipts.size()),
                        () -> actions.removeEntries(group, receipts)));
            if (!group.market && group.item > 0 && !group.neutral && !group.entries.isEmpty())
                menu.add(new Menu("Correct…", () -> actions.showMenu("Correct entry", correctActions(group.entries.get(0)))));
            // Owner 2026-11-21: charge rows can be ignored by weapon; ordinary item rows by name.
            // Owner live wording: the label names the row's own kind.
            String ignoreLabel = Kit.ignoreLabel(group.charge, group.table == COSTS_SUPPLIES,
                    group.item, group.composite, group.market);
            if (ignoreLabel != null) menu.add(new Menu(ignoreLabel, () -> actions.ignoreEntries(group, receipts)));
        }
        return new Row(group.id, icon(group.item), group.name
                        + (group.failed > 0 && failed.isEmpty() ? " (failed)" : "")
                        + (group.corrected ? " •" : ""), qty, value, shown, tip,
                group.incomplete() || group.market ? "" : gp(group.value), false, open, menu);
    }

    Row receiptRow(Receipt receipt) {
        Runnable open = protect.apply(() ->
                actions.select(receipt.transaction, receipt.id, null, Audit.CORRECTED));
        var menu = new ArrayList<Menu>(); menu.add(new Menu("Open", open));
        if (!data.readonly)
            menu.add(new Menu("Correct…", () -> actions.showMenu("Correct entry", correctActions(receipt))));
        return new Row(receipt.id, icon(receipt.item), receipt.name,
                receipt.quantity > 1 && receipt.item != 995 ? times(receipt.quantity) : "",
                receipt.unknown ? PRICE_PENDING : worth(receipt.value), receipt.unknown ? DIM : of(receipt.category),
                receipt.name + DOT + receipt.fix + DOT + receipt.why,
                receipt.unknown ? "" : gp(receipt.value),
                data.detail != null && data.detail.exact == receipt, open, menu);
    }

    void buildReview(Ledger data) {
        var rows = new ArrayList<Row>(); Pending chosen = null;
        data.review.rows.sort(comparing(row -> row.items.get(0), String.CASE_INSENSITIVE_ORDER));
        for (var row : data.review.rows) {
            String name = row.items.isEmpty() ? "Unknown item" : row.items.get(0);
            boolean selected = row.transaction.equals(reviewSelected); if (selected) chosen = row;
            Runnable open = () -> {
                        reviewSelected = selected ? "" : row.transaction; apply(this.data);
                    };
            rows.add(new Row(row.transaction, null, name, "", "Review", REVIEW, name + DOT + row.why,
                            gp(row.value), selected, open, List.of(new Menu("Decide…", open),
                                    new Menu("Report", () -> LinkBrowser.browse(msg("reviewReport"))))));
        }
        review.setTitle(msg("reviewtag") + data.review.total).setAction(null).setEmpty(data.readonly
                                ? msg("reviewRead") : data.review.total == 0 ? msg("nothingNeeds")
                                        : msg("reviewRow")).setRows(rows);
        body.add(review); if (chosen != null && !data.readonly) body.add(decisionPanel(chosen));
    }

    /** The inline decision panel under a selected review row: what it is, why, then the choices. */
    JComponent decisionPanel(Pending row) {
        var panel = stack(CARD, 4); pad(panel, 4, GAP, 6, GAP); panel.add(note(row.why, LABEL));
        String preview = netPreview(row, actions.reviewNets(row.transaction));
        if (!preview.isEmpty()) panel.add(note(preview, TEXT)); var buttons = row();
        for (var decision : Decision.values())
            if (row.decisions.contains(decision)) buttons.add(button(reviewLabel(decision), () -> {
                                    reviewSelected = ""; actions.decide(row.transaction, decision);
                                }));

        panel.add(buttons); return panel;
    }

    /** What Net becomes under a gain or a cost decision; nothing counts until the owner decides. */
    static String netPreview(Pending row, Map<Decision, Long> nets) {
        var text = new StringBuilder(); Long gain = nets.get(Decision.GAIN), cost = nets.get(Decision.COST);
        if (gain != null && row.decisions.contains(Decision.GAIN))
            text.append(msg("gainHelp")).append(signed(gain));
        if (cost != null && row.decisions.contains(Decision.COST))
            text.append(text.length() == 0 ? msg("ifCountedCost") : msg("asCostNet")).append(signed(cost));
        return text.toString();
    }

    JPopupMenu moreMenu() {
        var menu = new JPopupMenu();
        menu.add(item(corrections ? "Hide corrected" : "Show corrected"
                                        + (data == null ? "" : " (" + data.corrected.size() + ")"), () -> {
                            corrections = !corrections; if (data != null) apply(data);
                        }));
        // Owner 2026-10-01 (F01): undo mutates one run only; read-only scopes disable it. The two
        // raw last-change controls stay on the live run, because a finished Ledger's Undo is the
        // correction Undo below.
        boolean editable = data != null && !data.readonly && !actions.pinMenuTarget().isEmpty();
        boolean liveScope = data != null && data.entry.scope == CURRENT_GRIND;
        menu.add(item(msg("undoTip"), editable, actions::undoEdit)); menu.addSeparator();
        menu.add(item("Undo last change", editable && liveScope, actions::undoLast));
        menu.add(item("Restore last undo", editable && liveScope, actions::restoreUndo));
        menu.addSeparator();
        menu.add(item("Copy CSV", data != null, () -> {
            var selection = new StringSelection(tableCsv(data));
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
        }));
        return menu;
    }

    /** The visible Ledger rows as CSV, one line per group, in table order. */
    static String tableCsv(Ledger data) {
        var text = new StringBuilder("Name,Qty,Value\n");
        for (var table : List.of(data.income, data.cost, data.market))
            for (var group : table.groups)
                text.append(group.name).append(',')
                        .append(group.quantity < 0 ? "" : group.quantity).append(',').append(group.value).append('\n');
        return text.toString();
    }

    // ── detail: one group's receipts; the selected receipt opens in place ────────────────────
    void buildDetail(Ledger data) {
        detail.removeAll(); var open = data.detail;
        Group group = open.group;
        detail.add(back(raid ? data.entry.session.equals("raid:all") ? "All Time Raids" : "Attempt" : recent ? "Recent" : !isCat() ? "Ledger" : data.entry.table.label, recent ? actions::recent : () -> actions.select(null, null, null)));
        long latest = group.at; for (var receipt : open.entries) latest = max(latest, receipt.at);
        int count = group.market ? open.entries.size() : group.count;
        var heading = title(fallback(group.detail, group.name), group.incomplete() ? "—" : gp(group.value),
                        group.incomplete() ? DIM : sign(group.value), (count == 0 ? "" : count + (group.market
                                                        ? count == 1 ? " trade · " : " trades · "
                                                        : count == 1 ? " entry · " : " entries · ")) + "Latest "
                                + age(positive(data.at - latest)));
        if (group.item <= -100000) heading.add(new JLabel(icon(group.item)), WEST); detail.add(heading);
        var items = items(group);
        // A group visit starts its USED and ENTRY lists at the first page; refreshes keep theirs
        // (owner 2026-10-01, F07).
        String groupKey = String.join("|", data.entry.scope.name(), data.entry.session, group.id);
        if (!groupKey.equals(entryOwner)) {
            entryOwner = groupKey; detailItems.showPage(0); receipts.showPage(0);
        }
        // A charged weapon always lists what it spent, even one rune type (owner 1.2).
        boolean bagOpen = group.ids.contains(bagDetail); if (bagOpen) detail.add(back(group.name, () -> bagDetail = ""));
        if (!group.market && (items.size() > 1 || group.claim < 0 || group.charge || (group.death || group.table == KILL) && !items.isEmpty())) {
            detailItems.setTitle((bagOpen ? msg("lootingBag") : group.death && !group.neutral ? "LOST · " : group.charge || group.value < 0 ? "USED · " : "ITEMS · ") + items.size())
                    .setRows(items);
            detail.add(detailItems);
        }
        receipts(data, open);
        // An offer with nothing collected yet has no receipt to show or correct; none is invented.
        // One entry needs no list: the header names it and its detail opens below (owner 1.5.2).
        if (open.entries.isEmpty()) detail.add(note(msg("collectedEntries"), LABEL));
        else if (group.market || !Ledger.oneEntry(open.entries)) detail.add(receipts);
        if (open.exact != null) detail.add(receipt(data, open.exact));
    }

    /** The group's items summed across its entries: "Blood rune ×124" and what it came to. */
    List<Row> items(Group group) {
        if (group.death || group.table == KILL) {
            var rows = new ArrayList<Row>(); var contents = new ArrayList<Receipt>();
            boolean bag = any(group.entries, entry -> entry.bag);
            for (var entry : group.entries)
                if (entry.bag || bag && Engine.destroyedBag(entry.item)) contents.add(entry); else rows.add(receiptRow(entry));

            if (bag) {
                if (group.ids.contains(bagDetail)) {
                    return list(contents, this::receiptRow);
                }
                long value = contents.stream().mapToLong(entry -> entry.value).reduce(0, Safe::sum);
                boolean missing = any(contents, entry -> entry.unknown);
                String selectedBag = contents.stream().filter(entry -> entry.bag).findFirst().orElseThrow().transaction;
                rows.add(new Row("bag", icon(ItemID.LOOTING_BAG), "Looting bag", "", missing ? PRICE_PENDING : worth(value),
                                missing ? DIM : sign(value), "View contents", missing ? "" : gp(value), false,
                                () -> { bagDetail = selectedBag; apply(data); }, null));
            }
            return rows;
        }
        return list(matching(Ledger.itemTotals(group), item -> group.claim >= 0 || !Claims.lootKey(item.head.item)),
                        item -> new Row("item|" + item.head.item + "|" + item.head.name, icon(item.head.item), item.head.name,
                            item.head.item == 995 ? "" : times(item.quantity), item.incomplete ? PRICE_PENDING : worth(item.value()),
                            item.incomplete ? DIM : sign(item.value()), "",
                            item.incomplete ? "" : gp(item.value()), false, null, null));
    }

    /**
     * Every entry in the group: a trade each for Market, one canonical transaction each otherwise.
     */
    void receipts(Ledger data, Detail open) {
        Group group = open.group; var chosen = open.exact;
        var rows = new ArrayList<Row>();
        if (group.market) {
            for (var receipt : open.entries) {
                boolean realized = realized(receipt); long primary = !realized ? 0
                        : settlementCash(receipt.market, receipt.market.side == Offer.Side.SELL);
                rows.add(receiptRow(group.item, receipt.transaction, receipt.id, chosen != null
                                        && chosen.id.equals(receipt.id),
                                realized && receipt.market.done > 1 ? receipt.name + "  " + times(receipt.market.done) : receipt.name,
                                realized ? signed(primary)
                                        : stateWord(receipt.market), realized ? MARKET : DIM,
                                receiptSub(receipt, data.at) + (receipt.corrected
                                                ? msg("resultCorrected") : ""),
                                realized ? gp(primary) : "", receipt));
            }
        } else {
            // A multi-item group's entries say what each use spent ("Blood rune ×2"), not the group
            // again.
            boolean several = items(group).size() > 1 || group.charge;
            for (var card : Ledger.receiptCards(group)) {
                // A shop exchange's currency entries are named by what they bought or sold
                // (owner 2026-10-12): "Death rune ×5", not the tokkul that paid.
                var cardReceipt = Ledger.firstReceipt(open.entries, card.head.transaction);
                String rowName = several ? card.summaryText() : cardReceipt != null && !cardReceipt.traded.isEmpty()
                                        ? cardReceipt.traded : group.name;
                rows.add(receiptRow(group.item, card.head.transaction, card.representative,
                                chosen != null && chosen.transaction.equals(card.head.transaction), rowName,
                                card.incomplete ? PRICE_PENDING : signed(card.value()), card.incomplete ? DIM : sign(card.value()),
                                card.summaryText() + DOT + age(positive(data.at - card.at)) + (card.incomplete
                                                ? " · known value " + gp(card.known()) : ""),
                                card.incomplete ? "" : gp(card.value()), cardReceipt != null ? cardReceipt : card.head));
            }
        }
        receipts.setTitle("ENTRIES · " + rows.size()).setRows(rows);
    }

    Row receiptRow(int item, String identifier, String id, boolean selected, String name, String value,
            Tone tone, String tip, String exact, Receipt source) {
        Runnable open = () -> clickReceipt(identifier, id); var menus = new ArrayList<Menu>();
        if (!data.readonly)
            menus.add(new Menu("Correct…", () -> actions.showMenu("Correct entry", correctActions(source))));
        return new Row(id, icon(item), name, "", value, tone, tip, exact, selected, open, menus);
    }

    /** A receipt row opens its receipt under the list; clicking the open one closes it again. */
    void clickReceipt(String identifier, String id) {
        var open = data.detail; var chosen = open.exact;
        if (chosen != null && (open.group.market ? chosen.id.equals(id) : chosen.transaction.equals(identifier)))
            actions.select(null, null, open.group.id);
        else actions.select(identifier, id, null);
    }

    /** The selected receipt under its list: why, short GE facts, then its correction. */
    JComponent receipt(Ledger data, Receipt row) {
        var panel = stack(CARD, 4); pad(panel, 4, GAP, 6, GAP); var trade = row.market;
        boolean realized = trade != null && trade.realized() && trade.done > 0;
        // Why only earns its space for exceptional states; a clean realized trade says Sold /
        // Bought.
        boolean clean = realized && trade.done >= trade.filled && !row.review && !row.corrected && !row.split;
        // The selected row above already names the receipt and its value: say what happened, and
        // when.
        long at = trade == null ? row.at : !realized ? trade.timestampEpochMillis : trade.settledAt > 0
                                        ? trade.settledAt : row.at;
        String what = realized ? trade.side == Offer.Side.SELL ? "Sold" : "Bought" : trade != null
                                ? orderStateText(trade) : row.verb + (row.action.isEmpty() ? ""
                                                : DOT + row.action);
        panel.add(note(what + DOT + age(positive(data.at - at)), TEXT)); var facts = new KeyValue(null);
        if (trade == null) {
            panel.add(note(row.why, LABEL));
            if (data.detail.group.death || pendingCorrection == Correction.IGNORE)
                panel.add(note(msg("appliesWholeEntry"), LABEL));
            if (!row.tradedItems.isEmpty()) panel.add(note(row.tradedItems, LABEL));
            // Owner 2026-10-01 (F11): a Charges receipt discloses its captured unit price and
            // source.
            if (!row.priceBasis.isEmpty())
                facts.put("Price", row.priceBasis, PLAIN, row.priceBasis);
            if (row.priceSource != null && row.priceBasis.isEmpty())
                facts.put("Price source", row.priceSource.toString(), PLAIN);
        } else {
            facts = new KeyValue("MARKET"); String why = clean ? null : realized ? row.why : orderWhy(trade);
            if (why != null) facts.put("Why", why, PLAIN, why);
            for (String line : humanLines(trade, row.corrected)) {
                int split = line.indexOf('|');
                String label = split < 0 ? line : line.substring(0, split), value = split < 0 ? "" : line.substring(split + 1);
                facts.put(label, value, PLAIN, marketTip(trade, label, value));
            }
        }
        if (row.corrected || row.split) {
            facts.put("Originally", "automatic · " + gp(row.automaticValue), DIM); facts.put("Corrected to", row.fix, PLAIN);
        }
        if (facts.lines() > 0) panel.add(facts);
        // A read-only scope offers no correction; the wording the owner disliked is gone
        // (owner 1.8.0): the missing menu says it.
        if (data.readonly) return panel;
        actions.pinMenuTarget();
        if (preview != null && row.transaction.equals(transaction)) {
            var preview = new KeyValue("PREVIEW");
            if (share != null)
                preview.put("Keep", "×" + exact(share[1]), PLAIN)
                        .put("Others", "×" + exact(share[2] - share[1]), PLAIN);
            panel.add(preview.put("Current Net", gp(this.preview.currentNet), PLAIN).put(
                                    share != null ? "After split" : "After correction",
                                    gp(this.preview.afterNet), PLAIN).put("Change",
                                    gp(this.preview.change), sign(this.preview.change)));
            panel.add(note(this.preview.note(), LABEL)); JButton confirm = button("Confirm", true, this::confirm);
            named(confirm, msg("confirmCorrection"));
            panel.add(row(button("Cancel", () -> {
                                        clear(); actions.refresh();
                                    }), confirm));
        } else {
            JButton correct = button("Correct", () -> actions.showMenu("Correct entry", correctActions(row)));
            named(correct, msg("correctEntry")); panel.add(row(correct));
        }
        return panel;
    }

    Map<String, Runnable> correctActions(Receipt row) {
        boolean food = Verbs.rule("ate-food", lower(row.name)), item = row.market == null && row.item > 0;
        if (eatsItem != null) try { food = eatsItem.test(row.item); } catch (RuntimeException | AssertionError ex) { }
        return corrections(row.transaction, row.id, !row.neutral && !row.unknown && row.gain() && row.quantity >= 2,
                item && food && (row.review || "Used".equals(row.verb)), item && !row.neutral);
    }

    /** True when the live item composition offers a usable Eat action. */
    static boolean eats(ItemManager items, int id) {
        return eats(items.getItemComposition(id));
    }

    static boolean eats(ItemComposition item) {
        var actions = item == null ? null : item.getInventoryActions();
        return actions != null && stream(actions).anyMatch("Eat"::equalsIgnoreCase)
                && !Verbs.rule("inedible", lower(item.getName()));
    }

    static String marketTip(MarketRows.Row trade, String label, String value) {
        if (value.endsWith("Corrected")) return msg("resultAdjusted");
        switch (label) {
            case "Received":
                return "not proven".equals(value) ? msg("collectedCash") : msg("receivedCash");
            case "Spent":
                return msg("spentCash");
            case "GE tax":
                return msg("provenItem");
            case "Basis":
                return msg("basisUnknown").equals(value) ? msg("gpManagerDid") : null;
            case "Result":
                if ("—".equals(value))
                    return msg("gpManagerCannot") + msg("unknownReceived")
                            + (trade.costOnly ? msg("provenGe") : "");
                return value.endsWith("Partial") ? msg("resultCovered") : null;
            default:
                return null;
        }
    }

    /**
     * Gain / Cost / Transfer / Ignore, then Split and Undo, for one receipt: the same list in its
     * Correct ▾ menu and its row menu. A correction opens its Net preview on that receipt first.
     */
    Map<String, Runnable> corrections(String id, String contribId, boolean canSplit, boolean loss, boolean editable) {
        actions.pinMenuTarget(); var list = new LinkedHashMap<String, Runnable>();
        for (var decision : new Correction[] {
                    Correction.REVENUE, Correction.COST, Correction.TRANSFER, Correction.IGNORE
                })
            list.put(correctionLabel(decision), () -> {
                        pendingCorrection = decision; transaction = id; preview = actions.preview(id, decision);
                        actions.select(id, contribId, null);
                    });
        if (editable) list.put("Edit value…", () -> actions.editValue(id, contribId));
        if (loss) list.put("Ate", () -> actions.ate(id));
        if (canSplit)
            list.put("Split…", () -> actions.split(id, (split, preview) -> {
                                        clear(); transaction = id; share = split; this.preview = preview;
                                        actions.select(id, contribId, null);
                                    }));
        list.put(msg("undoReason"), actions::undoEdit); return list;
    }

    void clear() {
        pendingCorrection = null; transaction = null; preview = null; share = null;
    }

    void confirm() {
        if (share != null && preview != null) {
            actions.applySplit(transaction, share, preview.revision); clear(); actions.refresh();
            return;
        }
        if (pendingCorrection == null || preview == null || transaction == null)
            return;
        var result = actions.correct(transaction, pendingCorrection, preview.revision); clear(); actions.refresh();
        if (result != null && result != CorrectionOutcome.APPLIED) {
            body.add(note(result == CorrectionOutcome.STALE ? msg("changed") : msg("refused"), REVIEW.color));
            body.revalidate();
        }
    }

    static String correctionLabel(Correction decision) {
        return msg("correct-to." + decision, "Automatic");
    }

    static String reviewLabel(Decision decision) {
        return msg("review." + decision);
    }

    // ── small builders ───────────────────────────────────────────────────────────────────────
    JComponent back(String label, Runnable action) {
        JButton back = button("‹ " + label, () -> {
                            action.run(); if (data != null) apply(data);
                        });
        named(back, "Back to " + label); return row(back);
    }

    /** The detail title card: name and value on one line, a dim line under it. */
    static JComponent title(String name, String value, Tone tone, String sub) {
        var card = new JPanel(new BorderLayout(GAP, 2)); card.setBackground(CARD);
        pad(card, 5, GAP, 5, GAP); card.add(label(name, boldFont, WHITE), CENTER);
        card.add(label(value, numbers(12.5f), tone.color), EAST); card.add(dim(sub), SOUTH);
        return card;
    }


    boolean isCat() {
        return data != null && (recent || data.entry.table != null);
    }

    void scopeTitle() {
        if (data != null) scope.setText(fit(scope, data.scopeName,
                        scope.getWidth() > 0 ? max(1, scope.getWidth() - 30) : 80) + " ⌄");
    }

    void toggleSearch() {
        if (isCat()) return; searching = !searching;
        if (!searching) setSearch(""); actions.searchChanged(search.getText());
    }

    void searched() {
        if (!quietSearch) actions.searchChanged(search.getText());
    }

    void setSearch(String text) {
        quietSearch = true; search.setText(text); quietSearch = false;
    }
}

/** Ledger actions: scope menu, search, selection, corrections, splits and review decisions. */
class LedgerController implements LedgerPage.Actions {
    Sidebar panel; Engine engine;
    boolean live;

    LedgerController(Sidebar panel, boolean live) {
        this(panel); this.live = live;
    }

    Entry entry() {
        return live ? panel.category : panel.scope;
    }

    void entry(Entry next) {
        if (live) panel.category = next; else panel.scope = next;
    }

    public void recent() {
        panel.cat.resetOwner(); panel.category = null; panel.live.category(null); refresh();
    }

    LedgerController(Sidebar panel) {
        this.panel = panel; engine = panel.engine;
    }

    void mutate(Runnable domain) {
        panel.mutate(domain);
    }

    public void openScopeMenu(JComponent anchor) {
        showScopeMenu(anchor, 0);
    }

    JPopupMenu showScopeMenu(JComponent anchor, int page) {
        var menu = new JPopupMenu(); menu.add(item("Current Grind", () -> selectScope(CURRENT_GRIND, null, null)));
        menu.add(item("Runs today", () -> selectScope(TODAY, null, null)));
        var history = copied(engine.history());
        history.sort(comparingLong((Session itemData) -> itemData.startedAt).reversed());
        var groups = new LinkedHashMap<String, List<Session>>();
        for (var session : history) groups.computeIfAbsent(session.name(), key -> new ArrayList<>()).add(session);
        if (!groups.isEmpty()) {
            menu.addSeparator(); int size = 10, pages = pageCount(groups.size(), size);
            int current = clampPage(page, pages); int from = current * size, to = min(groups.size(), from + size);
            var status = new JMenuItem("History " + (from + 1) + "-" + to + " of " + groups.size());
            status.setEnabled(false); menu.add(status);
            if (pages > 1) {
                menu.add(item("Previous page", current > 0, () -> invokeLater(() ->
                                                        showScopeMenu(anchor, current - 1))));
                menu.add(item("Next page", current + 1 < pages, () -> invokeLater(
                                                () -> showScopeMenu(anchor, current + 1))));
                menu.addSeparator();
            }
            var entries = new ArrayList<>(groups.entrySet()); long now = now(); var zone = engine.timeZone();
            for (var entry : entries.subList(from, to)) {
                var list = entry.getValue();
                if (list.size() == 1) {
                    var session = list.get(0);
                    menu.add(item(msg("recent") + entry.getKey(),
                                    () -> selectScope(HISTORY, session.id(), session.name())));
                } else {
                    var submenu = new JMenu(msg("recent") + entry.getKey() + " (" + list.size() + ")");
                    for (var session : list) submenu.add(item(dayLabel(
                                    Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate(), now, zone),
                                    () -> selectScope(HISTORY, session.id(), session.name())));
                    menu.add(submenu);
                }
            }
        }
        if (anchor != null) menu.show(anchor, 0, anchor.getHeight() + 2);
        return menu;
    }

    void selectScope(Scope scope, String id, String name) {
        entry(entry().withScope(scope, id, name)); refresh();
    }

    public void costViewChanged(Cost view) {
        entry(entry().withCostView(view)); refresh();
    }

    public void searchChanged(String text) {
        if (live) return; entry(entry().withSearch(string(text))); refresh();
    }

    public void select(String identifier, String id, String groupId) {
        select(identifier, id, groupId, null);
    }

    public void select(String identifier, String id, String groupId, Audit focusAudit) {
        if (live && entry() == null) return;
        String transaction = empty(identifier) ? null : identifier, entry = empty(id) ? null : id,
            group = empty(groupId) ? null : groupId;
        Entry next = entry().withSelection(transaction, entry, group);
        if (focusAudit != null) next = next.withAudit(focusAudit);
        entry(next); refresh();
    }

    public Map<Decision, Long> reviewNets(String id) {
        var sessionId = targetId();
        return sessionId.isEmpty() ? Map.of() : engine.reviewNets(sessionId, id);
    }

    /** The canonical live or finished run this Ledger may correct; "" when it is read-only. */
    String targetId() {
        var target = Ledger.correctionScope(engine, entry());
        return target == null ? "" : target.id();
    }

    /** The session an open menu acts on: its pin when present, otherwise the live correction target. */
    private String correctionTarget() {
        return menuTarget.isEmpty() ? targetId() : menuTarget;
    }

    public Preview preview(String id, Correction decision) {
        var sessionId = correctionTarget();
        if (sessionId.isEmpty()) return null;
        var preview = Ledger.preview(engine, sessionId, id, decision, now());
        if (preview == null) panel.shell.tell("Not applied", msg("blocked"), true); return preview;
    }

    /**
     * Checked against the previewed revision and applied in one engine hold on the mutation owner,
     * which also saves at once; a refusal reports back while its owner is still shown.
     */
    public CorrectionOutcome correct(String id, Correction decision, long previewRevision) {
        if (live && entry() == null) return CorrectionOutcome.REFUSED; Object owner = panel.ownerToken;
        var sessionId = correctionTarget();
        if (sessionId.isEmpty()) return CorrectionOutcome.REFUSED;
        mutate(() -> {
                    boolean stale = engine.revision() != previewRevision || !sessionId.equals(targetId());
                    // A toast, not a page note: the refresh after this edit rebuilds the page.
                    if (stale || !engine.correctEntries(sessionId, List.of(id), decision, "Ledger correction"))
                        later(owner, () -> panel.shell.tell("Not applied",
                                        stale ? msg("changed") : msg("refused"), true));
                });
        return null;
    }

    /** Feedback from an edit run on the mutation owner, shown only while that owner is current. */
    void later(Object owner, Runnable feedback) {
        Runnable shown = () -> {
                    if (owner == panel.ownerToken) feedback.run();
                };
        Sidebar.onEdt(shown);
    }

    public void editValue(String id, String partId) {
        String owner = correctionTarget(); if (owner.isEmpty()) return;
        panel.editValue(owner, id, partId, () -> owner.equals(targetId()));
    }

    public void showMenu(String title, Map<String, Runnable> choices) {
        var items = new ArrayList<Shell.Choice>();
        choices.forEach((label, action) -> items.add(new Shell.Choice(label, false, action)));
        panel.shell.sheet(title, null, null, false, items.toArray(new Shell.Choice[0]));
    }

    /** Remove these N entries: the existing audited bulk correction, with its one Undo. */
    public void removeEntries(Meaning.Group group, Set<String> receipts) {
        if (group != null && !receipts.isEmpty()) panel.exclude(group.name, receipts, entry()).run();
    }

    /** Ignore completely: the same bulk correction, then the key joins the Settings list. */
    public void ignoreEntries(Meaning.Group group, Set<String> receipts) {
        if (group != null) {
            String key = Live.ignoreTarget(group);
            panel.ignore(group.charge ? key : group.name, key, receipts, entry()).run();
        }
    }

    public void split(String identifier, BiConsumer<long[], Preview> previewed) {
        Object token = panel.ownerToken; int id = -1;
        long total = 0; String name = "", owner;
        // The prompt's facts come from one engine hold; the EDT keeps no live receipt.
        synchronized (engine) {
            owner = correctionTarget();
            if (owner.isEmpty() || !owner.equals(targetId())) return;
            var session = engine.sessionFor(owner);
            var transaction = session == null ? null : session.lookup(identifier);
            if (transaction != null) {
                for (Flow flow : transaction.flows()) {
                    if (flow.quantity <= 0) continue;
                    if (id == -1) {
                        id = flow.item; name = flow.name;
                    } else if (id != flow.item) {
                        id = -1; break;
                    }
                    total += flow.quantity;
                }
            }
        }
        if (id <= 0 || total < 2) {
            // Owner 2026-10-01 (F02): only one kind of item in two or more units can be split.
            panel.shell.tell("Not split", owner.isEmpty() ? msg("entryLonger") : msg("splitNeeds"), true); return;
        }
        int splitItem = id; long splitTotal = total;
        String splitName = empty(name) ? "this item" : name, splitOwner = owner;
        panel.shell.prompt("Split entry", msg("keepof") + splitName + " ×" + total + " for your share?",
                        "", value -> {
                            long keep;
                            try {
                                keep = Long.parseLong(value.replace(",", ""));
                            } catch (NumberFormatException ex) {
                                keep = -1;
                            }
                            if (keep <= 0 || keep >= splitTotal) {
                                panel.shell.tell("Not split", msg("enterNumber") + (splitTotal - 1), true); return;
                            }
                            Preview preview = null;
                            // Owner, session, item and quantity are re-checked in the preview's hold.
                            synchronized (engine) {
                                var now = engine.sessionFor(splitOwner);
                                if (token == panel.ownerToken && splitOwner.equals(targetId()) && now != null
                                        && splittableSplit(now.lookup(identifier), splitItem, splitTotal))
                                    preview = Ledger.splitPreview(engine, splitOwner, identifier, splitItem, keep, now());
                            }
                            if (preview == null) {
                                panel.shell.tell("Not split", msg("entryChanged"), true); return;
                            }
                            // Owner 1.1: the split shows its Net preview first, like every other
                            // correction.
                            previewed.accept(new long[] {splitItem, keep, splitTotal}, preview);
                        });
    }

    public void applySplit(String id, long[] split, long previewRevision) {
        String owner = correctionTarget();
        if (owner.isEmpty()) return;
        Object token = panel.ownerToken;
        mutate(() -> {
                    // The sheet may be stale: re-check the session and the exact receipt before
                    // mutating.
                    var now = engine.sessionFor(owner);
                    Transaction current = now == null || !owner.equals(targetId()) ? null : now.lookup(id);
                    String why = engine.revision() != previewRevision ? msg("changed")
                                    : !splittableSplit(current, (int) split[0], split[2]) ? msg("entryChanged")
                                    : engine.splitItem(owner, id, (int) split[0], split[1], "Ledger split") ? null
                                    : msg("splitApplied");
                    if (why != null) later(token, () -> panel.shell.tell("Not split", why, true));
                });
    }

    /** One item kind only, and the quantity captured at the prompt is still exact. */
    static boolean splittableSplit(Transaction transaction, int id, long total) {
        if (transaction == null) return false; int found = -1;
        long sum = 0;
        for (Flow flow : transaction.flows()) {
            if (flow.quantity <= 0) continue; if (found == -1) found = flow.item;
            else if (found != flow.item) return false; sum += flow.quantity;
        }
        return found == id && sum == total;
    }

    String menuTarget = "";

    /** Pins an open mutation menu; the callback re-checks it against the live correction target. */
    public String pinMenuTarget() {
        menuTarget = targetId(); return menuTarget;
    }

    /**
     * Owner 2026-10-01 (F01): a stale menu never mutates; scope and session are re-checked here.
     */
    boolean undoAllowed() {
        return !menuTarget.isEmpty() && menuTarget.equals(targetId());
    }

    public void undoEdit() {
        var sessionId = correctionTarget();
        undo(() -> engine.undoEdit(sessionId));
    }

    /** Pin the dispatch too: a queued callback cannot follow a new session or menu. */
    void undo(Runnable action) {
        if (!undoAllowed()) return; String target = menuTarget;
        mutate(() -> { if (target.equals(menuTarget) && undoAllowed()) action.run(); });
    }

    public void undoLast() {
        if (entry() != null && entry().scope == Ledger.Scope.CURRENT_GRIND) undo(engine::undoTransaction);
    }

    public void restoreUndo() {
        if (entry() != null && entry().scope == Ledger.Scope.CURRENT_GRIND) undo(engine::restoreUndo);
    }

    /** Previews one Review decision, confirms it with its Net change, then applies it undoably. */
    public void decide(String id, Decision decision) {
        var target = Ledger.correctionScope(engine, entry()); if (target == null) return;
        String sessionId = target.id();
        var preview = engine.previewDecision(sessionId, decision, row -> row != null && id.equals(row.transaction),
            now());
        if (preview.rowCount() != 1) {
            panel.shell.tell("Not applied", msg("refused"), true); return;
        }
        String message = LedgerPage.reviewLabel(decision) + msg("decisionNet")
                        + signed(preview.netDelta) + " gp.";
        Object owner = panel.ownerToken;
        panel.shell.confirm("Review decision", message, "Apply", () -> mutate(() -> {
                                            if (!sessionId.equals(targetId())) return;
                                            int applied = engine.applyDecision(sessionId, preview);
                                            if (applied <= 0)
                                                later(owner, () -> panel.shell.tell("Not applied",
                                                                        applied < 0 ? msg("changed")
                                                                                        : msg("refused"), true));
                                        }));
    }



    public void ate(String id) {
        var sessionId = correctionTarget();
        if (sessionId.isEmpty()) return;
        mutate(() -> {
            if (sessionId.equals(targetId()))
                engine.correctEntries(sessionId, List.of(id), Correction.COST, "Review decision: ATE");
        });
    }

    public void refresh() {
        panel.refresh();
    }
}

/**
 * Live = what is happening now (SIDEBAR_SPEC.md §3): the hero band, the target card with pace, and
 * the plain Recent list and optional category view. Components are retained between ticks so hover
 * and menus survive. The page renders a {@link Live} and holds no engine.
 */
class LivePage extends Page {
    interface Actions {
        void togglePause();

        void openLedger(Entry entry);

        /** Opens a Recent row's detail in place, with a back link to the Recent list. */
        default void openRecent(Entry entry) {
            openLedger(entry);
        }

        default void openCategory(Meaning.Table table) {}


        /** Ignore completely: the Ledger row's confirmation and Settings-list write. */
        default Runnable ignore(String label, String key, Set<String> receipts) { return null; }

        /** Hide this charge from Recent only; no confirmation, restore it in Settings. */
        default void hideCharge(String weapon) {}

        /** Hide an item from Recent and HUD+ only; the Ledger keeps the booking. */
        default void hideItem(String name) {}

        /** Prepare a correction shortcut fenced to the menu's owner and running Grind. */
        default Runnable exclude(String name, Set<String> receipts) { return null; }

        default void correct(Entry entry) {}

        /** Clicking the running Grind's name renames it. */
        default void renameGrind() {}

        /** The header target button opens the existing Targets sheet. */
        default void openTargets() {}

        /** Ends the current goal only; the run and its session keep counting. */
        default void endGoal() {}

        /** True when gameplay alone starts tracking; otherwise use the Grinds tab. */
        default boolean autoStart() {
            return true;
        }
    }


    Hero hero = new Hero();
    JPanel target = new JPanel(new BorderLayout(0, 3));
    JLabel heading = dim(""), value = label("", numbers(12f), TEXT),
        pace = dim(""), targetTime = dim("");

    /** Under the Net while Live counts fresh: the run's whole total, "Free play +420M". */
    JLabel total = dim(""),

        risk = label("", smallFont, LOSS.color);
    /** The header's right cluster: status icons, single row. */
    ThinProgressBar targetBar = new ThinProgressBar();

    Table recent = new Table("RECENT").plain(); JPanel breakdown = stack(PANEL, GAP);

    /** Loot keys stay with the status icons; GE offers sit beside the Recent title. */
    JPanel counts = transparent(new FlowLayout(RIGHT, 4, 0)), signals = transparent(new FlowLayout(RIGHT, 4, 0));

    /** Small Set-goal button in the hero status line, shown only with no goal. */
    JButton setGoal = Table.glyphButton("Set goal");

    /** Small End-goal button in the target card header, shown only with a goal. */
    JButton endGoal = Table.glyphButton("End goal");

    ImageIcon geIcon = icon(() -> ImageUtil.loadImageResource(net.runelite.client.plugins.grandexchange.GrandExchangePlugin.class, "ge_icon.png"));
    String drawnCounts = "";

    /** The RECENT empty sentence currently set; only a change forces a table rebuild. */
    String emptyRecent = msg("nothing");

    boolean alwaysPvp;

    Actions actions;

    Live shown;

    LivePage(Actions actions, Function<Integer, BufferedImage> sprites) {
        this.actions = actions; this.sprites = sprites == null ? id -> null : sprites;
        signals.add(hero.icons); signals.add(counts);
        setGoal.setForeground(ACCENT); setGoal.setToolTipText("Set goal"); named(setGoal, "Set goal");
        setGoal.addActionListener(e -> actions.openTargets()); setGoal.setVisible(false); hero.statusRight.add(setGoal);
        endGoal.addActionListener(e -> actions.endGoal());
        clickable(hero.name, "Rename Grind", actions::renameGrind);
        risk.setToolTipText(msg("risk")); hero.under.add(total); hero.under.add(risk); target.setBackground(CARD);
        pad(target, 4, 6, 5, 6);
        var head = transparent(new BorderLayout()); head.add(heading, CENTER); head.add(endGoal, EAST); target.add(head, NORTH);
        var values = stack(CARD, 1); values.add(value); values.add(targetTime);
        var line = transparent(new BorderLayout(0, 2)); line.add(values, NORTH);
        targetBar.setMaximumValue(1000); targetBar.setBackground(LINE); line.add(targetBar, CENTER); line.add(pace, SOUTH);
        target.add(line, CENTER); recent.setEmpty(msg("nothing")); breakdown.setVisible(false);
        pad(body, 0, GAP, GAP, 0); for (var part : new JComponent[] {hero, signals, target, recent, breakdown}) body.add(part);
    }

    public String id() {
        return LIVE;
    }



    void category(LedgerPage page) {
        recent.setVisible(page == null); breakdown.setVisible(page != null);
        if (page != null && breakdown.getComponentCount() == 0) {
            page.body.setBorder(null); breakdown.add(page.body);
        }
    }

    /** A new account starts each Live table on its first page. */
    void clearOwner() {
        recent.resetPage(); category(null);
    }

    void apply(Live snapshot) {
        shown = snapshot;
        boolean loggedIn = !snapshot.offline; counts(snapshot); hero.icons(statusIcons(snapshot));
        setGoal.setVisible(snapshot.goal == null && snapshot.present);
        signals.setVisible(hero.icons.getComponentCount() + counts.getComponentCount() > 0);
        hero.status(snapshot.offline ? OFF : snapshot.paused && !snapshot.idle ? REVIEW.color
                        : !snapshot.present || snapshot.idle ? OFF : GAIN.color, statusTooltip(snapshot), identityOf(snapshot), wordOf(snapshot),
                loggedIn ? actions::togglePause : null);
        // Owner 1.5.2: Risk lives off the header, so a long name keeps its room.
        total.setVisible(snapshot.fresh);
        // Clicking it shows the whole run again; a running target keeps its own session.
        total.setToolTipText((snapshot.goal == null ? msg("runTotal") : msg("runTotalTarget"))
                        + (snapshot.milestone == null ? "" : " Milestone " + compact(snapshot.milestone) + ": "
                                        + percent((double) snapshot.run / snapshot.milestone)
                                        + "."));
        total.setText((snapshot.general ? "Free play " : "Grind ") + signed(snapshot.run));
        // Owner 1.8.0: RISK counts the keys too; they are always lost on death (OSRS Wiki).
        long exposure = sum(snapshot.risk, snapshot.keyValue);
        risk.setVisible(snapshot.possible && exposure > 0); risk.setText("RISK " + compact(exposure));
        risk.setToolTipText(snapshot.keyValue > 0 ? msg("risk") + " · items " + compact(snapshot.risk)
                        + " · keys " + compact(snapshot.keyValue) : msg("risk"));
        hero.under.setVisible(total.isVisible() || risk.isVisible());
        // Nothing booked yet reads as a dash, never the font's slashed zero.
        boolean booked = snapshot.booked();
        if (snapshot.present) {
            // Owner live 2026-10-13: with a Net target the hero carries the live pair
            // ("+38.0k / 200k"), so the target card never repeats the current Net; the pair counts
            // what the aim has earned since it was set (owner live 2026-10-14) and falls back to
            // the tight form when the spaced one cannot fit the hero line.
            String heroNet = signed(snapshot.net);
            if (booked && snapshot.goal != null && !snapshot.goal.time) {
                // Owner live 2026-10-14: the pair keeps its spaces up to 12 characters; longer
                // values fall back to the tight form so it never clips.
                String spaced = signed(snapshot.goal.current) + " / " + snapshot.goal.label;
                heroNet = spaced.length() <= 12 ? spaced
                                : signed(snapshot.goal.current) + "/" + snapshot.goal.label;
            }
            hero.big(booked ? heroNet : "—",
                    // The pair's colour follows the number it shows (owner live 2026-10-14).
                    booked ? snapshot.goal != null && !snapshot.goal.time ? sign(snapshot.goal.current)
                                    : sign(snapshot.net) : DIM, exactSigned(snapshot.net) + " gp · gains "
                            + exact(snapshot.income) + (snapshot.split ? " · supplies "
                                            + exact(snapshot.supplies) + " · losses " + exact(snapshot.loss)
                                    : " · costs " + exact(snapshot.cost) + msg("splitUnavailable"))
                            + (snapshot.goal == null ? msg("clickSet") : snapshot.goal.time ? "" : " · aim "
                                                    + exactSigned(snapshot.goal.current) + " of "
                                                    + exactGp(snapshot.goal.target)),
                    rateText(snapshot.ready, snapshot.rate), snapshot.ready,
                    clock(snapshot.elapsed) + " ACTIVE");
        } else
            hero.big("—", DIM, msg("nothingTracked"), "—", false, "");
        // Owner 2026-10-01 (F12): the hero names the rate basis and the tracked-time policy.
        hero.rate.setToolTipText(snapshot.ready ? msg("gpH") : null);
        hero.clock.setToolTipText(snapshot.present ? msg("trackedActive") : null);
        hero.strips(strips(snapshot)); applyTarget(snapshot);
        var ordered = new ArrayList<Recent>();
        // GE offers still on the exchange show only as the GE count icon (owner 2026-11-03), then
        // move to Recent once they settle.
        for (var row : snapshot.recent) if (!row.open) ordered.add(row);
        var rows = new ArrayList<Row>();
        var recentTotal = new Total();
        for (var row : ordered) {
            rows.add(rowOf(row)); if (row.positive == 0 && row.negative == 0) recentTotal.add(row.net());
            else recentTotal.add(row);
        }
        // Owner 2026-10-01 (F13): the empty card says which event starts tracking, never a fake
        // start.
        String empty = snapshot.offline ? msg("trackingWaits") : !snapshot.general ? msg("nothing")
                                : actions.autoStart() ? msg("trackingStarts") : msg("pressGrind");
        if (!empty.equals(emptyRecent)) {
            emptyRecent = empty; recent.setEmpty(empty);
        }
        recent.rowTitle("RECENT", rows);
        recent.setTotal(rows.isEmpty() ? "" : signed(recentTotal.value()), sign(recentTotal.value()));
    }

    void applyTarget(Live snapshot) {
        var goal = snapshot.goal; hero.name.setFocusable(!snapshot.general && snapshot.present);
        hero.name.setToolTipText(snapshot.general ? null : "Click to rename"
                                + (identityOf(snapshot).equals(hero.name.getText()) ? ""
                                        : DOT + identityOf(snapshot)));
        target.setVisible(goal != null); endGoal.setVisible(goal != null); if (goal == null) return;
        String title;
        if (goal.time) {
            // Owner 2026-10-01 (F10): a time target reads tracked Active Time, not fabricated Net.
            title = goal.reached ? "TARGET · reached" : "TARGET"; value.setText(goal.timeDetail);
            value.setToolTipText(duration(goal.target) + " of active play"); value.setVisible(true); targetTime.setVisible(false);
        } else {
            title = "TARGET · " + goal.label + DOT + goal.progress;
            // The hero owns the live Net pair; the card never repeats it (owner live 2026-10-13).
            value.setText(""); value.setToolTipText(null); value.setVisible(false);
            boolean hasTime = goal.timeDetail != null;
            targetTime.setText(hasTime ? goal.timeDetail : ""); targetTime.setVisible(hasTime);
        }
        targetBar.setValue((int) round(goal.fraction * 1000)); targetBar.setForeground(goal.reached ? GAIN.color : ACCENT);
        // A time target's line already counts down (owner 1.5.2: said once); a Net aim's pace line
        // carries its own wording, or waits for the rate.
        String pace = goal.eta; this.pace.setText(or(pace, msg("paceOnce")));
        this.pace.setVisible(goal.eta != null || !goal.reached && goal.timeDetail == null);
        // The title shrinks before it is cut; hover keeps it whole (owner 1.5.2).
        int room = target.getWidth() - 14;
        String fitted = shrink(heading, title, smallFont, room);
        // Still too long: the card says it is a target, so the label and progress go first.
        if (!fitted.equals(title))
            fitted = shrink(heading, title.replace("TARGET · ", ""), smallFont, room);
        heading.setText(fitted); heading.setToolTipText(title);
    }

    Row rowOf(Recent row) {
        var icon = icon(row.item); Entry entry = entryFor(row);
        String key = row.id + "|" + row.receiptId;
        var menu = new ArrayList<Menu>(); menu.add(new Menu(msg("open"), () -> actions.openLedger(entry)));
        if (!row.open) {
            if (!row.receipts.isEmpty()) {
                // A grouped row removes every entry behind it (owner 2026-11-02); Review rows use the
                // same existing confirmation and Undo path instead of a silent delete.
                var exclude = actions.exclude(row.name, row.receipts);
                if (exclude != null) menu.add(new Menu(row.receipts.size() > 1
                                ? format(msg("removeAllMenu"), row.receipts.size()) : "Remove entry…", exclude));
                menu.add(new Menu("Correct…", () -> actions.correct(entry)));
            }
            boolean charge = row.cost == Ledger.Cost.CHARGES;
            // One label answers both Hide and Ignore for this row kind.
            String ignoreLabel = Kit.ignoreLabel(charge, row.cost == Ledger.Cost.SUPPLIES,
                    row.item, row.composite, row.market);
            if (!row.receipts.isEmpty()) {
                if (charge && !empty(row.target))
                    menu.add(new Menu(msg("hideChargeMenu"), () -> actions.hideCharge(row.target)));
                else if (!row.market && row.cost == null && row.value >= 0 && ignoreLabel != null)
                    menu.add(new Menu("Hide from Recent & HUD", () -> actions.hideItem(row.name)));
            }
            // Owner live 1.8.0: the Ledger row's Ignore is back on Live. Owner 2026-11-21: only
            // an ordinary item row or a charge row can carry a matching Settings key.
            if (charge || ignoreLabel != null) {
                String label = charge ? row.target : row.name;
                var ignore = actions.ignore(label, row.target, row.receipts);
                if (ignore != null) menu.add(new Menu(ignoreLabel, ignore));
            }
        }
        // Ore a failed smelt lost sits beside the ore the bars used: say which is which.
        String name = msg("failed").equals(row.label) ? row.name + " (failed)" : row.name, tip = tipOf(row);
        if (shown != null && shown.ready && numeric(row))
            tip += DOT + rate(hourly(row.net(), shown.elapsed)) + "/h";
        var drawn = new Row(key, icon, name, row.qty, valueText(row), toneOf(row),
                tip, numeric(row) ? gp(row.net()) : "", false, () -> {
                    if (row.neutral) actions.openLedger(entry); else actions.openRecent(entry);
                },
                menu); return drawn;
    }

    List<List<Cell>> strips(Live snapshot) {
        if (!snapshot.present)
            return singletonList(asList(new Cell("GAINS", "—", DIM, "", null),
                            new Cell("SUPPLY", "—", DIM, "", null), new Cell("LOSS", "—", DIM, "", null)));
        Runnable ledger = () -> actions.openLedger(Entry.current());
        var money = money(snapshot.income, snapshot.supplies, snapshot.loss, snapshot.cost, snapshot.split, ledger);
        if (snapshot.market != 0 || snapshot.pendingMarket > 0)
            money.add(new Cell("TRADE", snapshot.market == 0 ? "open" : signed(snapshot.market), MARKET,
                            msg("realizedMarket"), ledger));
        for (Cell cell : money)
            for (var table : Meaning.Table.values())
                if (table.label.equals(cell.label)) cell.open = () -> actions.openCategory(table);
        var rows = new ArrayList<List<Cell>>(singletonList(money));
        // Auto follows the dangerous zone; Always exposes recorded stats anywhere. Risk keeps
        // its independent actual-zone predicate. Skull and Protect Item remain hidden.
        if (snapshot.possible || alwaysPvp) {
            rows.add(asList(new Cell("KILLS", valueOf(snapshot.kills), GAIN, msg("kt"),
                            () -> actions.openCategory(KILL)),
                    new Cell("DEATHS", valueOf(snapshot.deaths), LOSS,
                            msg("deathView"), () -> actions.openCategory(DEATH)),
                    new Cell("BEST", snapshot.bestKill == 0 ? "—" : signed(snapshot.bestKill), GAIN,
                                        "Best kill · " + snapshot.kills + " kills · " + snapshot.deaths + " deaths", null),
                    new Cell("STREAK", valueOf(snapshot.streak), snapshot.streak > 0 ? GAIN : DIM,
                                    msg("killsSince") + snapshot.bestStreak + " this Grind", null)));
        }
        return rows;
    }

    List<Cell> statusIcons(Live snapshot) {
        var list = new ArrayList<Cell>();
        if (snapshot.reviews > 0)
            list.add(new Cell("Review", "(!)" + snapshot.reviews, REVIEW, snapshot.reviews == 1 ? msg("itemNeeds")
                                    : snapshot.reviews + msg("itemsNeed"),
                            () -> actions.openLedger(Entry.current(Audit.REVIEW, null))));
        return list;
    }

    /** Rebuilds the count icons only when a count changes, so hover survives a tick. */
    void counts(Live snapshot) {
        // The GE icon's tooltip names each open offer: "Rune platebody ×1 · Offering".
        var offers = new StringBuilder(msg("geOffers") + snapshot.pendingMarket);
        for (var row : snapshot.recent)
            if (row.open) offers.append("<br>").append(row.name).append(blank(row.qty) ? "" : " " + row.qty)
                            .append(blank(row.marketSide) ? "" : " · " + row.marketSide);
        String key = snapshot.keys + "|" + snapshot.keyValue + "|" + offers; if (key.equals(drawnCounts)) return;
        drawnCounts = key; counts.removeAll();
        Runnable pending = () -> actions.openLedger(Entry.current());
        // Owner 1.8.0: the key icon deep-links to the KILL-focused Ledger.
        Runnable keys = () -> actions.openLedger(Entry.current().live(KILL));
        var keyImage = sprites.apply(ItemID.WILDY_LOOT_KEY0);
        String keyTip = msg("lootKeys") + snapshot.keys + (snapshot.keyValue > 0
                                ? msg("lootKeysWorth") + compact(snapshot.keyValue) : "");
        var keyButton = countButton(snapshot.keys, keyImage == null ? null : new ImageIcon(keyImage),
                "key", DIM, keyTip, keys);
        if (keyButton != null) counts.add(keyButton);
        recent.setPicker(countButton(snapshot.pendingMarket, geIcon, "GE", MARKET, "<html>" + offers, pending));
        counts.setVisible(counts.getComponentCount() > 0); counts.revalidate(); counts.repaint();
    }

    JButton countButton(long n, ImageIcon image, String fallback, Tone tone, String tip, Runnable open) {
        if (n <= 0) return null;
        // A borderless button, not a mouse listener: the safety audit bans mouse-event names.
        var label = new JButton(image == null ? fallback + " " + n : valueOf(n));
        label.setFont(smallFont); label.setForeground(tone.color);
        label.setIcon(image == null || image.getIconHeight() <= 12 ? image : new ImageIcon(
                                image.getImage().getScaledInstance(-1, 12, Image.SCALE_SMOOTH)));
        label.setIconTextGap(2); label.setToolTipText(tip); label.setBorder(null);
        label.setContentAreaFilled(false);
        label.setCursor(getPredefinedCursor(Cursor.HAND_CURSOR)); label.setName(fallback);
        named(label, "Open " + fallback + " details");
        label.addActionListener(e -> open.run()); return label;
    }

    static ImageIcon icon(Supplier<BufferedImage> load) {
        try {
            var image = load.get(); return image == null ? null : new ImageIcon(image);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    static Tone toneOf(Recent row) {
        if ("review".equals(row.tag)) return REVIEW; if (!numeric(row)) return DIM;
        return row.market ? MARKET : row.value >= 0 ? GAIN : row.cost == Cost.LOSS ? LOSS : SUPPLY;
    }

    static boolean numeric(Recent row) {
        return !row.neutral && !row.unknown && !"canceled".equals(row.tag)
                && (!row.market || row.known);
    }

    /** "1.93M/h" once the rate is established; never 0/h before that. */
    static String rateText(boolean established, long gpPerHour) {
        return established ? rate(gpPerHour) + "/h" : "Calculating…";
    }

    static String tipOf(Recent row) {
        var tip = new StringBuilder(row.name).append(DOT).append(metaOf(row));
        if (row.unknown) tip.append(msg("valueIncomplete"));
        if (row.market && !row.known && !row.amount)
            tip.append(msg("marketResult"));
        if (row.market && row.amount)
            tip.append(row.known ? msg("primaryValue") : msg("settlementResult"));
        if (row.entries > 1 && !metaOf(row).contains("entries"))
            tip.append(DOT).append(row.entries).append(" entries");
        return tip.toString();
    }

    /** Recent uses the canonical Result; cash evidence remains in Ledger details. */
    static String valueText(Recent row) {
        if (row.neutral) return "—"; if (row.unknown) return PRICE_PENDING;
        return "canceled".equals(row.tag) ? "Canceled" : row.market && !row.known ? "review".equals(row.tag) ? "Review" : row.marketSide.isEmpty() ? "Pending" : row.marketSide : row.market ? signed(row.net()) : worth(row.value);
    }

    /** What the row is: its state for review / unpriced rows, else action and quantity. */
    static String metaOf(Recent row) {
        if ("review".equals(row.tag)) return "Needs review"; if ("unpriced".equals(row.tag)) return "Unpriced";
        String qty = row.qty == null ? "" : DOT + row.qty;
        return !row.market && (row.label.isEmpty() || row.composite && row.name.equalsIgnoreCase(row.label)) ? string(row.qty) : row.label + qty;
    }

    /** Stable receipt identity drives Live navigation; search text stays a user-owned filter. */
    static Entry entryFor(Recent row) {
        var entry = new Entry(CURRENT_GRIND, null, null,
                // The Ledger always opens its Losses view on All (owner live 2026-10-13); the
                // row's own cost view still colours the tray and its menus.
                Cost.ALL, "", row.receiptId, row.id, null,
                row.ledgerReview ? Audit.REVIEW : null);
        return entry;
    }

    /** Current while a session window runs; plain running shows no word; exceptional states win. */
    static String wordOf(Live snapshot) {
        if (snapshot.hopping) return "RECONNECTING"; if (snapshot.offline) return "LOGGED OUT";
        if (!snapshot.present && snapshot.resumeSeconds > 0)
            return "RESUMING " + snapshot.resumeSeconds + "s";
        if (!snapshot.present) return ""; return snapshot.paused && !snapshot.idle ? "PAUSED" : snapshot.idle ? "AWAY" : snapshot.warming ? "CALIBRATING" : snapshot.fresh ? "CURRENT" : "";
    }

    /**
     * The status line names the run: a named Grind shows its name; free play shows the detected
     * activity label when there is one ("Trade"), blank otherwise (owner live 2026-10-14; the
     * 2026-10-13 retirement kept activity noise out of named runs).
     */
    static String identityOf(Live snapshot) {
        return activity(snapshot.general ? snapshot.activityLabel : snapshot.ownerLabel);
    }

    static String statusTooltip(Live snapshot) {
        String wording = snapshot.hopping ? "Reconnecting" : snapshot.offline ? msg("loggedOut")
                                : !snapshot.present ? msg("trackingClick") : snapshot.paused && !snapshot.idle
                                                ? msg("pausedClick") : snapshot.idle ? msg("waitingActivity")
                                                        : msg("liveTracking");
        return wording + (snapshot.present ? " · active " + duration(snapshot.elapsed) : "");
    }
}

/**
 * The GP Manager sidebar as a RuneLite PluginPanel: owns the GP Surface shell and the Live page,
 * reads engine state only inside {@link #refresh()} on the EDT, and asks the plugin for any domain
 * mutation through its client-thread owner.
 */
class Sidebar extends PluginPanel {
    Engine engine; Settings config;
    ItemManager itemManager; volatile SpriteManager spriteManager;

    /** Domain-mutation owner (charter V); the plugin binds the client thread, tests run direct. */
    volatile Consumer<Runnable> mutationOwner = Runnable::run;

    /** The one-time invite's close-time write; the plugin binds the real config write. */
    Runnable markInviteSeen = () -> {};

    Shell shell = new Shell(); LivePage live;
    LedgerPage ledger, cat; Entry category;
    GrindsPage plans; RaidsPage raids;
    GrindsController actions; Repository repository;
    Persistence storage;

    /**
     * The recovery origin whose toast was already presented; a per-tick refresh must not keep
     * restarting its dismiss timer. Cleared when the backend reports no recovery.
     */
    String presentedRecovery = "";

    /** The Ledger's typed context; presentation state only. */
    Entry scope = Entry.current();

    ConcurrentHashMap<Integer, BufferedImage> sprites = new ConcurrentHashMap<>();
    volatile Supplier<Risk> pvpSource = () -> Risk.NONE;

    /** HUD+ reads the same per-tick Live snapshot; null in previews and tests. */
    volatile Builder hud;

    volatile BooleanSupplier loggedInSource = () -> true;

    /** True while a world hop is in flight; presentation only. */
    volatile BooleanSupplier hoppingSource = () -> false;

    /** Preview/test seam: deterministic item sprites; null keeps the real ItemManager lookup. */
    volatile Function<Integer, BufferedImage> spriteOverride;

    /** Presentation-only loot visibility; null keeps every booked row visible. */
    volatile RecentFilter filter;

    volatile boolean active; boolean scheduled;

    /** A real change asked for the visible page to be re-read on the next drain. */
    boolean pageForced = true;

    /**
     * The revision and minute each page was last filled at. Switching back to a page whose data has
     * not changed shows its existing rows instead of re-reading and rebuilding them.
     */
    Map<String, String> pageKeys = new HashMap<>();

    volatile boolean suspended; volatile Object ownerToken = new Object();
    final Object ownerLock = new Object(); Object clearedOwner;
    Live snapshot;

    /**
     * The plugin supplies the current export/backup/recovery services; tests and previews may not.
     */
    Sidebar(Engine engine, Settings config, ItemManager items, Repository repository,
            Persistence persistence) {
        super(false); this.engine = engine; this.config = config; itemManager = items;
        this.repository = repository; storage = persistence;
        actions = new GrindsController(this); setLayout(new BorderLayout());
        setBackground(PANEL); live = new LivePage(new LiveActions(), this::sprite);
        ledger = new LedgerPage(new LedgerController(this), this::sprite);
        ledger.eatsItem = items == null ? null : id -> LedgerPage.eats(items, id);
        plans = new GrindsPage(actions); shell.addPage(live);
        shell.addPage(ledger); shell.addPage(plans); raids = new RaidsPage(this); shell.addPage(raids);
        add(shell, CENTER); shell.show(LIVE); shell.onShow = this::schedule;
        shell.sheetClosed = () -> {
            if (shell.pinned) {
                shell.pinned = false; markInviteSeen.run();
            }
        };
        shell.onGear = anchor -> actions.dataMenu().show(anchor, 0, anchor.getHeight() + 2); active = true;
    }

    /** Client-thread PvP facts (dangerous context, skull, Protect Item); presentation only. */
    void bindPvp(Supplier<Risk> source) {
        pvpSource = source == null ? () -> Risk.NONE : source;
    }

    /** HUD+ builds from this panel's per-tick snapshot, even while the sidebar is closed. */
    void bindHud(Builder builder) {
        hud = builder;
    }

    /**
     * A factory reset replaced the profile: the bound HUD+ trip starts clean, like a new profile.
     */
    void resetProfile() {
        var builder = hud;
        if (builder != null) {
            builder.resetPresentation();
            // Repaint on the next EDT pass instead of waiting up to a game tick.
            refresh();
        }
    }

    /** Whether the client is logged in; previews and tests stay logged in. */
    void bindLoggedIn(BooleanSupplier source) {
        loggedInSource = source == null ? () -> true : source;
    }

    /** Binds the transient hop signal; presentation only. */
    void bindHopping(BooleanSupplier source) {
        hoppingSource = source == null ? () -> false : source;
    }

    /**
     * The current loot visibility decision (the existing filter authority, bound by the plugin).
     * Presentation only: hidden rows stay booked, accounted and queryable; nothing here values.
     */
    void bindFilter(RecentFilter source) {
        filter = source; refresh();
    }

    /**
     * Coalesced refresh after a real change (an action, a booking, a setting): the visible page is
     * re-read. Safe from any thread and never blocks the caller.
     */
    void refresh() {
        if (isEventDispatchThread()) {
            pageForced = true; schedule(); return;
        }
        invokeLater(this::refresh);
    }

    /**
     * The plugin's per-game-tick pulse. Live values update in place; another visible page is
     * re-read only when the engine revision or the minute changed, so its rows (and any menu open
     * on them) are not rebuilt every tick.
     */
    void tick() {
        lastTickAt = now();
        if (isEventDispatchThread()) {
            schedule(); return;
        }
        invokeLater(this::tick);
    }

    /**
     * Game ticks stop while Windows resizes the client window, so a one-second fallback keeps the
     * Live clock and rate moving; it stays quiet while ticks arrive.
     */
    volatile long lastTickAt;

    Timer clockPulse = new Timer(1000, e -> {
                        if (now() - lastTickAt > 1200) schedule();
                    });

    public void addNotify() {
        active = true; super.addNotify(); clockPulse.start();
        if (!shell.pinned && !config.discordInviteSeen()) {
            shell.sheet(msg("inviteTitle"), msg("discordInviteBody"), null, true,
                new Shell.Choice("Join", true, () -> LinkBrowser.browse(msg("discord"))),
                new Shell.Choice("Dismiss", false, () -> {}));
        }
    }

    public void removeNotify() {
        active = false; clockPulse.stop(); super.removeNotify();
    }

    void schedule() {
        if (!scheduled) {
            scheduled = true; invokeLater(this::drain);
        }
    }

    void drain() {
        scheduled = false;
        try { refreshNow(); } catch (RuntimeException ex) { shell.failed("Refresh failed", ex); }
    }

    void refreshNow() {
        boolean showing = active || isShowing(); if (!showing && hud == null) return; showPersistenceWarning();
        if (suspended) return; long now = now();
        var pvp = pvpSource.get(); if (pvp == null) pvp = Risk.NONE; String page = shell.current;
        long minute = now / 60000; String key;
        Live snapshot; Ledger book = null;
        Runs data = null; Raid.State raid = null;
        Map<String,long[]> raidMoney = null; boolean raidProgress;
        Map<Integer, Flow> bestFlows = null; Map<Integer, String> bestRunIds = null;
        // Capture the small engine inputs under one short hold; the heavy projections below use
        // their detached snapshots and never block the client thread's engine mutations.
        LiveContext context;
        synchronized (engine) {
            key = engine.revision() + ":" + minute;
            raidProgress = engine.raids.unlocked(); var boundHud = hud;
            context = new LiveContext(engine.isIdlePaused(), filter, parseGp(config.minimumDisplayedLootValue()),
                            pvp, activityLabel(), !loggedInSource.getAsBoolean(),
                            boundHud == null ? "" : boundHud.interaction, hoppingSource.getAsBoolean());
        }
        snapshot = Live.capture(engine, now, context);
        if (pageForced)
            // A setting, search or scope change can alter a page without a new revision.
            pageKeys.clear();
        boolean pageDue = showing && !key.equals(pageKeys.get(page));
        if (category != null && this.snapshot != null
                && !this.snapshot.session.equals(snapshot.session)) category = null;
        if (pageDue && LIVE.equals(page) && category != null) {
            book = Ledger.capture(engine, now, category);
            if (category.search.isEmpty()) {
                if (category.table != KILL) book.income.total = snapshot.income;
                if (category.table != DEATH) book.cost.total = category.table == COSTS_LOSS
                            ? -snapshot.loss : -snapshot.supplies;
                book.market.total = snapshot.market;
            }
        } else if (pageDue && LEDGER.equals(page)) book = Ledger.capture(engine, now, scope);
        else if (pageDue && RAIDS.equals(page)) {
            String chosen;
            synchronized (engine) {
                if (raids.selected != null && !raids.selected.equals("all") && engine.raids.find(raids.selected) == null) raids.selected = null;
                chosen = fallback(raids.selected, "all");
            }
            // One scope for the overview and its Ledger capture: the derived view is reused
            // within a revision instead of being rebuilt as null and then all.
            engine.raids.read(chosen);
            synchronized (engine) {
                raid = engine.raids.snapshot();
                for (var run : raid.runs) run.partial |= engine.raids.missing.contains(run.id); raidMoney = engine.raids.totals;
                bestFlows = engine.raids.bestFlows; bestRunIds = engine.raids.bestRunIds;
            }
            if (raids.kind == null || raids.selected != null) book = Ledger.capture(engine, now, raids.entry);
        } else if (pageDue && GRINDS.equals(page)) data = Runs.capture(engine, now);
        if (hud != null) {
            hud.update(snapshot, context::flowVisible, now);
        }
        if (!showing) return; shell.raidsAvailable(raidProgress); pageForced = false;
        this.snapshot = snapshot; live.alwaysPvp = config.pvpView() == PvpView.Always;
        live.apply(snapshot); live.category(category == null ? null : cat);
        if (raid != null)
            raids.apply(raid,raidMoney,book,now,bestFlows,bestRunIds);
        else if (book != null) (LIVE.equals(page) ? cat : ledger).apply(book);
        else if (data != null) plans.apply(data);
        shell.pages.get(page).visible(true);
        if (book != null || data != null || raid != null) pageKeys.put(page, key);
    }

    /** Reports only backend-proven recovery or save failure states; successful saves stay quiet. */
    void showPersistenceWarning() {
        if (storage == null) return; var status = storage.saveStatus(); if (status == null) return;
        if (status.isFailure()) {
            // Owner 2026-10-01 (F06): a save failure stays visible until the backend recovers.
            String detail = status.detail.isEmpty() ? status.state.name() : status.detail;
            shell.notifySticky(storage.readOnly() ? "Read-only data" : "Data not saved", detail,
                    status.retry ? "Retry" : null, status.retry ? storage::scheduleSave : null);
            return;
        }
        shell.clearSticky();
        if (empty(status.origin)) {
            presentedRecovery = ""; return;
        }
        if (status.origin.equals(presentedRecovery)) return;
        presentedRecovery = status.origin;
        shell.notify(msg("recoveredBackup"), status.origin, false, null, null);
    }

    String activityLabel() {
        var active = engine.session(); String hint = active == null ? "" : active.activity();
        return GENERAL.equalsIgnoreCase(hint) || "Magic".equalsIgnoreCase(hint) ? "" : hint;
    }

    BufferedImage sprite(int id) {
        // Owner 1.1: item icons can be turned off everywhere.
        if (!config.showItemIcons()) return null;
        if (id <= -100000) return sprites.computeIfAbsent(id, key -> fitIcon(
                ImageUtil.loadImageResource(Kit.class, "skulls/" + (-key - 100000) + ".png"), ICON_BOX));
        if (id < -1 && spriteManager != null && !sprites.containsKey(id))
            // A named spell's row shows its spellbook icon; the sprite id arrives negated.
            spriteManager.getSpriteAsync(-id, 0, image -> {
                        if (image != null) spriteLoaded(id, image);
                    });
        if (id <= 0) return sprites.get(id);
        if (spriteOverride != null) {
            var override = spriteOverride.apply(id); if (override != null) return override;
        }
        if (itemManager == null) return null; var cached = sprites.get(id); if (cached != null) return cached;
        try {
            var image = itemManager.getImage(id, 20, false);
            if (image != null) {
                sprites.put(id, image);
                // Late sprites must rebuild the rows drawn without them, not just repaint: rows
                // keep
                // the icon they were built with until the page re-applies (owner 2026-10-01).
                image.onLoaded(() -> spriteLoaded(id, image));
            }
            return image;
        } catch (RuntimeException ex) {
            // The sprite cache is unavailable (headless preview): the row keeps its item name.
            return null;
        }
    }

    /** A sprite that arrived after its row was drawn: cache it and force the rows to rebuild. */
    void spriteLoaded(int id, BufferedImage image) {
        sprites.put(id, fitIcon(image, ICON_BOX)); refresh();
    }

    void suspend() {
        Object owner;
        synchronized (ownerLock) {
            suspended = true; owner = ownerToken = new Object();
        }
        sprites.clear(); engine.clearActionEvidence(); onEdt(() -> clearOwner(owner));
    }

    /** EDT-only; a direct resume must finish its pending clear before showing this owner. */
    void clearOwner(Object owner) {
        if (owner != ownerToken || owner == clearedOwner) return; clearedOwner = owner; cancelMenus(shell);
        shell.dismiss(); scope = Entry.current(); category = null;
        if (cat != null) cat.resetOwner();
        snapshot = null; pageKeys.clear(); pageForced = true;
        shell.clearSticky(); ledger.resetOwner(); raids.open(null,null); shell.raidsAvailable(false);
        live.clearOwner(); shell.pages.values().forEach(page -> page.visible(false)); shell.show(LIVE);
    }

    void resume() {
        Object owner = ownerToken;
        onEdt(() -> {
                    if (owner != ownerToken) return; clearOwner(owner);
                    synchronized (ownerLock) {
                        if (owner != ownerToken) return; suspended = false;
                    }
                    refreshNow();
                });
    }

    static void onEdt(Runnable task) {
        if (isEventDispatchThread()) {
            task.run(); return;
        }
        invokeLater(task);
    }

    /** The Live confirmation for removing these receipts; shared with the Ledger group row. */
    Runnable exclude(String name, Set<String> receipts) {
        return exclude(name, receipts, null);
    }

    Runnable exclude(String name, Set<String> receipts, Entry scope) {
        return correctRows(name, name, receipts, false, scope);
    }

    /** Ignore completely: `label` for the question, `key` for the persisted Settings entry. */
    Runnable ignore(String label, String key, Set<String> receipts) {
        return ignore(label, key, receipts, null);
    }

    Runnable ignore(String label, String key, Set<String> receipts, Entry scope) {
        return correctRows(label, key, receipts, true, scope);
    }

    private Runnable correctRows(String name, String key, Set<String> receipts, boolean keep, Entry scope) {
        Object owner = ownerToken; Session target;
        synchronized (engine) { target = scope == null ? engine.session() : Ledger.correctionScope(engine, scope); }
        return () -> {
            if (receipts.isEmpty() ? !keep : target == null) return;
            long seen = 0, net = 0;
            if (!receipts.isEmpty()) {
                synchronized (engine) {
                    var current = scope == null ? engine.session() : Ledger.correctionScope(engine, scope);
                    if (suspended || owner != ownerToken || target != current) return; seen = engine.revision();
                    // The same saturating totals Net shows, before and after: no wrap at the extremes.
                    net = subtract(target.netAfter(receipts, null), target.metrics(0).net);
                }
            }
            boolean many = receipts.size() > 1;
            String message = many
                            ? format(keep ? msg("ignoreAll") : msg("removeAll"), receipts.size(), signed(net))
                            : format(keep ? msg("ignoreOne") : msg("removeOne"), name, signed(net));
            long revision = seen;
            shell.confirm(keep ? "Ignore item" : many ? "Remove entries" : "Remove entry", message,
                            keep ? "Ignore" : "Remove", () -> mutate(() -> {
                                if (!receipts.isEmpty()) {
                                    if (engine.revision() != revision) {
                                        onEdt(() -> shell.tell("Not applied", msg("changed"), true)); return;
                                    }
                                    if (!engine.correctEntries(target.id(), receipts, Correction.IGNORE, "Ledger correction")) {
                                        onEdt(() -> shell.tell("Not applied", msg("refused"), true)); return;
                                    }
                                }
                                var source = keep ? filter : null;
                                if (source != null) source.ignoreItem(key);
                            }));
        };
    }

    void editValue(String sessionId, String id, String partId, BooleanSupplier valid) {
        Object token = ownerToken; String name; long current; Session session;
        synchronized (engine) {
            session = engine.sessionFor(sessionId);
            var part = session == null ? null : Part.part(session.lookup(id), partId);
            if (token != ownerToken || part == null) return;
            name = part.name; current = part.value;
        }
        shell.prompt("Edit value", format(msg("valuePrompt"), name), exact(abs(current)), raw -> {
            String text = lower(raw).replace(",", "").replace("_", "").replace(" ", "");
            long next = blank(raw) || !matches("target-net", text) ? INVALID : parseGp(text);
            if (next == INVALID) { shell.tell("Not applied", msg("enterNumber"), true); return; }
            Preview preview;
            synchronized (engine) {
                if (token != ownerToken || !valid.getAsBoolean() || engine.sessionFor(sessionId) != session) return;
                preview = Ledger.valuePreview(engine, sessionId, id, partId, next, now());
            }
            if (preview == null) { shell.tell("Not applied", msg("blocked"), true); return; }
            shell.confirm("Edit value", format(msg("valueConfirm"), name, exact(next), signed(preview.change)),
                            "Apply", () -> mutate(() -> {
                                String why = engine.sessionFor(sessionId) != session || engine.revision() != preview.revision
                                        ? "changed" : engine.editValue(sessionId, id, partId, next) ? "" : "refused";
                                if (!why.isEmpty()) onEdt(() -> { if (token == ownerToken) shell.tell("Not applied", msg(why), true); });
                            }));
        });
    }

    class LiveActions implements LivePage.Actions {
        public void togglePause() {
            mutate(() -> engine.togglePause(now()));
        }

        public void openLedger(Entry entry) {
            openEntry(entry);
        }

        public Runnable exclude(String name, Set<String> receipts) {
            return Sidebar.this.exclude(name, receipts);
        }

        public Runnable ignore(String label, String key, Set<String> receipts) {
            return Sidebar.this.ignore(label, key, receipts);
        }

        public void hideCharge(String weapon) {
            if (filter != null && !empty(weapon)) {
                filter.hideCharge(weapon); shell.tell(msg("chargeHidden"), null, false);
            }
            refresh();
        }

        public void hideItem(String name) {
            if (filter != null && !blank(name)) { filter.hideItem(name); refresh(); }
        }

        public void openRecent(Entry entry) {
            showPage(entry, true);
        }

        public void correct(Entry entry) {
            openRecent(entry); refreshNow();
            if (cat.data != null && cat.data.detail != null && cat.data.detail.exact != null)
                cat.actions.showMenu("Correct entry", cat.correctActions(cat.data.detail.exact));
        }

        public void openCategory(Meaning.Table table) {
            if (category != null && category.table == table) {
                cat.actions.recent(); return;
            }
            showPage(Entry.current().live(table), false);
        }

        void showPage(Entry entry, boolean recent) {
            category = entry;
            if (cat == null) {
                cat = new LedgerPage(new LedgerController(Sidebar.this, true), Sidebar.this::sprite);
                cat.eatsItem = itemManager == null ? null : id -> LedgerPage.eats(itemManager, id);
            }
            cat.recent = recent; cat.resetOwner(); live.category(cat); refresh();
        }

        public boolean autoStart() {
            return config.autoStartSession();
        }

        public void renameGrind() {
            Session active;
            synchronized (engine) { if (!engine.customActive()) return; active = engine.session(); }
            if (active == null) return;
            shell.prompt("Rename Grind", "Grind name", active.name(),
                    name -> mutate(() -> engine.renameActive(name)));
        }

        public void openTargets() {
            Sidebar.this.actions.openTargets();
        }

        public void endGoal() {
            Sidebar.this.actions.endGoal();
        }

    }

    /** Opens the Ledger at a typed context. */
    void openEntry(Entry entry) {
        ledger.prepareEntry(); scope = entry; shell.show(LEDGER); refresh();
    }

    void mutate(Runnable domain) {
        // A newer-format profile is display-only: no sidebar action may pretend to change it.
        if (engine.readOnly()) return;
        // The change runs on the mutation owner (the client thread in the plugin); the redraw is
        // queued only after it has applied, so the sidebar never repaints the pre-click state.
        Object owner = ownerToken; if (suspended) return;
        mutationOwner.accept(() -> {
                    synchronized (engine) {
                        if (suspended || ownerToken != owner) return; domain.run();
                    }
                    // A sidebar edit (rename, targets, Start/End) saves now rather than at the next
                    // heartbeat.
                    if (storage != null) storage.scheduleSave(); refresh();
                });
    }
}

/**
 * Owns the one GP Manager NavigationButton; install is idempotent, so disable/enable cannot
 * duplicate it, and uninstall always removes exactly what install added.
 *
 * <p>Sidebar navigation and overlay registration have separate lifecycles. The icon loader never
 * returns null, so a missing image cannot silently remove the navigation button.
 */
class Nav {
    static final Logger log = LoggerFactory.getLogger(Nav.class);

    interface NavigationHost {
        void add(NavigationButton button);

        void remove(NavigationButton button);
    }

    NavigationButton button;

    /** The runtime sidebar icon; never null so the required button cannot vanish silently. */
    static BufferedImage loadIcon() {
        try (InputStream stream = Nav.class.getResourceAsStream(msg("profitManager"))) {
            var image = stream == null ? null : javax.imageio.ImageIO.read(stream); if (image != null) return image;
            log.warn(msg("gpManagerIcon"));
        } catch (IOException ex) {
            log.warn(msg("iconResource"), ex);
        }
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }

    static NavigationHost toolbarHost(ClientToolbar toolbar) {
        return toolbar == null ? null : new NavigationHost() {
            public void add(NavigationButton navigationButton) {
                toolbar.addNavigation(navigationButton);
            }

            public void remove(NavigationButton navigationButton) {
                toolbar.removeNavigation(navigationButton);
            }
        };
    }

    /**
     * @return true when this call installed the button (host, panel and icon present).
     */
    synchronized boolean install(NavigationHost navigation, PluginPanel panel, BufferedImage icon) {
        if (button != null || navigation == null || panel == null || icon == null) return false;
        var next = NavigationButton.builder().tooltip("GP Manager").icon(icon).priority(5).panel(panel)
                        .build();
        navigation.add(next); button = next; return true;
    }

    synchronized void uninstall(NavigationHost navigation) {
        if (button != null && navigation != null) navigation.remove(button); button = null;
    }


}

/**
 * Grinds = management (SIDEBAR_SPEC.md §3): one section per Activity with its header and GRINDS
 * table, then All time. There is no per-run detail card and no sub-page. The page renders a {@link Grinds} and holds no engine.
 */
class GrindsPage extends Page {
    interface Actions {
        /** Shows Live. */
        void back();

        void openLedger(String id);

        void endGrind();

        void startGrind(String id, String nameOverride);

        void openTargets();

        /** Opens the Session sheet for the current Free play. */
        void newSession();

        /** Ends Free play's open session row, saving a non-empty window first. */
        void endFreePlay();

        /** Opens the Start Grind sheet. */
        void newGrind();

        void editSavedGrind(String id);

        void favoriteSavedGrind(String id, boolean favorite);

        void deleteSavedGrind(String id);

        void startAgain(String id);

        void deleteHistorical(String id);

        void renameSession(String id);

        /** A past Free play run becomes Free play again (owner 1.5.2). */
        void restoreFreePlay(String id);
    }

    Actions actions;
    JPanel list = stack(PANEL, GAP);

    /** Current Activity headers only: live custom and/or paused Free play. */
    JPanel runLists = stack(CARD, 0);

    /** Every finished/saved run across Activities, newest first. */
    Table previous = new Table(msg("previous"));
    final Set<String> expandedPrevious = new HashSet<>();

    /** All time as one compact strip; hovering it gives the full breakdown. */
    JPanel overall = stack(CARD, 0);

    Runs data;

    GrindsPage(Actions actions) {
        this.actions = actions;
        for (var part : new JComponent[]{runLists, previous, overall}) list.add(part);
        pad(body, 0, GAP, GAP, 0); body.add(list);
    }

    public String id() {
        return GRINDS;
    }


    void apply(Runs next) {
        data = next;
        applyAllTime(next.overall); applySections();
        relayout(body);
    }

    // ---- sections -----------------------------------------------------------------------------
    /** Every retained session, Free play included: Net, GP/h and Active, plus the computed bests. */
    void applyAllTime(AllTime all) {
        overall.removeAll(); var title = dim("ALL TIME");
        pad(title, 3, 6, 3, 6); overall.add(title);
        overall.add(strip(List.of(new Cell("NET", signed(all.net), sign(all.net),
                                        gp(all.net), null), new Cell("GP/H",
                                        all.rate == null ? "—" : rate(all.rate), PLAIN, null, null),
                                new Cell("ACTIVE", shortMs(all.activeMillis), PLAIN,
                                        duration(all.activeMillis), null))));
        // Owner 1.8.0: the computed bests finally render - the best run's Net and the best rate.
        if (all.bestName != null) {
            overall.add(Kit.row(dim("Best: "), label(all.bestName + " " + signed(all.bestNet),
                            smallFont, sign(all.bestNet).color)));
            // P3: the rate takes its own row so the card height includes its value at 213/225.
            if (all.rateName != null)
                overall.add(Kit.row(dim("Best/h "), label(all.rateName + " " + rate(all.bestRate) + "/h", smallFont, PLAIN.color)));
        }
        overall.revalidate();
    }

    void applySections() {
        if (data == null) return;
        runLists.removeAll();
        long now = now(); var zone = or(data.zone, ZoneId.systemDefault());
        var currentTable = new Table(msg("currentBand")); int currentCount = 0; boolean hasCustom = false;
        for (var activity : data.activities) {
            for (var run : activity.runs) if (run.live || run.paused) {
                currentTable.body.add(current(activity, run)); currentCount++;
                hasCustom |= !"free".equals(activity.id);
                break;
            }
        }
        if (!hasCustom) currentTable.body.add(statusRow("○", LABEL, "", "No Grind running",
                    button("Start", true, actions::newGrind)), 0);
        currentTable.setTitle(msg("currentBand") + DOT + currentCount); runLists.add(currentTable);
        var rows = previousRows(now, zone);
        previous.rowTitle(msg("previous"), rows); previous.setVisible(!rows.isEmpty());
        runLists.revalidate(); previous.revalidate();
    }

    String activeSummary() {
        var targets = new ArrayList<String>();
        if (data.activeNetTarget != null) targets.add(targetNet(data.activeNetTarget) + " Net");
        if (data.activeTimeTarget != null) targets.add(targetTime(data.activeTimeTarget));
        return rateLine(data.ready, data.rate) + DOT + duration(data.activeMillis) + " active · "
                        + (targets.isEmpty() ? "No targets" : join(DOT, targets))
                        + (data.hasActiveLast ? " · vs last " + signed(subtract(data.activeNet, data.activeLast)) : "")
                        + (data.pace != null && data.pace.present && data.pace.available ? " · " + data.pace.line
                                        + (data.pace.second == null ? "" : " · " + data.pace.second) : "");
    }

    List<Menu> manageMenu(Plan def) {
        String id = def.id();
        return asList(new Menu("Edit…", () -> actions.editSavedGrind(id)), new Menu(
                        def.favorite ? "Unfavourite" : "★ Favourite",
                        () -> actions.favoriteSavedGrind(id, !def.favorite)),
                new Menu("Delete…", () -> actions.deleteSavedGrind(id)));
    }

    List<Menu> activityMenu(Runs.Activity activity) {
        var def = activity.definition; if (def == null) return emptyList(); var menu = new ArrayList<Menu>();
        menu.add(new Menu("Start", () -> actions.startGrind(def.id(), null))); menu.addAll(manageMenu(def));
        return menu;
    }

    JPanel current(Runs.Activity activity, Runs.Recent currentRun) {
        int available = runLists.getWidth() > 0 ? runLists.getWidth() : 225;
        boolean custom = !"free".equals(activity.id), phase = custom && currentRun.window;
        var header = transparent(custom ? new FlowLayout(LEFT, available > 225 ? 2 : 1, 0) : null);
        if (!custom) header.setLayout(new BoxLayout(header, BoxLayout.X_AXIS));
        header.setOpaque(true); header.setBackground(CARD);
        pad(header, 3, 3, 3, custom ? 3 : 0);
        String headerName = activity.definition == null && !"free".equals(activity.id)
                        ? currentRun.name : activity.name,
                state = currentRun.paused ? msg("runState.paused")
                        : !custom && currentRun.window ? msg("current") : msg("runState.live"),
                fullName = (activity.definition != null && activity.definition.favorite ? "★ " : "") + headerName;
        var name = label(fullName, boldFont, TEXT); name.setToolTipText(headerName);
        if (custom) clickable(name, "Open Live", actions::back);
        var stateBadge = label(state, smallFont, currentRun.paused ? REVIEW.color : GAIN.color);
        long currentNet = phase ? currentRun.windowNet : currentRun.net;
        var net = label(valueText(currentNet), numbers(11.5f), sign(currentNet).color);
        net.setToolTipText(gp(currentNet));
        var span = custom ? label(clock(phase ? currentRun.windowMillis : currentRun.activeMillis), smallFont, LABEL) : null;
        var controls = row();
        if (custom) {
            JButton grind = button("Grind", actions::newSession);
            grind.setToolTipText("Grind controls"); controls.add(grind);
        } else if (currentRun.live) {
            JButton session = button("Session", actions::newSession);
            session.setToolTipText("Session controls"); controls.add(session);
        }
        if (activity.definition != null) {
            JButton menu = menuButton("···", () -> menuOf(activityMenu(activity)));
            named(menu, "Activity actions"); menu.setToolTipText("Activity actions"); controls.add(menu);
        }
        var compact = createCompoundBorder(createLineBorder(LINE), createEmptyBorder(2, 1, 2, 1));
        for (var control : controls.getComponents()) if (control instanceof JComponent) ((JComponent) control).setBorder(compact);
        int actionsWidth = controls.getComponentCount() == 0 ? 0 : controls.getPreferredSize().width + 4,
                used = 12 + stateBadge.getPreferredSize().width + 4 + net.getPreferredSize().width
                        + (span == null ? 0 : span.getPreferredSize().width + 4) + actionsWidth;
        boolean single = !custom || available > 213 && used + 12 <= available;
        int room = custom ? available - used + (single ? 0 : actionsWidth) : available - (single ? used : 12);
        name.setText(shrink(name, fullName, boldFont, max(12, room)));
        if (!custom) {
            header.add(name); header.add(Box.createHorizontalStrut(4)); header.add(stateBadge);
            header.add(Box.createHorizontalStrut(4)); header.add(net); header.add(Box.createGlue());
            if (currentRun.live) header.add(controls.getComponent(0));
        }
        else { header.add(stateBadge); header.add(name); header.add(net); header.add(span); }
        if (custom && controls.getComponentCount() > 0) header.add(controls);
        // 213 px moves the Grind actions to a second row (owner 2026-12-01).
        fit(header, single && header.getPreferredSize().width <= available ? 26 : 44);
        if (custom) {
            // The clock takes the rate slot; GP/h and the whole Grind total live in the tooltip.
            String tip = gp(currentRun.net) + DOT + activeSummary();
            header.setToolTipText(tip); name.setToolTipText(headerName + DOT + tip);
            net.setToolTipText(tip); span.setToolTipText(tip);
        }
        var section = stack(CARD, 0); section.add(header); section.setToolTipText(header.getToolTipText());
        // The current card's accent edge.
        section.setBorder(createMatteBorder(0, 2, 0, 0, ACCENT));
        if (custom) {
            // The current Grind's own hero row - state, clock and rate, with End.
            JButton end = button("End", actions::endGrind); end.setForeground(LOSS.color);
            end.setToolTipText("End this Grind");
            section.add(statusRow("●", currentRun.paused ? REVIEW.color : GAIN.color,
                            currentRun.paused ? "Paused" : "Running",
                            " " + clock(phase ? currentRun.windowMillis : currentRun.activeMillis) + DOT
                                            + rateLine(data.ready, data.rate), end));
        }
        if ("free".equals(activity.id) && currentRun.window) {
            JButton end = button("End", actions::endFreePlay); end.setForeground(LOSS.color);
            end.setToolTipText(msg("sessionEndTip"));
            section.add(statusRow("●", GAIN.color, "Session",
                    " " + clock(currentRun.windowMillis) + " · " + valueText(currentRun.windowNet), end));
        }
        section.setName(activity.id); return section;
    }

    /** The one 22 px CURRENT slot: a Grind Stop, the Start prompt, or Free play's End. */
    JPanel statusRow(String mark, Color color, String title, String detail, JButton action) {
        var line = transparent(new BorderLayout(4, 0));
        line.add(row(label(mark, smallFont, color), label(title, boldFont, TEXT), dim(detail)), CENTER);
        line.add(action, EAST); fit(line, 22); return line;
    }

    List<Row> previousRows(long now, ZoneId zone) {
        var runs = new ArrayList<Runs.Recent>();
        for (var activity : data.activities) {
            if (activity.archived) continue;
            for (var run : activity.runs) if (!run.live && !run.paused) runs.add(run);
        }
        runs.sort(comparingLong((Runs.Recent run) -> run.startedAt).reversed());
        var groups = new LinkedHashMap<String, List<Runs.Recent>>();
        for (var run : runs) groups.computeIfAbsent(run.name, key -> new ArrayList<>()).add(run);
        var rows = new ArrayList<Row>();
        for (var group : groups.entrySet()) {
            var list = group.getValue();
            if (list.size() == 1) { rows.add(previousRow(list.get(0), now, zone)); continue; }
            var latest = list.get(0); String state = latest.saved ? msg("runState.saved") : msg("runState.finished");
            String name = group.getKey(), key = "group:" + name;
            var row = new Row(key, null, name + DOT + list.size(), state, valueText(latest.net),
                            sign(latest.net), name + DOT + list.size() + " runs" + DOT
                                            + contextLine(latest, now, zone) + DOT + state,
                            gp(latest.net), false, () -> {
                                if (!expandedPrevious.remove(name)) expandedPrevious.add(name); applySections();
                            }, runMenu(latest));
            row.fitName = true; rows.add(row);
            if (expandedPrevious.contains(name)) for (var run : list) rows.add(previousRow(run, now, zone));
        }
        return rows;
    }

    Row previousRow(Runs.Recent run, long now, ZoneId zone) {
        var day = Instant.ofEpochMilli(run.startedAt).atZone(zone).toLocalDate();
        String when = run.name + DOT + dayLabel(day, now, zone);
        String state = run.saved ? msg("runState.saved") : msg("runState.finished");
        String tip = run.name + DOT + day + DOT + contextLine(run, now, data.zone) + DOT
                        + state;
        var row = new Row(run.session, null, when, state, valueText(run.net), sign(run.net), tip,
                        gp(run.net), false, () -> actions.openLedger(run.session), runMenu(run));
        row.fitName = true; return row;
    }

    List<Menu> runMenu(Runs.Recent run) {
        var menus = new ArrayList<Menu>();
        menus.add(new Menu(msg("open"), () -> actions.openLedger(run.session)));
        menus.add(new Menu("Rename…", () -> actions.renameSession(run.session)));
        if (!run.general) menus.add(new Menu("Start again", () -> actions.startAgain(run.session)));
        else if (!run.saved) menus.add(new Menu("Restore…", () -> actions.restoreFreePlay(run.session)));
        menus.add(new Menu("Delete…", () -> actions.deleteHistorical(run.session)));
        return menus;
    }

    // ---- text ---------------------------------------------------------------------------------
    /** Date and duration context: Today/Yesterday/date plus Active Time, never internal ids. */
    static String contextLine(Runs.Recent recent, long now, ZoneId zone) {
        var z = or(zone, ZoneId.systemDefault());
        return dayLabel(Instant.ofEpochMilli(recent.startedAt).atZone(z).toLocalDate(), now, z) + DOT
                + shortMs(recent.activeMillis);
    }

    /** Understandable signed money: explicit "0 GP" for zero, never a bare 0. */
    static String valueText(long net) {
        return net == 0 ? "0 GP" : signed(net);
    }

    static String rateLine(boolean established, long gpPerHour) {
        return established ? rate(gpPerHour) + "/h" : "—  GP/h";
    }

}

/** Grinds actions: start, save, edit, targets, history, export, backups and recovery. */
class GrindsController implements GrindsPage.Actions {
    Sidebar panel; Engine engine;
    Shell shell; Repository repository;
    Persistence storage;

    /** One bond's live price for the target form's preset; 0 hides the button (owner 1.5.0). */
    static LongSupplier bondPrice = () -> 0;

    Session session() {
        return engine.session();
    }

    GrindsController(Sidebar panel) {
        this.panel = panel; engine = panel.engine; shell = panel.shell; repository = panel.repository;
        storage = panel.storage;
    }

    void mutate(Runnable domain) {
        panel.mutate(domain);
    }

    void openEntry(Entry entry) {
        panel.openEntry(entry);
    }

    public void back() {
        shell.show(LIVE); panel.refresh();
    }

    public void openLedger(String id) {
        var active = session();
        if (active != null && active.id().equals(id)) openEntry(Entry.current());
        else {
            var history = id == null ? null : engine.saved(id);
            if (id != null && history == null) {
                shell.tell(msg("sessionGone"), null, true); return;
            }
            openEntry(new Entry(HISTORY, id, history == null ? null : history.name()));
        }
    }

    public void endGrind() {
        var ending = session(); if (ending == null || !engine.customActive()) return;
        String endedId = ending.id(), endedName = ending.name(); Object owner = panel.ownerToken;
        mutate(() -> {
                    if (session() != ending || !engine.finishCustom(now())) return;
                    var ended = engine.historyMetrics(endedId, now());
                    Runnable done = () -> {
                        if (panel.suspended || panel.ownerToken != owner) return;
                        shell.notify(endedName + " ended", ended == null ? "" : signed(ended.net), false, null, null);
                    }; Sidebar.onEdt(done);
                });
    }

    public void newSession() { sheet(); }

    void sheet() {
        var target = engine.session(); boolean custom = engine.customActive();
        var content = stack(CARD, 4);
        content.add(note(custom ? msg("grindHelp") : msg("sessionHelp"), LABEL, 110));
        var choices = new ArrayList<Shell.Choice>();
        choices.add(new Shell.Choice("Reset", true, () -> mutate(() -> {
                    if (custom) engine.resetGrind(now()); else engine.newLive(now());
                })));
        if (!custom) choices.add(new Shell.Choice("Target\u2026", false, () -> {
                    shell.close(); openTargets();
                }));
        if (engine.raids.active == null && target != null && !target.isClosed())
            choices.add(new Shell.Choice(msg("discard"), false, () -> {
            if (engine.session() != target || engine.customActive() != custom) return;
            shell.confirm(custom ? "Discard Grind?" : "Discard session?",
                    custom ? msg("discardGrind") : msg("discardSession"), msg("discard"),
                    () -> mutate(() -> {
                        if (engine.session() == target && engine.customActive() == custom)
                            engine.discardLive(now(), target);
                    }));
        }));
        shell.sheet(custom ? "Grind" : "Session", null, content, false, choices.toArray(new Shell.Choice[0]));
    }

    /** Fresh start from the gear menu: the run so far moves to Grinds history (owner 1.5.2). */
    void startFreePlayOver() {
        shell.confirm("Fresh start?", msg("freePlayOver"), "Fresh start", () -> {
                    mutate(() -> {
                        if (engine.startFreePlayOver(now()))
                            Sidebar.onEdt(() -> shell.tell("Free play kept", msg("oldRunSaved"), false));
                    }); shell.show(LIVE);
                });
    }

    public void endFreePlay() {
        mutate(() -> {
            var source = session(); Long start = source == null ? null : source.sessionStartAt;
            if (start != null) {
                var copy = engine.captureLiveSession(source, start, now());
                if (copy != null && !copy.session.transactions().isEmpty()) engine.saveLiveSession(start, copy);
            }
            engine.showWholeRun();
            engine.setTargets(null, null, now());
        }); shell.show(LIVE);
        shell.tell(msg("sessionClosed"), msg("sessionDetail"), false);
    }

    /**
     * Ends the current goal with its scope (owner 2026-12-11): a named Grind finishes behind retained
     * Free play; Free play returns to its previous whole run. A finished run and its Grind definition
     * keep their targets, and no session copy is saved.
     */
    public void endGoal() {
        mutate(() -> {
            if (engine.customActive()) engine.finishCustom(now());
            else {
                if (engine.session().targetGp() == null) engine.setMilestone(null);
                engine.setTargets(null, null, now()); engine.showWholeRun();
            }
        });
    }

    public void startGrind(String id, String nameOverride) {
        var definition = id == null ? null : engine.plan(id);
        String name = !blank(nameOverride) ? nameOverride.trim()
                        : definition == null ? "" : definition.name();
        Long net = definition == null ? null : definition.targetGp(),
            time = definition == null ? null : definition.timeTargetMillis();
        if (definition != null) id = definition.id();
        if (id != null && engine.customActive() && session() != null && id.equals(session().grindId())) {
            shell.show(LIVE); panel.refresh(); return;
        }
        startGrind(name, id, net, time);
    }

    /**
     * Start a Grind through the switch guard and show it on Live, saying Free play is kept (owner
     * 1.5.0: a fresh Grind's empty Live read as lost data).
     */
    void startGrind(String name, String id, Long net, Long time) {
        whenSwitchAllowed(name, () -> mutate(() -> {
                    if (engine.startGrind(name, id, net, time, now()))
                        Sidebar.onEdt(() -> {
                                    shell.show(LIVE); shell.tell(name + " started", msg("freePlayKept"), false);
                                });
                }));
    }

    public void openTargets() {
        var active = session(); if (active == null) return;
        var form = grindForm(null, active.targetGp(), active.timeTargetMillis());
        // Free play's milestone counts all of Free play; a target counts fresh (owner 1.5.2).
        boolean general = !engine.customActive();
        if (general) {
            form.add(dim(msg("milestoneFree")));
            picks(form, inline(form, "milestoneField", "Milestone",
                            active.milestoneGp == null ? "" : targetNet(active.milestoneGp)), "100m", "500m", "1b",
                    "2b", "5b", "Clear=");
        }
        targetSheet(msg("target"), form, "Save", (name, net, time) -> {
                    Long target = applyNet(net, active.targetGp()),
                        duration = applyTime(time, active.timeTargetMillis()),
                        milestone = applyNet(field(form, "milestoneField"), active.milestoneGp);
                    mutate(() -> {
                                engine.saveTargets(target, duration, now()); if (general) engine.setMilestone(milestone);
                            });
                });
    }

    /**
     * The one Start Grind sheet, from Live and Grinds (owner 1.5.0): your Grinds start in one
     * click, the one you are playing right now first; or a name with its targets, which becomes a
     * Grind. Owner 2026-10-01 (F22): the list is bounded to five rows with paging.
     */
    public void newGrind() {
        var active = session(); String doing = active == null || engine.customActive() ? "" : active.activity();
        if (ActivityDetector.GENERAL.equalsIgnoreCase(doing)) doing = ""; var playing = engine.grindNamed(doing);
        var saved = copied(engine.plans(false));
        saved.sort(comparing((Save.Plan plan) -> !plan.favorite));
        var content = stack(CARD, 2);
        new Paged(saved.size(), (box, from, to) -> {
                            for (var plan : saved.subList(from, to)) {
                                JButton start = button((plan.favorite ? "★ " : "") + plan.name()
                                                        + (plan == playing ? " · now" : ""), () -> {
                                                    shell.close(); startGrind(plan.id(), null);
                                                });
                                start.setHorizontalAlignment(SwingConstants.LEFT);
                                start.setToolTipText(plan.name() + " · right-click to manage");
                                start.setComponentPopupMenu(menuOf(panel.plans.manageMenu(plan)));
                                start.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22)); box.add(start);
                            }
                        }).build(content);
        if (!saved.isEmpty()) content.add(dim(msg("newone")));
        // What you are doing now names a new Grind, unless it already is one (listed first).
        var form = grindForm(playing == null ? doing : "", null, null); form.add(content, 0);
        targetSheet(msg("start"), form, "Start", (name, net, time) -> {
                            if (name.isEmpty()) return; var known = engine.grindNamed(name);
                            startGrind(known == null ? name : known.name(),
                                    known == null ? null : known.id(), applyNet(net, null),
                                    applyTime(time, null));
                        });
    }

    /**
     * One bounded choice list: at most five rows, with previous/next paging when there are more.
     * Paging refills the list box in place, so the sheet - and any typed name - is never rebuilt.
     */
    static final class Paged {
        interface Fill {
            void fill(JPanel box, int from, int to);
        }

        JPanel box = stack(CARD, 2); int total;
        Fill fill; int page;
        JButton prev = button("‹", () -> show(page - 1)), next = button("›", () -> show(page + 1));
        JLabel range = dim(""); JPanel bar = transparent(new FlowLayout(LEFT, 4, 0));

        Paged(int total, Fill fill) {
            this.total = total; this.fill = fill; bar.add(prev); bar.add(next);
            bar.add(range);
        }

        /** Adds the list (and its pager) to the sheet body and renders the first page. */
        void build(JPanel content) {
            content.add(box); if (total > 5) content.add(bar); redraw(); // Choice rows a bounded sheet list shows at once (owner 2026-10-01, F22).
        }

        void show(int requested) {
            page = clampPage(requested, pageCount(total, 5)); redraw();
        }

        void redraw() {
            box.removeAll(); int from = page * 5, to = min(total, from + 5); fill.fill(box, from, to);
            applyPager(range, prev, next, page, pageCount(total, 5), total == 0 ? ""
                                    : from + 1 + "–" + to + " of " + total);
            box.revalidate();
        }
    }

    /** Name and targets; a running run of this Grind follows the change (owner 1.5.0). */
    public void editSavedGrind(String id) {
        var definition = engine.plan(id); if (definition == null) return;
        targetSheet("Edit " + definition.name(), grindForm(definition.name(), definition.targetGp(),
                        definition.timeTargetMillis()), "Save",
                (name, net, time) -> {
                    Long target = applyNet(net, definition.targetGp()),
                        duration = applyTime(time, definition.timeTargetMillis());
                    mutate(() -> engine.updateSavedGrind(id, name, target, duration, definition.favorite));
                });
    }

    public void renameSession(String id) {
        var session = engine.saved(id); if (session == null) return;
        shell.prompt("Rename session", "Name", session.name(), name -> mutate(() -> {
            if (engine.saved(id) != session) return; session.rename(name); engine.changed();
        }));
    }

    public void favoriteSavedGrind(String id, boolean favorite) {
        var definition = engine.plan(id); if (definition == null) return;
        mutate(() -> engine.updateSavedGrind(id, definition.name(), definition.targetGp(),
                                definition.timeTargetMillis(), favorite));
    }

    public void deleteSavedGrind(String id) {
        var definition = engine.plan(id); if (definition == null) return;
        shell.confirm("Delete " + definition.name(), msg("removesMy"), "Delete",
                () -> mutate(() -> engine.deleteSavedGrind(id)));
    }

    /** Starts the run's Grind with its current setup; an older one-off run becomes a Grind. */
    public void startAgain(String id) {
        var active = session();
        Session session = empty(id) || active != null && id.equals(active.id()) ? active : engine.saved(id);
        if (session == null) return; var plan = engine.plan(session.grindId());
        if (plan == null) plan = engine.grindNamed(session.name());
        if (plan != null) startGrind(plan.id(), null);
        else startGrind(session.name(), null, session.targetGp(), session.timeTargetMillis());
    }

    public void restoreFreePlay(String id) {
        shell.confirm(msg("restorefp"), msg("restoreFreePlay"), "Restore", () -> {
                    mutate(() -> {
                        if (engine.restoreFreePlay(id, now()))
                            Sidebar.onEdt(() -> shell.tell(msg("freePlayRestored"), msg("freePlayOther"), false));
                    }); shell.show(LIVE);
                });
    }

    public void deleteHistorical(String id) {
        var session = engine.saved(id); if (session == null) return;
        shell.confirm("Delete " + session.name(), msg("removesRun"), "Delete", () -> {
                    mutate(() -> {
                        if (!engine.deleteHistory(id)) return;
                        // The deleted run is no longer a scope: never leave its empty Ledger open.
                        Entry current = panel.scope;
                        if (current != null && current.scope == HISTORY && id.equals(current.session))
                            panel.scope = Entry.current();
                    });
                });
    }

    /** The gear menu beside the tabs: profile-wide data actions, from any page. */
    JPopupMenu dataMenu() {
        var menu = new JPopupMenu();
        menu.add(item("Back up profile", storage != null && !storage.readOnly(), () -> off(() -> storage.writeBackup(now()), backup -> shell.tell(
                                msg("profileBacked"), valueOf(backup.getFileName()), false), msg("backupFailed"))));
        menu.add(item(msg("copyData"), () -> copyData()));
        menu.add(item("Discord", () -> LinkBrowser.browse(msg("discord")))); menu.addSeparator();
        Session current; Record fix;
        synchronized (engine) {
            current = session(); fix = current == null ? null : current.latestCorrection();
        }
        Object owner = panel.ownerToken;
        menu.add(item(fix == null || fix.changes().stream()
                        .allMatch(change -> change.newCorrection == Correction.IGNORE)
                        ? msg("undoRemoval") : msg("undoTip"), fix != null, () -> mutate(() -> {
                            if (owner == panel.ownerToken && session() == current
                                    && current.latestCorrection() == fix && !engine.undoEdit())
                                Sidebar.onEdt(() -> {
                                    if (owner == panel.ownerToken)
                                        shell.tell("Not applied", msg("blocked"), true);
                                });
                        })));
        menu.add(item("Set target…", session() != null, this::openTargets));
        menu.add(item("Fresh start…", session() != null && !engine.customActive(), this::startFreePlayOver));
        menu.add(item(msg("factoryReset"), storage != null, () -> factoryReset())); return menu;
    }

    /** Name (when given) and the two targets, each with its quick picks. */
    static JPanel grindForm(String name, Long net, Long time) {
        var form = stack(CARD, 2); if (name != null) inline(form, "nameField", "Name", name); long bond = bondPrice.getAsLong();
        picks(form, inline(form, "netField", "Net", net == null ? "" : targetNet(net)), "5m",
                bond > 0 ? "Bond=" + targetNet(bond) : "10m", "20m", "50m", "100m", "1b", "Clear=");
        picks(form, inline(form, "timeField", "Time", time == null ? "" : targetTime(time)), msg("timePicks").split(" "));
        return form;
    }

    /** A label beside its field (owner 1.5.0: a short, sleek target sheet). */
    static JTextField inline(JPanel form, String key, String label, String value) {
        var field = new JTextField(value); var name = dim(label);
        name.setPreferredSize(new Dimension(max(34, label.length() * 7), name.getPreferredSize().height));
        var line = transparent(new BorderLayout()); line.add(name, WEST); line.add(field); form.add(line);
        form.putClientProperty(key, field); return field;
    }

    /**
     * One-click values under a target field ("label=value" when they differ; Clear empties it). The
     * pick matching the field is lit, so the sheet shows the current target at a glance.
     */
    static void picks(JPanel form, JTextField field, String... picks) {
        var row = transparent(new GridLayout(1, 0)); pad(row, 0, 0, 2, 0); Map<JButton, String> values = new LinkedHashMap<>();
        Runnable light = () -> values.forEach((chip, value) -> chip.setForeground(
                                                value.equalsIgnoreCase(field.getText().trim()) ? ACCENT : LABEL));
        for (String pick : picks) {
            String[] part = pick.split("=", -1); String value = part[part.length - 1];
            JButton chip = button(part[0], () -> {
                                field.setText(value); light.run();
                            });
            pad(chip, 1, 0, 1, 0); chip.setContentAreaFilled(false); values.put(chip, value); row.add(chip);
        }
        field.addCaretListener(e -> light.run()); light.run(); form.add(row);
    }

    static String field(JPanel form, String key) {
        Object field = form.getClientProperty(key);
        return field instanceof JTextField ? ((JTextField) field).getText().trim() : "";
    }

    interface TargetSave {
        void save(String name, String net, String time);
    }

    /**
     * Malformed targets keep the same draft and saved-picker page open for correction.
     */
    void targetSheet(String title, JPanel form, String action, TargetSave save) {
        shell.sheet(title, null, form, false, new Shell.Choice(action, true, () -> {
                            String net = field(form, "netField"), time = field(form, "timeField");
                            if (inputsValid(net, time) && parseNet(field(form, "milestoneField"))
                                            != INVALID)
                                save.save(field(form, "nameField"), net, time);
                            else {
                                shell.tell("Targets not saved", msg("useNumber"), true); targetSheet(title, form, action, save);
                            }
                        }));
    }

    /** One Grind at a time: starting another asks to end the running one first (spec §4). */
    void whenSwitchAllowed(String nextName, Runnable start) {
        var free = engine.freePlay();
        if (free != null && free.sessionStartAt != null) {
            shell.tell(msg("endSessionFirst"), null, true); return;
        }
        if (session() == null || !engine.customActive()) {
            start.run(); return;
        }
        var now = panel.snapshot;
        String running = session().name() + (now == null ? ""
                                : " (" + signed(now.net) + ", " + clock(now.elapsed) + ")");
        // The engine never replaces a running Grind silently: Switch ends it first, then starts.
        shell.confirm("Switch Grind", "End " + running + " and start " + nextName + "?", "Switch", () -> {
                    mutate(() -> engine.finishCustom(now())); start.run();
                });
    }

    void shareSummary(Supplier<String> text) {
        try {
            copyText(text.get()); shell.tell("Summary copied", "Ready to paste.", false);
        } catch (RuntimeException failed) {
            shell.failed("Copy failed", failed);
        }
    }

    static String summary(String name, long net, long income, long cost, long supplies, long lost,
            boolean split, long elapsed) {
        return format(ROOT, msg("sessionSummary"), name, exactSigned(net), clock(elapsed),
                RateReadiness.isEstablished(elapsed) ? exact(hourly(net, elapsed)) : "Calculating…",
                exact(income), exact(cost)) + (split ? format(ROOT, msg("summaryCosts"),
                        exact(supplies), exact(lost)) : "");
    }

    /** Puts text on the local system clipboard. */
    void copyText(String text) {
        var selection = new StringSelection(text);
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
    }

    /**
     * Disk work runs on the persistence worker, never Swing's thread, so RuneLite stays responsive;
     * its result comes back on Swing's thread only while the completed account/lifecycle still owns
     * the UI. Reset may advance its own lifecycle generation during the work.
     */
    <T> void off(Callable<T> work, Consumer<T> done, String failed) {
        var worker = storage.executor(); if (worker == null) return; long request = storage.request.get();
        var owner = storage.owner;
        worker.execute(() -> {
                    try {
                        storage.busy = true; Runnable presentation;
                        long completed;
                        synchronized (storage) {
                            if (request != storage.request.get()
                                            || !Objects.equals(owner, storage.owner)) return;
                            try {
                                T result = work.call(); presentation = () -> done.accept(result);
                            } catch (Exception ex) {
                                presentation = () -> shell.failed(failed, ex);
                            }
                            // Reset legitimately advances the generation; pin its finished result.
                            completed = storage.request.get();
                        }
                        Runnable ready = presentation;
                        invokeLater(() -> {
                                    if (!storage.closing && completed == storage.request.get()
                                                    && Objects.equals(owner, storage.owner)) ready.run();
                                });
                    } finally {
                        storage.busy = false;
                    }
                });
    }

    void copyData() {
        if (repository == null) return; String path = valueOf(repository.dataDir()); copyText(path);
        shell.tell(msg("dataFolder"), path, false);
    }

    /**
     * Delete Profile (owner 1.5.2): Back up & delete writes a validated safety copy first and a
     * failed copy refuses; Delete without backup cannot be undone.
     */
    void factoryReset() {
        shell.sheet("Delete Profile", msg("resetsGp"), null, false,
                new Shell.Choice(msg("backupdel"), true, () -> resetNow(true)),
                new Shell.Choice("Delete without backup", false, () -> resetNow(false)));
    }

    /** The direct delete: one confirmation already happened in the sheet. */
    void resetNow(boolean backup) {
        off(() -> storage.factoryReset(now(), backup),
                this::reset, "Delete failed");
    }

    void reset(Persistence.Reset result) {
        // The profile was replaced: HUD+ must not keep the old trip's loot or moments.
        if (result.isApplied()) {
            panel.resetProfile();
            // The safety copy is one click from its folder (owner 2026-10-16).
            shell.notify("Profile reset", msg("freshProfile"), false, msg("copyPath"), this::copyData);
        } else
            shell.tell("Reset refused", result.getDetail(), true);
    }
}

/**
 * Grinds read model: the one Activity projection (named Grinds, Free play and Other runs), each
 * with its Live/Finished/Saved Runs. Targets and Pace are derived from canonical facts; estimates
 * never feed accounting, completion or PBs.
 */
@AllArgsConstructor
class Runs {
    /** Derived pace over canonical facts; nothing here is booked or persisted. */
    @AllArgsConstructor
    static class Pace {
        /** True when a Pace question exists at all (at least one target). */
        boolean present,

            available;
        String line, second;

        /** No target at all: there is no Pace question to answer, so no row renders. */
        static Pace none() {
            return new Pace(false, false, "", null);
        }
    }

    /**
     * Mode A/B/C pace. A: time until the Net target. B: projected Net at the Active-Time target. C:
     * both plus the required average. Unavailable evidence reads "Calculating…" instead of a
     * fabricated precision; estimates stay visually dim.
     */
    static Pace pace(Long profit, Long targetMillis, long net, boolean ready, long rate, long active) {
        if (profit == null && targetMillis == null) return Pace.none();
        if (!ready) return new Pace(true, false, "Calculating…", null);
        if (profit != null && targetMillis == null) {
            if (net >= profit) return new Pace(true, true, "Target reached", null);
            if (rate <= 0)
                // The rate is established and genuinely non-positive: an ETA would be fabricated.
                return new Pace(true, true, msg("notEarning"), null);
            long minutes = positive(round(subtract(profit, net) * 60d / rate));
            return new Pace(true, true, "~" + durationMinutes(minutes) + " remaining", null);
        }
        // A time target counts down; a projected Net only repeated GP/h (owner 1.5.2).
        long remaining = positive(targetMillis - active); String left = durationMinutes(remaining / 60000) + " left";
        if (profit == null)
            return new Pace(true, true, remaining <= 0 ? msg("timeTarget") : left, null);
        if (remaining <= 0)
            return new Pace(true, true, msg("timeTarget"), "Required average was "
                            + compact(requiredAverage(profit, net, active)) + "/h");
        long required = requiredAverage(profit, net, targetMillis);
        return new Pace(true, true, left, "Required average " + compact(required) + "/h");
    }

    static long requiredAverage(long target, long net, long byMillis) {
        return hourly(positive(subtract(target, net)), byMillis);
    }

    static String durationMinutes(long minutes) {
        return minutes < 90 ? minutes + "m" : minutes / 60 + "h " + minutes % 60 + "m";
    }

    /**
     * One Activity: a named Grind with its stable id, the built-in Free play, or the legacy Other
     * runs bucket for an unlinked run. Runs are Live, Finished or Saved snapshots; only canonical
     * runs feed Net, so a Saved copy never counts twice.
     */
    static class Activity {
        final String id, name; final Plan definition;
        final List<Recent> runs = new ArrayList<>();

        /** Hidden: the owning Plan is archived; the Activity list excludes it. */
        boolean archived;

        Activity(String id, String name, Plan definition) {
            this.id = id; this.name = name; this.definition = definition;
            archived = definition != null && definition.archived;
        }

    }

    /** One recent canonical instance, rendered with Grind language. */
    @AllArgsConstructor
    static class Recent {
        String session, name; long startedAt, net, activeMillis;

        /** A Free play run (current or reset); its Activity groups them. */
        boolean general;

        /** A read-only saved Live window; its own Activity row, never canonical money. */
        boolean saved;

        /** Derived state; window marks an open Free play session. */
        boolean live, paused, window;

        /** Open Free play session window clock and Net. */
        long windowMillis, windowNet;
    }

    long activeNet, rate; boolean ready;
    long activeMillis; Long activeNetTarget, activeTimeTarget;
    /** The active run's linked Grind's last finished Net; renders "vs last" when one exists. */
    boolean hasActiveLast; long activeLast;

    Pace pace;

    /** Every Activity for the management list, archived included; the page filter decides. */
    List<Activity> activities;

    ZoneId zone;
    AllTime overall;

    /** The All time card: every retained session (Free play included) from canonical metrics. */
    @AllArgsConstructor
    static class AllTime {
        long net, activeMillis; Long rate;
        String bestName;
        long bestNet; String rateName;
        long bestRate;
    }

    static AllTime allTime(Engine engine, long now) {
        var summary = engine.summary(); long net = 0, active = 0, best = 0, bestRate = 0;
        String bestName = null, rateName = null; var seen = new HashSet<String>();
        var sessions = copied(engine.history()); sessions.add(engine.session()); sessions.add(engine.freePlay());
        for (var session : sessions) {
            if (session == null || !seen.add(session.id())) continue; var run = summary.run(engine, session, now);
            var metrics = run.metrics; net = sum(net, metrics.net); active = sum(active, metrics.elapsed);
            if (!session.isClosed()) continue;
            if (bestName == null || run.net() > best) {
                bestName = session.name(); best = run.net();
            }
            if (run.rate != null && (rateName == null || run.rate > bestRate)) {
                rateName = session.name(); bestRate = run.rate;
            }
        }
        return new AllTime(net, active, RateReadiness.isEstablished(active) ? hourly(net, active) : null,
                bestName, best, rateName, bestRate);
    }

    static Runs capture(Engine engine, long now) {
        Money summary; Session active; List<Session> sessions; List<Saved> saved;
        List<Plan> plans; ZoneId zone;
        // The heavy folds below read only these detached inputs and the session scalars they name,
        // so the client thread is never blocked behind a whole-history presentation pass.
        synchronized (engine) {
            summary = engine.summary(); active = engine.session();
            sessions = copied(engine.sessions()); saved = copied(engine.saved);
            plans = engine.plans(true); zone = engine.timeZone();
        }
        long net = 0, rate = 0;
        boolean ready = false; long elapsed = 0;
        Long target = null, duration = null;
        if (active != null) {
            var metrics = summary.metrics(active, now); net = metrics.net;
            rate = metrics.rate; ready = RateReadiness.isEstablished(metrics.elapsed);
            elapsed = metrics.elapsed; target = active.targetGp(); duration = active.timeTargetMillis();
        }
        // The Active Time target's own window counts from when it was set (owner live 2026-10-13);
        // the displayed Active Time above stays the run's total.
        long targetWindowMillis = active == null ? 0 : active.timeWindowMillis(elapsed);
        Pace pace = pace(target, duration, active == null ? net : active.progress(net),
                        ready, rate, targetWindowMillis);
        // One read-side Activity list: every Grind, the built-in Free play and the legacy Other
        // runs bucket. The engine still owns one active Run per Activity; nothing here starts one.
        var activities = new ArrayList<Activity>(); var byId = new LinkedHashMap<String, Activity>();
        for (var definition : plans)
            ensureActivity(activities, byId, new Activity(definition.id(), definition.name(), definition));
        for (var session : sessions) {
            if (session == null) continue; var metrics = summary.run(engine, session, now).metrics;
            boolean live = session == active && !session.isClosed(),
                paused = !session.isClosed() && (!live || session.paused), linked = session.grind || session.isLinked();
            var run = new Recent(session.id(), linked ? session.name() : "Free play",
                            session.startedAt, metrics.net, metrics.elapsed, !linked, false, live, paused, false, 0, 0);
            run.window = live && session.sessionStartAt != null;
            if (run.window) { run.windowMillis = session.live(now); run.windowNet = summary.fact(session).window(session).windowMoney.net; }
            activityFor(session, activities, byId).runs.add(run);
        }
        // A Saved snapshot is its own read-only row under the same Activity; it never enters
        // recent or the canonical totals.
        for (var savedRun : saved) {
            if (savedRun == null || savedRun.session == null) continue;
            Session session = savedRun.session; var metrics = savedRun.view().metrics(session, now);
            boolean linked = session.grind || session.isLinked();
            activityFor(session, activities, byId).runs.add(new Recent(savedRun.id, session.name(),
                            session.startedAt, metrics.net, metrics.elapsed, !linked, true, false, false, false, 0, 0));
        }
        for (var activity : activities)
            activity.runs.sort(comparingLong((Recent run) -> run.startedAt).reversed());
        // The active run's own Grind, when linked: its last finished Net answers "vs last".
        boolean hasActiveLast = false; long activeLast = 0;
        if (active != null && active.isLinked()) {
            var activity = byId.get(active.grindId());
            if (activity != null) for (var run : activity.runs)
                if (!run.live && !run.saved && !run.paused) { hasActiveLast = true; activeLast = run.net; break; }
        }
        var profileZone = zone;
        return new Runs(net, rate, ready,
                elapsed, target, duration, hasActiveLast, activeLast, pace, activities,
                profileZone, allTime(engine, now));
    }

    static Activity activityFor(Session session, List<Activity> activities, Map<String, Activity> byId) {
        if (!session.grind && !session.isLinked())
            return ensureActivity(activities, byId, new Activity("free", "Free play", null));
        var plan = byId.get(session.grindId());
        return plan != null ? plan : ensureActivity(activities, byId, new Activity("other", "Other runs", null));
    }

    static Activity ensureActivity(List<Activity> activities, Map<String, Activity> byId, Activity activity) {
        var known = byId.get(activity.id); if (known != null) return known;
        activities.add(activity); byId.put(activity.id, activity); return activity;
    }
}

/**
 * Shared Grind facts: one session's run metrics and the factual target wording the Grinds pages
 * show. Nothing here books, prices, persists or feeds accounting.
 */
class History {
    /**
     * One session's shared facts: the retained summary's metrics, else the session's own
     * correction-aware totals, plus the full-session rate once established. Grinds, Grind history
     * and the All time card all read sessions through this, so the pages cannot disagree.
     */
    static class Run {
        Metrics metrics;
        Long rate;

        /** Detached metrics supplied by the revision summary; fields keep their existing names. */
        Run(Metrics metrics) {
            this.metrics = metrics;
            rate = RateReadiness.isEstablished(metrics.elapsed) ? hourly(metrics.net, metrics.elapsed) : null;
        }

        long net() {
            return metrics.net;
        }
    }
}

/**
 * One presentation law for "is this GP/h trustworthy yet". A computed rate is only meaningful once
 * the Grind has real Active Time behind it; before that the canonical number is a data-availability
 * artifact, not a rate, and every surface must render the unavailable form ("—") instead of a
 * fabricated 0/h.
 *
 * <p>The minimum window is the historical accepted value (the retired {@code RateAvailability} used
 * the same 60 seconds); it is presentation-only and never affects accounting.
 */
class RateReadiness {
    /**
     * GP/h is Net over canonical Active Time; it is shown once that Active Time reaches the floor.
     *
     * @param activeMillis Active Time of the displayed rate window
     */
    static boolean isEstablished(long active) {
        return active >= 60000L;
    }
}

/** Observed raid history; canonical receipts remain the sole financial owners. */
class Raid {
    static final List<String[]> RULES = rows("raid_history");

    static class Run extends Copy {
        String id, mode; long started, ended;
        boolean complete, claimed, partial, died, failed; Set<String> owners = new HashSet<>();
    }

    static class State extends Copy {
        List<Run> runs = new ArrayList<>(); List<Claim> claims = new ArrayList<>(); long[] clears = new long[RULES.size()];
        int seen; String death;
        Map<Integer, Long> supplies = nums();
    }

    static class Claim extends Copy {
        String id; int chest; int[] epoch;
        Map<Integer, Long> remaining = linkedMap(); boolean observed;
    }

    @AllArgsConstructor
    static class Sample {
        int kind; boolean inside;
        String mode; int[] counters;
    }

    final Engine engine; State state = new State();
    Run active; Sample[] previous = new Sample[RULES.size()];
    int absent, absentTick = -1; long revision = -1;
    String selected; Map<String, long[]> totals = new HashMap<>();
    Set<String> missing = new HashSet<>(); Saved view;
    /** Best positive flow per family kind (transient read-model, not saved). */
    Map<Integer, Flow> bestFlows = new HashMap<>();
    /** The run id the best flow came from, for recency display. */
    Map<Integer, String> bestRunIds = new HashMap<>();

    Raid(Engine engine) {
        this.engine = engine;
    }

    static int kind(String id) {
        return id != null && (id.length() == 1 || id.length() == 38 && id.charAt(1) == ':')
                && id.charAt(0) >= '0' && id.charAt(0) - '0' < RULES.size() ? id.charAt(0) - '0' : -1;
    }

    Run find(String id) {
        return firstMatch(state.runs, run -> Objects.equals(id, run.id));
    }

    String activeId() {
        return active == null ? null : active.id;
    }

    void changed() {
        revision = -1; engine.changed();
    }

    Run start(int kind, String mode, long now, boolean partial) {
        var run = new Run(); run.id = kind + ":" + uuid(); run.mode = mode; run.started = now;
        run.partial = partial; state.runs.add(0, run); state.seen |= 1 << kind; changed();
        return run;
    }

    void observe(Sample sample, long now, int tick) {
        int kind = sample.kind; if (kind < 0 || kind >= RULES.size()) return; var old = previous[kind]; previous[kind] = sample;
        if (sample.inside) {
            if (active == null || kind(active.id) != kind || active.complete && old != null && !old.inside) {
                end(now); if (kind != 3 && old != null && !old.inside) state.claims.removeIf(claim -> kind(claim.id) == kind);
                active = start(kind, sample.mode, now, old == null || old.inside); prune();
            }
            absent = 0;
        }
        if (active != null && kind(active.id) == kind) {
            if (old != null && old.counters.length == sample.counters.length) {
                int count = 0; boolean invalid = false;
                for (int i = 0; i < sample.counters.length; i++) {
                    long delta = (long) sample.counters[i] - old.counters[i]; count += delta == 1 ? 1 : 0;
                    invalid |= delta != 0 && delta != 1;
                }
                if (invalid || count > 1) {
                    active.partial = true; changed();
                } else if (count == 1) complete(active, now);
            }
            if (!sample.inside && absentTick != tick) {
                absentTick = tick; if (++absent >= 3) end(now);
            }
        }
    }

    void complete(Run run, long now) {
        if (run.complete) return; run.complete = true; run.ended = now;
        int kind = kind(run.id), chest = Integer.parseInt(RULES.get(kind)[2]);
        state.claims.removeIf(item -> item.chest == chest && !run.id.equals(item.id));
        var claim = firstMatch(state.claims, item -> run.id.equals(item.id));
        if (claim == null) {
            claim = new Claim(); claim.id = run.id; claim.chest = chest; state.claims.add(claim);
        }
        claim.epoch = previous[kind].counters.clone(); changed();
    }

    void end(long now) {
        if (active == null) return; if (active.ended == 0) active.ended = now;
        active = null; absent = 0; changed();
    }

    /** Restore visibility only from retained raid identities; no attempts or money are inferred. */
    void recoverVisibility() {
        read("all");
        for (var id : totals.keySet()) state.seen |= 1 << kind(id);
    }

    boolean unlocked() {
        return state.seen != 0 || !state.runs.isEmpty() || stream(state.clears).anyMatch(n -> n > 0);
    }

    void death() {
        var sample = active == null ? null : previous[kind(active.id)];
        state.death = sample == null || sample.inside ? activeId() : null; if (state.death != null) active.died = true;
        changed();
    }

    void fee(Transaction row) {
        var run = find(state.death); if (run == null || row == null) return; for (var flow : row.flows()) flow.raid = run.id;
        run.owners.add(engine.session().id()); changed();
    }

    /** A source-confirmed dose allowance, spent first when borrowed and owned stock mix. */
    boolean supplies(List<Flow> flows, boolean use, Map<Integer, Long> loot) {
        if (!use) claim(flows, f -> byId("raid_pickaxes").containsKey(f.item), (f, q) -> engine.events.take(Inbox.RAID_STORE, -1,
                q - (f.gain() ? min(q, amount(loot, f.item)) : 0L),
                e -> e.data == state && e.x == Long.signum(f.quantity)));
        if (state.supplies.isEmpty() && engine.events.peek(Inbox.LOAN) == null) return false;
        if (!use) {
            claim(flows, Flow::gain, (flow, quantity) -> {
                long n = engine.events.take(Inbox.LOAN, flow.item,
                        quantity - min(quantity, amount(loot, flow.item)), e -> e.data == state);
                if (n > 0) {
                    state.supplies.merge(ItemVariationMapping.map(flow.item),
                            multiply(n, max(1, Verbs.dose(flow.name))), Safe::sum);
                    changed();
                }
                return n;
            });
            // A borrowed hammer removed outside a death wipe is stripped without a booking.
            claim(flows, f -> f.item == 2347 && f.cost() && !engine.death.wipePending(), (f, q) -> {
                long n = take(state.supplies, 2347, q); if (n > 0) changed(); return n;
            }); return false;
        }
        boolean applied = false;
        for (int family : copied(state.supplies.keySet())) {
            var group = matching(flows, f -> ItemVariationMapping.map(f.item) == family); long used = 0, cost = 0, vials = 0;
            for (var f : group) {
                int dose = Verbs.dose(f.name);
                used = subtract(used, multiply(f.quantity, max(1, dose))); cost = subtract(cost, f.value);
                if (dose == 1 && f.cost()) vials = sum(vials, Safe.abs(f.quantity));
            }
            long free = take(state.supplies, family, used); if (free == 0) continue; changed(); applied = true;
            var containers = nums(); containers.put(229, min(free, vials));
            claim(flows, f -> f.gain() && f.item == 229, (f, q) -> take(containers, 229, q));
            if (free == used) flows.removeAll(group);
            else {
                // Captured unit quotes and physical quantities stay exact; only paid GP remains.
                long credit = cost <= 0 ? 0 : multiply(cost, free) / used;
                for (var f : group) if (f.cost()) {
                    long n = min(credit, Safe.abs(f.value)); f.value = sum(f.value, n); credit -= n;
                }
            }
        }
        return applied;
    }

    void received(String id, Session owner, long now) {
        var run = find(id);
        if (run == null) {
            run = start(kind(id), "Partial capture", now, true); run.id = id; prune();
        }
        run.complete = true; run.claimed = true; if (run.ended == 0) run.ended = now;
        run.owners.add(owner.id()); changed();
    }

    void logout(long now) {
        if (active != null) active.partial = true; end(now); restore(snapshot());
    }

    void restore(State saved) {
        state = copy(saved); active = null; previous = new Sample[RULES.size()]; absent = 0;
        absentTick = -1; if (state.runs == null) state.runs = new ArrayList<>();
        state.runs.removeIf(run -> run == null || kind(run.id) < 0 || run.id.length() != 38 || run.started <= 0);
        state.seen &= (1 << RULES.size()) - 1;
        for (var run : state.runs) {
            state.seen |= 1 << kind(run.id); if (run.owners == null) run.owners = new HashSet<>();
            if (run.ended == 0) {
                run.ended = run.started; run.partial = true;
            }
        }
        if (state.claims == null) state.claims = new ArrayList<>();
        state.claims.removeIf(claim -> claim == null || kind(claim.id) < 0 || claim.epoch == null || claim.remaining == null
                || claim.chest != Integer.parseInt(RULES.get(kind(claim.id))[2]));
        for (var claim : state.claims) claim.remaining = cash(claim.remaining);
        state.clears = state.clears == null ? new long[RULES.size()] : copyOf(state.clears, RULES.size());
        for (int i = 0; i < RULES.size(); i++) state.clears[i] = max(0, state.clears[i]); prune(); changed();
    }

    State snapshot() {
        return copy(state);
    }

    static State copy(State saved) {
        if (saved == null) return new State(); var copy = shallow(saved);
        copy.runs = list(saved.runs, run -> Copy.copy(run, next ->
                next.owners = next.owners == null ? null : new HashSet<>(next.owners)));
        copy.claims = list(saved.claims, claim -> Copy.copy(claim, next -> {
            next.epoch = next.epoch == null ? null : next.epoch.clone();
            next.remaining = next.remaining == null ? null : new LinkedHashMap<>(next.remaining);
        })); copy.supplies = positive(saved.supplies);
        copy.clears = saved.clears == null ? null : saved.clears.clone(); return copy;
    }

    void prune() {
        int count = 0; var kept = new HashSet<String>();
        var iterator = state.runs.iterator();
        while (iterator.hasNext()) {
            var run = iterator.next(); boolean pending = any(state.claims, claim -> run.id.equals(claim.id));
            if (run == active || pending || Objects.equals(run.id, state.death)
                    || ++count <= max(1, engine.config.maxHistorySessions())) kept.add(run.id);
            else {
                if (run.complete) state.clears[kind(run.id)] = sum(state.clears[kind(run.id)], 1); iterator.remove();
            }
        }
        for (var session : engine.sessions()) if (session.compactedRaids != null) {
            var next = new HashMap<String, long[]>();
            session.compactedRaids.forEach((id, money) -> add(next, kept.contains(id) ? id : Integer.toString(kind(id)), money));
            session.compactedRaids = next;
        }
    }

    static void add(Map<String, long[]> values, String id, long[] money) {
        if (kind(id) < 0 || money == null || money.length != 2 || money[0] < 0 || money[1] < 0) return;
        var total = values.computeIfAbsent(id, key -> new long[2]);
        for (int i = 0; i < 2; i++) total[i] = sum(total[i], money[i]);
    }

    static void compact(Session session, Transaction row) {
        for (var flow : row.flows()) if (flow != null && kind(flow.raid) >= 0) {
            if (session.compactedRaids == null) session.compactedRaids = new HashMap<>(); var money = Accounting.flow(row, flow);
            add(session.compactedRaids, flow.raid, new long[] {money.income, money.cost});
        }
    }

    static Map<String, long[]> copyMoney(Map<String, long[]> source) {
        if (source == null) return null; var copy = new HashMap<String, long[]>();
        source.forEach((id, money) -> copy.put(id, money == null ? null : money.clone())); return copy;
    }

    /** One revision-scoped fold when Raids is viewed; a selected attempt reuses existing Ledger. */
    Saved read(String id) {
        Money summary; List<Session> sessions; Map<String, Map<String, long[]>> compactedRaids; State saved; long current;
        synchronized (engine) {
            current = engine.revision();
            if (revision == current && Objects.equals(id, selected)) return view;
            summary = engine.summary(); sessions = engine.sessions(); saved = snapshot();
            compactedRaids = new HashMap<>();
            for (var session : sessions) compactedRaids.put(session.id(), copyMoney(session.compactedRaids));
        }
        boolean all = "all".equals(id);
        var totals = new HashMap<String, long[]>(); var missing = new HashSet<String>();
        var bestFlows = new HashMap<Integer, Flow>(); var bestRunIds = new HashMap<Integer, String>();
        var owners = new HashSet<String>(); var derived = new Session("Raid receipts", 1, Mode.GENERAL);
        for (var session : sessions) {
            owners.add(session.id());
            var held = compactedRaids.get(session.id());
            if (held != null) held.forEach((key, money) -> {
                add(totals, key, money); if (key.length() > 1) add(totals, Integer.toString(kind(key)), money);
                if (all || Objects.equals(key, id)) {
                    derived.retainedRevenue = sum(derived.retainedRevenue, money[0]);
                    derived.retainedCosts = sum(derived.retainedCosts, money[1]); derived.compactedTransactionCount++;
                }
            });
            for (var row : summary.fact(session).transactions) {
                var flows = fresh();
                for (var flow : row.flows()) if (flow != null && kind(flow.raid) >= 0) {
                    var money = Accounting.flow(row, flow);
                    var value = new long[] {money.income, money.cost}; add(totals, flow.raid, value);
                    add(totals, Integer.toString(kind(flow.raid)), value);
                    if (money.income > 0 && (all || Objects.equals(id, flow.raid))) {
                        int family = kind(flow.raid);
                        var best = bestFlows.get(family);
                        if (best == null || flow.value > best.value) {
                            bestFlows.put(family, flow); bestRunIds.put(family, flow.raid);
                        }
                    }
                    if (all || Objects.equals(id, flow.raid)) flows.add(Copy.copy(flow));
                }
                if (!flows.isEmpty()) {
                    var copy = Copy.copy(row); copy.replaceFlows(flows); derived.transactions.add(copy);
                }
            }
        }
        for (var run : saved.runs) if (!owners.containsAll(run.owners)) missing.add(run.id);
        synchronized (engine) {
            selected = id; this.totals = totals; this.missing = missing;
            this.bestFlows = bestFlows; this.bestRunIds = bestRunIds;
            view = new Saved("raid:" + id, derived, List.of()); revision = current; return view;
        }
    }



    static Map<Integer, Long> positive(Map<Integer, Long> values) {
        return quantities(values, item -> item > 0);
    }

    /** A short-lived request only annotates already-booked canonical quantities. */
    static class Request {
        Claim claim; State owner;
        int tick; long at;
        boolean bank, inventory; Map<Integer, Long> last, proof = nums();
        Map<Transaction, Session> rows = new LinkedHashMap<>();
    }

    static class Native {
        final GpManagerPlugin plugin; final Raid history;
        Request request; List<Request> requests = new ArrayList<>();

        Native(GpManagerPlugin plugin) {
            this.plugin = plugin; history = plugin.engine.raids;
        }

        boolean ready() {
            return plugin.client != null && plugin.client.isClientThread()
                    && plugin.client.getGameState() == GameState.LOGGED_IN;
        }

        boolean live(Request request) {
            if (request == null || request.owner != history.state || !history.state.claims.contains(request.claim) || !ready()) return false;
            int tick = plugin.tick(); return tick >= request.tick && (long) tick - request.tick <= 10;
        }

        static int number(String[] row, int column) {
            return Integer.parseInt(row[column]);
        }

        Sample sample(String[] row) {
            var client = plugin.client;
            int kind = number(row, 0), slot = plugin.varbit(number(row, 7)) - (kind == 2 ? 1 : 0); boolean inside;
            if (kind == 0) inside = plugin.varbit(number(row, 6)) > 0 && slot >= 0 && plugin.varbit(number(row, 8)) > 0;
            else {
                String name = client.getLocalPlayer() == null ? null : client.getLocalPlayer().getName(),
                    member = slot < 0 || slot >= number(row, 10) ? null : client.getVarcStrValue(number(row, 9) + slot);
                inside = name != null && member != null && Text.standardize(name).equals(Text.standardize(member))
                        && Widgets.visible(client, number(row, 5) << 16)
                        && (kind == 3 ? client.getTopLevelWorldView().isInstance() && plugin.varbit(number(row, 12)) == 0
                                : kind == 2 ? client.getTopLevelWorldView().isInstance() && plugin.varbit(number(row, 8)) == 1
                                : plugin.varbit(number(row, 8)) == 2 || plugin.varbit(number(row, 8)) == 3);
            }
            int[] counters = stream(row[11].split(",")).mapToInt(Integer::parseInt).map(client::getVarpValue).toArray();
            return new Sample(kind, inside, kind == 0 ? plugin.varbit(number(row, 12)) > 0 ? "Challenge" : "Normal"
                    : kind == 2 ? "Level " + plugin.varbit(number(row, 12)) : "Observed mode", counters);
        }

        void chat(String message, long now) {
            synchronized (history.engine) {
                var run = history.active;
                if (run != null && (kind(run.id) == 2 || kind(run.id) == 3) && !run.complete
                        && message.equalsIgnoreCase("You failed to survive the " + RULES.get(kind(run.id))[1].replaceFirst("^The ", "") + ".") && ready()) {
                    run.failed = run.died = true; history.state.death = run.id;
                    if (kind(run.id) == 2) {
                        var held = plugin.containers.captureDeathOwned();
                        history.engine.armDeathReclaim(plugin.consumeTicks(), held == null ? null : held.items, emptyMap());
                    }
                    history.end(now);
                }
            }
        }

        void pulse(long now) {
            synchronized (history.engine) {
                if (!ready()) return; for (var rule : RULES) history.observe(sample(rule), now, plugin.tick());
                requests.removeIf(value -> !live(value)); if (!live(request)) request = null;
            }
        }

        Claim preview(String[] rule) {
            int kind = number(rule, 0), chest = number(rule, 2), flag = number(rule, 4);
            var container = plugin.container(chest); var sample = sample(rule);
            if (container == null || !Widgets.visible(plugin.client, number(rule, 3) << 16)
                    || (flag > 0 ? plugin.varbit(flag) == 0 : !sample.inside)) return null;
            var claim = firstMatch(history.state.claims, item -> item.chest == chest);
            if (claim != null && !Arrays.equals(claim.epoch, sample.counters)) return null;
            if (claim == null) {
                claim = new Claim();
                claim.id = history.active != null && kind(history.active.id) == kind
                        ? history.active.id : kind + ":" + uuid();
                claim.chest = chest; claim.epoch = sample.counters; history.state.claims.add(claim);
            }
            var contents = cash(plugin.counts(container)); if (!claim.observed) claim.remaining = positive(contents);
            else {
                for (var item : claim.remaining.entrySet())
                    item.setValue(min(item.getValue(), amount(contents, item.getKey())));
                claim.remaining.values().removeIf(qty -> qty <= 0);
            }
            claim.observed = true; return claim;
        }

        void menu(net.runelite.api.events.MenuOptionClicked event, long now) {
            var clicked = event.getMenuAction();
            synchronized (history.engine) {
                if (event.isConsumed()) return;
                if (live(request)) container(request.claim.chest, plugin.container(request.claim.chest));
                requests.removeIf(value -> !live(value));
                var rule = firstMatch(RULES, row -> number(row, 3) == event.getParam1() >>> 16);
                String option = lower(Text.removeTags(event.getMenuOption()), false);
                if (ready() && clicked != null && clicked.name().startsWith("GAME_OBJECT_")
                        && Signals.rule("pickaxe-store", option) && byId("raid_pickaxe_stores").containsKey(event.getId())) {
                    var move = history.engine.events.put(Inbox.RAID_STORE, -1, 1, plugin.consumeTicks(), null);
                    move.data = history.state; move.x = option.startsWith("take") ? 1 : -1;
                }
                var active = history.active;
                if (ready() && active != null && sample(RULES.get(kind(active.id))).inside
                        && Signals.rule("take-or-buy", option)) {
                    String action = clicked == null ? "" : clicked.name();
                    for (var loan : cached("raid_supplies")) {
                        int item = number(loan, 3), stock = number(loan, 4);
                        if (number(loan, 0) != kind(active.id) || !action.startsWith(loan[1])
                                || number(loan, 2) != (action.startsWith("CC_OP") ? event.getParam1() >>> 16 : event.getId())
                                || stock > 0 && !plugin.counts(plugin.container(stock)).containsKey(event.getItemId())) continue;
                        String count = option.replaceFirst("^(take|buy)-", "");
                        long n = item > 0 ? 1 : count.matches("[0-9]+") ? min(28, Charges.digits(count)) : 28;
                        item = item > 0 ? item : plugin.containers.canonical(event.getItemId());
                        if (item > 0) history.engine.events.add(Inbox.LOAN, item, n, 6, null).data = history.state;
                    }
                }
                // Only an executed reward disposition ends the current request.
                if (rule != null && Signals.rule("chest-action", option))
                    request = null;
                if (!option.startsWith("take") && !option.equals("bank-all") || rule == null || !ready()) return;
                var claim = preview(rule); if (claim == null || claim.remaining.isEmpty()) return;
                boolean bank = option.equals("bank-all"); requests.removeIf(value -> value.claim != claim);
                request = firstMatch(requests, value -> value.bank == bank);
                if (request == null) {
                    request = new Request(); request.claim = claim;
                    request.owner = history.state; request.tick = plugin.tick(); request.at = now; request.bank = bank;
                    requests.add(request);
                }
                request.last = positive(claim.remaining);
            }
        }

        void container(int id, ItemContainer container) {
            synchronized (history.engine) {
                if (id == net.runelite.api.gameval.InventoryID.INV)
                    for (var value : requests) if (live(value) && !value.bank) value.inventory = true;
                if (!live(request) || id != request.claim.chest || container == null) return; var next = cash(plugin.counts(container));
                if (any(next.entrySet(), item -> item.getValue() > amount(request.last, item.getKey()))) {
                    requests.removeIf(value -> value.claim == request.claim); request = null; return;
                }
                request.last.forEach((item, qty) -> {
                    long gone = qty - amount(next, item); if (gone > 0) request.proof.merge(item, gone, Safe::sum);
                }); request.last = next; request.claim.remaining = positive(next);
                assign(request);
            }
        }

        void booked(Transaction row, boolean bank, int chest) {
            synchronized (history.engine) {
                if (row == null || row.isTransfer() || row.original() == TRADE
                        || any(requests, value -> value.rows.containsKey(row))) return;
                var owner = history.engine.sessionHolding(row.id()); if (owner == null) return;
                for (var value : requests) if (live(value) && row.timestamp >= value.at && bank == value.bank
                        && (bank ? chest == value.claim.chest : value.inventory) && value.rows.size() < 32) {
                    value.rows.put(row, owner); assign(value); return;
                }
            }
        }

        void assign(Request request) {
            for (var entry : request.rows.entrySet()) {
                var row = entry.getKey(); var owner = entry.getValue(); if (owner.lookup(row.id()) != row) continue;
                var old = row.flows; var next = fresh();
                var proof = new HashMap<>(request.proof); boolean changed = false;
                var before = Accounting.transaction(row);
                for (var flow : old) {
                    long qty = flow == null || flow.quantity <= 0 || flow.raid != null ? 0
                            : min(flow.quantity, amount(proof, flow.item));
                    if (qty == 0) {
                        next.add(flow); continue;
                    }
                    var part = qty == flow.quantity ? Copy.copy(flow) : flow.part(qty); part.raid = request.claim.id; next.add(part);
                    if (qty < flow.quantity) next.add(flow.rest(qty)); proof.put(flow.item, proof.get(flow.item) - qty); changed = true;
                }
                if (!changed) continue; row.replaceFlows(next);
                var after = Accounting.transaction(row);
                if (before.income != after.income || before.cost != after.cost || before.included != after.included) {
                    row.replaceFlows(old); continue;
                }
                request.proof = proof; owner.dirty(); history.received(request.claim.id, owner, row.timestamp);
            }
        }
    }
}

/** Existing paged Ledger tables embedded in the selected raid, with read-only receipt details. */
class RaidsPage extends Page {
    Sidebar panel; JPanel overview = stack(PANEL, GAP), detail = stack(PANEL, GAP);
    Table history = new Table("ATTEMPTS"); LedgerPage ledger;
    Entry entry = Entry.current().withScope(HISTORY, "raid:all", "Raid receipts").live(GAINS); Integer kind;
    String selected;

    RaidsPage(Sidebar panel) {
        this.panel = panel;
        var actions = new LedgerController(panel) {
            Entry entry() {
                return RaidsPage.this.entry;
            }

            void entry(Entry next) {
                RaidsPage.this.entry = next;
            }
        }; ledger = new LedgerPage(actions, panel::sprite); ledger.noteWidth = 112;
        ledger.raid = true; ledger.income.title.setToolTipText("Saved loot entries");
        ledger.protect = action -> {
            Object owner = panel.ownerToken; return () -> { if (owner == panel.ownerToken && !panel.suspended) action.run(); };
        }; pad(ledger.body, 0, 0, 0, 0); history.setPageSize(15);
        pad(body, 0, GAP, GAP, GAP); body.add(overview); body.add(history); body.add(detail);
    }

    public String id() {
        return RAIDS;
    }



    void open(Integer kind, String id) {
        this.kind = kind; selected = id;
        entry = Entry.current().withScope(HISTORY, "raid:" + fallback(id, "all"), "Raid receipts")
                        .live(id == null ? GAINS : null);
        ledger.resetOwner(); history.resetPage(); panel.refresh();
    }

    static long net(long[] money) {
        return subtract(money[0], money[1]);
    }

    /** An ended attempt lists only as a completion or a booked raid death fee (owner 2026-11-20). */
    static boolean listed(Raid.Run run, long[] money) {
        return run.ended == 0 || run.complete || money[1] != 0;
    }

    /** Where a run stands, in the one wording both raid lists show. */
    static String statusOf(Raid.Run run) {
        return run.ended == 0 ? "In progress" : run.claimed ? "Loot received"
            : run.complete ? "Not claimed" : "Death Fee";
    }

    static long elapsed(Raid.Run run, long now) {
        return max(0, (run.ended == 0 ? now : run.ended) - run.started);
    }

    /** Completed runs plus the retained clears count for one raid family. */
    static long clears(Raid.State state, int family) {
        return state.clears[family] + state.runs.stream()
                .filter(run -> Raid.kind(run.id) == family && run.complete).count();
    }

    /** Loot lives in the table below; the summary keeps its signed total and actual death fees. */
    static KeyValue card(String title, long[] money) {
        long net = net(money); var card = new KeyValue(title);
        var value = label(signed(net), numbers(18), sign(net).color);
        value.setToolTipText(gp(net)); card.body.add(Kit.row(value));
        card.body.add(Kit.row(dim("Death fees:"), label(signed(-money[1]), smallFont, LOSS.color)));
        return card;
    }

    /** One raid or attempt row: Net on the right in its tone, the exact amount on hover. */
    static Row row(String id, String name, String detail, long[] money, String tip, Runnable open) {
        long net = net(money);
        return new Row(id, null, name, detail, signed(net), sign(net), tip, gp(net), false, open, List.of());
    }

    void apply(Raid.State state, Map<String, long[]> totals, Ledger data, long now,
            Map<Integer, Flow> bestFlows, Map<Integer, String> bestRunIds) {
        overview.removeAll(); detail.removeAll(); history.setVisible(selected == null);
        var rows = new ArrayList<Row>();
        if (kind != null || selected != null) overview.add(button(selected == null || kind == null ? msg("prevr")
                : msg("prevatt"), () -> open(selected == null ? null : kind, null)));
        if (kind == null) {
            long[] all = new long[2];
            totals.forEach((id, money) -> {
                if (id.length() == 1) for (int i = 0; i < 2; i++) all[i] = sum(all[i], money[i]);
            }); if (data != null) data.income.total = all[0];
            overview.add(card("All Time Raids", all));
            for (int i = 0; i < Raid.RULES.size(); i++) if ((state.seen & 1 << i) != 0) {
                final int raid = i; long[] money = totals.getOrDefault(Integer.toString(i), new long[2]);
                long count = clears(state, i);
                String name = Raid.RULES.get(i)[1];
                var family = card(name, money); long net = net(money);
                if (count > 0) family.body.add(Kit.row(dim("Clears " + count + " · "
                        + gp(net / max(1, count)) + "/clear")));
                var best = bestFlows.get(raid);
                if (best != null) {
                    var bestFrom = state.runs.stream().filter(run -> Objects.equals(run.id, bestRunIds.get(raid))).findFirst().orElse(null);
                    var line = Kit.row(dim("Best: "), label(best.name + " · " + gp(best.value), smallFont, GAIN.color));
                    if (bestFrom != null) {
                        long since = state.runs.stream()
                                .filter(run -> Raid.kind(run.id) == raid && run.started > bestFrom.started).count();
                        line.add(dim(since == 0 ? "this raid" : since == 1 ? "1 raid ago" : since + " raids ago"));
                    }
                    family.body.add(line);
                }
                long unclaimed = state.runs.stream()
                        .filter(run -> Raid.kind(run.id) == raid && run.complete && !run.claimed).count();
                if (unclaimed > 0) family.body.add(Kit.row(dim(unclaimed + " loot not claimed")));
                clickable(family.body, "Open " + name, () -> open(raid, null));
                overview.add(family);
            }
            if (selected == null) for (var run : state.runs) {
                int family = Raid.kind(run.id); if (family < 0) continue;
                long[] money = totals.getOrDefault(run.id, new long[2]);
                if (!listed(run, money)) continue;
                if (rows.size() >= 15) break;
                String name = Raid.RULES.get(family)[1];
                var row = row(run.id, name, statusOf(run), money,
                        name + DOT + shortMs(elapsed(run, now)) + (run.partial ? " · Partial capture" : ""),
                        () -> open(family, run.id));
                row.fitName = true; rows.add(row);
            }
        }
        if (kind != null && kind >= 0 && kind < Raid.RULES.size()
                && (state.seen & 1 << kind) != 0 && selected == null) {
            long[] money = totals.getOrDefault(Integer.toString(kind), new long[2]);
            long done = clears(state, kind);
            String name = Raid.RULES.get(kind)[1], count = "Clears " + done;
            overview.add(note(name + DOT + count + " · Net " + signed(net(money)), TEXT, 128));
        }
        for (var run : state.runs) if (kind != null && Raid.kind(run.id) == kind) {
            long[] money = totals.getOrDefault(run.id, new long[2]);
            if (!listed(run, money)) continue;
            long took = elapsed(run, now);
            String status = statusOf(run), caption = status + (run.partial ? " · Partial capture" : "");
            rows.add(row(run.id, status, shortMs(took), money, caption, () -> open(kind, run.id)));
            if (Objects.equals(run.id, selected)) {
                String title = Raid.RULES.get(kind)[1]; detail.add(note(title + DOT + run.mode, TEXT, 128));
                detail.add(note(caption, LABEL, 128)); Object owner = panel.ownerToken; detail.add(card(null, money));
                detail.add(button("Copy summary", () -> {
                    if (owner != panel.ownerToken || panel.suspended) return;
                    panel.actions.shareSummary(() -> GrindsController.summary(title + DOT + caption, net(money),
                            money[0], money[1], 0, money[1], true, took));
                }));
            }
        }
        if (data != null) {
            ledger.apply(data); (selected == null ? overview : detail).add(ledger.body());
        }
        history.rowTitle(kind == null ? "RAIDS" : "ATTEMPTS", rows); detail.setVisible(selected != null); relayout(body);
    }
}
