# EZAN Uygulaması — Vakit Geldiğinde Ezan & Bildirim Gelmeme Sorunları Kök Neden Analizi ve Çözüm Raporu

> **İncelenen Depo:** `https://github.com/smitelagwar/EZAN`  
> **Yerel Kopya:** `C:\Users\hsyn\Desktop\EZAN`  
> **Güncel İncelenen Commit:** `3b6dcca` (`2027-01-02 13:51:03 +0300` — `fix(alarm): update alarm scheduling and alert activity behaviors`, `v9.0`, `versionCode = 9`, `targetSdk = 37`, `minSdk = 24`)  
> **Önceki Denetim Tabanı:** `d155f2c` (`2027-01-02 12:59:23 +0300`)  
> **Denetim Yöntemi:** Satır satır `git show 3b6dcca` + tam kaynak kod & birleştirilmiş `AndroidManifest.xml` incelemesi + gerçek cihaz ekran görüntüsü analizi + yerel Gradle / Robolectric (API 36) test koşuları (`191` mevcut test + `15` özel `3b6dcca` doğrulama testi).  
> **Kaynak Kod Değişikliği:** Bu çalışma salt-okunur teşhis ve test amaçlıdır; uygulamanın kaynak kodunda kalıcı değişiklik yapılmamıştır.

---

## 1. Commit `3b6dcca` Değerlendirmesi: Ne Gerçekten Çözüldü, Ne Hâlâ Açık, Ne Yeni Bozuldu?

GitHub'a pushlanan **`3b6dcca`** commit'i (10 dosya, +386 / -71 satır) doğrudan *"Öğle ezanı titreşimde çalmadı, tam ekran alarm gelmedi"* şikâyetine odaklanmış ve **önemli birkaç gerçek iyileştirme** yapmıştır. Ancak önceki rapordaki **24 sorundan yalnızca 1'i tam, 5'i kısmen** çözülmüş; **18'ine hiç dokunulmamış** ve commit'in kendi içinde **3 yeni P0 regresyon (`B-25`, `B-26`, `B-27A/B`)** ortaya çıkmıştır.

> **Not (Ekran Görüntüsündeki 3 Manuel Dosya):** Önceki ajanın "Manual edit" bölümünde görünen `.build-outputs/app-debug.apk`, `app/build.gradle.kts` ve `debug.keystore.base64` değişiklikleri GitHub `origin/main` dalına pushlanmamıştır (binary APK ve keystore'un Git'e girmemesi güvenlik açısından doğrudur; ancak `app/build.gradle.kts` içindeki yerel test/derleme düzeltmeleri de depoya yansımamıştır).

### 1.1 `3b6dcca` ile Gerçekten İyileşenler ✅
1. **Tüm ana vakitler + Sahur artık `AlarmManager.setAlarmClock()` ile kuruluyor** (`PrayerAlarmScheduler.kt:311-321`, `DirectBootAlarmMirror.kt:208`). Artık Güneş'ten sonra gelen Öğle, İkindi, Akşam, Yatsı vakitleri `setExactAndAllowWhileIdle()` seviyesine düşürülmüyor. *(Önceki `B-05` kısmen çözüldü.)*
2. **Geçici ses odağı kaybı (`AUDIOFOCUS_LOSS_TRANSIENT`) artık `EzanPlaybackService`'i öldürmüyor** (`EzanPlaybackService.kt:147`). Canlı test `FIXED_B01` ile doğrulandı. *(Ancak aynı değişiklik yeni `B-27A` yarışını doğurdu.)*
3. **Ses tuşu ve ters çevirme sahte susturmalarında önemli sertleştirme** (`EzanAudioFocusPlayer.kt:134-135, 728-739, 776-788, 948-956, 1015-1026`):
   - `STREAM_MUSIC` ve `STREAM_NOTIFICATION` izleme listesinden çıkarıldı (`FIXED_B04` ile doğrulandı).
   - `SELF_VOLUME_CHANGE_GRACE_MS` `1200 ms → 2200 ms` artırıldı ve grace sonunda `volumeBaselineResnapshotted` eklendi.
   - İlk titreşim motoru sarsıntısının ters çevirmeyi yanlış tetiklemesini önleyen `FLIP_SENSOR_ARM_GRACE_MS = 1200 ms` eklendi.
   - Alarm akışı için `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` ve `setWillPauseWhenDucked(false)` kullanıldı.
4. **HyperOS "sessiz kanal" bastırmasına karşı yeni `v3` alarm kanalı** (`PrayerNotificationHelper.kt:35, 468-500` + `res/raw/alarm_channel_silent.wav`, `1004 byte`, `60 ms`, `8 kHz` mono PCM, `0` sıfır-dışı örnek): Kanal `USAGE_ALARM` + `setBypassDnd(true)` ile tanımlandı ve eski `v2` kanalı siliniyor.
5. **Erken ekran uyandırma yarışı giderildi & `singleInstance` eklendi:** `wakeScreenBrieflyIfOff()` artık `startForeground()` öncesinde değil 450 ms failsafe içinde çağrılıyor; `PrayerAlertActivity` `android:launchMode="singleInstance"` yapıldı (`AndroidManifest.xml:78`).

### 1.2 `3b6dcca` Sonrası Hâlâ AÇIK Olan ve YENİ Doğan Kritik Sorunlar 🔴
1. **[YENİ P0 — `B-27A` & `B-27B`] `EzanPlaybackService` durma izleyicisi kırıldı + her vakit sonrası "silinemeyen zombi bildirim" kalıyor:**
   - `EzanAudioFocusPlayer.stopLocked()` önce `_activePlayback = null`, sonra `_isPlaying = false`, en son `_lastStopReason = reason` yazıyor. `EzanPlaybackService`'teki yeni `activePlayback.collectLatest` (`Dispatchers.Main.immediate`) senkron çalıştığı anda `isPlaying == true` gördüğü için **durma olayını tamamen kaçırıyor** (`NEW_BUG_B27A` canlı doğrulandı).
   - `3b6dcca` bildirime `setOngoing(true)` ve `setAutoCancel(false)` ekledi; ancak ezan doğal bittiğinde `STOP_FOREGROUND_DETACH` bildirimi **güncellemeden** ayırıyor → bildirim çubuğunda `FLAG_ONGOING_EVENT = true`, `FLAG_AUTO_CANCEL = false` ve bayat **"Ezanı Sustur"** düğmeli zombi bildirim takılı kalıyor (`NEW_BUG_B27B` canlı doğrulandı).
2. **[YENİ P0 — `B-25`] 450 ms `CountDownLatch` / Main-Thread geçişinde çift bildirim ve çift aktivite başlatma yarışı:**
   - Main Thread'den çağrıldığında (veya soğuk Doze uyanışında FGS >450 ms sürdüğünde) `promotion.foregroundPosted == false` dönüyor → `PrayerNotificationHelper` `notify()` ile bildirimi basıyor, milisaniyeler sonra `EzanPlaybackService.onStartCommand()` aynı `notificationId` ile `startForeground()` çağırıp **ikinci kez** basıyor (`NEW_BUG_B25` canlı doğrulandı). Üstelik `3b6dcca`'ya eklenen yeni Robolectric testi Main Thread'de koştuğu için yeni `EzanPlaybackService` kod yolunu **hiç çalıştırmadı**.
3. **[YENİ P0 — `B-26`] Tam ekran alarm / BAL akışında 3 gizli kusur:**
   - `EzanPlaybackService` yorumunun aksine Android 14–16'da `mediaPlayback` FGS **BAL (Background Activity Launch) muafiyeti taşımaz**. `PrayerNotificationHelper.kt:403`'teki `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` API 35+/36'da **deprecated** (Kotlin derleyicisi uyarı veriyor) ve sessiz BAL engeli exception fırlatmadığı için fallback'e hiç düşmüyor.
   - FGS başlatılamazsa (`serviceStarted == false`) ve ekran kilitliyse `PrayerNotificationHelper.kt:381` failsafe ekran uyandırma ve aktivite başlatmayı tamamen atlıyor.
   - `FULL_SCREEN_INTENT_FAILSAFE_MS = 450 ms`, soğuk Compose `PrayerAlertActivity` açılışı (500–1200 ms) için çok kısa olduğundan çift açılış/erken ekran uyandırma üretebiliyor.
4. **[HÂLÂ AÇIK P0'lar — `B-02`, `B-03`, `B-04` (kalıntı), `B-05`, `B-06`, `B-07`, `B-08`, `B-09`]:**
   - **`B-02`:** `EzanPlaybackService` `payload == null` iken hâlâ `startForeground()` çağırmadan çıkıyor (Android 12–16 çökmesi).
   - **`B-03`:** Ekran açıkken normal ekran kararması (`ACTION_SCREEN_OFF`) hâlâ `POWER_KEY` sanılıp hem ezanı kesiyor hem bildirimi siliyor (`STILL_OPEN_B03`).
   - **`B-04` (kalıntı):** `STREAM_RING` hâlâ izleniyor → `STREAM_ALARM` üzerinde ezan çalarken DND / `PrayerAutoSilentReceiver` (135 sn sonrası) / profil değişimi `STREAM_RING`'i değiştirirse ezan kesilip bildirim siliniyor (`STILL_OPEN_B04_residual`).
   - **`B-05` & `B-12`:** `PrayerAlarmReceiver.kt`'ye hiç dokunulmadı; `MAX_LATE_GRACE_MS` hâlâ **2 dakika** (`STILL_OPEN_B05`) ve ön hatırlatmalar + Cuma hatırlatması hâlâ asla `setAlarmClock()` almıyor (`STILL_OPEN_B12`).
   - **`B-06`:** `scheduleUpcomingAlarms()` hâlâ kilitsiz (`synchronized` yok) ve OS/HyperOS alarmları sildiğinde `ON_RESUME` parmak izi hâlâ 0 alarm bırakıyor (`STILL_OPEN_B06`).
   - **`B-07`:** `PrayerAlarmReceiver`, `EzanPlaybackService`, `EzanStopReceiver`, `PrayerAlertActivity` manifestte hâlâ `directBootAware="false"` (`STILL_OPEN_B07`).
   - **`B-08`:** Yeni `v3` kanalı bile başlangıçta oluşturulmuyor (`STILL_OPEN_B08`), eski `v2` ayarları ilk vakit anında siliniyor, `CHANNEL_VIBRATE` hâlâ `bypassDnd = false`, ve `STREAM_ALARM == 0` + DND `SecurityException` sessizliği + 0 dB fallback eksikliği sürüyor.
   - **`B-09`:** `POST_NOTIFICATIONS` kapalıyken FGS ve `PrayerAlertActivity` hâlâ atlanıyor (`STILL_OPEN_B09`).
5. **[HÂLÂ AÇIK P1/P2/P3'ler — `B-10..B-23`]:** `isStaleCityAlarm` `cacheKey` hatası, gece yarısı `23:59` ledger zehirlenmesi, `catch (_: Throwable)` sıfır teşhis günlüğü, gerçek alarm hattını test etmeyen "Test Bildirimi", kapalı `v3` kanalı / `STREAM_ALARM == 0` / Pil Tasarrufu varken bile %100 READY gösteren `EzanHealthChecker`, tıklayınca sahte tamamlanan OEM adımları, 10 sn receiver ANR riski, `VakitViewModel` Sahur & ay geçişi, `RTC` canlı sayaç, ölü `enqueueLowCacheTopUp`, özel MP3 kalıcı izni ve Windows Türkçe locale test kırığı **tamamen açık duruyor**.

### Güncel Durum & Kanıt Matrisi (`3b6dcca`)

| Durum | Kodlar | Adet |
| :--- | :--- | :---: |
| **✅ ÇÖZÜLDÜ** (kenar notlu) | `B-01` *(ancak `B-27A` doğurdu)* | **1** |
| **🟡 KISMEN ÇÖZÜLDÜ** (kritik açık sürüyor) | `B-04`, `B-05`, `B-06`, `B-08`, `B-09` | **5** |
| **🔴 HİÇ DOKUNULMADI — AÇIK** | `B-02`, `B-03`, `B-07`, `B-10`..`B-24` | **18** |
| **🆕 YENİ REGRESYON (`3b6dcca`)** | `B-25`, `B-26`, `B-27` (`B-27A` + `B-27B`) | **3** |
| **TOPLAM TAKİP EDİLEN** | `B-01` .. `B-27` | **27** *(26 açık/kısmi/yeni + 1 çözülen)* |

---

## 2. Yapılan Testler ve Canlı Doğrulama Kanıtları (`3b6dcca`)

| Test Koşusu | Komut / Ortam | Sonuç | Bulgular |
| :--- | :--- | :--- | :--- |
| **1. `3b6dcca` Mevcut Tam Test Paketi (`en_US` JVM)** | `-I test_locale.gradle testDebugUnitTest --continue` | **191 test: 190 PASS, 1 FAIL** | Yeni eklenen 2 test (`AlarmFreshnessAndAuditRegressionTest`) geçti; `VakitDatabase MIGRATION_3_4` hâlâ Windows SQLite WAL kilidiyle kaldı (`B-23`). Kotlin derleyicisi `PrayerNotificationHelper.kt:403` için `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` deprecated uyarısı verdi (`B-26`). |
| **2. Varsayılan Windows (`tr_TR`) Test Koşusu** | `gradle-wrapper.jar testDebugUnitTest` (önceki + build dosyası değişmedi) | **180+ FAIL (`UnsatisfiedLinkError`)** | `app/build.gradle.kts` değişmediğinden Türkçe Windows yerel ayarında Conscrypt `"wındows-x86_64"` hatası devam ediyor (`B-23`). |
| **3. Yeni 15 Maddelik `3b6dcca` Canlı Doğrulama Paketi** | `AlarmNotificationPost3b6dccaAuditTest` (Robolectric API 36) | **15 / 15 PASS (`BUILD SUCCESSFUL`, 21 sn)** | `FIXED_B01` ve `FIXED_B04` çözümleri doğrulandı; `B-02`, `B-03`, `B-04` (`STREAM_RING`), `B-05`, `B-06`, `B-07`, `B-08`, `B-09`, `B-12`, `B-14` açıkları ve **yeni `B-25`, `B-27A`, `B-27B` regresyonları** gerçek üretim sınıfları üzerinde birebir kanıtlandı. |
| **4. Yeni `alarm_channel_silent.wav` + Raw MP3 Kontrolü** | `ffprobe` + PCM byte analizi | **WAV `1004 byte`, `0.060s`, `0` sıfır-dışı PCM** + **8/8 MP3 SAĞLAM** | Yeni WAV dosyası saf dijital sessizlik (tıkırtı yok, ancak `EzanAudioFocusPlayer` düşerse sesli fallback de sağlamaz). |
| **5. Önceki `d155f2c` 14 Maddelik Kök-Neden Paketi** | `AlarmNotificationRootCauseAuditTest` | **14 / 14 PASS** | `B-10`, `B-11`, `B-17`, `B-18` (kodları `3b6dcca`'da hiç değişmedi) hâlâ birebir geçerlidir. |

---

## 3. YENİ P0 KRİTİK Regresyonlar (`3b6dcca` ile Eklenenler)

### `B-25` [P0 KRİTİK — YENİ (`3b6dcca`)] `EzanPlaybackService` 450 ms `CountDownLatch` / Main-Thread Yarışı → Çift Bildirim & Çift Tam Ekran Başlatma
- **Durum:** 🆕 **YENİ REGRESYON (`3b6dcca`)** — Canlı Test `NEW_BUG_B25` ile **DOĞRULANDI ✅**
- **Konumlar:**
  - `app/src/main/java/com/example/alarm/EzanPlaybackService.kt:197-263`
  - `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:362-390`
- **Kök Neden:**
  1. `EzanPlaybackService.promoteWithNotification()` `ContextCompat.startForegroundService()` çağırıp Main Thread değilse `payload.startedLatch.await(450 ms)` bekliyor; Main Thread'deyse (`Looper.myLooper() == Looper.getMainLooper()`) hiç beklemeden `foregroundPosted = false` dönüyor.
  2. **Soğuk Doze uyanışı (>450 ms) veya Main Thread çağrısı (ör. Test Bildirimi, ön plan yakalama, Robolectric):**
     - `promotion.foregroundPosted` **`false`** döner.
     - `PrayerNotificationHelper.kt:378` `NotificationManagerCompat.from(context).notify(notificationId, builtNotification)` ile bildirimi 1. kez basar (ve ekran açıksa `launchFullScreenAlarmActivity` çağırır).
     - Hemen ardından `EzanPlaybackService.onStartCommand()` Main Thread'de çalışır ve aynı `notificationId` ile `ServiceCompat.startForeground(...)` çağırarak bildirimi **2. kez** basar (ve ekran açıksa `launchFullScreenAlarmActivity`'yi **2. kez** çağırır!).
  3. **Test Körlüğü Yan Etkisi:** `3b6dcca`'da eklenen `vibrate mode Ogle prayer...` Robolectric testi Main Thread'de çalıştığı için `promotion.foregroundPosted = false` aldı; yani yeni `EzanPlaybackService.onStartCommand()` yolunu ve `fullScreenFailsafeJob`'u **hiç test etmeden** geçti.
- **Çözüm:**
  - En temiz mimari çözüm: `PrayerNotificationHelper` içinde `NotificationManagerCompat.notify()` ile `EzanPlaybackService.startForeground()` arasında **tek otorite** kuralı koyun:
    1. `PrayerAlarmReceiver` doğrudan `EzanPlaybackService`'i başlatsın; bildirimi oluşturup `startForeground()` basma ve `EzanAudioFocusPlayer.play()` başlatma işi yalnızca `EzanPlaybackService` içinde yapılsın.
    2. Mevcut `promoteWithNotification()` korunacaksa: `promotion.serviceStarted == true` olduğunda `PrayerNotificationHelper` **hiç `notify()` ve `launchFullScreenAlarmActivity()` çağırmamalı**, yalnızca `serviceStarted == false` (OS `ForegroundServiceStartNotAllowedException` fırlattıysa) fallback olarak `notify()` basmalıdır. `onStartCommand` başarısız olursa zaten kendi `notify()` fallback'ini çalıştırmaktadır.

---

### `B-26` [P0 KRİTİK — YENİ (`3b6dcca`)] Tam Ekran Alarm / BAL Akışında 3 Gizli Kusur (Yanlış FGS BAL Varsayımı, Deprecated API, Kilit Ekranı Fallback Boşluğu)
- **Durum:** 🆕 **YENİ REGRESYON (`3b6dcca`)** — Kod & Kotlin derleyici uyarısı ile **DOĞRULANDI ✅**
- **Konumlar:**
  - `app/src/main/java/com/example/alarm/EzanPlaybackService.kt:103-135`
  - `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:378-419`
- **Kök Neden:**
  1. **Yanlış Android 14–16 BAL Varsayımı & Deprecated Sabit:**
     - `EzanPlaybackService.kt:103` yorumunda *"active Foreground Service carries full Android 14–16 BAL exemption"* yazıyor — bu **Android 14–16 (API 34–37) için yanlıştır**. `mediaPlayback` Foreground Service tek başına BAL (Background Activity Launch) muafiyeti **vermez**; BAL muafiyeti yalnızca `AlarmManager.setAlarmClock()` teslim penceresinden veya kullanıcı onaylı `SYSTEM_ALERT_WINDOW` / Xiaomi *"Arka planda açılır pencereleri görüntüle"* izninden gelir.
     - `PrayerNotificationHelper.kt:403`: `ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED` API 35+/36'da **deprecated** (`compileDebugKotlin` uyarısı: `'static field MODE_BACKGROUND_ACTIVITY_START_ALLOWED: Int' is deprecated`). API 35+'ta karşılığı `MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS` (ancak yine de gönderen sürecin BAL yetkisi gerekir).
     - Üstelik Android BAL bir `PendingIntent.send(...)` çağrısını sessizce engellediğinde **exception fırlatmaz**; `launchedViaPendingIntent` `true` döner ve `startActivity` fallback'i çalışmaz.
  2. **FGS Başlatılamazsa Kilit Ekranında Failsafe Sıfırlanıyor:**
     - `PrayerNotificationHelper.kt:378-388`: `promotion.serviceStarted == false` olduğunda (ör. ön hatırlatma, Cuma hatırlatması, `useAlarmClockForPrayers = false` veya Android 15/16 FGS kısıtı) ve ekran kilitliyken (`isDeviceLockedOrScreenOff == true`), `if (isFullScreenMode && !isDeviceLockedOrScreenOff)` **false** olur ve `EzanPlaybackService` çalışmadığı için `fullScreenFailsafeJob` da **hiç çalışmaz**. HyperOS `fullScreenIntent`'i bastırırsa ekran hiç uyanmaz ve alarm ekranı hiç açılmaz!
  3. **`FULL_SCREEN_INTENT_FAILSAFE_MS = 450 ms` Çok Kısa:**
     - Derin uykudan uyanan bir cihazda SystemUI'ın `fullScreenIntent` ile soğuk Compose `PrayerAlertActivity`'yi başlatıp `onResume()` satırına (`isActivityResumed = true`) ulaşması çoğu zaman **500–1200 ms** sürer. 450 ms'de failsafe erken tetiklenip `wakeScreenBrieflyIfOff()` + 2. kez `launchFullScreenAlarmActivity()` çalıştırır.
- **Çözüm:**
  1. `PrayerNotificationHelper.kt:403`: API 36+ için `MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS` (API 34–35 için `MODE_BACKGROUND_ACTIVITY_START_ALLOWED`) kullanın; ekran açıkken başka bir uygulamada (`!isDeviceLockedOrScreenOff`) BAL kısıtı nedeniyle `PrayerAlertActivity` açılamama ihtimaline karşı kullanıcıya **yüksek öncelikli heads-up bildirimi** (dokununca `PrayerAlertActivity`) her zaman görünür bırakın.
  2. `PrayerAlertActivity.onCreate()` girişinde hemen `isActivityStartingOrResumed = true` bayrağı koyun (yalnız `onResume` beklemeyin) ve `FULL_SCREEN_INTENT_FAILSAFE_MS`'yi `900–1200 ms` yapın.
  3. `promotion.serviceStarted == false` ve `isFullScreenMode && isDeviceLockedOrScreenOff` durumunda da (ör. `PrayerAlarmReceiver` coroutine'i içinde) aynı 1000 ms failsafe `wakeScreenBrieflyIfOff()` + `launchFullScreenAlarmActivity()` yolunu çalıştırın.
  4. Gerçek cihazda (Xiaomi HyperOS) ekran açıkken de tam ekran açılması isteniyorsa *"Diğer İzinler → Arka planda çalışırken açılır pencereleri görüntüle"* izninin gerçekten açık olması zorunludur (`B-14`, `B-22`).

---

### `B-27` [P0 KRİTİK — YENİ (`3b6dcca`)] İki Parçalı `EzanPlaybackService` Durma Körlüğü (`B-27A`) & Silinemeyen Zombi `setOngoing` Bildirim (`B-27B`)
- **Durum:** 🆕 **YENİ REGRESYON (`3b6dcca`)** — Canlı Testler `NEW_BUG_B27A` & `NEW_BUG_B27B` ile **DOĞRULANDI ✅**
- **Konumlar:**
  - `app/src/main/java/com/example/alarm/EzanPlaybackService.kt:142-179`
  - `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:1098-1128`
  - `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:318-325`
  - `app/src/main/java/com/example/alarm/PrayerAlertActivity.kt:61-73`
- **Kök Neden:**
  - **`B-27A` (`monitorJob` Durma Olayını Tamamen Kaçırıyor):**
    - `EzanAudioFocusPlayer.stopLocked()` satır `1116–1125`:
      ```kotlin
      _activePlayback.value = null       // (1) Main.immediate collectLatest ANINDA tetiklenir!
      _isPlaying.value = false           // (2) Henüz çalışmadı — monitorJob isPlaying==true görür!
      if (wasPlaying) {
          _lastStopReason.value = reason // (3) En son yazılıyor!
      }
      ```
    - `3b6dcca`'da `EzanPlaybackService.startPlaybackMonitor()` `activePlayback.collectLatest` içine `if (active == null && !EzanAudioFocusPlayer.isPlaying.value)` şartı koydu. `scope` `Dispatchers.Main.immediate` kullandığı için `_activePlayback.value = null` anında `collectLatest` senkron koşar, `_isPlaying.value` hâlâ **`true`** olduğu için `stopServiceCleanly()` **atlanır** ve `_isPlaying` izlenmediği için bir daha hiç tetiklenmez!
    - Eğer `onPlaybackStopped()` içindeki `startService(ACTION_STOP_SERVICE)` herhangi bir nedenle gecikir veya reddedilirse FGS **3.5 dakika boyunca zombi olarak çalışmaya devam eder**; IO thread'inden durdurulduğunda ise `lastStopReason` henüz yazılmadan okunursa `null` görüp bildirimi silebilir!
  - **`B-27B` (`setOngoing(true)` + `STOP_FOREGROUND_DETACH` → Silinemeyen Zombi Bildirim):**
    - `3b6dcca`, çalan bildirime `.setOngoing(true)` ve `.setAutoCancel(false)` + `"Ezanı Sustur"` aksiyonu ekledi (`PrayerNotificationHelper.kt:318-334`).
    - Ezan doğal bittiğinde (`COMPLETED_NATURALLY`) veya telefon görüşmesinde durakladığında `EzanPlaybackService.stopServiceCleanly(keepNotification = true)` yalnızca `STOP_FOREGROUND_DETACH` çağırıyor; bildirimi **güncellemiyor**!
    - Sonuç: Her vakit ezanı bittikten sonra bildirim çubuğunda `FLAG_ONGOING_EVENT = true`, `FLAG_AUTO_CANCEL = false` ve hâlâ **"Ezanı Sustur"** butonu bulunan zombi bir bildirim takılı kalıyor. Android 7–13 ve birçok HyperOS görünümünde kaydırılarak silinemiyor; üzerine dokunulduğunda `PrayerAlertActivity.onCreate()` `MainActivity` açıp kapanıyor ama **`notifId`'yi iptal etmediği için bildirim yine gitmiyor!**
- **Çözüm:**
  1. **`B-27A` Düzeltmesi:** `EzanAudioFocusPlayer.stopLocked()` içinde yazım sırasını **mutlaka** şu sıraya alın (veya tek bir atomik `PlaybackSessionState` `StateFlow` kullanın):
     ```kotlin
     if (wasPlaying) {
         lastCompletedNaturallyElapsedMs = if (reason == EzanStopReason.COMPLETED_NATURALLY) {
             SystemClock.elapsedRealtime()
         } else 0L
         _lastStopReason.value = reason // 1. ÖNCE sebep
     }
     _isPlaying.value = false           // 2. SONRA isPlaying
     _activePlayback.value = null       // 3. EN SON activePlayback (veya tek StateFlow)
     ```
     `EzanPlaybackService.startPlaybackMonitor()` içinde `if (active == null)` kontrolü tek başına yeterli olsun ve `reason == null` iken varsayılan `keepNotification = true` yapılsın.
  2. **`B-27B` Düzeltmesi:** `EzanPlaybackService.stopServiceCleanly(keepNotification = true)` içinde `STOP_FOREGROUND_DETACH` hemen sonrasında (veya öncesinde) aynı `activeNotificationId` ile **temizlenmiş, sessiz, `setOngoing(false)`, `setAutoCancel(true)`, `"Ezanı Sustur"` aksiyonsuz ve `contentIntent = mainPendingIntent`** olan özet bildirimi `NotificationManagerCompat.notify()` ile güncelleyin (`CHANNEL_SILENT`, `setOnlyAlertOnce(true)`). Ayrıca `PrayerAlertActivity.onCreate()` `liveNow == null` durumunda `fallbackOnCreate.notificationId`'yi `NotificationManagerCompat.cancel()` ile temizlesin.

---

## 4. Önceki P0 KRİTİK Sorunların Güncel Durumu (`B-01` .. `B-09`)

### `B-01` [P0 KRİTİK] Geçici Ses Odağı Kaybı (`AUDIOFOCUS_LOSS_TRANSIENT`) `EzanPlaybackService`'i Öldürüp Bildirimi Siliyordu
- **Güncel Durum (`3b6dcca`):** ✅ **ANA SORUN ÇÖZÜLDÜ** (`FIXED_B01` canlı doğrulandı) — ancak aynı değişiklik **`B-27A`** regresyonunu doğurdu!
- **Konumlar:** `EzanPlaybackService.kt:142-155`, `EzanAudioFocusPlayer.kt:222-260`
- **Güncel Değerlendirme:** `EzanPlaybackService` artık `activePlayback` gözlediği için geçici ses odağı kaybında (`pausedByTransientFocus = true`) FGS kendini kapatmıyor ve bildirimi silmiyor.
- **Kalan Kenar Düzeltme:** `B-27A`'daki yazım sırasını düzeltin ve `EzanPlaybackService.kt:150` içinde `reason == null` durumunu `keepNotification = true` kapsamına alın.

---

### `B-02` [P0 KRİTİK] `EzanPlaybackService.onStartCommand` `payload == null` Olduğunda `startForeground()` Çağırmadan Çıkıyor → Android 12–16 Çökmesi
- **Güncel Durum (`3b6dcca`):** 🔴 **HİÇ ÇÖZÜLMEDİ — AÇIK** (`STILL_OPEN_B02` canlı doğrulandı)
- **Konum:** `app/src/main/java/com/example/alarm/EzanPlaybackService.kt:64-75, 206-237`
- **Kök Neden:**
  - `3b6dcca` yalnızca `if (EzanAudioFocusPlayer.activePlayback.value == null && !EzanAudioFocusPlayer.isPlaying.value)` şartını ekledi; **`ServiceCompat.startForeground(...)` hâlâ hiç çağrılmıyor!**
  - Üstelik `payload == null` geldiği anda `activePlayback != null` ise artık `stopSelf()` bile çağırmıyor ve `startForeground()` da çağırmıyor → Android 12–16 kesin olarak **`ForegroundServiceDidNotStartInTimeException`** fırlatıp uygulamayı çökertir.
  - Tekil statik `pendingForegroundPayload` sızıntı/ezilme riski de aynen sürüyor.
- **Çözüm:**
  1. `Intent` içine minimal fallback bilgilerini (`EXTRA_NOTIF_ID`, `EXTRA_TITLE`, `EXTRA_BODY`, `EXTRA_CHANNEL_ID`) ekleyin; `payload == null` olsa bile önce hafif bir fallback bildirimle `ServiceCompat.startForeground(...)` çağırıp hemen ardından `stopServiceCleanly(...)` ile kapatın.
  2. Tekil statik alan yerine benzersiz `handoffToken: Long` anahtarlı `ConcurrentHashMap<Long, ForegroundLaunchPayload>` kullanın ve token'ı `Intent` ile geçirin.

---

### `B-03` [P0 KRİTİK] Normal Ekran Kapanma Zaman Aşımı (`ACTION_SCREEN_OFF`), Sahte `POWER_KEY` Tetikleyip Hem Ezanı Kesiyor Hem Bildirimi Siliyor
- **Güncel Durum (`3b6dcca`):** 🔴 **HİÇ DOKUNULMADI — AÇIK** (`STILL_OPEN_B03` canlı doğrulandı)
- **Konum:** `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:837-858, 1102-1110`
- **Kök Neden:**
  - `EzanAudioFocusPlayer.kt:849-853`: `if (!keepingScreenOn && !screenWasInteractiveAtStart) return` satırı hiç değiştirilmedi.
  - Ekran açıkken (`screenWasInteractiveAtStart == true`) başka uygulamada `PrayerAlertActivity` öne gelemediyse (BAL engeli `B-26`, HyperOS "Arka planda açılır pencere" kapalı veya kullanıcı tam ekranı kapattıysa → `keepingScreenOn == false`), ekran 15–30 sn sonra kendi kendine söndüğünde `ACTION_SCREEN_OFF` **"Güç Tuşu" sanılıp** ezanı kesiyor ve `NotificationManagerCompat.cancel()` ile bildirimi de siliyor.
- **Çözüm:**
  - `ACTION_SCREEN_OFF` yalnızca `isAlertActivityKeepingScreenOn == true` (veya `AlertPresentationPolicy.isAppInForeground == true`) iken güç tuşu kabul edilmelidir:
    ```kotlin
    if (!powerKeyForceArmedForTest) {
        if (nowElapsed < suppressScreenOffUntilElapsedMs) return
        if (!isAlertActivityKeepingScreenOn && !AlertPresentationPolicy.isAppInForeground) return
    }
    ```

---

### `B-04` [P0 KRİTİK] Ses Akışı İzlemesi — `STREAM_MUSIC` Düzeltildi, Ancak `STREAM_RING` Hâlâ `STREAM_ALARM` Ezanını ve Bildirimi Siliyor
- **Güncel Durum (`3b6dcca`):** 🟡 **KISMEN ÇÖZÜLDÜ** (`FIXED_B04` geçti, ama `STILL_OPEN_B04_residual` açık!)
- **Konum:** `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:769-818, 1015-1026`
- **Ne Çözüldü:** `STREAM_MUSIC` ve `STREAM_NOTIFICATION` çıkarıldı; grace `2.2 sn` oldu; `volumeBaselineResnapshotted` + `expectedOverriddenStreamVolume` eklendi.
- **Kalan Kök Neden:**
  1. `watchedStreams = linkedSetOf(activeStreamType, AudioManager.STREAM_RING)` satır `776`'da **`STREAM_RING` hâlâ izleniyor**.
  2. Ezan `STREAM_ALARM` üzerinde çalarken (özellikle titreşim/DND geçişi, MIUI ses profili, akıllı saat veya `PrayerAutoSilentReceiver`'ın 135 sn erteleme tavanından sonra `ringerMode`'u değiştirmesiyle) `STREAM_RING` değişirse `stop(EzanStopReason.VOLUME_KEY)` tetiklenip **ezanı kesiyor ve bildirimi siliyor**.
  3. `volumeChangedReceiver` (`EzanAudioFocusPlayer.kt:800-807`), `watchdogJob` henüz `volumeBaselineResnapshotted = true` yapmadan 2.201. ms'de gelen bir yayında eski `initialStreamVolumes` ile kıyas yapabiliyor.
- **Çözüm:**
  1. `activeStreamType == AudioManager.STREAM_ALARM` olduğunda `watchedStreams` **yalnızca `setOf(AudioManager.STREAM_ALARM)`** olsun (`STREAM_RING` yalnız `effectiveStream == STREAM_NOTIFICATION` ve `RINGER_MODE_NORMAL` iken izlensin).
  2. `volumeChangedReceiver` içinde de `!volumeBaselineResnapshotted` ise önce taze `rebaseline` yapıp ilk yayını taban kabul edin (veya `resnapshotted` işini `Handler.postDelayed` ile tam `SELF_VOLUME_CHANGE_GRACE_MS` anında tek yerden yürütün).

---

### `B-05` [P0 KRİTİK] `SCHEDULE_EXACT_ALARM` Açıkken 2 Dakika Tolerans Paradoksu (`MAX_LATE_GRACE_MS`)
- **Güncel Durum (`3b6dcca`):** 🟡 **KISMEN ÇÖZÜLDÜ** (tüm ana vakitler `setAlarmClock()` aldı, ancak **2 dk kesme paradoksu hiç değişmedi** — `STILL_OPEN_B05` canlı doğrulandı!)
- **Konum:** `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:182-194, 303-336`
- **Ne Çözüldü:** Tüm ana vakitler (Güneş, Öğle, İkindi, Akşam, Yatsı) ve Sahur artık `setAlarmClock()` alıyor; böylece Öğle'nin Güneş sonrası `setExactAndAllowWhileIdle()`'a düşme sorunu bitti.
- **Kalan Kök Neden:**
  - `PrayerAlarmReceiver.kt`'ye hiç dokunulmadı: `canScheduleExactAlarms() == true` iken `MAX_LATE_GRACE_MS = 2 dakika` (izni olmayan kullanıcıda 15 dakika!).
  - `useAlarmClockForPrayers == false` olan kullanıcılar, ön hatırlatmalar, Cuma hatırlatması (`B-12`) veya HyperOS Pil Tasarrufu/CPU yoğunluğu nedeniyle 2 dk 1 sn geciken bir alarm hâlâ `SKIP_STALE_LATE` ile **ne ses ne bildirim vermeden sessizce çöpe atılıyor**.
- **Çözüm:**
  - Ana vakitlerde `MAX_LATE_GRACE_MS`'yi `canExact` açıkken de **15 dakika** (veya `PowerManager.isPowerSaveMode == true` iken 20 dakika) yapın; bir sonraki vakit henüz girmediyse geciken ana vakti asla tamamen sessizce düşürmeyin (>10 dk gecikmelerde en azından görünür *"Vakit girdi · Pil tasarrufu gecikmesi"* bildirimi gösterin).

---

### `B-06` [P0 KRİTİK] `PrayerAlarmScheduler.scheduleUpcomingAlarms` Eşzamanlı Yarış (Lock Yok) + `lastScheduleFingerprint` Körlüğü
- **Güncel Durum (`3b6dcca`):** 🟡 **KISMEN ÇÖZÜLDÜ** (`nextUpcomingPrayerKey` eklendi, ancak **lock yok ve OS alarm silmesini hâlâ görmüyor** — `STILL_OPEN_B06` canlı doğrulandı!)
- **Konumlar:** `PrayerAlarmScheduler.kt:78-126, 318-365`, `VakitViewModel.kt:207-208, 437-447`
- **Kalan Kök Neden:**
  1. `scheduleUpcomingAlarms()` 10 farklı çağrı noktasından paralel çağrılabilir ve **hâlâ `synchronized` kilidi yoktur**; Thread 2'nin `cancelAlarm()` döngüsü Thread 1'in yeni kurduğu `setAlarmClock()` kayıtlarını silebilir.
  2. `nextUpcomingPrayerKey` yalnızca bir vakit geçince değişir; aynı vakit penceresi içinde Xiaomi HyperOS / Android alarmları sildiyse ve kullanıcı uygulamayı açtıysa (`ON_RESUME` → `forceReschedule = false`), fingerprint aynı kaldığı için fonksiyon `false` dönüp **0 alarm kurulu bırakır**.
- **Çözüm:**
  1. `private val scheduleLock = Any()` ile `scheduleUpcomingAlarms()` gövdesini `synchronized(scheduleLock)` içine alın.
  2. Fingerprint eşleşse bile erken `return false` öncesi `PendingIntent(..., FLAG_NO_CREATE)` ve `useAlarmClockForPrayers && canExact -> alarmManager.nextAlarmClock != null` canlılık kontrolü yapın.
  3. Aktif vakitleri `cancelAlarm` + `scheduleSingle` yerine `FLAG_UPDATE_CURRENT` ile atomik güncelleyin; yalnız artık devre dışı olan `requestCode`'ları iptal edin.

---

### `B-07` [P0 KRİTİK] Direct Boot (`LOCKED_BOOT_COMPLETED`) Hâlâ Tamamen Kırık
- **Güncel Durum (`3b6dcca`):** 🔴 **HİÇ ÇÖZÜLMEDİ — AÇIK** (`STILL_OPEN_B07` canlı doğrulandı)
- **Konumlar:** `AndroidManifest.xml:63-91, 151-178`, `PrayerAlarmReceiver.kt:55-60`, `DirectBootAlarmMirror.kt`
- **Kök Neden:** `3b6dcca`, `DirectBootAlarmMirror.kt`'de tüm vakitleri `setAlarmClock()` yaptı ama **`PrayerAlarmReceiver`, `EzanPlaybackService`, `EzanStopReceiver` ve `PrayerAlertActivity` manifestte hâlâ `directBootAware="false"`!** Ayrıca `PrayerAlarmReceiver.onReceive()` `UserManager.isUserUnlocked` kontrolü yapmadan Credential-Encrypted DataStore/Room okuduğu için gece yeniden başlayan cihazda sabah/İmsak alarmları hiç çalışmaz.
- **Çözüm:**
  1. Bu 4 bileşene `android:directBootAware="true"` ekleyin.
  2. `PrayerAlarmReceiver.onReceive()` ve `VakitApplication.onCreate()` başında `UserManager.isUserUnlocked == false` ise CE DataStore/Room'a dokunmadan `DirectBootAlarmMirror`'dan okuyarak çalma + yeniden planlama yapın.

---

### `B-08` [P0 KRİTİK] Bildirim Kanalları Başlangıçta Oluşturulmuyor + `v2→v3` Geçişinde Ayar Kaybı + `CHANNEL_VIBRATE` DND Engeli + Sessiz Fallback Eksikliği
- **Güncel Durum (`3b6dcca`):** 🟡 **KISMEN ÇÖZÜLDÜ** (`v3` + `alarm_channel_silent.wav` HyperOS "sessiz kanal" sorununu azalttı, ancak **4 kritik sorun açık** — `STILL_OPEN_B08` canlı doğrulandı!)
- **Konumlar:** `PrayerNotificationHelper.kt:434-507`, `VakitApplication.kt:88-115`, `EzanAudioFocusPlayer.kt:885-925`
- **Kalan Kök Neden:**
  1. `ensureChannel()` hâlâ `private` ve `VakitApplication.onCreate()` içinde çağrılmıyor → uygulama güncellendiğinde/kurulduğunda ilk vakit çalana kadar `vakit_channel_alarm_af_v3` kanalı sistem ayarlarında **hiç görünmüyor**.
  2. İlk `AlertMode.SOUND` vakti geldiğinde `deleteNotificationChannel("vakit_channel_alarm_af_v2")` çağrılıp `v3` açıldığı için kullanıcının önceki kanalda açtığı HyperOS Kayan Bildirim / Kilit Ekranı ayarları sıfırlanabilir.
  3. `CHANNEL_VIBRATE` (Güneş vakti varsayılanı!) hâlâ `setSound(null, null)` ve **`setBypassDnd(true)` yok** → DND açıkken Güneş ve titreşimli vakitler tamamen bastırılır.
  4. `alarm_channel_silent.wav` saf sessizlik olduğundan `EzanAudioFocusPlayer.play()` başarısız olursa veya DND altında `setStreamVolume` `SecurityException` atıp `STREAM_ALARM == 0` kalırsa **hâlâ 0 dB sessiz başarısızlık** yaşanır (`play()` ise `STARTED` döner!).
- **Çözüm:**
  1. `PrayerNotificationHelper.ensureAllChannels(context)` metodunu `public` yapıp `VakitApplication.onCreate()` içinde çağırın (böylece `v3`, `vibrate`, `silent` kanalları ilk açılışta hemen görünür olur).
  2. `CHANNEL_VIBRATE`'e `setBypassDnd(true)` ve `VISIBILITY_PUBLIC` ekleyin.
  3. `EzanAudioFocusPlayer.play()` sonrası `am.getStreamVolume(effectiveStream) == 0` veya `FAILED` tespit edilirse gerçek ses URI'si gömülü acil yedek kanal (`vakit_channel_alarm_fallback_v1`) + `VibrationEffect` (`USAGE_ALARM`) tetikleyin.

---

### `B-09` [P0 KRİTİK] `POST_NOTIFICATIONS` Yokken FGS & `PrayerAlertActivity` Atlaması + Non-AlarmClock FGS Reddi
- **Güncel Durum (`3b6dcca`):** 🟡 **KISMEN ÇÖZÜLDÜ** (ana vakitler `setAlarmClock` aldığı için FGS muafiyeti iyileşti, ancak **`POST_NOTIFICATIONS` atlaması açık** — `STILL_OPEN_B09` canlı doğrulandı; ayrıca `B-25` ve `B-26` doğdu!)
- **Konum:** `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:202-206`
- **Kalan Kök Neden:**
  - `if (!hasNotifPerm) return playbackStarted` satırı değişmedi: Bildirim izni kapalıyken ses başlıyor ama `EzanPlaybackService` (FGS) ve `PrayerAlertActivity` hiç başlatılmıyor → Cached App Freezer sesi kesiyor ya da kullanıcı sesi durduracak ekran bulamıyor.
  - Ön hatırlatma, Cuma hatırlatması ve `useAlarmClockForPrayers == false` durumlarında `setExactAndAllowWhileIdle` alıcısından `mediaPlayback` FGS başlatma Android 15/16'da hâlâ `ForegroundServiceStartNotAllowedException` riski taşıyor.
- **Çözüm:**
  - `POST_NOTIFICATIONS` kapalı olsa dahi `playbackStarted == true` ise `EzanPlaybackService`'i başlatın (Android 13–16'da FGS bildirim izni olmadan da süreci donmadan ayakta tutar) ve `PrayerAlertActivity` erişimini koruyun.

---

## 5. P1 YÜKSEK Sorunlar (Tamamı `3b6dcca` Sonrası Hâlâ AÇIK 🔴)

### `B-10` [P1 YÜKSEK — 🔴 AÇIK] `isStaleCityAlarm` — Aynı Şehirde `diyanetIlceId` Sonradan Çözümlenince `cacheKey` Değişip Alarmı Çöpe Atıyor
- **Konumlar:** `PrayerAlarmReceiver.kt:179-186`, `PrayerModels.kt:283-289`
- **Kök Neden:** Çevrimdışı seçilen şehirde `cacheKey = "66-yozgat_merkez"` iken Diyanet ID gelince `"diyanet_9930"` olur; aynı şehrin önceden kurulu alarmı `isStaleCityAlarm = true` ile `SKIP_STALE_EARLY` olarak çöpe atılır.
- **Çözüm:** Stale şehir kontrolünü `city.cacheKey` yerine sabit mantıksal konum kimliği `"${city.id}|${normalize(city.district ?: city.province)}"` üzerinden yapın.

---

### `B-11` [P1 YÜKSEK — 🔴 AÇIK] Gece Yarısı `23:59` Yatsı Alarmının `00:00:02`'de Gelmesi Ertesi Günün Dispatch Ledger'ını Zehirliyor
- **Konum:** `PrayerAlarmReceiver.kt:116-140, 211-225`
- **Kök Neden:** `PrayerAlarmReceiver` `EXTRA_SCHEDULED_DATE_ISO`'yu hiç okumuyor. `23:59` Yatsı 2 sn gecikip `00:00:02`'de gelirse ertesi günün tarihine `tryClaimDispatch` yazar ve ertesi gecenin gerçek Yatsı ezanını kopya sanarak kalıcı bloklar.
- **Çözüm:** `EXTRA_SCHEDULED_DATE_ISO` okuyup gece yarısı taşmalarında ledger, suppression ve saat çözümlemesini planlanan gün tarihinden yapın.

---

### `B-12` [P1 YÜKSEK — 🔴 AÇIK] Ön Hatırlatmalar ve Cuma Hatırlatması Hâlâ Asla `setAlarmClock()` Alamıyor
- **Canlı Test Kanıtı:** `STILL_OPEN_B12` (`3b6dcca`) **DOĞRULANDI ✅**
- **Konum:** `PrayerAlarmScheduler.kt:311-321`
- **Kök Neden:** `3b6dcca` yalnızca `!item.isReminder || item.isSahurAlarm` olanlara `setAlarmClock()` verdi; `fallbackNearestReqCode` ise yalnız `!hasPrimaryOrSahur` ise hesaplanıyor. Ana vakitlerden biri mevcut olduğu sürece **Cuma özel hatırlatması (`12:57`)** ve **tüm vakit öncesi hatırlatmalar** hâlâ Doze/HyperOS Pil Tasarrufu altında geciken `setExactAndAllowWhileIdle()` kullanıyor.
- **Çözüm:** Kronolojik olarak sıradaki en yakın ön hatırlatma / Cuma hatırlatmasını da `setAlarmClock()` ile kurun (Android durum çubuğunda yalnızca en yakın tek alarmı gösterir).

---

### `B-13` [P1 YÜKSEK — 🔴 AÇIK] `PrayerAlarmReceiver` Hataları Sıfır İzle Yutuyor + "Test Bildirimi" Gerçek Alarm Hattını Hiç Test Etmiyor
- **Konumlar:** `PrayerAlarmReceiver.kt:288-291`, `VakitViewModel.kt:2868-2929`
- **Kök Neden:** `catch (_: Throwable) { }` tüm hataları ve atlama sebeplerini (`SKIP_STALE_LATE`, `isSuppressed`, `FGS_DENIED`, `FAILED`) sıfır logla yutar. Ayarlar'daki "Test Bildirimi Gönder" ise ön plandan doğrudan `PrayerNotificationHelper.showPrayerNotification()` çağırır (`AlarmManager` → `PrayerAlarmReceiver` → kilit ekranı uyanması hattına hiç dokunmaz).
- **Çözüm:**
  1. Kalıcı **Son 30 Alarm Teşhis Günlüğü (`AlarmDiagnosticLog`)** ekleyip Ayarlar → Pil, İzinler & Cihaz sayfasında gösterin (her teslimin `delayMs`, karar, `ringerMode`, `STREAM_ALARM`, FGS ve hata kaydı).
  2. **"10 Saniye Sonra Gerçek Kilit Ekranı Alarm Testi"** ekleyin (`AlarmManager.setAlarmClock` → `PrayerAlarmReceiver` → `EzanPlaybackService` → `PrayerAlertActivity`).

---

### `B-14` [P1 YÜKSEK — 🔴 AÇIK] `EzanHealthChecker` Kritik Sorunları Görmüyor + OEM Adımları Tıklanınca Sahte "Tamamlandı" İşaretleniyor
- **Canlı Test Kanıtı:** `STILL_OPEN_B14` (`3b6dcca`, `vakit_channel_alarm_af_v3` `IMPORTANCE_NONE` + `STREAM_ALARM = 0`) **DOĞRULANDI ✅**
- **Konumlar:** `EzanHealthChecker.kt:71-319`, `BatteryHealthHelper.kt:56-60`, `MainActivity.kt:536-544, 1063-1070`, `SettingsDevicePage.kt:275-285`
- **Kök Neden:**
  1. `vakit_channel_alarm_af_v3` kanalının kapalı (`IMPORTANCE_NONE`) veya düşük öncelikli olması, `STREAM_ALARM == 0`, `PowerManager.isPowerSaveMode == true`, `AlarmManager.nextAlarmClock == null` ve eksik Xiaomi/OEM adımları hiç denetlenmiyor → hepsi bozukken bile **"Ezan Tamamen Hazır %100"** diyor.
  2. Xiaomi/OEM izin satırına dokunulduğu anda kullanıcı hiçbir şalter açmasa bile `toggleOemStepCompleted(stepId, true)` ile kalıcı "Açıldı ✅" yazılıyor.
  3. `BatteryHealthHelper.isIgnoringBatteryOptimizations` hata durumunda `true` dönüyor.
- **Çözüm:** Bu 5 gerçek sistem kontrolünü `EzanHealthChecker`'a ekleyin; OEM adımlarını tıklamayla değil kullanıcı onayı veya 10 sn gerçek alarm testi başarısıyla doğrulayın; pil kontrolü hata fallback'ini `false` yapın.

---

### `B-15` [P1 YÜKSEK — 🔴 AÇIK] `PrayerAlarmReceiver` 10 sn ANR Sınırı + 180s/210s Kesme + `PrayerAutoSilentReceiver` 135 sn Çakışması
- **Konumlar:** `PrayerAlarmReceiver.kt:28-36, 203-287`, `EzanAudioFocusPlayer.kt:133`, `EzanPlaybackService.kt:205`, `PrayerAutoSilentReceiver.kt:107`
- **Kök Neden:**
  1. `PrayerAlarmReceiver.onReceive()` tek 10 sn'lik `goAsync()` penceresinde DataStore + 2x Room + `delay(3000)` + senkron `MediaPlayer.prepare()` + 14+ Alarm IPC + canlı bildirim + widget yenileme yapıyor.
  2. `MAX_PLAYBACK_WAKELOCK_MS = 180s` / `MAX_FOREGROUND_DURATION_MS = 210s` uzun cami ezanlarını keser.
  3. **`PrayerAutoSilentReceiver.kt:107` (`3b6dcca` sonrası yeni doğrulanan etkileşim):** `EzanAudioFocusPlayer.isPlaying.value && deferCount < 6` tavanı `15s + 6×20s = 135s` sürer (`ezan_klasik.mp3` = 153s, `ezan_makam.mp3` = 156s!). 135. saniyede `activateAutoSilent` `ringerMode`'u sessize alır → `B-04`'teki kalan `STREAM_RING` izlemesi tetiklenip **ezanın son 20 saniyesini `VOLUME_KEY` diye keser ve bildirimi siler!** Ayrıca geçici odak duraklatmasında `isPlaying == false` iken `activePlayback != null` olmasına rağmen oto-sessiz erken devreye girer.
- **Çözüm:** Oynatma + yeniden planlamayı `EzanPlaybackService` IO coroutine'ine taşıyın; süre tavanını 6 dk'ya çıkarın; `PrayerAutoSilentReceiver` `activePlayback.value != null` ve `MAX_EZAN_DEFERS = 12` (4 dk) kontrol etsin.

---

### `B-16` [P1 YÜKSEK — 🔴 AÇIK] `VakitViewModel` Ön Plan & Ay Geçişi Hataları + Kurulum İzin Atlaması + `setUseAlarmClockForPrayers` Senkronu
- **Konumlar:** `VakitViewModel.kt:305-340, 766-782, 921-945, 2456-2465`, `OnboardingWizardScreen.kt:251-256`, `VakitlerScreen.kt`
- **Kök Neden:**
  1. `VakitViewModel.kt:772`: Ön plan Sahur yakalamasında `|| isSahurAlarm` hâlâ eksik; satır `921`'de gereksiz `isFastingViewActive` şartı var.
  2. `VakitViewModel.kt:304-315`: Ay/yıl değişiminde `observeMonth` eski aya kilitli kalır.
  3. `OnboardingWizardScreen.kt:253`: "Hızlı Bitir" Adım 4 (`PERMISSIONS`) görülmeden kurulumu bitirir; `VakitlerScreen`'de eksik izin uyarı şeridi yok.
  4. `VakitViewModel.kt:2459` (`3b6dcca` notu): `setUseAlarmClockForPrayers(true)` artık `useAlarmAudioStream = true` ve `fullScreenSilenceEnabled = true` yapıyor, **ancak** önceki sürümden güncelleyip `useAlarmClockForPrayers` zaten açık olan bir kullanıcı bu anahtarı kapatıp açmadıkça eski kapalı `useAlarmAudioStream` değeri kendiliğinden açılmaz.
- **Çözüm:** `VakitViewModel` Sahur & `_activeDayIso` düzeltmelerini yapın, "Hızlı Bitir"i izinlerden sonraya alın ve ana ekrana eksik izin/kapalı alarm akışı uyarı şeridi ekleyin.

---

## 6. P2 ORTA Sorunlar (Tamamı `3b6dcca` Sonrası Hâlâ AÇIK 🔴)

- **`B-17` [P2 — 🔴 AÇIK] Canlı Geri Sayım Non-Wakeup `RTC` (`LiveCountdownNotificationHelper.kt:909-933`):** Vakit geçişi ve mute bitişinde `AlarmManager.RTC_WAKEUP` + `setExactAndAllowWhileIdle` kullanılmalı.
- **`B-18` [P2 — 🔴 AÇIK] Ölü `enqueueLowCacheTopUp` + `UNMETERED + CHARGING` (`DiyanetCacheRefreshWorker.kt:102-155`):** Periyodik yenilemede `NetworkType.CONNECTED` + `setRequiresBatteryNotLow(true)` kullanılmalı ve `enqueueLowCacheTopUp` `PrayerAlarmReceiver`/`BootCompletedReceiver`'dan çağrılmalı (`< 7` gün kaldığında).
- **`B-19` [P2 — 🔴 AÇIK] Cuma/İleri Gün Room Atlaması + Eski `tzdata` (`PrayerAlarmScheduler.kt:585-667`, `DiyanetPrayerCalculator.kt:44`):** `dayLookup` ile Room resmi vakti okunmalı; `turkeyTimeZone` sabit `GMT+03:00` olmalı.
- **`B-20` [P2 — 🔴 AÇIK] Özel MP3 İzin Kalıcılığı Eksik & `PrayerAlertSheet` Sıfırlaması (`VakitViewModel.kt:2173-2235`, `PrayerAlertSheet.kt:475-478`):** `OpenDocument` + `takePersistableUriPermission` (veya iç depolamaya kopya) eklenmeli; `PrayerAlertSheet` mod düzenlerken `customRingtoneUri`'yi silmemeli.
- **`B-21` [P2 — 🔴 AÇIK] `DirectBootAlarmMirror` İlçe/Ayar Eksikliği & `VakitApplication` Koruması (`DirectBootAlarmMirror.kt:60-150`, `VakitApplication.kt:88-115`):** Mirror'a `lat`/`lon`, `useAlarmAudioStream`, `ezanVolumePercent`, `soundId`, `fullScreenSilenceEnabled` ve 7 günlük vakit eklenmeli; `VakitApplication.onCreate()` `UserManager.isUserUnlocked` kontrol etmeli.

---

## 7. P3 Cihaz (Xiaomi HyperOS), Test/Derleme Altyapısı ve Geçmiş Karşılaştırma

### `B-22` [CİHAZ / XIAOMI HYPEROS — 🔴 ZORUNLU DOĞRULAMA]
Depodaki ekran görüntülerinde (`public/assets/aistudio/`) test cihazı **Xiaomi HyperOS (Android 16)** ve **Pil Tasarrufu + Rahatsız Etme (DND) + Sessiz/Titreşim** açık görünmektedir. `3b6dcca` yüklendikten sonra gerçek telefonda şunların **elle kontrol edilmesi** zorunludur:
1. Uygulama içi **Ayarlar → Susturma Seçenekleri:**
   - **Telefon Sessizdeyken de Çal (`useAlarmAudioStream`):** **AÇIK** *(titreşimde çalması için şart; ayrıca telefonun donanım Alarm ses seviyesi > 0 olmalı)*
   - **Ezan Okunurken Tam Ekran Aç (`fullScreenSilenceEnabled`):** **AÇIK**
   - **Güç Tuşuyla Sustur:** `B-03` düzeltilene kadar geçici olarak test için kapalı tutmak faydalıdır.
2. **HyperOS Sistem Ayarları (koddan okunamayan katman):**
   - *Uygulama Bilgileri → Otomatik Başlatma:* **AÇIK**
   - *Uygulama Bilgileri → Pil tasarrufu:* **Kısıtlama yok**
   - *Uygulama Bilgileri → Diğer izinler:* **Kilit ekranında göster** = **AÇIK** ve **Arka planda çalışırken açılır pencereleri görüntüle** = **AÇIK** *(ekran açıkken tam ekran alarm gelmesinin HyperOS'taki gerçek anahtarı budur — `B-26`!)*
   - *Uygulama Bilgileri → Bildirimler:* İlk bir test bildirimi gönderdikten sonra yeni oluşan **"Ezan ve Vakit Bildirimleri" (`v3`)** kanalına girip **Bildirimlere izin ver, Kayan bildirimler, Kilit ekranı bildirimleri, Ses ve Titreşim** açık olduğunu doğrulayın *(aksi halde `B-08` yüzünden eski `v2` silinip yeni `v3` varsayılan HyperOS kısıtıyla açılır!)*.
   - *Son Uygulamalar (Recents):* Uygulama kartını **Kilitle (🔒)**.

### `B-23` [TEST & DERLEME ALTYAPISI — 🔴 AÇIK]
1. **Türkçe Windows Locale Conscrypt Çökmesi:** `app/build.gradle.kts` içine `tasks.withType<Test>().configureEach { jvmArgs("-Duser.language=en", "-Duser.country=US") }` hâlâ eklenmedi.
2. **Türkçe `.lowercase()` UI Hataları:** `OnboardingWizardSteps.kt:941` ve `OemBackgroundGuideCard.kt:248` (`"XIAOMI".lowercase()` → `"xıaomı"`!) hâlâ `Locale.US` kullanmıyor.
3. **Eksik `gradlew.bat` ve `debug.keystore`:** `debug.keystore` repoda yok (`debug.keystore.base64` pushlanmadı); `app/build.gradle.kts:33` dosya yoksa standart Android debug imzasına düşmeli.
4. **`VakitDatabase MIGRATION_3_4` Windows WAL Hatası:** Test `191` içinde hâlâ tek başarısız test (`SQLiteCantOpenDatabaseException code 14`); `JournalMode.TRUNCATE` + benzersiz temp DB adıyla çözülmeli.

### `B-24` [ÖZET KARŞILAŞTIRMA] `AUDIT_REPORT.md` → `d155f2c` → `3b6dcca` Evrimi

| Alan | `d155f2c` Durumu | `3b6dcca` Sonrası Durum |
| :--- | :--- | :--- |
| **Ana vakit `setAlarmClock`** | Yalnız 1. vakit (`Güneş` → `Öğle` düşüyordu) | ✅ Tüm ana vakitler + Sahur `setAlarmClock` (ama ön hatırlatma/Cuma hâlâ değil — `B-12`) |
| **Geçici odak kaybı FGS (`B-01`)** | FGS ölüp bildirimi siliyordu | ✅ FGS canlı kalıyor — ancak 🆕 `B-27A` durma izleyicisi kırıldı |
| **Durdurma / Bitiş bildirimi** | Normal kapanıyordu | 🆕 `B-27B` `setOngoing(true)` + `DETACH` silinemeyen zombi bildirim doğurdu |
| **Çift `notify()` / Latch** | Her zaman çift `notify()` | 🆕 `B-25` Main-Thread & >450 ms soğuk başlangıçta hâlâ çift `notify()` + çift launch |
| **Tam ekran / BAL (`B-26`)** | Erken `wakeScreen` + Receiver `startActivity` | 🟡 Erken `wakeScreen` düzeltildi + `singleInstance`, ama 🆕 `B-26` yanlış FGS BAL varsayımı, deprecated API, kilit ekranı fallback boşluğu |
| **Ses tuşu & ters çevirme (`B-04`)** | 4 stream + asenkron yarış | 🟡 `STREAM_MUSIC` & flip grace düzeltildi; `STREAM_RING` hâlâ kesiyor |
| **Ekran kararması `POWER_KEY` (`B-03`)** | Zaman aşımı ezan + bildirimi siliyor | 🔴 Hiç dokunulmadı |
| **2 dk `MAX_LATE_GRACE_MS` (`B-05`)** | >2 dk gecikme sessiz çöpe atılıyor | 🔴 Hiç dokunulmadı |
| **Scheduler kilidi & fingerprint (`B-06`)** | Kilitsiz + OS wipe körü | 🟡 `nextUpcomingPrayerKey` eklendi; lock yok + OS wipe hâlâ kör |
| **Direct Boot (`B-07`)** | `directBootAware="false"` | 🔴 Hiç dokunulmadı |
| **Kanallar & sessiz fallback (`B-08`)** | Başlangıçta yok, `setSound(null)` | 🟡 `v3` + 60 ms sessiz WAV eklendi; başlangıçta yine yok, `VIBRATE` DND yok, 0 dB fallback yok |
| **Teşhis / Sağlık / Gerçek Alarm Testi (`B-13`, `B-14`)** | Sıfır log, sahte %100, sahte OEM tik | 🔴 Hiç dokunulmadı |

---

## 8. Güncellenmiş Uygulama Yol Haritası (`3b6dcca` Üzerinden Kalan İşler)

### Faz 1 — Hemen Kapatılması Gereken P0 Regresyonlar & Açıklar (En Yüksek Öncelik)
1. **`B-27A` + `B-27B` + `B-02` + `B-25` (`EzanPlaybackService` & `EzanAudioFocusPlayer` & `PrayerNotificationHelper`):**
   - `EzanAudioFocusPlayer.stopLocked()` yazım sırasını `_lastStopReason → _isPlaying → _activePlayback` yapın (veya tek atomik `StateFlow`); `monitorJob` yalnız `active == null` beklesin ve `reason == null` için `keepNotification = true` kullansın.
   - `stopServiceCleanly(keepNotification = true)` içinde `STOP_FOREGROUND_DETACH` sonrası aynı `notificationId`'yi `setOngoing(false)`, `setAutoCancel(true)`, aksiyonsuz temiz bildirimle güncelleyin; `PrayerAlertActivity.onCreate()` bayat bildirimi iptal etsin.
   - `onStartCommand` `payload == null` dahil her yolda önce `startForeground()` çağırsın; token'lı harita kullansın.
   - `promotion.serviceStarted == true` ise `PrayerNotificationHelper` ikinci kez `notify()` / `launchFullScreenAlarmActivity()` çağırmasın (tek otorite = `EzanPlaybackService`); yalnızca `serviceStarted == false` ise fallback çalışsın.
2. **`B-26` (Tam Ekran Alarm & BAL Düzeltmesi):**
   - `PrayerNotificationHelper.kt:403`: API 36+ `MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS` kullanın.
   - `PrayerAlertActivity.onCreate()` girişinde `isActivityStartingOrResumed = true` işaretleyin ve `FULL_SCREEN_INTENT_FAILSAFE_MS`'yi `1000 ms` yapın.
   - `promotion.serviceStarted == false && isFullScreenMode && isDeviceLockedOrScreenOff` durumunda da kilit ekranı failsafe uyandırma + başlatma çalıştırın.
3. **`B-03` + `B-04` (Kalan Sahte Susturma Katilleri):**
   - `ACTION_SCREEN_OFF` yalnız `isAlertActivityKeepingScreenOn || AlertPresentationPolicy.isAppInForeground` iken `POWER_KEY` saysın.
   - `activeStreamType == STREAM_ALARM` iken `watchedStreams` listesinden `STREAM_RING`'i çıkarın (`setOf(STREAM_ALARM)`).
4. **`B-05` + `B-06` + `B-12` + `B-10` + `B-11` (`PrayerAlarmReceiver` & `PrayerAlarmScheduler`):**
   - `PrayerAlarmScheduler.scheduleUpcomingAlarms()` üzerine `synchronized(scheduleLock)` ekleyin; fingerprint eşleşse bile `PendingIntent(FLAG_NO_CREATE)` + `nextAlarmClock != null` doğrulaması yapın; `FLAG_UPDATE_CURRENT` ile atomik güncelleyin.
   - En yakın ön hatırlatma / Cuma hatırlatmasına da `setAlarmClock()` verin.
   - Ana vakitlerde `MAX_LATE_GRACE_MS`'yi **15 dk** yapın (bir sonraki vakit girmediyse tamamen çöpe atmayın).
   - `isStaleCityAlarm` kontrolünü `cacheKey` yerine sabit şehir+ilçe kimliğinden yapın; `EXTRA_SCHEDULED_DATE_ISO` okuyup gece yarısı ledger zehirlenmesini önleyin.
5. **`B-08` + `B-09` (Kanallar, DND, 0 dB Fallback & `POST_NOTIFICATIONS`):**
   - `PrayerNotificationHelper.ensureAllChannels(context)` metodunu `VakitApplication.onCreate()` içinde çağırın.
   - `CHANNEL_VIBRATE` kanalına `setBypassDnd(true)` ekleyin; `EzanAudioFocusPlayer` `FAILED` veya `STREAM_ALARM == 0` ise gerçek sesli yedek kanal + `USAGE_ALARM` titreşim fallback'i çalıştırın.
   - `POST_NOTIFICATIONS` kapalıyken de `EzanPlaybackService`'i başlatın.

### Faz 2 — Direct Boot, Teşhis Günlüğü & Gerçek Alarm Testi
6. **`B-07` + `B-21` (Direct Boot):** `PrayerAlarmReceiver`, `EzanPlaybackService`, `EzanStopReceiver`, `PrayerAlertActivity` → `android:directBootAware="true"`; `PrayerAlarmReceiver` ve `VakitApplication` içinde `UserManager.isUserUnlocked` kontrolü + genişletilmiş `DirectBootAlarmMirror`.
7. **`B-13` + `B-14` (Teşhis & Gerçek Test):** `AlarmDiagnosticLog` (son 30 alarm kaydı), **"10 sn Sonra Gerçek Kilit Ekranı Alarm Testi"**, `EzanHealthChecker` içine `v3` kanal `IMPORTANCE`, `STREAM_ALARM == 0`, `isPowerSaveMode`, `nextAlarmClock == null` ve gerçek OEM adım doğrulaması (tıklamayla sahte tik kaldırma).

### Faz 3 — Önbellek, Canlı Bildirim, Özel MP3 & Test Altyapısı
8. **`B-15` + `B-16` + `B-17` + `B-18` + `B-19` + `B-20` + `B-23`:**
   - Receiver'daki ağır işi `EzanPlaybackService` IO coroutine'ine taşıma, `MAX_FOREGROUND_DURATION_MS` 6 dk, `PrayerAutoSilentReceiver` `activePlayback != null` + 4 dk erteleme.
   - `VakitViewModel` Sahur `useAlarmStream` + `_activeDayIso` ay geçişi + kurulum izin kapısı + ana ekran eksik izin banner'ı.
   - `LiveCountdownNotificationHelper` vakit sınırında `RTC_WAKEUP`, `DiyanetWorkScheduler` `CONNECTED` + `enqueueLowCacheTopUp` bağlantısı, `GMT+03:00`, `takePersistableUriPermission` + `PrayerAlertSheet` özel ses korunumu.
   - `app/build.gradle.kts` `en_US` test JVM argümanları + `gradlew.bat` + `Locale.US` düzeltmeleri + `MIGRATION_3_4` `JournalMode.TRUNCATE`.

---

## 9. Düzeltme Sonrası Zorunlu Kabul Testi Kontrol Listesi

- [ ] **Otomatik Testler (CI / Yerel):** `PrayerAlarmReceiver.onReceive()` + `EzanPlaybackService` uçtan uca Robolectric testleri — `B-25` (tek bildirim, sıfır çift post), `B-27A` (`monitorJob` durmayı yakalıyor), `B-27B` (doğal bitiş sonrası `FLAG_ONGOING_EVENT == 0` ve `FLAG_AUTO_CANCEL != 0` ve `"Ezanı Sustur"` kaldırılmış), `B-02` (`payload == null` `startForeground` çağırıyor), `B-03` (`ACTION_SCREEN_OFF` zaman aşımı kesmiyor), `B-04` (`STREAM_RING` değişimi `STREAM_ALARM` ezanını kesmiyor), `B-05` (3 dk geç alarm çalıyor), `B-06` (OS alarm silme sonrası `ON_RESUME` geri kuruyor), `B-07` (Direct Boot manifest `true`), `B-08` (kanallar açılışta mevcut + `CHANNEL_VIBRATE` `bypassDnd = true`), `B-10`, `B-11`, `B-12`, `B-14`, `MIGRATION_3_4`.
- [ ] **Gerçek Xiaomi HyperOS Testi #1 (Titreşim + DND + Pil Tasarrufu + Kilit Ekranı):** Uygulamayı son uygulamalardan kaydır, 2 dk sonraya gerçek alarm testi kur, telefonu kilitle → tam dakikasında ekran uyanır, `PrayerAlertActivity` gelir, ezan titreşimde duyulur; doğal bittiğinde bildirim kaydırılabilir/temiz hâle döner.
- [ ] **Gerçek Xiaomi HyperOS Testi #2 (Ekran Açık Başka Uygulamada):** YouTube/WhatsApp açıkken vakit girer → ezan kesintisiz çalar, ekran 15 sn sonra zaman aşımıyla kapansa bile ezan ve bildirim silinmez.
- [ ] **Gerçek Xiaomi HyperOS Testi #3 (Gece Yeniden Başlatma):** Telefon yeniden başlatılıp PIN girilmeden beklenir → kurulu test/sabah vakti Direct Boot'ta çalar.
- [ ] **Teşhis Doğrulaması:** Ayarlar → Son Alarm Geçmişi ekranında son alarmın gecikme ms'i, `FIRE_ON_TIME`, `FGS_OK` ve `STARTED` kaydı net görünür.
