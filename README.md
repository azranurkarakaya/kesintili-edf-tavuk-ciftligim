# Tavuk Çiftliği — Kesintili EDF

Java Swing ile hazırlanmış, 10 gerçek tavuk iş parçacığı ve 3 kişilik yemlik içeren 90 saniyelik simülasyon. Piksel tavuklar ve grafikler kodla çizilir; resim dosyası, internet, Maven veya ek kütüphane gerekmez. PDF raporu bu teslimata dahil değildir.

## Çalıştırma

Windows, macOS veya Linux masaüstünde **Java 8 veya üzeri** gerekir. Java kuruluysa hazır uygulamayı çalıştırın:

```sh
java -jar dist/TavukCiftligi.jar
```

- **Windows:** `baslat.bat`
- **macOS:** `Baslat.command` dosyasına çift tıklayın; terminalden `sh Baslat.command` da kullanılabilir.
- **Linux:** `sh baslat.sh`

Arayüzden veri setini seçip **Başlat** düğmesine basın. Her simülasyon saniyesi gerçek bir saniyedir. Üç sayaç sırasıyla yeme ilerlemesini, kalan tokluğu ve ölüm eşiğine kalan süreyi gösterir. **Durdur** koşuyu iptal eder; tekrar başlatmak zamanı sıfırlar. 90. saniyede grafik sekmesi otomatik açılır. Çizgiler alttaki tavuk düğmeleriyle gizlenebilir; grafikte fareyle bir saniyenin değerleri incelenebilir. Küçük pencerelerde içerik kaydırılır.

## Kaynaktan derleme

**JDK 8 veya üzeri** gerekir. Ana klasörde:

```sh
# macOS / Linux
sh build.sh

# Windows
build.bat
```

Üretilen `dist/TavukCiftligi.jar` Java 8 uyumludur. Kaynak dosyalarının kodlaması UTF-8'dir. IDE kullanılıyorsa `src` kaynak klasörüdür; ana sınıf `farm.Main`.

## Doğrulama

```sh
java -jar dist/TavukCiftligi.jar --test
```

Testler gerçek tavuk thread'leriyle EDF sırasını, 3 yer sınırını, kovulmayı, orantılı tokluğu, deadline korunmasını, ölüm sonrası devamı, deterministik sonuçları ve thread kapanışını kontrol eder. Duvar saati beklemeden iki veri setinin sonucunu almak için:

```sh
java -jar dist/TavukCiftligi.jar --headless standard
java -jar dist/TavukCiftligi.jar --headless short
```

## Zaman kuralları

- Başlangıçta tüm tavuklar tam toktur; ilk açlıkları kendi T sürelerinin sonunda başlar.
- Açlık anında `mutlak deadline = o anki saniye + S` hesaplanır. Yemliğe giriş bu deadline'ı değiştirmez; açlık sayacı yemek yerken de ilerler.
- Aynı saniyenin tüm durum güncellemeleri bitince monitör EDF seçimini yapar. Boş yerlere en yakın deadline girer. Yemlik doluysa, bekleyenin deadline'ı en uzak yiyenden **kesin olarak daha yakınsa** kovulma gerçekleşir. Eşitlikte mevcut yiyen kalır; bekleyenler tavuk numarasına göre sıralanır.
- Kovulmada `oran = yenilen saniye / C`, `yeni tokluk = ceil(T × oran)`. Pozitif süre, saniye hassasiyeti için yukarı yuvarlanır. Grafikte ilk kısmi tokluk tam oranla gösterilir ve kalan dinlenme süresine göre sıfıra iner. Yeniden acıkınca yeni açlık dönemi başlar.
- Yemek tam deadline anında biterse tamamlanma başarılı kabul edilir. Bitmezse tavuk ölür. Ölen tavuklar yemliği işgal etmez; simülasyon 90. saniyeye kadar devam eder.
- Zaman 0–90 dahil **91 örnek** kaydedilir. Grafikte tok tavuk için kalan doygunluk, aç tavuk için negatif açlık oranı, yiyen tavuk için `100 × yenilen/C`, ölü tavuk için −100 gösterilir. Yeme ilerlemesi pozitif olsa bile deadline tehlikesi sürebilir; ayrı ölüm sayacı bunu gösterir.

Bu kurallarla standart senaryoda 10 tavuk hayatta kalır. `S₀=10, S₂=11, S₈=12` senaryosunda Tavuk 2: 36 sn, Tavuk 0: 37 sn, Tavuk 6 ve 8: 43 sn'de ölür. 0, 2 ve 8 için S, C'den küçüktür. Tavuk 6 son açlık döneminde 9 saniye beklediği için kalan 6 saniyede C=10 öğününü tamamlayamaz. İki senaryo da 90 saniyeye ulaşır; arayüz gerçek kayıtlardan üretilen sonuçları gösterir.

## Kaynak düzeni

| Dosya | Görevi |
| --- | --- |
| `Chicken.java` | Her tavuğun bağımsız iş parçacığı |
| `FeederMonitor.java` | `ReentrantLock`, `Condition`, EDF kuyruğu, kovulma ve durumlar |
| `SimulationEngine.java` | Saniyelik saat, 90 saniye sınırı ve güvenli thread kapanışı |
| `Scenario.java`, `ChickenConfig.java` | İki veri seti ve C/T/S parametreleri |
| `ChickenSnapshot.java`, `FarmSnapshot.java`, `SimulationResult.java` | Değişmez anlık kayıtlar, geçmiş ve sonuç özeti |
| `ChickenState.java` | TOK / ACIKTI / YİYOR / ÖLÜ durumları |
| `FarmFrame.java`, `ChickenCard.java` | Swing arayüzü ve üç ilerleme çubuğu |
| `SatietyChart.java`, `PixelChicken.java` | 10 renkli grafik ve özgün piksel tavuklar |
| `Main.java`, `SimulationSelfTest.java` | Başlangıç ve bağımlılıksız kontroller |
