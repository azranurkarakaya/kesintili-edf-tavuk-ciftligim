package farm;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.plaf.basic.BasicProgressBarUI;

/** Bir tavuğun anlık durumunu, üç ayrı gerçek ilerleme çubuğuyla gösterir. */
public final class ChickenCard extends JPanel {
    private static final Color INK = new Color(40, 57, 67);
    private static final Color MUTED = new Color(97, 111, 115);
    private final JLabel name = new JLabel();
    private final JLabel status = new JLabel();
    private final JLabel parameters = new JLabel();
    private final JLabel detail = new JLabel();
    private final JProgressBar eating = new JProgressBar();
    private final JProgressBar satiety = new JProgressBar();
    private final JProgressBar deadline = new JProgressBar();
    private final ChickenArt art = new ChickenArt();
    private ChickenConfig config;
    private Color cardColor = new Color(237, 247, 232);
    private Color outline = new Color(213, 229, 206);

    public ChickenCard(ChickenConfig config) {
        setOpaque(false);
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(13, 14, 11, 14));
        setPreferredSize(new Dimension(222, 229));
        setMinimumSize(new Dimension(188, 220));

        JPanel header = transparent(new BorderLayout(8, 0));
        JPanel identity = transparent(new GridLayout(2, 1, 0, 4));
        name.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        name.setForeground(INK);
        status.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        status.setBorder(BorderFactory.createEmptyBorder(2, 7, 2, 7));
        status.setOpaque(true);
        JPanel stateLine = transparent(new BorderLayout());
        stateLine.add(status, BorderLayout.WEST);
        identity.add(name);
        identity.add(stateLine);
        header.add(identity, BorderLayout.CENTER);
        header.add(art, BorderLayout.EAST);

        JPanel meters = transparent(new GridLayout(3, 1, 0, 7));
        meters.add(meter("Yeme ilerlemesi", eating, new Color(222, 154, 57)));
        meters.add(meter("Kalan tokluk", satiety, new Color(81, 154, 118)));
        meters.add(meter("Ölüm eşiğine kalan", deadline, new Color(209, 104, 93)));

        JPanel footer = transparent(new BorderLayout(0, 2));
        parameters.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        parameters.setForeground(MUTED);
        detail.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        detail.setForeground(INK);
        footer.add(parameters, BorderLayout.NORTH);
        footer.add(detail, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);
        add(meters, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
        setConfig(config);
    }

    private static JPanel transparent(java.awt.LayoutManager layout) {
        JPanel result = new JPanel(layout);
        result.setOpaque(false);
        return result;
    }

    private static JPanel meter(String caption, JProgressBar bar, Color color) {
        JPanel panel = transparent(new BorderLayout(0, 2));
        JLabel label = new JLabel(caption);
        label.setForeground(MUTED);
        label.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        bar.setPreferredSize(new Dimension(100, 16));
        bar.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        bar.setForeground(color);
        bar.setBackground(new Color(255, 255, 255, 180));
        bar.setBorder(BorderFactory.createEmptyBorder());
        bar.setStringPainted(true);
        bar.setUI(new BasicProgressBarUI() {
            @Override protected Color getSelectionForeground() { return INK; }
            @Override protected Color getSelectionBackground() { return INK; }
        });
        panel.add(label, BorderLayout.NORTH);
        panel.add(bar, BorderLayout.CENTER);
        return panel;
    }

    public void setConfig(ChickenConfig value) {
        config = value;
        name.setText("Tavuk " + config.id);
        parameters.setText("C = " + config.eatingSeconds + "   T = " + config.fullSeconds
                + "   S = " + config.starvationSeconds + " sn");
        eating.setMaximum(config.eatingSeconds);
        satiety.setMaximum(config.fullSeconds);
        deadline.setMaximum(config.starvationSeconds);
        eating.setValue(0);
        eating.setString("0 / " + config.eatingSeconds + " sn");
        satiety.setValue(config.fullSeconds);
        satiety.setString(config.fullSeconds + " sn");
        deadline.setValue(0);
        deadline.setString("Henüz başlamadı");
        detail.setText("Tam tok · acıkmayı bekliyor");
        art.id = config.id;
        art.state = ChickenState.SATIATED;
        art.frame = 0;
        setState(ChickenState.SATIATED);
    }

    public void updateSnapshot(ChickenSnapshot snapshot, int second) {
        ChickenState state = snapshot.state;
        eating.setValue(snapshot.eatenSeconds);
        eating.setString(snapshot.eatenSeconds + " / " + config.eatingSeconds + " sn");
        satiety.setValue(snapshot.satietySecondsRemaining);
        satiety.setString(snapshot.satietySecondsRemaining + " sn");
        boolean hungry = state == ChickenState.HUNGRY || state == ChickenState.EATING;
        deadline.setValue(hungry ? snapshot.deadlineSecondsRemaining : 0);
        deadline.setString(hungry ? snapshot.deadlineSecondsRemaining + " sn"
                : state == ChickenState.DEAD ? "Süre doldu" : "Açlık başlamadı");
        if (state == ChickenState.DEAD) {
            detail.setText(snapshot.deathSecond + ". saniyede deadline kaçırıldı");
        } else if (hungry) {
            detail.setText("Mutlak deadline: " + snapshot.absoluteDeadline + " sn");
        } else {
            detail.setText("Tam öğün: " + snapshot.meals + "  ·  Kesinti: " + snapshot.preemptions);
        }
        art.state = state;
        art.frame = second;
        setState(state);
        repaint();
    }

    private void setState(ChickenState state) {
        switch (state) {
            case EATING:
                status.setText("YİYOR");
                cardColor = new Color(255, 244, 214);
                outline = new Color(235, 207, 147);
                status.setBackground(new Color(246, 215, 142));
                status.setForeground(new Color(110, 77, 22));
                break;
            case HUNGRY:
                status.setText("ACIKTI");
                cardColor = new Color(255, 231, 219);
                outline = new Color(236, 183, 158);
                status.setBackground(new Color(249, 192, 161));
                status.setForeground(new Color(137, 65, 36));
                break;
            case DEAD:
                status.setText("ÖLÜ");
                cardColor = new Color(234, 235, 239);
                outline = new Color(204, 207, 216);
                status.setBackground(new Color(206, 208, 217));
                status.setForeground(new Color(80, 82, 96));
                break;
            default:
                status.setText("TOK");
                cardColor = new Color(237, 247, 232);
                outline = new Color(200, 220, 190);
                status.setBackground(new Color(208, 231, 195));
                status.setForeground(new Color(57, 102, 58));
        }
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(70, 55, 30, 10));
        g.fillRoundRect(1, 3, getWidth() - 2, getHeight() - 3, 22, 22);
        g.setColor(cardColor);
        g.fillRoundRect(0, 0, getWidth() - 2, getHeight() - 3, 22, 22);
        g.setStroke(new BasicStroke(1f));
        g.setColor(outline);
        g.drawRoundRect(0, 0, getWidth() - 2, getHeight() - 3, 22, 22);
        g.dispose();
        super.paintComponent(graphics);
    }

    private static final class ChickenArt extends JPanel {
        int id;
        int frame;
        ChickenState state = ChickenState.SATIATED;

        ChickenArt() {
            setOpaque(false);
            setPreferredSize(new Dimension(49, 49));
        }

        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            PixelChicken.paint(g, 0, 0, 2, SatietyChart.colorForChicken(id), state, frame);
            g.dispose();
        }
    }
}
