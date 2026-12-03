package farm;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** Dosya ya da resim kütüphanesi gerektirmeyen, özgün 24x24 piksel tavuk. */
public final class PixelChicken {
    public static final int SIZE = 24;

    private PixelChicken() { }

    public static void paint(Graphics2D graphics, int x, int y, int pixelSize,
                             Color accent, ChickenState state, int animationFrame) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.translate(x, y);
        g.scale(pixelSize, pixelSize);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        boolean dead = state == ChickenState.DEAD;
        boolean eating = state == ChickenState.EATING;
        int bob = !dead && (animationFrame & 1) == 1 ? 1 : 0;
        Color edge = dead ? new Color(119, 125, 132) : new Color(92, 69, 53);
        Color feather = dead ? new Color(218, 222, 222) : new Color(255, 250, 225);
        Color shade = dead ? new Color(190, 197, 199) : new Color(237, 217, 174);
        Color gold = dead ? new Color(159, 160, 147) : new Color(229, 157, 51);
        g.setColor(new Color(38, 52, 57, 25));
        g.fillRect(5, 22, 15, 1);
        g.fillRect(7, 23, 11, 1);
        // Kuyruk, gövde, iki ayak ve kanat; tüm kenarlar tam piksele oturur.
        rect(g, edge, 2, 9 + bob, 3, 5);
        rect(g, edge, 4, 11 + bob, 4, 7);
        rect(g, feather, 3, 10 + bob, 2, 3);
        rect(g, feather, 5, 12 + bob, 2, 4);
        rect(g, gold, 9, 19, 2, 3);
        rect(g, gold, 14, 19, 2, 3);
        rect(g, gold, 8, 21, 4, 1);
        rect(g, gold, 14, 21, 4, 1);
        rect(g, edge, 7, 9 + bob, 12, 11);
        rect(g, edge, 5, 11 + bob, 15, 7);
        rect(g, feather, 7, 10 + bob, 11, 9);
        rect(g, feather, 6, 12 + bob, 13, 5);
        rect(g, shade, 7, 13 + bob, 6, 4);
        rect(g, feather, 8, 13 + bob, 4, 2);
        rect(g, shade, 10, 18 + bob, 7, 1);
        int headY = (eating ? 7 : 4) + bob;
        // İbik ve gerdan, ölünce soluklaşır.
        Color comb = dead ? new Color(165, 166, 176) : new Color(224, 86, 82);
        rect(g, comb, 14, headY - 3, 2, 4);
        rect(g, comb, 17, headY - 4, 2, 5);
        rect(g, comb, 19, headY - 2, 2, 3);
        rect(g, edge, 13, headY, 8, 9);
        rect(g, feather, 14, headY + 1, 6, 7);
        rect(g, feather, 12, headY + 5, 3, 6);
        rect(g, gold, 21, headY + 4, 3, 2);
        rect(g, gold, 21, headY + 6, 2, 1);
        rect(g, comb, 19, headY + 8, 2, 3);
        rect(g, accent, 13, headY + 8, 5, 2);
        rect(g, accent.darker(), 12, headY + 9, 2, 3);
        if (dead) {
            rect(g, edge, 17, headY + 2, 1, 1);
            rect(g, edge, 19, headY + 2, 1, 1);
            rect(g, edge, 18, headY + 3, 1, 1);
            rect(g, edge, 17, headY + 4, 1, 1);
            rect(g, edge, 19, headY + 4, 1, 1);
        } else {
            rect(g, edge, 18, headY + 3, 2, 2);
            rect(g, Color.WHITE, 18, headY + 3, 1, 1);
            rect(g, new Color(247, 174, 136), 17, headY + 6, 2, 1);
            if (state == ChickenState.HUNGRY) {
                rect(g, edge, 17, headY + 1, 3, 1);
            }
        }
        if (eating) {
            rect(g, gold, 20, 21, 1, 1);
            rect(g, gold, 22, 19, 1, 1);
            rect(g, gold, 23, 22, 1, 1);
        }
        g.dispose();
    }

    private static void rect(Graphics2D g, Color color, int x, int y, int w, int h) {
        g.setColor(color);
        g.fillRect(x, y, w, h);
    }
}
