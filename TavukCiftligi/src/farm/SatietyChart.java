package farm;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.ToolTipManager;
import javax.swing.plaf.basic.BasicToggleButtonUI;

/** 91 saniyelik örnekten çizilen, tavuk bazında süzülebilen Java2D grafiği. */
public final class SatietyChart extends JPanel {
    private static final Color INK = new Color(42, 58, 66);
    private static final Color MUTED = new Color(100, 115, 119);
    private static final Color[] COLORS = {
        new Color(197, 93, 47), new Color(31, 132, 113),
        new Color(108, 89, 180), new Color(202, 75, 118),
        new Color(173, 129, 21), new Color(39, 114, 176),
        new Color(123, 134, 47), new Color(37, 151, 159),
        new Color(155, 91, 139), new Color(116, 83, 57)
    };
    private List<FarmSnapshot> history = Collections.emptyList();
    private final boolean[] visible = new boolean[10];
    private final Plot plot = new Plot();
    private int highlightedId = -1;

    public SatietyChart() {
        super(new BorderLayout(0, 10));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        final JPanel legend = new JPanel(new GridLayout(0, 5, 7, 6));
        legend.setOpaque(false);
        for (int i = 0; i < 10; i++) {
            final int id = i;
            visible[i] = true;
            JToggleButton chip = new LegendButton(i);
            chip.setIcon(new ChickenIcon(i));
            chip.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            chip.setForeground(COLORS[i].darker());
            chip.setBackground(new Color(255, 253, 246));
            chip.setFocusPainted(false);
            chip.setToolTipText("Tavuk " + i + " çizgisini göster / gizle");
            chip.addActionListener(e -> { visible[id] = chip.isSelected(); plot.repaint(); });
            chip.addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { highlightedId = id; plot.repaint(); }
                @Override public void mouseExited(MouseEvent e) { highlightedId = -1; plot.repaint(); }
            });
            legend.add(chip);
        }
        add(plot, BorderLayout.CENTER);
        add(legend, BorderLayout.SOUTH);
        addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) {
                int columns = getWidth() < 610 ? 2 : 5;
                GridLayout layout = (GridLayout) legend.getLayout();
                if (layout.getColumns() != columns) {
                    layout.setColumns(columns);
                    legend.revalidate();
                }
            }
        });
        setPreferredSize(new Dimension(980, 520));
        setMinimumSize(new Dimension(420, 360));
    }

    public static Color colorForChicken(int id) {
        return COLORS[Math.floorMod(id, COLORS.length)];
    }

    public void setHistory(List<FarmSnapshot> snapshots) {
        history = Collections.unmodifiableList(new ArrayList<FarmSnapshot>(snapshots));
        plot.repaint();
    }

    private static final class ChickenIcon implements javax.swing.Icon {
        private final int id;
        ChickenIcon(int id) { this.id = id; }
        public int getIconWidth() { return 28; }
        public int getIconHeight() { return 25; }
        public void paintIcon(java.awt.Component c, Graphics g, int x, int y) {
            PixelChicken.paint((Graphics2D) g, x, y, 1, COLORS[id], ChickenState.SATIATED, 0);
        }
    }

    private static final class LegendButton extends JToggleButton {
        private final int id;
        LegendButton(int id) {
            super("Tavuk " + id, true);
            this.id = id;
            setUI(new BasicToggleButtonUI());
            setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
            setContentAreaFilled(false);
            setOpaque(false);
            setRolloverEnabled(true);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color base = COLORS[id];
            double strength = isSelected() ? (getModel().isRollover() ? 0.22 : 0.11) : 0.025;
            g.setColor(new Color((int)(255 + (base.getRed()-255)*strength),
                (int)(255 + (base.getGreen()-255)*strength), (int)(255 + (base.getBlue()-255)*strength)));
            g.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
            g.setColor(isSelected() ? new Color(base.getRed(),base.getGreen(),base.getBlue(),90) : new Color(227,225,214));
            g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 12, 12);
            g.dispose();
            super.paintComponent(graphics);
        }
    }

    private final class Plot extends JComponent {
        private static final int LEFT = 68, RIGHT = 26, TOP = 66, BOTTOM = 54;
        private int hoverSecond = -1;

        Plot() {
            setOpaque(false);
            setPreferredSize(new Dimension(920, 390));
            ToolTipManager.sharedInstance().registerComponent(this);
            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    int w = getWidth() - LEFT - RIGHT;
                    hoverSecond = w > 0 && e.getX() >= LEFT && e.getX() <= LEFT + w
                        && e.getY() >= TOP && e.getY() <= getHeight() - BOTTOM
                        ? Math.max(0, Math.min(90, (int) Math.round(90.0 * (e.getX() - LEFT) / w))) : -1;
                    repaint();
                }
                @Override public void mouseExited(MouseEvent e) { hoverSecond = -1; repaint(); }
            };
            addMouseMotionListener(mouse);
            addMouseListener(mouse);
        }

        @Override public String getToolTipText(MouseEvent e) {
            if (hoverSecond < 0 || history.isEmpty() || hoverSecond >= history.size()) { return null; }
            FarmSnapshot sample = history.get(hoverSecond);
            StringBuilder html = new StringBuilder("<html><b>").append(sample.second).append(". saniye</b>");
            for (ChickenSnapshot chicken : sample.chickens) {
                int id = chicken.config.id;
                if (!visible[id]) { continue; }
                Color color = COLORS[id];
                String hex = String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
                html.append("<br><font color='").append(hex).append("'>● Tavuk ").append(id)
                    .append(": </font>").append(String.format(java.util.Locale.ROOT, "%+.0f%%", chicken.satietyPercent))
                    .append(" · ").append(stateName(chicken.state));
                if (chicken.state == ChickenState.HUNGRY || chicken.state == ChickenState.EATING) {
                    html.append(" · deadline ").append(chicken.deadlineSecondsRemaining).append(" sn");
                }
            }
            return html.append("</html>").toString();
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(255, 253, 247));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
            g.setColor(INK);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
            PixelChicken.paint(g, 17, 5, 2, COLORS[7], ChickenState.SATIATED, 0);
            g.drawString("Kümesin 90 saniyesi", 78, 29);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            g.setColor(MUTED);
            g.drawString("Renkler tavukları, × ölümü gösterir. Alttan seç; fareyle saniyeleri incele.", 78, 48);
            int width = getWidth() - LEFT - RIGHT;
            int height = getHeight() - TOP - BOTTOM;
            if (width < 100 || height < 50) { g.dispose(); return; }
            int zero = y(0, height);
            g.setColor(new Color(236, 247, 235));
            g.fillRect(LEFT, TOP, width, zero - TOP);
            g.setColor(new Color(255, 240, 233));
            g.fillRect(LEFT, zero, width, TOP + height - zero);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            for (int value = -100; value <= 100; value += 50) {
                int py = y(value, height);
                g.setColor(value == 0 ? new Color(171, 188, 176) : new Color(219, 224, 212));
                g.setStroke(new BasicStroke(value == 0 ? 1.4f : 1f));
                g.drawLine(LEFT, py, LEFT + width, py);
                g.setColor(MUTED);
                String label = (value > 0 ? "+" : "") + value + "%";
                g.drawString(label, LEFT - 10 - g.getFontMetrics().stringWidth(label), py + 4);
            }
            for (int second = 0; second <= 90; second += 10) {
                int px = x(second, width);
                g.setColor(new Color(222, 225, 214));
                g.setStroke(new BasicStroke(1f));
                g.drawLine(px, TOP, px, TOP + height);
                g.setColor(MUTED);
                String label = String.valueOf(second);
                g.drawString(label, px - g.getFontMetrics().stringWidth(label) / 2, TOP + height + 19);
            }
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
            g.setColor(new Color(96, 132, 93));
            g.drawString("TOKLUK", LEFT + 8, TOP + 16);
            g.setColor(new Color(169, 109, 91));
            g.drawString("AÇLIK", LEFT + 8, zero + 17);
            // Grafik alanı dışına çizgi taşmasını engeller; eksenler kesilmez.
            Graphics2D lines = (Graphics2D) g.create();
            lines.clipRect(LEFT - 4, TOP - 4, width + 8, height + 8);
            for (int id = 0; id < 10; id++) {
                if (!visible[id] || history.isEmpty()) { continue; }
                Path2D line = new Path2D.Double();
                boolean started = false;
                ChickenSnapshot previous = null;
                for (FarmSnapshot sample : history) {
                    ChickenSnapshot chicken = sample.chickens.get(id);
                    double px = x(sample.second, width);
                    double py = y(chicken.satietyPercent, height);
                    if (!started) { line.moveTo(px, py); started = true; }
                    else { line.lineTo(px, py); }
                    if (chicken.state == ChickenState.DEAD && (previous == null || previous.state != ChickenState.DEAD)) {
                        lines.setColor(COLORS[id]);
                        lines.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        lines.drawLine((int) px - 4, (int) py - 4, (int) px + 4, (int) py + 4);
                        lines.drawLine((int) px - 4, (int) py + 4, (int) px + 4, (int) py - 4);
                    }
                    previous = chicken;
                }
                lines.setColor(COLORS[id]);
                lines.setStroke(new BasicStroke(highlightedId == id ? 3.5f : 1.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                lines.draw(line);
                FarmSnapshot last = history.get(history.size() - 1);
                ChickenSnapshot endpoint = last.chickens.get(id);
                int ex = x(last.second, width), ey = y(endpoint.satietyPercent, height);
                lines.fillOval(ex - 3, ey - 3, 6, 6);
            }
            lines.dispose();
            if (highlightedId >= 0 && visible[highlightedId] && !history.isEmpty()) {
                FarmSnapshot sample = history.get(history.size() - 1);
                ChickenSnapshot chicken = sample.chickens.get(highlightedId);
                int px = x(sample.second, width);
                int py = y(chicken.satietyPercent, height);
                PixelChicken.paint(g, px - 26, Math.max(TOP - 20, py - 25), 1,
                    COLORS[highlightedId], chicken.state, sample.second);
            }
            if (hoverSecond >= 0 && hoverSecond < history.size()) {
                int px = x(hoverSecond, width);
                g.setColor(new Color(76, 91, 96, 140));
                g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4f, 4f}, 0f));
                g.drawLine(px, TOP, px, TOP + height);
                FarmSnapshot sample = history.get(hoverSecond);
                for (ChickenSnapshot chicken : sample.chickens) {
                    int id = chicken.config.id;
                    if (!visible[id]) { continue; }
                    int py = y(chicken.satietyPercent, height);
                    g.setColor(Color.WHITE); g.fillOval(px - 4, py - 4, 8, 8);
                    g.setColor(COLORS[id]); g.setStroke(new BasicStroke(2f)); g.drawOval(px - 4, py - 4, 8, 8);
                }
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
                String label = hoverSecond + " sn";
                int tw = g.getFontMetrics().stringWidth(label);
                g.setColor(INK); g.fillRoundRect(px - tw / 2 - 7, TOP + height + 4, tw + 14, 22, 8, 8);
                g.setColor(Color.WHITE); g.drawString(label, px - tw / 2, TOP + height + 19);
            }
            g.setColor(MUTED);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            String axis = "Zaman (saniye)";
            FontMetrics fm = g.getFontMetrics();
            g.drawString(axis, LEFT + (width - fm.stringWidth(axis)) / 2, getHeight() - 9);
            Graphics2D labelGraphics = (Graphics2D) g.create();
            labelGraphics.rotate(-Math.PI / 2);
            String label = "Doygunluk (%)";
            labelGraphics.drawString(label, -(TOP + (height + fm.stringWidth(label)) / 2), 14);
            labelGraphics.dispose();
            if (history.isEmpty()) {
                g.setColor(new Color(255, 253, 247, 230));
                g.fillRoundRect(LEFT + width / 2 - 152, zero - 48, 304, 96, 14, 14);
                PixelChicken.paint(g, LEFT + width / 2 - 125, zero - 28, 2, COLORS[0], ChickenState.SATIATED, 0);
                g.setColor(INK); g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
                g.drawString("Hikâye birazdan başlıyor", LEFT + width / 2 - 61, zero - 5);
                g.setColor(MUTED); g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
                g.drawString("Simülasyonu başlatınca çizgiler oluşur.", LEFT + width / 2 - 61, zero + 15);
            }
            g.dispose();
        }

        private int x(int second, int width) { return LEFT + (int) Math.round(second * width / 90.0); }
        private int y(double percent, int height) { return TOP + (int) Math.round((100 - percent) * height / 200.0); }
    }

    private static String stateName(ChickenState state) {
        switch (state) {
            case EATING: return "YİYOR";
            case HUNGRY: return "ACIKTI";
            case DEAD: return "ÖLÜ";
            default: return "TOK";
        }
    }
}
