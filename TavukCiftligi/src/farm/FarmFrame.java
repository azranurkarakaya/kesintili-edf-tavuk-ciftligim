package farm;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.ScrollPaneConstants;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import javax.swing.plaf.basic.BasicProgressBarUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

/** Swing yalnızca EDT üzerinde güncellenir; simülasyon ayrı iş parçacıklarındadır. */
public final class FarmFrame extends JFrame {
    private final FarmView view;

    public FarmFrame() {
        super("Tavuk Çiftliği · Kesintili EDF Simülasyonu");
        view = new FarmView(true);
        setContentPane(view);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        // Görev çubuğu/dock hariç gerçek ekran alanına sığar; küçük laptoplarda taşmaz.
        Rectangle usable = new Rectangle(getGraphicsConfiguration().getBounds());
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(getGraphicsConfiguration());
        usable.x += insets.left;
        usable.y += insets.top;
        usable.width = Math.max(1, usable.width - insets.left - insets.right);
        usable.height = Math.max(1, usable.height - insets.top - insets.bottom);
        setMinimumSize(new Dimension(Math.min(830, usable.width), Math.min(660, usable.height)));
        int width = Math.min(1380, usable.width);
        int height = Math.min(940, usable.height);
        setBounds(usable.x + (usable.width - width) / 2,
                usable.y + (usable.height - height) / 2, width, height);
    }

    @Override public void dispose() {
        view.close();
        super.dispose();
    }

    /** Grafik ve kartların, pencere açmadan ekran görüntüsüyle doğrulanabilmesi için. */
    public static JPanel createContentPreview(FarmSnapshot snapshot, SimulationResult result) {
        FarmView preview = new FarmView(false);
        if (result != null) {
            preview.scenario.setSelectedItem(result.scenario);
        }
        if (snapshot != null) {
            preview.showSnapshot(snapshot);
            if (result == null && snapshot.second > 0) {
                preview.status.setText(snapshot.second < 90 ? "ÇALIŞIYOR" : "90 SANİYE TAMAMLANDI");
            }
        }
        if (result != null) {
            preview.showResult(result);
        }
        return preview;
    }

    private static final class FarmView extends JPanel {
        private static final Color PAPER = new Color(251, 248, 240);
        private static final Color INK = new Color(35, 55, 65);
        private static final Color MUTED = new Color(107, 119, 120);
        private static final Color LINE = new Color(227, 224, 211);
        private final JComboBox<Scenario> scenario = new JComboBox<Scenario>(Scenario.values());
        private final JButton start = button("Başlat", true);
        private final JButton restart = button("Yeniden başlat", false);
        private final JLabel status = new JLabel("HAZIR");
        private final JLabel clock = new JLabel("00 / 90 sn");
        private final JLabel alive = new JLabel("10 tavuk hayatta");
        private final JLabel waiting = new JLabel("Bekleyen yok · tüm tavuklar başlangıçta tam tok");
        private final JLabel[] slots = new JLabel[3];
        private final JProgressBar timeline = new JProgressBar(0, 90);
        private final JTabbedPane tabs = new JTabbedPane();
        private final JPanel cards = new JPanel(new GridLayout(0, 5, 12, 12));
        private final JPanel liveContent = new JPanel(new BorderLayout(0, 14));
        private final List<ChickenCard> chickenCards = new ArrayList<ChickenCard>();
        private final SatietyChart chart = new SatietyChart();
        private final JTextArea events = textArea(11);
        private final JTextArea analysis = textArea(12);
        private final List<FarmSnapshot> history = new ArrayList<FarmSnapshot>();
        private SimulationEngine engine;
        private long generation;
        private boolean running;
        private boolean initialized;
        private int columns = 5;
        private final boolean interactive;

        FarmView(boolean interactive) {
            this.interactive = interactive;
            setLayout(new BorderLayout(0, 16));
            setBackground(PAPER);
            setBorder(BorderFactory.createEmptyBorder(22, 24, 18, 24));
            add(buildHeader(), BorderLayout.NORTH);
            tabs.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            tabs.setBackground(PAPER);
            tabs.setForeground(INK);
            tabs.setBorder(BorderFactory.createEmptyBorder());
            tabs.setUI(new WarmTabbedPaneUI());
            tabs.addTab("  Canlı çiftlik  ", buildLive());
            tabs.addTab("  Doygunluk grafiği  ", buildChart());
            add(tabs, BorderLayout.CENTER);
            JLabel note = new JLabel("1 saniye = 1 simülasyon adımı   ·   En yakın mutlak deadline önce   ·   Yemlik kapasitesi: 3");
            note.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
            note.setForeground(MUTED);
            add(note, BorderLayout.SOUTH);
            start.addActionListener(event -> {
                if (running) {
                    stopSimulation();
                } else {
                    startSimulation();
                }
            });
            restart.addActionListener(event -> startSimulation());
            scenario.addActionListener(event -> {
                if (initialized && !running) {
                    resetView();
                }
            });
            initialized = true;
            resetView();
        }

        private JPanel buildHeader() {
            JPanel header = clear(new BorderLayout(12, 15));
            JPanel title = clear(new BorderLayout(12, 0));
            JPanel titleText = clear(new BorderLayout(0, 4));
            JLabel kicker = label("GERÇEK ZAMANLI SİSTEMLER", 10, Font.BOLD, new Color(113, 133, 113));
            JLabel heading = label("Tavuk Çiftliği", 29, Font.BOLD, INK);
            JLabel subtitle = label("Kesintili EDF çizelgelemesi · Minik tavukların büyük zaman yarışı", 12, Font.PLAIN, MUTED);
            titleText.add(kicker, BorderLayout.NORTH);
            titleText.add(heading, BorderLayout.CENTER);
            titleText.add(subtitle, BorderLayout.SOUTH);
            title.add(new BrandMark(), BorderLayout.WEST);
            title.add(titleText, BorderLayout.CENTER);
            JPanel counters = clear(new BorderLayout(0, 5));
            clock.setFont(new Font(Font.MONOSPACED, Font.BOLD, 24));
            clock.setForeground(INK);
            clock.setHorizontalAlignment(SwingConstants.RIGHT);
            alive.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            alive.setForeground(MUTED);
            alive.setHorizontalAlignment(SwingConstants.RIGHT);
            counters.add(clock, BorderLayout.CENTER);
            counters.add(alive, BorderLayout.SOUTH);
            title.add(counters, BorderLayout.EAST);

            JPanel controlArea = clear(new BorderLayout(12, 7));
            JPanel controls = clear(new FlowLayout(FlowLayout.LEFT, 0, 0));
            JLabel scenarioLabel = label("Veri seti  ", 11, Font.BOLD, INK);
            controls.add(scenarioLabel);
            scenario.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            scenario.setBackground(Color.WHITE);
            scenario.setPreferredSize(new Dimension(260, 34));
            controls.add(scenario);
            controls.add(Box.createHorizontalStrut(10));
            controls.add(start);
            controls.add(Box.createHorizontalStrut(7));
            controls.add(restart);
            JPanel statePanel = clear(new BorderLayout());
            status.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
            status.setForeground(new Color(67, 112, 88));
            status.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
            statePanel.add(status, BorderLayout.CENTER);
            controlArea.add(controls, BorderLayout.CENTER);
            controlArea.add(statePanel, BorderLayout.EAST);
            timeline.setPreferredSize(new Dimension(100, 5));
            timeline.setForeground(new Color(107, 164, 126));
            timeline.setBackground(new Color(232, 229, 217));
            timeline.setBorder(BorderFactory.createEmptyBorder());
            timeline.setUI(new BasicProgressBarUI());
            controlArea.add(timeline, BorderLayout.SOUTH);
            header.add(title, BorderLayout.NORTH);
            header.add(controlArea, BorderLayout.CENTER);
            return header;
        }

        private JPanel buildLive() {
            JPanel body = clear(new BorderLayout(0, 12));
            body.setBorder(BorderFactory.createEmptyBorder(14, 0, 0, 0));
            JPanel feeder = new RoundedPanel(new Color(244, 238, 223));
            feeder.setLayout(new BorderLayout(14, 7));
            feeder.setBorder(BorderFactory.createEmptyBorder(12, 15, 12, 15));
            JPanel feederName = clear(new BorderLayout(0, 3));
            feederName.add(label("YEMLİK", 11, Font.BOLD, INK), BorderLayout.NORTH);
            feederName.add(label("3 kişilik sofra", 10, Font.PLAIN, MUTED), BorderLayout.SOUTH);
            feeder.add(feederName, BorderLayout.WEST);
            JPanel seats = clear(new GridLayout(1, 3, 10, 0));
            for (int i = 0; i < slots.length; i++) {
                slots[i] = label("Yer " + (i + 1) + " · boş", 12, Font.BOLD, MUTED);
                slots[i].setHorizontalAlignment(SwingConstants.CENTER);
                slots[i].setOpaque(true);
                slots[i].setBackground(new Color(255, 252, 244));
                slots[i].setBorder(BorderFactory.createEmptyBorder(8, 5, 8, 5));
                seats.add(slots[i]);
            }
            feeder.add(seats, BorderLayout.CENTER);
            waiting.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            waiting.setForeground(MUTED);
            waiting.setBorder(BorderFactory.createEmptyBorder(3, 0, 0, 0));
            feeder.add(waiting, BorderLayout.SOUTH);
            liveContent.setOpaque(false);
            liveContent.add(feeder, BorderLayout.NORTH);
            cards.setOpaque(false);
            liveContent.add(cards, BorderLayout.CENTER);
            JScrollPane liveScroll = new JScrollPane(liveContent);
            liveScroll.setBorder(BorderFactory.createEmptyBorder());
            liveScroll.getViewport().setBackground(PAPER);
            liveScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            liveScroll.getVerticalScrollBar().setUnitIncrement(20);
            liveScroll.getViewport().addComponentListener(new ComponentAdapter() {
                @Override public void componentResized(ComponentEvent event) {
                    updateColumns(liveScroll.getViewport().getWidth());
                }
            });
            body.add(liveScroll, BorderLayout.CENTER);
            JPanel log = new RoundedPanel(new Color(244, 243, 235));
            log.setLayout(new BorderLayout(10, 7));
            log.setBorder(BorderFactory.createEmptyBorder(9, 13, 9, 13));
            log.add(label("OLAY AKIŞI", 10, Font.BOLD, MUTED), BorderLayout.NORTH);
            JScrollPane logScroll = new JScrollPane(events);
            logScroll.setBorder(BorderFactory.createEmptyBorder());
            logScroll.setOpaque(false);
            logScroll.getViewport().setOpaque(false);
            logScroll.setPreferredSize(new Dimension(100, 55));
            log.add(logScroll, BorderLayout.CENTER);
            body.add(log, BorderLayout.SOUTH);
            return body;
        }

        private JScrollPane buildChart() {
            JPanel page = new ScrollableChartPage();
            page.setLayout(new BorderLayout(0, 12));
            page.setOpaque(false);
            page.setMinimumSize(new Dimension(420, 550));
            page.setBorder(BorderFactory.createEmptyBorder(14, 0, 0, 0));
            page.add(chart, BorderLayout.CENTER);
            JPanel resultPanel = new RoundedPanel(new Color(242, 245, 235));
            resultPanel.setLayout(new BorderLayout(0, 6));
            resultPanel.setBorder(BorderFactory.createEmptyBorder(12, 15, 12, 15));
            resultPanel.add(label("90 SANİYENİN ARDINDAN", 10, Font.BOLD, new Color(77, 117, 89)), BorderLayout.NORTH);
            analysis.setLineWrap(true);
            analysis.setWrapStyleWord(true);
            JScrollPane results = new JScrollPane(analysis);
            results.setBorder(BorderFactory.createEmptyBorder());
            results.setOpaque(false);
            results.getViewport().setOpaque(false);
            results.setPreferredSize(new Dimension(100, 95));
            resultPanel.add(results, BorderLayout.CENTER);
            page.add(resultPanel, BorderLayout.SOUTH);
            JScrollPane scroll = new JScrollPane(page);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getViewport().setBackground(PAPER);
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.getVerticalScrollBar().setUnitIncrement(20);
            return scroll;
        }

        private void updateColumns(int width) {
            int next = width >= 1120 ? 5 : width >= 840 ? 4 : width >= 630 ? 3 : 2;
            if (next != columns) {
                columns = next;
                cards.setLayout(new GridLayout(0, columns, 12, 12));
                cards.revalidate();
            }
        }

        private void resetView() {
            history.clear();
            chart.setHistory(Collections.<FarmSnapshot>emptyList());
            cards.removeAll();
            chickenCards.clear();
            Scenario selected = selectedScenario();
            for (ChickenConfig config : selected.configs()) {
                ChickenCard card = new ChickenCard(config);
                chickenCards.add(card);
                cards.add(card);
            }
            clock.setText("00 / 90 sn");
            alive.setText("10 tavuk hayatta");
            timeline.setValue(0);
            events.setText("[00 sn] Hazır. Tavuklar tam tok; Başlat ile 90 saniyelik simülasyon başlar.\n");
            analysis.setText("Simülasyon sürerken kayıtlar burada birikir. 90. saniyede tüm tavukların doygunluk eğrileri ve sonuçları gösterilir.");
            waiting.setText("Bekleyen yok · tüm tavuklar başlangıçta tam tok");
            for (int i = 0; i < slots.length; i++) {
                slots[i].setText("Yer " + (i + 1) + " · boş");
                slots[i].setForeground(MUTED);
                slots[i].setBackground(new Color(255, 252, 244));
            }
            status.setText("HAZIR");
            status.setForeground(new Color(67, 112, 88));
            start.setText("Başlat");
            restart.setEnabled(false);
            start.setEnabled(interactive);
            scenario.setEnabled(interactive);
            tabs.setSelectedIndex(0);
            cards.revalidate();
            cards.repaint();
        }

        private Scenario selectedScenario() {
            Scenario value = (Scenario) scenario.getSelectedItem();
            return value == null ? Scenario.STANDARD : value;
        }

        private void startSimulation() {
            close();
            resetView();
            final long current = ++generation;
            running = true;
            scenario.setEnabled(false);
            start.setText("Durdur");
            restart.setEnabled(true);
            status.setText("ÇALIŞIYOR");
            status.setForeground(new Color(67, 112, 88));
            engine = new SimulationEngine(selectedScenario(), snapshot -> SwingUtilities.invokeLater(() -> {
                if (generation == current) {
                    showSnapshot(snapshot);
                }
            }), result -> SwingUtilities.invokeLater(() -> {
                if (generation == current) {
                    running = false;
                    engine = null;
                    showResult(result);
                }
            }));
            engine.start();
        }

        private void stopSimulation() {
            close();
            status.setText("DURDURULDU");
            status.setForeground(new Color(163, 112, 53));
            start.setText("Baştan başlat");
            scenario.setEnabled(true);
        }

        void close() {
            generation++;
            if (engine != null) {
                engine.stop();
                engine = null;
            }
            running = false;
        }

        private void showSnapshot(FarmSnapshot snapshot) {
            history.add(snapshot);
            clock.setText(String.format("%02d / 90 sn", snapshot.second));
            timeline.setValue(snapshot.second);
            alive.setText(snapshot.aliveCount() + " tavuk hayatta · " + snapshot.eatingCount() + " / 3 yer dolu");
            List<ChickenSnapshot> eaters = new ArrayList<ChickenSnapshot>();
            List<ChickenSnapshot> queue = new ArrayList<ChickenSnapshot>();
            for (ChickenSnapshot chicken : snapshot.chickens) {
                chickenCards.get(chicken.config.id).updateSnapshot(chicken, snapshot.second);
                if (chicken.state == ChickenState.EATING) {
                    eaters.add(chicken);
                } else if (chicken.state == ChickenState.HUNGRY) {
                    queue.add(chicken);
                }
            }
            Comparator<ChickenSnapshot> edf = Comparator.comparingInt((ChickenSnapshot c) -> c.absoluteDeadline)
                    .thenComparingInt(c -> c.config.id);
            Collections.sort(eaters, edf);
            Collections.sort(queue, edf);
            for (int i = 0; i < slots.length; i++) {
                if (i < eaters.size()) {
                    ChickenSnapshot chicken = eaters.get(i);
                    slots[i].setText("Tavuk " + chicken.config.id + "  ·  " + chicken.deadlineSecondsRemaining + " sn kaldı");
                    slots[i].setForeground(INK);
                    slots[i].setBackground(tint(SatietyChart.colorForChicken(chicken.config.id), 0.15));
                } else {
                    slots[i].setText("Yer " + (i + 1) + " · boş");
                    slots[i].setForeground(MUTED);
                    slots[i].setBackground(new Color(255, 252, 244));
                }
            }
            StringBuilder pending = new StringBuilder("EDF sırası: ");
            if (queue.isEmpty()) {
                pending.append("bekleyen yok");
            } else {
                for (int i = 0; i < queue.size(); i++) {
                    if (i > 0) {
                        pending.append("   ›   ");
                    }
                    ChickenSnapshot chicken = queue.get(i);
                    pending.append("T").append(chicken.config.id).append(" (")
                            .append(chicken.deadlineSecondsRemaining).append(" sn)");
                }
            }
            waiting.setText(pending.toString());
            for (String event : snapshot.events) {
                events.append(String.format("[%02d sn] %s%n", snapshot.second, event));
            }
            if (events.getLineCount() > 100) {
                try {
                    events.replaceRange("", 0, events.getLineEndOffset(events.getLineCount() - 80));
                } catch (javax.swing.text.BadLocationException ignored) {
                    // Belge yalnızca EDT üzerinde değiştiğinden bu yol normalde kullanılmaz.
                }
            }
            events.setCaretPosition(events.getDocument().getLength());
            chart.setHistory(new ArrayList<FarmSnapshot>(history));
        }

        private void showResult(SimulationResult result) {
            chart.setHistory(result.history);
            analysis.setText(result.summary());
            analysis.setCaretPosition(0);
            status.setText("90 SANİYE TAMAMLANDI");
            status.setForeground(new Color(67, 112, 88));
            start.setText("Tekrar başlat");
            start.setEnabled(interactive);
            restart.setEnabled(interactive);
            scenario.setEnabled(interactive);
            tabs.setSelectedIndex(1);
        }

        private static Color tint(Color color, double strength) {
            return new Color((int) (255 + (color.getRed() - 255) * strength),
                    (int) (255 + (color.getGreen() - 255) * strength),
                    (int) (255 + (color.getBlue() - 255) * strength));
        }

        private static JPanel clear(java.awt.LayoutManager layout) {
            JPanel panel = new JPanel(layout);
            panel.setOpaque(false);
            return panel;
        }

        private static JLabel label(String text, int size, int style, Color color) {
            JLabel label = new JLabel(text);
            label.setFont(new Font(Font.SANS_SERIF, style, size));
            label.setForeground(color);
            return label;
        }

        private static JButton button(String text, boolean primary) {
            JButton button = new JButton(text);
            button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
            button.setForeground(primary ? Color.WHITE : INK);
            button.setBackground(primary ? INK : new Color(237, 232, 218));
            button.setOpaque(true);
            button.setFocusPainted(false);
            button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(primary ? INK : new Color(218, 214, 200)),
                    BorderFactory.createEmptyBorder(8, 13, 8, 13)));
            return button;
        }

        private static JTextArea textArea(int size) {
            JTextArea area = new JTextArea();
            area.setEditable(false);
            area.setOpaque(false);
            area.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, size));
            area.setForeground(new Color(84, 103, 105));
            area.setBorder(BorderFactory.createEmptyBorder());
            return area;
        }

        private static final class BrandMark extends JPanel {
            BrandMark() {
                setOpaque(false);
                setPreferredSize(new Dimension(66, 64));
            }

            @Override protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(new Color(249, 225, 170));
                g.fillRoundRect(0, 0, 64, 64, 20, 20);
                PixelChicken.paint(g, 8, 6, 2, new Color(230, 163, 52), ChickenState.SATIATED, 0);
                g.dispose();
            }
        }

        /** Metal/platform varsayımlarına bağlı olmayan, krem renkli yalın sekmeler. */
        private static final class WarmTabbedPaneUI extends BasicTabbedPaneUI {
            @Override protected void installDefaults() {
                super.installDefaults();
                tabInsets = new Insets(8, 14, 8, 14);
                selectedTabPadInsets = new Insets(0, 0, 0, 0);
                tabAreaInsets = new Insets(0, 0, 9, 0);
                contentBorderInsets = new Insets(0, 0, 0, 0);
            }

            @Override protected void paintTabBackground(Graphics graphics, int placement, int index,
                    int x, int y, int width, int height, boolean selected) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(selected ? new Color(239, 227, 197) : PAPER);
                g.fillRoundRect(x, y, Math.max(1, width - 5), height, 12, 12);
                g.dispose();
            }

            @Override protected void paintTabBorder(Graphics graphics, int placement, int index,
                    int x, int y, int width, int height, boolean selected) {
                if (selected) {
                    Graphics2D g = (Graphics2D) graphics.create();
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(new Color(226, 213, 180));
                    g.drawRoundRect(x, y, Math.max(1, width - 6), height - 1, 12, 12);
                    g.dispose();
                }
            }

            @Override protected void paintContentBorder(Graphics graphics, int placement, int selectedIndex) {
                Insets insets = tabPane.getInsets();
                int y = insets.top + calculateTabAreaHeight(placement, runCount, maxTabHeight);
                graphics.setColor(LINE);
                graphics.drawLine(insets.left, y, tabPane.getWidth() - insets.right - 1, y);
            }

            @Override protected void paintFocusIndicator(Graphics graphics, int placement,
                    java.awt.Rectangle[] rectangles, int index, Rectangle icon,
                    Rectangle text, boolean selected) {
                // Seçili sekmenin dolgusu odak bilgisini zaten görünür kılar.
            }
        }

        /** Küçük pencerelerde grafiği sıkıştırmak yerine dikey kaydırma sağlar. */
        private static final class ScrollableChartPage extends JPanel implements Scrollable {
            @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
            @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 20; }
            @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
                return Math.max(20, visible.height - 30);
            }
            @Override public boolean getScrollableTracksViewportWidth() { return true; }
            @Override public boolean getScrollableTracksViewportHeight() {
                return getParent() instanceof JViewport && getParent().getHeight() >= getMinimumSize().height;
            }
        }

        private static final class RoundedPanel extends JPanel {
            private final Color color;

            RoundedPanel(Color color) {
                this.color = color;
                setOpaque(false);
            }

            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(color);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g.dispose();
                super.paintComponent(graphics);
            }
        }
    }
}
