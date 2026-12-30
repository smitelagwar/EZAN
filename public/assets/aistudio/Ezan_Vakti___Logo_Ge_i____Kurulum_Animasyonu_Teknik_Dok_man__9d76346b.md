# Ezan Vakti — Logo Morphing, İlk Kurulum ve Ana Ekran Geçiş Sistemi Teknik Dokümanı

> **Yapay Zeka (AI) ve Geliştirici İçin Üst Düzey Talimat:**  
> Bu doküman **Ezan Vakti** uygulamasının açılış/karşılama (Welcome) ve kurulum tamamlama (Onboarding Finale) akışlarında kullanılacak **8 ikonlu vektör dönüşüm (morphing) sisteminin** eksiksiz teknik şartnamesidir.  
> Sistemi uygularken aşağıdaki **SVG path verilerini, geçiş sıralamasını, 3-katmanlı morphing mimarisini, zaman çizelgelerini, renk token'larını ve hata önleme kurallarını** birebir uygulayın. Hedef kalite standardı: **sıfır takılma (60/120 FPS), sıfır görsel kırılma/düğümlenme, meditatif ve mimari bir akışkanlık.**

---

## 1. Genel Vizyon ve Kullanıcı Deneyimi Mimarisi

**Ezan Vakti** uygulaması, kullanıcının ibadet vakitlerini takip ettiği dingin, sade ve güven veren bir yardımcıdır. Logo geçiş sistemi rastgele bir "slayt gösterisi" gibi değil; **İslami mimarinin temel formlarının (mihrap, hilal, kubbe, kemer, minare) birbirine evrilerek sonunda uygulamanın en saf özü olan `#26 Minare & Çeyrek Kubbe` logosunda karar kılması** şeklinde kurgulanmıştır.

Sistem uygulamada **üç ayrı bağlamda** çalışır:

| Bağlam | Nerede Çalışır? | Davranış Özeti | Süre |
| :--- | :--- | :--- | :--- |
| **Mod A — Karşılama Döngüsü (Ambient Welcome)** | Uygulama ilk kez açıldığında, kurulum başlamadan önceki "Hoş Geldiniz / Başla" ekranında | 8 ikon birbirine sakin, meditatif ve kesintisiz bir döngü içinde dönüşür. Kullanıcıyı bekletmez; buton her an aktiftir. | Sürekli döngü (~`2.55s` / adım) |
| **Mod B — Kurulum Büyük Finali (Grand Finale)** | Şehir, hesaplama yöntemi ve bildirim ayarları bitip **"Kurulumu Tamamla / Başla"** butonuna basıldığında | Seçili 7 motif artan bir ritimle (*crescendo*) birbirine evrilir, `#13 Hilal & Kubbe`'den hilal çözünürken içindeki yapı **`#26` resmi logosuna** genişler ve özel bir perde/ölçek efektiyle **Ana Ekrana** açılır. | Toplam `3.2s – 3.5s` (+ API gerekiyorsa akıllı bekleme) |
| **Mod C — Günlük Hızlı Açılış (Cold Launch)** | Kurulum tamamlandıktan sonraki her normal uygulama açılışında | Kullanıcı ezan vaktine hızlı ulaşmak ister; 8 ikonluk uzun sekans **tekrarlanmaz**. Yalnızca `#26` logosu `450ms–600ms` zarif bir mikro-animasyonla belirir ve ana ekran açılır. | `0.45s – 0.60s` |

---

## 2. Resmi İkon Envanteri ve Ham SVG Path Verileri

Tüm ikonlar **`viewBox="0 0 100 100"`** koordinat sisteminde, **yalnızca düz dolgu (`fill`, `stroke="none"`)** kullanır. Aşağıdaki 8 ikon, geçiş sırasına göre dizilmiştir.

### 2.1. İkon Kataloğu (Geçiş Sırasına Göre)

#### Adım 1 — `#09 İç İçe Mihrap` *(Açılış / Kapı)*
- **Parça Sayısı:** 2 (`Slot A`: Dış Kemer, `Slot B`: İç Kemer)
- **Optik Merkez Düzeltmesi:** `dx: 0, dy: 0`
- **Path Verileri:**
  - `Slot A`: `M16 86 V56 C16 33 30 19 50 14 C70 19 84 33 84 56 V86 H70 V56 C70 40 61 30 50 25 C39 30 30 40 30 56 V86 Z`
  - `Slot B`: `M35 86 V59 C35 46 41 38 50 33 C59 38 65 46 65 59 V86 H55 V60 C55 52 53 47 50 44 C47 47 45 52 45 60 V86 Z`

#### Adım 2 — `#27 Hilal & Kubbe Sade` *(Gece & Sükûnet)*
- **Parça Sayısı:** 2 (`Slot A`: Kubbe Yarım Küresi, `Slot B`: Üst Hilal)
- **Optik Merkez Düzeltmesi:** `dx: 0, dy: +1`
- **Path Verileri:**
  - `Slot A`: `M16 84 C16 60 31 46 50 46 C69 46 84 60 84 84 Z`
  - `Slot B`: `M52 14 C38 16 32 28 38 38 C43 44 53 45 61 40 C51 40 45 34 45 26 C45 20 48 16 52 14 Z`

#### Adım 3 — `#16 Vakit Kubbesi` *(Zaman & Kırılım)*
- **Parça Sayısı:** 2 (`Slot A`: Sol Kubbe Yarısı, `Slot B`: Sağ Kubbe Yarısı)
- **Optik Merkez Düzeltmesi:** `dx: 0, dy: +1`
- **Path Verileri:**
  - `Slot A`: `M18 84 V56 C18 32 32 18 50 14 V50 L28 84 Z`
  - `Slot B`: `M55 16 C72 21 82 35 82 56 V84 H36 L55 54 Z`

#### Adım 4 — `#01 Sütun & Kubbe` *(Akışkan Kenetlenme)*
- **Parça Sayısı:** 2 (`Slot A`: Sol Kavisli Sütun, `Slot B`: Sağ Kubbe Kaburgası)
- **Optik Merkez Düzeltmesi:** `dx: 0, dy: 0`
- **Path Verileri:**
  - `Slot A`: `M18 14 H36 V48 C36 67 45 77 58 82 C33 85 18 70 18 47 Z`
  - `Slot B`: `M40 20 C66 20 82 36 82 58 V86 H64 V56 C64 38 55 27 40 20 Z`

#### Adım 5 — `#29 İkiz Kavis` *(Dikeyleşme & Denge)*
- **Parça Sayısı:** 2 (`Slot A`: Sol Yükselen Kavis, `Slot B`: Sağ Kısa Kavis)
- **Optik Merkez Düzeltmesi:** `dx: 0, dy: +1`
- **Path Verileri:**
  - `Slot A`: `M20 84 V44 C20 26 32 16 50 14 C40 26 37 38 37 52 V84 Z`
  - `Slot B`: `M44 34 C66 34 80 48 80 68 V84 H63 V66 C63 52 55 42 44 34 Z`

#### Adım 6 — `#03 Yükselen Minare` *(Minare Formunun Doğuşu)*
- **Parça Sayısı:** 2 (`Slot A`: Sivri Külahlı Minare, `Slot B`: Sağ Çeyrek Kubbe Kavisi)
- **Optik Merkez Düzeltmesi:** `dx: -0.5, dy: +1`
- **Path Verileri:**
  - `Slot A`: `M26 12 C29 22 33 28 36 33 V86 H18 V33 C21 28 24 22 26 12 Z`
  - `Slot B`: `M41 26 C67 27 83 44 83 68 V86 H63 V66 C63 48 54 35 41 26 Z`

#### Adım 7 — `#13 Hilal & Kubbe` *(Büyük Final Öncesi Çekirdek — 3 Parçalı)*
- **Parça Sayısı:** **3** (`Slot A`: İç Minare, `Slot B`: İç Çeyrek Kubbe, `Slot C`: Kuşatan Büyük Hilal)
- **Optik Merkez Düzeltmesi:** `dx: 0, dy: 0`
- **Path Verileri (KRİTİK: Slot sırasına dikkat edin!):**
  - `Slot A` *(İç Minare)*: `M46 22 H56 V66 H46 Z`
  - `Slot B` *(İç Çeyrek Kubbe)*: `M60 36 C74 38 83 49 83 66 H60 Z`
  - `Slot C` *(Büyük Hilal — Aksesuar Katmanı)*: `M48 14 C25 18 14 37 16 58 C18 76 34 86 55 86 C68 86 78 81 84 74 C72 77 58 75 46 68 C31 58 27 37 40 22 C43 18 45 16 48 14 Z`

#### Adım 8 (FİNAL — RESMİ UYGULAMA LOGOSU) — `#26 Minare & Çeyrek Kubbe`
- **Parça Sayısı:** 2 (`Slot A`: Resmi Minare Sütunu, `Slot B`: Resmi Çeyrek Kubbe)
- **Optik Merkez Düzeltmesi:** `dx: -1, dy: 0` *(Minare sol kenarda dar, kubbe sağda geniş olduğundan `-1` birim sola optik dengeleme önerilir.)*
- **Önerilen Uygulama İkonu Ölçeği:** `%73` (`translate(13.50 13.50) scale(0.730)`)
- **Path Verileri:**
  - `Slot A` *(Minare)*: `M20 16 H34 V84 H20 Z`
  - `Slot B` *(Çeyrek Kubbe)*: `M40 36 C65 36 82 54 82 84 H40 Z`

---

## 3. Koreografi Mantığı ve Geometrik Ahenk Haritası

İkonların sırası rastgele seçilmemiştir; her adım bir sonraki adımın **siluetini, parça konumunu ve negatif alan yönünü** önceden hazırlar. Böylece insan gözü kesik kesik "ikon değişimi" değil, **tek bir heykelsi kütlenin akışkan başkalaşımını** izler.

### 3.1. Adım Adım Dönüşüm Senaryosu

| Geçiş | Görsel Hikâye | Slot A (Birincil Kütle) | Slot B (İkincil Kütle) | Slot C (Hilal Katmanı) |
| :--- | :--- | :--- | :--- | :--- |
| **`#09 → #27`** | İki iç içe mihrap kemeri yumuşar; dış kemer dolgun bir kubbeye oturur, iç kemer yükselip kıvrılarak tepede hilale dönüşür. | Dış kemer → Alt Kubbe | İç kemer → Üst Hilal | Pasif (`opacity: 0`) |
| **`#27 → #16`** | Kubbe yukarı esnerken üstteki hilal aşağı inip kubbeyi keskin bir vakit yarığıyla ikiye böler. | Alt Kubbe → Sol Kubbe Yarısı | Üst Hilal → Sağ Kubbe Yarısı | Pasif (`opacity: 0`) |
| **`#16 → #01`** | İki kubbe yarısı arasındaki yarık genişleyip kavislenir; sol parça aşağıdan kıvrılan sütuna, sağ parça kemer kaburgasına akışır. | Sol Yarım → Sol Sütun | Sağ Yarım → Sağ Kubbe | Pasif (`opacity: 0`) |
| **`#01 → #29`** | Sol sütunun alt kıvrımı düz tabana otururken üst ucu sivrileşir; ikiz kavis oluşur. | Sol Sütun → Sol Kavis | Sağ Kubbe → Sağ Kavis | Pasif (`opacity: 0`) |
| **`#29 → #03`** | Sol kavis tamamen dikleşip sivri külahlı minareye dönüşür; sağ kavis çeyrek kubbe kaburgası olarak sabitlenir. | Sol Kavis → Sivri Minare | Sağ Kavis → Çeyrek Kaburga | Pasif (`opacity: 0`) |
| **`#03 → #13`** | Minare ve sağ kubbe sağa doğru kompaktlaşarak çekirdek haline gelir; aynı anda sol taraftan zarif bir büyük hilal sarıcı bir yay çizerek sahneye girer. | Sivri Minare → İç Minare (`x:46..56`) | Sağ Kaburga → İç Çeyrek Kubbe (`x:60..83`) | **Giriş:** `scale(0.86) → 1.0`, `rotate(-14°) → 0°`, `opacity: 0 → 1` |
| **`#13 → #26` (BÜYÜK FİNAL)** | **İmza Anı:** Kuşatan büyük hilal şafak söküyormuş gibi dışa doğru açılıp çözünürken, içindeki minyatür minare ve çeyrek kubbe doğrudan tam ölçekli resmi **`#26`** logosuna büyüyüp kilitlenir! | İç Minare → Resmi Minare (`x:20..34`) | İç Çeyrek Kubbe → Resmi Çeyrek Kubbe (`x:40..82`) | **Çıkış:** `scale(1.0) → 1.24`, `rotate(0°) → -18°`, `opacity: 1 → 0` |

> **Neden `#13 → #26` Geçişi Bu Kadar Güçlüdür?**  
> `#13` logosunun içindeki iki küçük şekil (`Slot A` ve `Slot B`), geometrik olarak **`#26` resmi logosunun birebir minyatür halidir**. Bu sayede son geçişte hiçbir deformasyon veya düğümlenme olmaz: minare doğrudan minareye, çeyrek kubbe doğrudan çeyrek kubbeye genişlerken etrafındaki hilal zarifçe açılıp kaybolur.

### 3.2. Mod A (Karşılama Döngüsü) İçin Geri Dönüş Köprüsü (`#26 → #09`)

Karşılama ekranında animasyon sonsuz döngüde çalışacağı için `#26` logosunda biraz daha uzun (`2.4s`, marka mühürleme) beklenir, ardından `#09`'a yumuşak bir kapanış köprüsü yapılır:
- **Seçenek 1 (Önerilen — Temiz Morph):** `Slot A` (Minare) genişleyip kavislenerek `#09`'un Dış Kemerine, `Slot B` (Çeyrek Kubbe) sola kayıp simetrikleşerek `#09`'un İç Kemerine morph olur (`850ms`, `cubic-bezier(0.65, 0, 0.35, 1)`).
- **Seçenek 2 (Yumuşak Nefes Köprüsü):** Eğer cihaz performansı düşükse `#26` hafifçe `scale(0.94)` ve `opacity: 0` olurken `#09` `scale(1.04) → 1.0` ve `opacity: 0 → 1` ile `500ms`'de sahneyi devralır.

---

## 4. Teknik Mimari: Kusursuz Vektör Morphing Nasıl Kodlanır?

Ham SVG `d` string'lerini doğrudan birbirine interpolate etmeye çalışmak **spagetti, papyon (bowtie) ve köşe patlaması** hatalarına yol açar. Bunun yerine tüm platformlarda çalışan **3-Katmanlı Uniform Arc-Length Resampling** mimarisi uygulanmalıdır.

### 4.1. 3-Katmanlı (3-Slot) Sahne Yapısı

Sahne (Canvas/SVG) daima `100×100` mantıksal birimindedir ve üst üste 3 katmandan oluşur:

1. **`Layer 0` (Arka Plan / Perde):** Zümrüt (`#0F3D34`) veya seçili tema rengi.
2. **`Layer 1` (`Slot A` — Sürekli Morph Katmanı):** Her 8 ikonda da aktiftir (`opacity: 1`).
3. **`Layer 2` (`Slot B` — Sürekli Morph Katmanı):** Her 8 ikonda da aktiftir (`opacity: 1`).
4. **`Layer 3` (`Slot C` — Hilal Aksesuar Katmanı):** Yalnızca `#13` adımında aktiftir; `#03 → #13` sırasında yay çizerek belirir, `#13 → #26` sırasında büyüyüp dönerek çözünür.

### 4.2. Matematiksel Ön İşleme (Pre-Processing Pipeline)

Uygulama başlarken (veya derleme zamanında tek seferlik) her bir SVG path aşağıdaki 4 adımdan geçirilerek **`N = 64` noktalı kapalı poligon dizisine** (veya yumuşak Catmull-Rom/Cubic spline'a) dönüştürülür:

1. **Eşit Yay Uzunluğu Örnekleme (Uniform Arc-Length Resampling):**
   Toplam uzunluğu $L$ olan bir eğri üzerinde $i \in \{0, 1, \dots, N-1\}$ için örnekleme noktaları şu mesafelerde alınır:
   $$s_i = \frac{i}{N} \cdot L, \qquad P_i = \gamma(s_i) = (x_i, y_i)$$
   *(Öneri: Standart ekranlar için $N = 64$, büyük tablet/120Hz ekranlar için $N = 96$.)*

2. **Saat Yönü Normalizasyonu (Winding Order — Shoelace Formülü):**
   Bir şeklin saat yönünde (CW) diğerinin ters yönde (CCW) çizilmesi morph sırasında şekli kendi içine katlar. İşaretli alan hesaplanır:
   $$A = \frac{1}{2} \sum_{i=0}^{N-1} \left(x_i y_{(i+1)\bmod N} - x_{(i+1)\bmod N} y_i\right)$$
   Ekran koordinat sisteminde ($y$ aşağı artar) $A < 0$ ise nokta dizisi ters çevrilir (`reverse()`), böylece tüm 8 ikonun tüm parçaları garanti olarak **saat yönünde (CW)** olur.

3. **En İyi Başlangıç Noktası Hizalama (Cyclic Phase Alignment):**
   İki şekil $P$ (kaynak) ve $Q$ (hedef) arasındaki geçişte noktaların en kısa yoldan gitmesi için optimal kaydırma indeksi $k^*$ bulunur:
   $$k^* = \arg\min_{0 \le k < N} \sum_{i=0}^{N-1} \| P_i - Q_{(i+k)\bmod N} \|^2$$
   Hedef dizi $k^*$ kadar döndürülür (`rotateLeft(Q, k*)`). Bu tek adım, morphing'deki gereksiz dönme ve burkulmaların **%95'ini ortadan kaldırır**.

4. **İnterpolasyon ve Easing (Kare Kare Çizim):**
   $t \in [0, 1]$ ilerleme değeri önce zamansal eğriden geçirilir ($u = E(t)$), ardından her nokta doğrusal olarak hesaplanır:
   $$R_i(t) = (1 - u) P_i + u Q_i$$
   - **Önerilen Morph Easing Eğrisi:** `cubic-bezier(0.65, 0, 0.35, 1)` (Yumuşak başlar, ortada kararlı akar, hedefe ipek gibi oturur — asla mekanik/lineer görünmez).
   - **Final Mühürlenme (`#13 → #26`) Easing Eğrisi:** `cubic-bezier(0.22, 1, 0.36, 1)` (Güçlü bir ivmeyle açılır, hedefte son derece zarif ve ağırbaşlı yavaşlayarak durur).

### 4.3. Gelişmiş İnce Dokunuş: Mikro-Ölçek Nefesi (Subtle Kinetic Breath)

Saf nokta interpolasyonu sırasında şeklin ara karesi (özellikle `#09 → #27` ve `#27 → #16` geçişlerinde) $t = 0.5$ anında görsel olarak çok hafif küçülmüş veya şişmiş hissedilebilir. Bunu dengelemek için her morph sırasında konteynere çok ince bir **nefes eğrisi** uygulanır:
$$\text{scale}(t) = 1 - 0.035 \cdot \sin(\pi t)$$
Bu `%3.5`'lik mikro-büzülme ve geri açılma, geçişe **organik ağırlık ve elastikiyet** kazandırır (asla zıplayan çizgi film efekti yaratmaz).

### 4.4. Platform Bazlı Uygulama Rehberi

| Platform / Teknoloji | Önerilen Motor | Uygulama Özeti |
| :--- | :--- | :--- |
| **Flutter (Dart)** | `CustomPainter` + `dart:ui` `PathMetric` | SVG path'lerini `path_parsing` ile `Path`'e çevir. `computeMetrics()` üzerinden her şekli `N = 64` noktaya örnekle, Shoelace + Cyclic Alignment'ı `initState` içinde 1 kez hesapla ve `Float64List` olarak önbellekle. `AnimationController` ile `Canvas.drawPath` üzerinden 60/120 FPS çiz. |
| **React Native** | `@shopify/react-native-skia` + `reanimated` + `flubber` | `flubber.interpolate(pathA, pathB, { maxSegmentLength: 2 })` ile önceden örnekleme yap veya Skia `Path` üzerinde JS tarafında 64 noktalı Float32Array üretip UI Thread'de `useDerivedValue` ile çiz. **Asla her frame'de React `setState` kullanma!** |
| **Android (Jetpack Compose)** | `Canvas` + `android.graphics.PathMeasure` | `PathParser.createPathFromPathData()` ile path'leri yükle, `PathMeasure.getPosTan()` ile 64 nokta örnekle, `Animatable(0f)` ile UI thread'de sıfır allocation (ön-tahsisli `Path.rewind()`) yaparak çiz. |
| **iOS (SwiftUI)** | `Canvas` / `Shape` (`Animatable`) + `CGPath` | `CGPath` üzerine `N = 64` arc-length örnekleyici yaz (veya `TimelineView(.animation)` içinde `GraphicsContext.fill` kullan). Metal destekli `drawingGroup()` ile 120Hz ProMotion akıcılığı garanti edilir. |
| **Web (React / Next / Vanilla)** | `flubber` + `requestAnimationFrame` (veya GSAP `MorphSVG`) | `flubber.interpolate` interpolatörlerini başlangıçta dizi halinde oluştur, `rAF` döngüsünde doğrudan `<path d="...">` attribute'unu DOM üzerinden güncelle (React state re-render tetiklemeden). |
| **Alternatif (Kodsuz Tasarım Boru Hattı)** | **Rive (`.riv`) State Machine** | Eğer tasarım ekibi animasyonu Rive editöründe hazırlayacaksa: `WelcomeLoop` ve `OnboardingFinale` adlı iki State Machine durumu + `triggerFinale` / `dataReady` input'ları tanımlanır. Tüm platformlarda birebir aynı görünüm alınır. |

---

## 5. Detaylı Zaman Çizelgeleri ve Akış Senaryoları

### 5.1. Mod A — İlk Açılış / Karşılama Ekranı (Ambient Welcome)

Kullanıcı uygulamayı indirip ilk kez açtığında karşısına çıkan ekrandır.

- **Ekran Düzeni:**
  - **Üst/Orta Alan (%55):** Zümrüt (`#0F3D34`) veya Gece Siyahı (`#111214`) temiz zemin üzerinde, ekran genişliğinin yaklaşık `%32`–`%38`'i (telefonlarda `120dp–148dp`) boyutunda merkezlenmiş animasyonlu logo sahnesi.
  - **Alt Alan (%45):**
    - Başlık: **Ezan Vakti** (`Plus Jakarta Sans SemiBold`)
    - Alt metin: *"Sade, dingin ve tam vaktinde."*
    - Birincil CTA Butonu: **"Kuruluma Başla"** (Tam genişlik, yüksek kontrastlı `#E8DFC8` veya `#FFFFFF` buton, üzerinde `#0F3D34` metin).
- **Zamanlama Döngüsü (Sakin ve Meditatif):**
  - Her geçiş (Morph): **`750ms`** (`cubic-bezier(0.65, 0, 0.35, 1)`)
  - Ara ikonlarda bekleme (Hold): **`1400ms`**
  - `#26` Resmi Logoda bekleme (Hero Hold): **`2600ms`** *(Kullanıcının bilinçaltında ana logoyu tanıması için)*
  - Toplam 1 tam tur: ~`18.4 saniye`
- **Kullanıcı "Kuruluma Başla"ya Bastığında:**
  - Döngü sertçe kesilmez; logo hafifçe küçülerek (`scale 1.0 → 0.85`, `opacity 1 → 0`, `250ms`) sahneden çekilir veya bir sonraki adımın (Şehir Seçimi) üst başlığına küçük statik `#26` ikonu olarak yerleşir.
  - **Önemli:** Ekran kaydırıldığında veya arka plana alındığında döngü `pause()` edilerek pil tüketimi sıfırlanır.

---

### 5.2. Mod B — Kurulum Tamamlama Büyük Finali (Grand Finale & Ana Ekran Geçişi)

Kullanıcı şehir seçimi, konum/hesaplama tercihi ve bildirim izinlerini tamamlayıp son ekrandaki **"Tamamla / Başla"** butonuna bastığında bu sekans devreye girer.

#### Adım 1: Hazırlık ve Güvenli Kayıt (`t = 0ms`)
- **Kritik Mühendislik Kuralı:** Butona basıldığı milisaniyede:
  1. Buton kilitlenir (çift tıklama önlenir).
  2. Kullanıcının seçtiği şehir ve ayarlar yerel depolamaya (`SharedPreferences` / `UserDefaults` / `SQLite`) yazılır ve `onboarding_completed = true` olarak işaretlenir. *(Böylece animasyon ortasında telefon kapansa bile kullanıcı kurulumu baştan yapmak zorunda kalmaz.)*
  3. **Arka Planda Asenkron İşler Başlatılır:** Seçilen şehrin namaz vakitleri API'den çekilir, yerel veritabanına kaydedilir ve ezan bildirim alarmları planlanır. **Finale animasyonu bu işlemler için akıllı bir görsel maske görevi görür.**

#### Adım 2: Sahneye Giriş (`t = 0ms – 300ms`)
- Mevcut kurulum formu zarifçe aşağı kayıp solar (`translateY(+16dp)`, `opacity: 0`, `250ms`).
- Ekran tamamen marka zemin rengine (`#0F3D34` Zümrüt veya kullanıcının seçtiği koyu/açık tema rengine) bürünür.
- Merkezde `#09 İç İçe Mihrap` belirir (`scale 0.88 → 1.0`, `opacity: 0 → 1`, `300ms`).

#### Adım 3: Hızlanan Ritimli Morphing Sekansı (`t = 300ms – 2650ms`)
Final sekansında her ikon eşit sürede geçmez! İlk adımlar sakin başlar, ortada akış hızlanır (*crescendo*), `#13 → #26` geçişinde ise görkemli ve ağırbaşlı bir yavaşlamayla zirveye ulaşır:

| Zaman Aralığı | Aşama | Süre | Ritim Karakteri | Alttaki Durum Metni (Soft Fade) |
| :--- | :--- | :--- | :--- | :--- |
| `300ms – 450ms` | `#09` Hold | `150ms` | Sakin başlangıç | *"Ayarlarınız kaydediliyor"* |
| `450ms – 780ms` | `#09 → #27` Morph | `330ms` | Akıcı giriş | *"Ayarlarınız kaydediliyor"* |
| `780ms – 880ms` | `#27` Hold | `100ms` | Kısa nefes | *"Vakitler hesaplanıyor"* |
| `880ms – 1160ms` | `#27 → #16` Morph | `280ms` | Hızlanma | *"Vakitler hesaplanıyor"* |
| `1160ms – 1240ms` | `#16` Hold | `80ms` | Ritim artışı | *"Vakitler hesaplanıyor"* |
| `1240ms – 1500ms` | `#16 → #01` Morph | `260ms` | Zirve akış | *"Vakitler hesaplanıyor"* |
| `1500ms – 1570ms` | `#01` Hold | `70ms` | Akışkan geçiş | *"Bildirimler hazırlanıyor"* |
| `1570ms – 1820ms` | `#01 → #29` Morph | `250ms` | Zirve akış | *"Bildirimler hazırlanıyor"* |
| `1820ms – 1890ms` | `#29` Hold | `70ms` | Hızlı nefes | *"Bildirimler hazırlanıyor"* |
| `1890ms – 2150ms` | `#29 → #03` Morph | `260ms` | Minare doğuşu | *"Bildirimler hazırlanıyor"* |
| `2150ms – 2240ms` | `#03` Hold | `90ms` | Hazırlık | *"Ezan Vakti hazır"* |
| `2240ms – 2540ms` | `#03 → #13` Morph | `300ms` | Hilal kucaklaması | *"Ezan Vakti hazır"* |
| `2540ms – 2700ms` | `#13` Hold | `160ms` | **Dramatik duraksama** | *"Ezan Vakti hazır"* |
| `2700ms – 3220ms` | **`#13 → #26` FİNAL MORPH** | **`520ms`** | **Ağırbaşlı açılım (`easeOutExpo`)** | **Metin: "Ezan Vakti"** *(Kalıcı marka başlığı)* |
| `3220ms – 3620ms` | **`#26` Mühürlenme (Hero Hold)** | **`400ms`** | Haptik tık + dingin odak | **"Ezan Vakti"** |

> **Akıllı Veri Senkronizasyonu (Smart Hold Kuralı):**  
> `t = 3620ms` anında arka plandaki vakit hesaplama/API çağrısı henüz bitmediyse, sistem **asla hata vermez veya donmuş gibi görünmez**. `#26` logosu çok hafif, sakin bir nefes animasyonu (`scale 1.0 ↔ 1.03`, `1200ms` periyot) yapmaya başlar. Veri gelir gelmez (veya maksimum `5000ms` timeout'ta çevrimdışı/yerel hesaplama fallback'i devreye girerek) Adım 4'e geçilir!

#### Adım 4: Ana Ekrana İmza Geçiş Efekti (`t = 3620ms – 4220ms`, `600ms`)

Kullanıcıyı şaşırtacak ve "uygulama gerçekten açıldı" hissini zirveye çıkaracak **birincil önerilen geçiş efekti** aşağıdadır:

##### Birincil Öneri: **"Mühürlü Yükseliş ve Kademeli Perde Açılışı" (Emerald Reveal + Staggered Lift)**
1. **Faz 4A (`0ms – 220ms`):** Merkezdeki `#26` logosu hafifçe gerilip (`scale 1.0 → 0.95`) ardından yukarı doğru hafif bir ivmeyle hareket ederken (veya ana ekranın üst barındaki küçük `#26` ikonunun tam koordinatına **Shared Element / Hero Transition** ile kayıp küçülürken), alttaki "Ezan Vakti" yazısı `150ms`'de solarak kaybolur.
2. **Faz 4B (`120ms – 520ms`):** Zümrüt renkli (`#0F3D34`) tam ekran perde, iki seçenekten biriyle açılır:
   - **Varyasyon 1 (Mimari Perde — En Sade ve Prestijli):** Zümrüt zemin yukarı doğru `cubic-bezier(0.76, 0, 0.24, 1)` eğrisiyle çekilerek ana ekranın **Üst Vakit Kartı / Header** alanına dönüşür (eğer ana ekranın üst kısmı zümrüt ise kusursuz bütünleşir!).
   - **Varyasyon 2 (Işık Yayılımı / Iris Reveal):** `#26` logosunun merkezinden dışa doğru yumuşak dairesel bir maske (radial clip-path) açılarak ana ekranı ortaya çıkarır.
3. **Faz 4C (`220ms – 600ms`):** Ana ekranın elemanları bir anda pat diye belirmek yerine **kademeli (staggered)** olarak `translateY(+20dp) → 0` ve `opacity: 0 → 1` ile yerine oturur:
   - `220ms`: Kalan süre sayacı (Hero Timer)
   - `290ms`: Şehir & tarih satırı
   - `360ms`: 6 vakit listesi (İmsak, Güneş, Öğle, İkindi, Akşam, Yatsı — her satır `30ms` gecikmeli)
   - `440ms`: Alt navigasyon çubuğu (Bottom Navigation Bar)

---

## 6. Renk, Tema, Tipografi ve Dokunsal (Haptik) Sistem

### 6.1. Onaylı Renk Eşleşmeleri (Animasyon Sahnesi İçin)

| Tema Modu | Sahne Zemini | İkon Dolgu Rengi | Alt Durum Metni |
| :--- | :--- | :--- | :--- |
| **Marka Zümrüt (Önerilen Varsayılan)** | `#0F3D34` | `#E8DFC8` (Sıcak Kum) | `rgba(232, 223, 200, 0.72)` |
| **Gece Siyahı (Dark Mode)** | `#111214` | `#F4F1EA` (Kırık Beyaz) | `rgba(244, 241, 234, 0.65)` |
| **Saf Beyaz (Light Mode)** | `#FFFFFF` | `#0F3D34` (Zümrüt) veya `#141414` (Siyah) | `rgba(20, 20, 20, 0.58)` |
| **Editoryal Taş (Warm Light)** | `#EBE8E2` | `#141414` (Kömür Siyahı) | `rgba(20, 20, 20, 0.60)` |

> **Önemli Renk Kuralı:** Kurulum ekranı hangi temada olursa olsun, **Büyük Final** için **Marka Zümrüt (`#0F3D34` + `#E8DFC8`)** kullanılması uygulamanın marka kimliğini (uygulama ikonu ile birebir uyum) en güçlü şekilde mühürler. Eğer kullanıcı kurulumda açıkça "Saf Siyah / AMOLED" tema seçtiyse final sahnesi `#111214` + `#F4F1EA` olarak açılabilir.

### 6.2. Dokunsal Geri Bildirim (Haptic Feedback) Haritası

Haptik geri bildirim abartılmamalı; yalnızca **iki kritik anda** kullanılmalıdır (sistem titreşim ayarlarına saygı duyularak):
1. **`t = 3220ms` (`#13 → #26` Kilitlenme Anı):** Çok ince, temiz bir onay tıklaması (`iOS: UIImpactFeedbackGenerator(.light)` / `Android: HapticFeedbackConstants.CLOCK_TICK` veya `CONFIRM`).
2. **`t = 3620ms` (Ana Ekran Perdesi Açılırken):** Yumuşak başarı hissi (`iOS: UINotificationFeedbackGenerator().notificationOccurred(.success)` / `Android: HapticFeedbackConstants.GESTURE_END`).

*(Ara ikon geçişlerinin her birinde titreşim KULLANILMAMALIDIR; 7 kez üst üste titremek kullanıcıyı rahatsız eder ve ucuz hissettirir.)*

---

## 7. Karşılaşılabilecek Bütün Teknik Sıkıntılar, Riskler ve Kesin Çözümleri

Aşağıdaki 12 problem, vektör morphing ve açılış animasyonlarında geliştiricilerin ve yapay zeka araçlarının **en sık düştüğü hatalardır**. Uygulama geliştirilirken bu maddelerin tamamı baştan çözülmelidir.

### Sorun 1: Spagetti / Papyon (Bowtie) Şeklinde Bozulmuş Morph Geçişi
- **Neden Olur?** İki SVG path'inin nokta sayısı, çizim yönü (CW/CCW) veya başlangıç noktası farklıdır.
- **Kesin Çözüm:** Bölüm 4.2'deki **3 aşamalı normalizasyon** (64 noktalı Arc-Length Resampling + Shoelace CW zorlaması + Cyclic Minimum-Distance Alignment) kesinlikle uygulanmalıdır. Ham SVG path string'leri asla doğrudan interpolate edilmemelidir.

### Sorun 2: `#13 Hilal & Kubbe` İkonunun 3 Parçalı Olması (Diğer 7 İkon 2 Parçalı)
- **Neden Olur?** 2 parçalı bir ikondan 3 parçalı bir ikona geçerken 3. parça ya aniden "pat diye" ekranda belirir ya da yanlış parçayla birleşir.
- **Kesin Çözüm:** **3-Slot Mimarisi** zorunludur. `#13`'ün içindeki minare `Slot A`'ya, içindeki çeyrek kubbe `Slot B`'ye eşlenir; dışındaki büyük hilal ise bağımsız **`Slot C`** katmanında tutulur. `#03 → #13` geçişinde `Slot C` dönerek ve büyüyerek (`scale 0.86 → 1.0`, `rotate -14° → 0°`, `opacity 0 → 1`) sahneye girer; `#13 → #26` geçişinde dışa doğru genişleyip (`scale 1.0 → 1.24`, `rotate 0° → -18°`, `opacity 1 → 0`) kaybolur.

### Sorun 3: İkonlar Arası Görsel Zıplama (Optik Merkez & Taban Kayması)
- **Neden Olur?** Bazı ikonlar `y=12..86` aralığındayken bazıları `y=16..84` aralığındadır; `#26` ise sağ ağırlıklıdır.
- **Kesin Çözüm:** Bölüm 2.1'de her ikon için verilen **`dx, dy` optik merkez ofsetleri** doğrudan örnekleme noktalarına ön-işleme sırasında eklenmelidir. Böylece 8 ikonun tamamı tek bir sabit eksen üzerinde ağırlık merkezi hiç şaşmadan dönüşür.

### Sorun 4: Kurulum Sonu İşlemleriyle Çakışan Takılma (Frame Drop / Jank)
- **Neden Olur?** Kullanıcı "Tamamla"ya bastığında uygulama aynı anda SQLite veritabanı yazar, JSON parse eder, 30 günlük ezan alarmı kurar ve animasyon çizmeye çalışır. Ana thread (UI Thread) bloklanınca animasyon takılır.
- **Kesin Çözüm:**
  - Tüm 8 ikonun `64` noktalı koordinat dizileri animasyon başlamadan önce **arka plan thread'inde** (Flutter `Isolate`, Android `Dispatchers.Default`, iOS `Task.detached`, Web `Worker` veya init anında) hazırlanır.
  - Ağ istekleri, veritabanı kayıtları ve bildirim zamanlaması **kesinlikle IO/Background thread'de** çalıştırılır.
  - Render döngüsünde her karede yeni `Path` veya dizi nesnesi (`new Array`, `new Path`) **oluşturulmaz**; önceden ayrılmış (pre-allocated) buffer'lar yeniden kullanılır (`path.rewind()`).

### Sorun 5: İnternet Yavaşlığı veya API Hatası Nedeniyle Animasyonun Takılı Kalması
- **Neden Olur?** Animasyon bitişi API cevabına sıkı sıkıya bağlanırsa, kullanıcının interneti yokken veya Diyanet/vakit sunucusu yavaşken uygulama final ekranında sonsuza kadar bekler.
- **Kesin Çözüm:**
  - `minDuration = 3620ms` (animasyon erken kesilmez), `maxWaitAfterFinale = 4500ms` (en fazla 4.5 sn nefes alarak beklenir).
  - İdeal mimaride ezan vakitleri **çevrimdışı astronomik hesaplama** (Adhan kütüphanesi vb.) ile anında hesaplanabilir veya önbellekli şehir tablosu kullanılır; API cevabı geç kalırsa timeout sonunda çevrimdışı verilerle Ana Ekrana geçilir ve arka planda sessizce güncellenir.

### Sorun 6: Native Splash'ten Uygulama İçi Karşılama Ekranına Geçerken "Beyaz Flaş" (Flash of White)
- **Neden Olur?** Android `SplashScreen` / iOS `LaunchScreen.storyboard` beyaz veya siyah renkteyken uygulama ilk karesini `#0F3D34` Zümrüt çizene kadar 100-200ms beyaz ekran parlar.
- **Kesin Çözüm:**
  - Android `values/styles.xml` (`windowSplashScreenBackground`) ve iOS `LaunchScreen` arka plan rengi birebir **`#0F3D34`** (Zümrüt) olarak ayarlanmalı ve ortasına `#26` logosu (`#E8DFC8`) konulmalıdır.
  - İlk açılışta Native Splash kalktığı anda uygulama içi ilk kare aynı `#0F3D34` zeminle başlar; sıfır renk patlaması yaşanır.

### Sorun 7: Final Sırasında Uygulamanın Kapatılması veya Arka Plana Atılması
- **Neden Olur?** Kullanıcı tam final animasyonu oynarken gelen aramaya cevap verir veya uygulamayı kapatır. Eğer `onboarding_completed` bayrağı animasyonun *sonunda* kaydediliyorsa, kullanıcı geri döndüğünde tüm kurulumu baştan yapmak zorunda kalır.
- **Kesin Çözüm:** Ayarlar ve `onboarding_completed = true` bayrağı **animasyonun 0. milisaniyesinde (butona basıldığı an)** kalıcı depolamaya yazılır. Animasyon sırasında uygulama arka plana alınıp geri dönüldüğünde:
  - Eğer geçen süre `> 1.5s` ise kullanıcıyı bekletmeden doğrudan Ana Ekrana yönlendirilir.
  - Eğer `< 1.5s` ise kaldığı yerden yumuşakça devam eder.

### Sorun 8: Geri Tuşu (Android Back), Jestler ve Çift Tıklama Koruması
- **Neden Olur?** Final sekansı oynarken kullanıcı yanlışlıkla Android geri tuşuna basar veya swipe-back yapar; yarım kalmış kurulum ekranına döner ve durum bozulur.
- **Kesin Çözüm:** Mod B (Büyük Final) aktif olduğu `3.6s` boyunca sistem Geri tuşu (`PopScope` / `BackHandler` / `interactivePopGestureRecognizer`) geçici olarak kilitlenir ve navigasyon yığını (`Navigation Stack`) temizlenerek Ana Ekran yeni kök (`root`) ekran olarak açılır (Ana Ekrandan geri basınca kurulum ekranına dönülmemelidir!).

### Sorun 9: Erişilebilirlik — "Hareketi Azalt" (Reduce Motion) Ayarı
- **Neden Olur?** Hareket hassasiyeti olan kullanıcılar işletim sisteminden animasyonları kapatmıştır (`prefers-reduced-motion: reduce`, iOS `isReduceMotionEnabled`, Android `ANIMATOR_DURATION_SCALE == 0`).
- **Kesin Çözüm:** Sistem bayrağı `true` ise:
  - **Mod A (Karşılama):** Morphing kapatılır; yalnızca statik `#26` logosu gösterilir (veya `3s` aralıklarla sade `400ms` cross-fade).
  - **Mod B (Final):** Hızlı 8 ikon morphing atlanır; `#26` logosu `350ms` fade-in ile görünür, `600ms` bekler ve doğrudan fade ile Ana Ekrana geçilir.

### Sorun 10: Farklı Ekran Boyutları, Çentikler (SafeArea) ve Tablet Düzeni
- **Neden Olur?** Sabit piksel boyutları (ör. `260px`) küçük ekranlı telefonlarda (iPhone SE / 5.4" Android) alt metinle çakışır, tabletlerde ise çok küçük kalır.
- **Kesin Çözüm:** Logo sahne boyutu dinamik ve sınırlandırılmış (`clamp`) olmalıdır:
  $$\text{logoSize} = \text{clamp}\big(\min(W, H) \times 0.34,\; 112\text{dp},\; 180\text{dp}\big)$$
  Alt durum metni sahnenin tam `32dp` altında sabit yükseklikli bir kutuda yer alır (metin değiştiğinde logo yukarı-aşağı zıplamaz!).

### Sorun 11: Bellek Sızıntısı ve Pil Tüketimi (Mod A Döngüsü)
- **Neden Olur?** Karşılama ekranındaki sonsuz döngü (`Mod A`), kullanıcı kurulumun 2. adımına geçtiğinde widget/ekran bellekten silinmezse arka planda gizlice 60 FPS çizim yapmaya devam eder.
- **Kesin Çözüm:** Ekran görünürlük yaşam döngüsüne (`AppLifecycleState`, `onPause/onResume`, `VisibilityDetector`, `useFocusEffect`) bağlanarak ekran odaktan çıktığı an `AnimationController` durdurulmalı (`stop()`), ekran yok edildiğinde kesinlikle `dispose()` edilmelidir.

### Sorun 12: Eski / Düşük Donanımlı Cihazlarda 60 FPS Koruma
- **Neden Olur?** 6-7 yıllık giriş seviyesi Android cihazlarda yüksek nokta sayısı (`N = 96`) + blur/gölge efekti FPS'yi 25-30'a düşürebilir.
- **Kesin Çözüm:**
  - Logoların kendisinde **asla `drop-shadow`, `blur`, `gradient` kullanılmamalıdır** (zaten tasarım dilimiz saf düz dolgu!).
  - `N = 64` nokta sayısı tüm modern ve eski cihazlarda GPU'ya neredeyse sıfır yük bindirir.
  - Eğer ilk 3 karede ortalama frame süresi `> 32ms` (< 30 FPS) ölçülürse otomatik olarak `N = 32` örnekleme veya temiz cross-fade moduna düşen adaptif koruma eklenebilir.

---

## 8. Modüler Kod Yapısı Önerisi (AI İçin Dosya Mimarisi)

Bu sistemi uygulamanıza entegre ederken tek bir dev dosya yerine şu 4 temiz modüle ayırmanız önerilir:

```text
/branding/logo_morph/
├── logo_paths.dart (veya .ts / .kt / .swift)
│   └── 8 ikonun ham SVG path sabitleri, slot eşlemeleri (A/B/C) ve optik (dx, dy) ofsetleri
├── path_morph_engine.dart (veya .ts / .kt / .swift)
│   └── Arc-Length Resampling (N=64), Shoelace CW normalizasyonu, Cyclic Phase Alignment ve Lerp motoru
├── logo_morph_view.dart (veya .tsx / .kt / .swift)
│   └── 3-Slot Canvas/SVG renderer, mikro-nefes eğrisi, Reduce Motion desteği, yaşam döngüsü yönetimi
└── onboarding_finale_screen.dart (veya .tsx / .kt / .swift)
    └── Mod B zaman çizelgesi, arka plan API/DB senkronizasyonu, haptik tetikleyiciler ve Ana Ekran perde açılışı
```

---

## 9. Yapay Zeka / Geliştirici İçin Teslim Kontrol Listesi (Definition of Done)

Uygulama tamamlandığında aşağıdaki her maddenin tek tek doğrulandığından emin olun:

- [ ] **Geometri Doğruluğu:** 8 ikonun tamamı (`#09, #27, #16, #01, #29, #03, #13, #26`) bu dokümandaki birebir SVG path verileriyle çiziliyor; hiçbirinde ekstra stroke, gölge veya yuvarlatma yok.
- [ ] **Sıralama ve Ahenk:** Geçişler tam olarak `#09 → #27 → #16 → #01 → #29 → #03 → #13 → #26` sırasını izliyor.
- [ ] **Büyük Final Kırılımı (`#13 → #26`):** `#13`'teki büyük hilal (`Slot C`) büyüyüp dönerek çözünürken, içindeki minare (`Slot A`) ve çeyrek kubbe (`Slot B`) kesintisiz biçimde resmi `#26` logosuna genişliyor.
- [ ] **Sıfır Bozulma:** Tüm geçişlerde CW normalizasyonu + Cyclic Phase Alignment aktif; hiçbir ara karede papyon/düğümlenme oluşmuyor.
- [ ] **Mod A (Karşılama):** İlk açılış ekranında sakin döngü çalışıyor, kullanıcı butona her an basabiliyor, ekran kapanınca animasyon `dispose` oluyor.
- [ ] **Mod B (Kurulum Finali):** "Tamamla" butonuna basıldığında ayarlar anında kaydediliyor, arka planda vakitler hazırlanırken ~`3.6s` crescendo sekansı oynuyor ve `#26` mühürlendikten sonra Zümrüt perde/staggered lift ile Ana Ekrana geçiliyor.
- [ ] **Mod C (Günlük Açılış):** Kurulum sonrası normal açılışlarda kullanıcı 3.6 saniye bekletilmiyor; yalnızca `0.5s` hızlı `#26` açılışı çalışıyor.
- [ ] **Navigasyon Güvenliği:** Ana Ekrandan geri tuşuna basıldığında kurulum veya final ekranına geri dönülmüyor.
- [ ] **Erişilebilirlik & Çevrimdışı Dayanıklılık:** "Hareketi Azalt" açıkken sade geçiş çalışıyor; internet yoksa animasyon sonsuza kadar beklemeden yerel hesaplama ile Ana Ekrana açılıyor.
- [ ] **Renk Bütünlüğü:** Zümrüt (`#0F3D34`), Sıcak Kum (`#E8DFC8`), Gece Siyahı (`#111214`) ve Saf Beyaz (`#FFFFFF`) token'ları Native Splash'ten Ana Ekrana kadar flaşsız (parlamasız) uyumlu çalışıyor.