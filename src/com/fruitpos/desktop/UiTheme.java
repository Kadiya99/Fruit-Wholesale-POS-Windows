package com.fruitpos.desktop;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.BasicSplitPaneDivider;
import javax.swing.plaf.basic.BasicSplitPaneUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.plaf.basic.ComboPopup;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.DecimalFormat;

/**
 * Modern Material-inspired desktop theme with custom anti-aliased rounded buttons,
 * elevated cards, status pill renderers, and full Day / Night mode styling.
 */
public final class UiTheme {
    public static Color PRIMARY = new Color(0x16, 0x7A, 0x48);
    public static Color PRIMARY_HOVER = new Color(0x12, 0x65, 0x3B);
    public static Color PRIMARY_SOFT = new Color(0xE6, 0xF4, 0xEC);
    public static int buttonRadius = 10;
    public static boolean amoled = false;
    public static final Color ACCENT_TEAL = new Color(0x0D, 0x94, 0x88);
    public static final Color ACCENT_AMBER = new Color(0xD9, 0x77, 0x06);
    public static final Color ACCENT_BLUE = new Color(0x25, 0x63, 0xEB);
    public static final Color ACCENT_RED = new Color(0xDC, 0x26, 0x26);
    public static final Color ACCENT_INDIGO = new Color(0x4F, 0x46, 0xE5);

    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");

    private UiTheme() {}

    public static void applyTheme(String hexColor, int btnRadius) {
        applyTheme(hexColor, btnRadius, amoled);
    }

    public static void applyTheme(String hexColor, int btnRadius, boolean amoledMode) {
        applyTheme(hexColor, btnRadius, amoledMode, false);
    }

    public static void applyTheme(String hexColor, int btnRadius, boolean amoledMode, boolean darkMode) {
        Color base = parseHexColor(hexColor, new Color(0x16, 0x7A, 0x48));
        PRIMARY = base;
        PRIMARY_HOVER = scaleColor(base, 0.82f);
        PRIMARY_SOFT = blend(base, Color.WHITE, 0.88f);
        buttonRadius = Math.max(0, Math.min(28, btnRadius));
        amoled = amoledMode;
        try {
            UIManager.put("OptionPane.background", bg(darkMode));
            UIManager.put("Panel.background", bg(darkMode));
            UIManager.put("OptionPane.messageForeground", text(darkMode));
            UIManager.put("OptionPane.messageFont", uiFont(Font.PLAIN, 13));
        } catch (Exception ignored) {}
    }

    public static Color parseHexColor(String hex, Color fallback) {
        if (hex == null) return fallback;
        String clean = hex.trim().replace("#", "");
        if (clean.length() != 6) return fallback;
        try {
            int rgb = Integer.parseInt(clean, 16);
            return new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        } catch (Exception e) {
            return fallback;
        }
    }

    public static String toHexColor(Color c) {
        if (c == null) return "#167A48";
        return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
    }

    private static Color scaleColor(Color c, float factor) {
        int r = Math.max(0, Math.min(255, Math.round(c.getRed() * factor)));
        int g = Math.max(0, Math.min(255, Math.round(c.getGreen() * factor)));
        int b = Math.max(0, Math.min(255, Math.round(c.getBlue() * factor)));
        return new Color(r, g, b);
    }

    private static Color blend(Color a, Color b, float ratioB) {
        float ratioA = 1.0f - ratioB;
        int r = Math.max(0, Math.min(255, Math.round(a.getRed() * ratioA + b.getRed() * ratioB)));
        int g = Math.max(0, Math.min(255, Math.round(a.getGreen() * ratioA + b.getGreen() * ratioB)));
        int bl = Math.max(0, Math.min(255, Math.round(a.getBlue() * ratioA + b.getBlue() * ratioB)));
        return new Color(r, g, bl);
    }

    public static String money(double v) { return MONEY.format(v); }

    public static Color bg(boolean dark) {
        if (dark && amoled) return Color.BLACK;
        return dark ? new Color(0x0F, 0x14, 0x12) : new Color(0xF1, 0xF5, 0xF3);
    }
    public static Color sidebarBg(boolean dark) {
        if (dark && amoled) return Color.BLACK;
        return dark ? blend(PRIMARY, new Color(0x10, 0x15, 0x13), 0.86f) : scaleColor(PRIMARY, 0.62f);
    }
    public static Color sidebarHover(boolean dark) {
        if (dark && amoled) return new Color(0x16, 0x16, 0x16);
        return dark ? blend(PRIMARY, new Color(0x18, 0x22, 0x1E), 0.72f) : scaleColor(PRIMARY, 0.80f);
    }
    public static Color sidebarActive(boolean dark) {
        return dark ? scaleColor(PRIMARY, 0.90f) : PRIMARY;
    }
    public static Color selectionBg(boolean dark) {
        if (dark && amoled) return blend(PRIMARY, Color.BLACK, 0.60f);
        return dark ? blend(PRIMARY, new Color(0x18, 0x22, 0x1E), 0.55f) : blend(PRIMARY, Color.WHITE, 0.82f);
    }
    public static Color selectionFg(boolean dark) {
        return dark ? Color.WHITE : scaleColor(PRIMARY, 0.55f);
    }
    public static Color card(boolean dark) {
        if (dark && amoled) return new Color(0x09, 0x09, 0x09);
        return dark ? new Color(0x18, 0x20, 0x1C) : Color.WHITE;
    }
    public static Color cardAlt(boolean dark) {
        if (dark && amoled) return new Color(0x12, 0x12, 0x12);
        return dark ? new Color(0x1E, 0x28, 0x23) : new Color(0xF7, 0xFA, 0xF8);
    }
    public static Color inputBg(boolean dark) {
        if (dark && amoled) return new Color(0x0E, 0x0E, 0x0E);
        return dark ? new Color(0x22, 0x2D, 0x27) : Color.WHITE;
    }
    public static Color border(boolean dark) {
        if (dark && amoled) return new Color(0x28, 0x28, 0x28);
        return dark ? new Color(0x2E, 0x3C, 0x34) : new Color(0xD8, 0xE2, 0xDC);
    }
    public static Color secondaryFill(boolean dark) {
        if (dark && amoled) return new Color(0x11, 0x11, 0x11);
        return dark ? new Color(0x23, 0x2F, 0x29) : new Color(0xF8, 0xFA, 0xF9);
    }
    public static Color secondaryHover(boolean dark) {
        if (dark && amoled) return new Color(0x1E, 0x1E, 0x1E);
        return dark ? new Color(0x2D, 0x3D, 0x35) : new Color(0xE8, 0xF0, 0xEC);
    }
    public static Color text(boolean dark) { return dark ? new Color(0xEE, 0xF5, 0xF1) : new Color(0x16, 0x20, 0x1B); }
    public static Color muted(boolean dark) { return dark ? new Color(0x97, 0xA9, 0x9F) : new Color(0x5A, 0x6B, 0x62); }

    public static Font uiFont(int style, int size) {
        return new Font("Nirmala UI", style, size);
    }

    public static Font monoFont(int style, int size) {
        return new Font("Consolas", style, size);
    }

    /** Custom painted rounded button that looks sharp regardless of OS Look & Feel. */
    public static final class RoundedButton extends JButton {
        private Color fillColor;
        private Color hoverColor;
        private Color borderColor;
        private boolean hovered = false;
        private int radius;

        public RoundedButton(String text, Color fill, Color hover, Color fg, Color border, int radius) {
            super(text);
            this.fillColor = fill;
            this.hoverColor = hover;
            this.borderColor = border;
            this.radius = radius;
            setForeground(fg);
            setFont(uiFont(Font.BOLD, 13));
            setFocusPainted(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(8, 16, 8, 16));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        public void setPalette(Color fill, Color hover, Color fg, Color border) {
            this.fillColor = fill;
            this.hoverColor = hover;
            this.borderColor = border;
            setForeground(fg);
            repaint();
        }

        public void setCornerRadius(int radius) {
            this.radius = radius;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int r = radius < 0 ? buttonRadius : radius;
            Color bg = !isEnabled()
                    ? new Color(0x9C, 0xA3, 0xAF, 120)
                    : (hovered ? hoverColor : fillColor);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r);
            if (borderColor != null) {
                g2.setColor(borderColor);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, r, r);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Custom anti-aliased rounded card panel with subtle border & optional left accent stripe. */
    public static final class RoundedCard extends JPanel {
        private final Color fillColor;
        private final Color borderColor;
        private final Color accentStripe;
        private final int radius;

        public RoundedCard(boolean dark) {
            this(card(dark), border(dark), null, 14, new EmptyBorder(14, 16, 14, 16));
        }

        public RoundedCard(boolean dark, Color accentStripe) {
            this(card(dark), border(dark), accentStripe, 14, new EmptyBorder(14, 18, 14, 16));
        }

        public RoundedCard(Color fill, Color border, Color accentStripe, int radius, Border padding) {
            this.fillColor = fill;
            this.borderColor = border;
            this.accentStripe = accentStripe;
            this.radius = radius;
            setOpaque(false);
            setBorder(padding);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fillColor);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (accentStripe != null) {
                g2.setColor(accentStripe);
                g2.fillRoundRect(0, 0, 5, getHeight() - 1, 5, 5);
            }
            g2.setColor(borderColor);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static JButton primaryButton(String text) {
        return new RoundedButton(text, PRIMARY, PRIMARY_HOVER, Color.WHITE, null, -1);
    }

    public static JButton accentButton(String text, Color color) {
        return new RoundedButton(text, color, color.darker(), Color.WHITE, null, -1);
    }

    public static JButton secondaryButton(String text) {
        return secondaryButton(text, false);
    }

    public static JButton secondaryButton(String text, boolean dark) {
        return new RoundedButton(text, secondaryFill(dark), secondaryHover(dark), text(dark), border(dark), -1);
    }

    public static JButton dangerButton(String text) {
        return new RoundedButton(text, ACCENT_RED, ACCENT_RED.darker(), Color.WHITE, null, -1);
    }

    public static JPanel cardPanel(boolean dark) {
        return new RoundedCard(dark);
    }

    public static JPanel accentCardPanel(boolean dark, Color accent) {
        return new RoundedCard(dark, accent);
    }

    public static JLabel pillBadge(String text, Color bg, Color fg) {
        JLabel l = new JLabel(text) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        l.setFont(uiFont(Font.BOLD, 11));
        l.setForeground(fg);
        l.setOpaque(false);
        l.setBorder(new EmptyBorder(3, 10, 3, 10));
        return l;
    }

    public static void styleField(JTextField f, boolean dark) {
        f.setFont(uiFont(Font.PLAIN, 13));
        f.setBackground(inputBg(dark));
        f.setForeground(text(dark));
        f.setCaretColor(text(dark));
        f.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(border(dark), 1, true),
                new EmptyBorder(6, 10, 6, 10)));
    }

    public static void styleCombo(JComboBox<?> cb, boolean dark) {
        cb.setFont(uiFont(Font.PLAIN, 13));
        cb.setBackground(inputBg(dark));
        cb.setForeground(text(dark));
        cb.setOpaque(true);
        cb.setBorder(BorderFactory.createLineBorder(border(dark), 1, true));

        // Override Windows L&F native white combo painting so Dark Mode text is always crisp & readable
        cb.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton btn = new JButton() {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        g2.setColor(inputBg(dark));
                        g2.fillRect(0, 0, getWidth(), getHeight());
                        int cx = getWidth() / 2;
                        int cy = getHeight() / 2;
                        int[] xs = {cx - 4, cx + 4, cx};
                        int[] ys = {cy - 2, cy - 2, cy + 3};
                        g2.setColor(muted(dark));
                        g2.fillPolygon(xs, ys, 3);
                        g2.dispose();
                    }
                };
                btn.setPreferredSize(new Dimension(24, 24));
                btn.setBackground(inputBg(dark));
                btn.setBorder(new EmptyBorder(0, 4, 0, 6));
                btn.setFocusPainted(false);
                btn.setContentAreaFilled(false);
                btn.setOpaque(false);
                btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                return btn;
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                g.setColor(inputBg(dark));
                g.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
            }

            @Override
            protected ComboPopup createPopup() {
                BasicComboPopup popup = new BasicComboPopup(comboBox) {
                    @Override
                    protected JScrollPane createScroller() {
                        JScrollPane sc = super.createScroller();
                        sc.getViewport().setBackground(card(dark));
                        sc.setBorder(BorderFactory.createLineBorder(border(dark), 1));
                        return sc;
                    }
                };
                popup.setBorder(BorderFactory.createLineBorder(border(dark), 1));
                popup.getList().setBackground(card(dark));
                popup.getList().setForeground(text(dark));
                popup.getList().setSelectionBackground(selectionBg(dark));
                popup.getList().setSelectionForeground(selectionFg(dark));
                return popup;
            }
        });

        cb.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                JLabel l = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                l.setFont(uiFont(Font.PLAIN, 13));
                l.setOpaque(true);
                l.setBorder(new EmptyBorder(5, 10, 5, 10));
                if (!cb.isEnabled() && index == -1) {
                    l.setBackground(cardAlt(dark));
                    l.setForeground(muted(dark));
                } else if (isSelected && index >= 0) {
                    l.setBackground(selectionBg(dark));
                    l.setForeground(selectionFg(dark));
                } else {
                    l.setBackground(index == -1 ? inputBg(dark) : card(dark));
                    l.setForeground(text(dark));
                }
                return l;
            }
        });
    }

    /** Styles JTabbedPane so tab labels & backgrounds stay crisp in Day, Dark, and AMOLED modes. */
    public static void styleTabbedPane(JTabbedPane tabs, boolean dark) {
        tabs.setFont(uiFont(Font.BOLD, 13));
        tabs.setOpaque(true);
        tabs.setBackground(bg(dark));
        tabs.setForeground(text(dark));
        tabs.setUI(new BasicTabbedPaneUI() {
            @Override
            protected void installDefaults() {
                super.installDefaults();
                tabInsets = new Insets(8, 14, 8, 14);
                selectedTabPadInsets = new Insets(0, 0, 0, 0);
                tabAreaInsets = new Insets(4, 2, 0, 2);
                contentBorderInsets = new Insets(2, 0, 0, 0);
            }

            @Override
            protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex,
                                              int x, int y, int w, int h, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isSelected ? card(dark) : cardAlt(dark));
                g2.fillRoundRect(x + 2, y + 2, w - 4, h - 2, 10, 10);
                if (isSelected) {
                    g2.setColor(PRIMARY);
                    g2.fillRect(x + 6, y + h - 3, Math.max(0, w - 12), 3);
                }
                g2.dispose();
            }

            @Override
            protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex,
                                          int x, int y, int w, int h, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isSelected ? PRIMARY : border(dark));
                g2.drawRoundRect(x + 2, y + 2, w - 5, h - 2, 10, 10);
                g2.dispose();
            }

            @Override
            protected void paintText(Graphics g, int tabPlacement, Font font, FontMetrics metrics,
                                     int tabIndex, String title, Rectangle textRect, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(font);
                g2.setColor(isSelected ? text(dark) : muted(dark));
                g2.drawString(title, textRect.x, textRect.y + metrics.getAscent());
                g2.dispose();
            }

            @Override
            protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
                int width = tabPane.getWidth();
                int top = calculateTabAreaHeight(tabPlacement, runCount, maxTabHeight);
                g.setColor(border(dark));
                g.fillRect(0, top, width, 1);
            }

            @Override
            protected void paintFocusIndicator(Graphics g, int tabPlacement, Rectangle[] rects,
                                               int tabIndex, Rectangle iconRect, Rectangle textRect, boolean isSelected) {
                // Clean focus — no dotted white box
            }
        });
    }

    /** Styles JSplitPane divider to blend seamlessly with the current Day / Night background. */
    public static void styleSplitPane(JSplitPane sp, boolean dark) {
        sp.setBorder(null);
        sp.setOpaque(false);
        sp.setBackground(bg(dark));
        sp.setUI(new BasicSplitPaneUI() {
            @Override
            public BasicSplitPaneDivider createDefaultDivider() {
                return new BasicSplitPaneDivider(this) {
                    @Override
                    public void paint(Graphics g) {
                        g.setColor(bg(dark));
                        g.fillRect(0, 0, getWidth(), getHeight());
                    }
                };
            }
        });
    }

    public static JScrollPane styledScroll(JComponent view, boolean dark) {
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(BorderFactory.createLineBorder(border(dark), 1));
        sp.getViewport().setBackground(card(dark));
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    /** Applies modern spacing, zebra striping, header styling, and colored status cells to JTable. */
    public static void styleTable(JTable table, boolean dark, int... rightAlignCols) {
        table.setRowHeight(34);
        table.setFont(uiFont(Font.PLAIN, 13));
        table.setBackground(card(dark));
        table.setForeground(text(dark));
        table.setGridColor(border(dark));
        table.setShowHorizontalLines(true);
        table.setShowVerticalLines(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(selectionBg(dark));
        table.setSelectionForeground(selectionFg(dark));

        java.util.Set<Integer> rightCols = new java.util.HashSet<>();
        for (int c : rightAlignCols) rightCols.add(c);

        JTableHeader hdr = table.getTableHeader();
        hdr.setFont(uiFont(Font.BOLD, 12));
        hdr.setPreferredSize(new Dimension(hdr.getPreferredSize().width, 36));
        hdr.setBackground(cardAlt(dark));
        hdr.setForeground(muted(dark));
        hdr.setReorderingAllowed(false);
        hdr.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean isSelected, boolean hasFocus, int row, int col) {
                JLabel cell = (JLabel) super.getTableCellRendererComponent(t, val, false, false, row, col);
                cell.setOpaque(true);
                cell.setBackground(cardAlt(dark));
                cell.setForeground(muted(dark));
                cell.setFont(uiFont(Font.BOLD, 12));
                cell.setHorizontalAlignment(rightCols.contains(col) ? SwingConstants.RIGHT : SwingConstants.LEFT);
                cell.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, border(dark)),
                        new EmptyBorder(0, 10, 0, 10)));
                return cell;
            }
        });

        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean isSelected, boolean hasFocus, int row, int col) {
                JLabel cell = (JLabel) super.getTableCellRendererComponent(t, val, isSelected, hasFocus, row, col);
                cell.setBorder(new EmptyBorder(0, 10, 0, 10));
                cell.setHorizontalAlignment(rightCols.contains(col) ? SwingConstants.RIGHT : SwingConstants.LEFT);
                if (!isSelected) {
                    cell.setBackground(row % 2 == 0 ? card(dark) : cardAlt(dark));
                    String txt = val == null ? "" : val.toString();
                    if (txt.startsWith("Due:")) {
                        cell.setForeground(ACCENT_AMBER);
                        cell.setFont(uiFont(Font.BOLD, 13));
                    } else if ("Settled".equals(txt) || "Paid".equals(txt)) {
                        cell.setForeground(PRIMARY);
                        cell.setFont(uiFont(Font.BOLD, 13));
                    } else if (txt.contains("Purchased") || txt.contains("මිලදී ගත්")) {
                        cell.setForeground(ACCENT_INDIGO);
                        cell.setFont(uiFont(Font.BOLD, 12));
                    } else {
                        cell.setForeground(text(dark));
                        cell.setFont(uiFont(rightCols.contains(col) ? Font.BOLD : Font.PLAIN, 13));
                    }
                }
                return cell;
            }
        });
    }

    /** Recursively applies the active Day / Dark / AMOLED theme to all controls in a dialog form. */
    public static void styleTree(Container root, boolean dark) {
        for (Component c : root.getComponents()) {
            if (c instanceof JTextField) {
                styleField((JTextField) c, dark);
            } else if (c instanceof JComboBox<?>) {
                JComboBox<?> cb = (JComboBox<?>) c;
                styleCombo(cb, dark);
                if (cb.isEditable() && cb.getEditor().getEditorComponent() instanceof JTextField) {
                    JTextField ed = (JTextField) cb.getEditor().getEditorComponent();
                    ed.setFont(uiFont(Font.PLAIN, 13));
                    ed.setBackground(inputBg(dark));
                    ed.setForeground(text(dark));
                    ed.setCaretColor(text(dark));
                    ed.setBorder(new EmptyBorder(4, 8, 4, 8));
                }
            } else if (c instanceof JLabel) {
                JLabel l = (JLabel) c;
                l.setFont(uiFont(l.getFont().getStyle(), Math.max(12, l.getFont().getSize())));
                l.setForeground(text(dark));
            } else if (c instanceof JCheckBox) {
                c.setForeground(text(dark));
                ((JCheckBox) c).setOpaque(false);
            } else if (c instanceof JPanel && !(c instanceof RoundedCard)) {
                ((JPanel) c).setOpaque(false);
                styleTree((Container) c, dark);
            } else if (c instanceof Container && !(c instanceof JButton)) {
                styleTree((Container) c, dark);
            }
        }
    }

    /** Shows a fully themed modal form dialog matching Day / Dark / AMOLED + Theme Color + Button Shape. */
    public static boolean showThemedFormDialog(
            Component parent, String title, JPanel formPanel, boolean dark, String okLabel, String cancelLabel) {
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        JDialog dlg = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        final boolean[] accepted = {false};

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 14, 18));

        // Accent header strip
        JPanel hdr = new JPanel(new BorderLayout());
        hdr.setOpaque(false);
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(uiFont(Font.BOLD, 16));
        titleLbl.setForeground(text(dark));
        hdr.add(titleLbl, BorderLayout.WEST);
        hdr.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, PRIMARY),
                new EmptyBorder(0, 0, 8, 0)));
        root.add(hdr, BorderLayout.NORTH);

        // Styled body card
        styleTree(formPanel, dark);
        formPanel.setOpaque(false);
        JPanel bodyCard = cardPanel(dark);
        bodyCard.setLayout(new BorderLayout());
        bodyCard.add(formPanel, BorderLayout.CENTER);
        root.add(bodyCard, BorderLayout.CENTER);

        // Footer buttons
        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton cancelBtn = secondaryButton(cancelLabel, dark);
        cancelBtn.addActionListener(e -> dlg.dispose());
        JButton okBtn = primaryButton(okLabel);
        okBtn.addActionListener(e -> {
            accepted[0] = true;
            dlg.dispose();
        });
        foot.add(cancelBtn);
        foot.add(okBtn);
        root.add(foot, BorderLayout.SOUTH);

        dlg.getRootPane().setDefaultButton(okBtn);
        dlg.getRootPane().registerKeyboardAction(
                e -> dlg.dispose(),
                KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dlg.setContentPane(root);
        dlg.pack();
        Dimension pref = dlg.getPreferredSize();
        dlg.setSize(Math.max(420, Math.min(760, pref.width + 24)), Math.max(210, Math.min(680, pref.height + 12)));
        dlg.setLocationRelativeTo(owner != null ? owner : parent);
        dlg.setVisible(true);
        return accepted[0];
    }

    /** Shows a fully themed modal option picker dialog (returns chosen option index, or -1 if closed). */
    public static int showThemedOptionDialog(
            Component parent, String title, String message, boolean dark, String... options) {
        Window owner = parent instanceof Window ? (Window) parent : SwingUtilities.getWindowAncestor(parent);
        JDialog dlg = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
        final int[] result = {-1};

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(bg(dark));
        root.setBorder(new EmptyBorder(16, 18, 16, 18));

        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(uiFont(Font.BOLD, 16));
        titleLbl.setForeground(text(dark));
        titleLbl.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, PRIMARY),
                new EmptyBorder(0, 0, 8, 0)));
        root.add(titleLbl, BorderLayout.NORTH);

        JPanel msgCard = cardPanel(dark);
        msgCard.setLayout(new BorderLayout());
        JTextArea area = new JTextArea(message);
        area.setEditable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(uiFont(Font.PLAIN, 13));
        area.setForeground(text(dark));
        area.setColumns(38);
        msgCard.add(area, BorderLayout.CENTER);
        root.add(msgCard, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            JButton b;
            if (i == 0) b = primaryButton(options[i]);
            else if (i == 1 && options.length > 2) b = accentButton(options[i], ACCENT_INDIGO);
            else b = secondaryButton(options[i], dark);
            b.addActionListener(e -> {
                result[0] = idx;
                dlg.dispose();
            });
            btns.add(b);
        }
        root.add(btns, BorderLayout.SOUTH);

        dlg.getRootPane().registerKeyboardAction(
                e -> dlg.dispose(),
                KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dlg.setContentPane(root);
        dlg.pack();
        dlg.setMinimumSize(new Dimension(440, 190));
        dlg.setLocationRelativeTo(owner != null ? owner : parent);
        dlg.setVisible(true);
        return result[0];
    }

    public static void showFullAccessRequired(Component parent, DataStore store, String featureName, Runnable onActivated) {
        Strings s = store.strings();
        int choice = JOptionPane.showOptionDialog(
                parent,
                (featureName != null ? featureName + "\n\n" : "") + s.fullAccessRequired(),
                s.t("Full Access අවශ්‍යයි", "Full Access Required"),
                JOptionPane.YES_NO_OPTION,
                JOptionPane.INFORMATION_MESSAGE,
                null,
                new Object[]{s.t("Full Access සක්‍රීය කරන්න", "Activate Full Access"), s.close()},
                s.t("Full Access සක්‍රීය කරන්න", "Activate Full Access")
        );
        if (choice == 0) {
            Window owner = SwingUtilities.getWindowAncestor(parent);
            PhoneSignInDialog dlg = new PhoneSignInDialog(owner, store, true);
            dlg.setVisible(true);
            if (onActivated != null) onActivated.run();
        }
    }

    /**
     * FlowLayout subclass that computes true wrapped multi-row preferred height
     * based on the parent container width, preventing button clipping inside BoxLayout / BorderLayout.
     */
    public static final class WrapLayout extends FlowLayout {
        public WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            return layoutSize(target, true);
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            Dimension min = layoutSize(target, false);
            min.width -= (getHgap() + 1);
            return min;
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getSize().width;
                Container container = target;
                while (targetWidth == 0 && container.getParent() != null) {
                    container = container.getParent();
                    targetWidth = container.getSize().width;
                }
                if (targetWidth <= 0) targetWidth = 780;

                int hgap = getHgap();
                int vgap = getVgap();
                Insets insets = target.getInsets();
                int maxWidth = Math.max(120, targetWidth - (insets.left + insets.right + hgap * 2));

                Dimension dim = new Dimension(0, 0);
                int rowWidth = 0;
                int rowHeight = 0;
                int nmembers = target.getComponentCount();
                for (int i = 0; i < nmembers; i++) {
                    Component m = target.getComponent(i);
                    if (!m.isVisible()) continue;
                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowWidth + d.width > maxWidth && rowWidth > 0) {
                        dim.width = Math.max(dim.width, rowWidth);
                        if (dim.height > 0) dim.height += vgap;
                        dim.height += rowHeight;
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) rowWidth += hgap;
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }
                dim.width = Math.max(dim.width, rowWidth);
                if (dim.height > 0) dim.height += vgap;
                dim.height += rowHeight;
                dim.width += insets.left + insets.right + hgap * 2;
                dim.height += insets.top + insets.bottom + vgap * 2;
                return dim;
            }
        }
    }

    public static JPanel lockedView(DataStore store, String featureTitle, Runnable onActivated) {
        boolean dark = store.settings.darkMode;
        Strings s = store.strings();
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(bg(dark));

        JPanel box = accentCardPanel(dark, ACCENT_AMBER);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setPreferredSize(new Dimension(460, 240));

        JLabel badge = pillBadge("FULL ACCESS ONLY", new Color(0xFE, 0xF3, 0xC7), new Color(0x92, 0x40, 0x0E));
        badge.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel title = new JLabel(featureTitle);
        title.setFont(uiFont(Font.BOLD, 20));
        title.setForeground(text(dark));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JTextArea desc = new JTextArea(s.fullAccessRequired());
        desc.setWrapStyleWord(true);
        desc.setLineWrap(true);
        desc.setEditable(false);
        desc.setOpaque(false);
        desc.setFont(uiFont(Font.PLAIN, 13));
        desc.setForeground(muted(dark));
        desc.setMaximumSize(new Dimension(400, 80));

        JButton btn = accentButton(s.t("Full Access සක්‍රීය කරන්න", "Activate Full Access"), ACCENT_AMBER);
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.addActionListener(e -> showFullAccessRequired(outer, store, featureTitle, onActivated));

        box.add(Box.createVerticalStrut(10));
        box.add(badge);
        box.add(Box.createVerticalStrut(10));
        box.add(title);
        box.add(Box.createVerticalStrut(10));
        box.add(desc);
        box.add(Box.createVerticalStrut(14));
        box.add(btn);

        outer.add(box);
        return outer;
    }
}
