package farm;

import java.awt.GraphicsEnvironment;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Uygulamanın tek giriş noktası. Java 8 veya üzeri yeterlidir. */
public final class Main {
    private Main() { }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            if ("--test".equals(args[0])) {
                SimulationSelfTest.main(new String[0]);
                return;
            }
            if ("--headless".equals(args[0])) {
                Scenario scenario = args.length > 1 && "short".equalsIgnoreCase(args[1])
                    ? Scenario.SHORT_DEADLINES : Scenario.STANDARD;
                SimulationResult result = SimulationEngine.runFast(scenario);
                System.out.println(result.summary());
                return;
            }
            System.out.println("Kullanım: java -jar dist/TavukCiftligi.jar [--headless [standard|short] | --test]");
            return;
        }
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("Grafik arayüzü için masaüstü oturumu gerekiyor. "
                + "Arayüzsüz doğrulama: java -jar dist/TavukCiftligi.jar --test");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                // Swing'in kendi görünümü, işletim sistemleri arasında tutarlı davranır.
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
                // Varsayılan Swing görünümü de tüm bileşenleri destekler.
            }
            new FarmFrame().setVisible(true);
        });
    }
}
