# Ezan Vakti — Paranoyak Kod, Alarm Güvenilirliği, Performans ve Çökme Denetim Raporu

> **Denetim Kapsamı:** Bu rapor **salt-okunur (read-only)** olarak hazırlanmış; hiçbir kaynak dosya değiştirilmemiştir. Kod tabanı şu üç düşmanca varsayımla satır satır taranmıştır:
> 1. *"Vakit geldiğinde alarm vaktinde çalmıyor, yarıda kesiliyor veya tam ekran açılmıyor."*
> 2. *"Uygulama orta/giriş seviye (3–4 GB RAM) cihazlarda kasıyor, takılıyor, pil tüketiyor veya ANR veriyor."*
> 3. *"Uygulama belirli kenar durumlarda, uzun kullanımda veya Release APK (`isMinifyEnabled = true`) ortamında çöküyor."*
>
> **Hedef Ortam Odağı:** Xiaomi MIUI / HyperOS, Samsung One UI, Android 14–16 (`targetSdk = 37`, `minSdk = 24`), 3–4 GB RAM cihazlar ve Google Play politikalarıyla tam uyumlu çözümler.

---

## Özet Risk Tablosu

| Kategori | KRİTİK | YÜKSEK | ORTA | DÜŞÜK | Toplam |
| :--- | :---: | :---: | :---: | :---: | :---: |
| **1. Alarm & Vakit Güvenilirliği (`A-*`)** | 6 | 6 | 3 | 0 | **15** |
| **2. Performans, Kasma, Pil & ANR (`P-*`)** | 3 | 4 | 3 | 1 | **11** |
| **3. Çökme, Bellek, Veri Kaybı & Release (`C-*`)** | 0 | 4 | 3 | 1 | **8** |
| **GENEL TOPLAM** | **9** | **14** | **9** | **2** | **34** |

---

## Bölüm 1: Alarm & Vakit Güvenilirliği ("Vaktinde Çalmıyor / Kesiliyor / Açılmıyor")

### `A-01` [KRİTİK] Ezan Çalarken Foreground Service Yok — Cached App Freezer ve MIUI/HyperOS Ezanı Saniyeler İçinde Kesiyor
- **Dosyalar:** `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:168-224`, `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:127-475`
- **Gerçek Dünya Senaryosu:** Android 14+ cihazda `USE_FULL_SCREEN_INTENT` izni kapalıysa, Xiaomi'de "Kilit ekranında göster" kapalıysa veya kullanıcı "Tam ekran sessize alma" ayarını kapattıysa `PrayerAlertActivity` öne gelemez. `PrayerAlarmReceiver.onReceive` içindeki `pendingResult.finish()` çağrıldığı anda sürecin aktif hiçbir ön plan bileşeni (Foreground Activity veya Foreground Service) kalmaz.
- **Kök Neden:** Android 12–16'nın **Cached App Freezer** mekanizması ve MIUI/HyperOS bellek yöneticisi, ön plan bileşeni olmayan bir süreci elinde `PARTIAL_WAKE_LOCK` olsa bile birkaç saniye içinde dondurur (`cgroup freeze`) veya sonlandırır. Sonuç: 2–3 dakikalık tam ezan sesi, yumuşak ses yükseltme (fade-in) ve tekrarlı zil çalma daha 5–10. saniyede aniden kesilir.
- **Çözüm Planı (Play Policy Uyumlu):**
  - `AndroidManifest.xml` içine `FOREGROUND_SERVICE` ve `FOREGROUND_SERVICE_MEDIA_PLAYBACK` izinleri ile `android:foregroundServiceType="mediaPlayback"` tanımlı özel bir `EzanPlaybackService` eklemek (Google Play `system_integrity` gereksinimlerine uygun).
  - Ezan/zil çalarken bildirimi `startForeground(notificationId, notification, FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)` ile ön plana yükseltmek; oynatma bittiğinde veya kullanıcı "Sustur" dediğinde `stopForeground(STOP_FOREGROUND_REMOVE)` + `stopSelf()` çağırmak.
  - Android 14+ arka plan kısıtlamasından dolayı `ForegroundServiceStartNotAllowedException` fırlatılırsa güvenli şekilde mevcut `PrayerNotificationHelper` + `EzanAudioFocusPlayer` yoluna düşmek.

### `A-02` [KRİTİK] `ACTION_SCREEN_OFF` (Güç Tuşu) Dinleyicisi, 4 Saniyelik Ekran Uyandırma Süresi Bitince Ezanı Kendisi Öldürüyor
- **Dosyalar:** `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:722-747`, `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:355-367`
- **Gerçek Dünya Senaryosu:** Telefon kilitliyken vakit girer. `PrayerNotificationHelper.wakeScreenBrieflyIfOff()` ekranı 4 saniyeliğine uyandırır (`4_000L` ms `SCREEN_BRIGHT_WAKE_LOCK`). Eğer tam ekran `PrayerAlertActivity` öne gelip `FLAG_KEEP_SCREEN_ON` tutamadıysa (veya ekran kilidi açıkken normal ekran zaman aşımı 15–30 sn sonra dolduysa), 4 saniye sonra ekran kendiliğinden kararır. Sistem `Intent.ACTION_SCREEN_OFF` yayınlar; `EzanAudioFocusPlayer`'ın `powerKeyReceiver` dinleyicisi `POWER_KEY_ARM_GRACE_MS = 600L` geçtiği için bu otomatik ekran kararmasını **kullanıcı güç tuşuna bastı** sanarak `EzanStopReason.POWER_KEY` ile ezanı anında susturur!
- **Kök Neden:** Android'de `Intent.ACTION_SCREEN_OFF` yayınında "kullanıcı güç tuşuna bastı" ile "ekran zaman aşımı / wake lock süresi doldu" ayrımı yoktur. 4 saniyelik `alarm_screen_wake` kilidi dolduğunda her zaman `ACTION_SCREEN_OFF` tetiklenir.
- **Çözüm Planı:**
  - `wakeScreenBrieflyIfOff` ile ekran uyandırıldığında bu wake lock'un kendi bitiş penceresinde `ACTION_SCREEN_OFF` olayını susturma tetikleyicisi olarak saymamak; güç tuşu ile susturmayı yalnızca `PrayerAlertActivity` ön planda ve `FLAG_KEEP_SCREEN_ON` aktifken (yani ekranın zaman aşımıyla kendi kendine kapanamayacağı garanti iken) veya fiziksel `KeyEvent` / `VolumeButton` / kullanıcı etkileşimiyle silahlandırmak.
  - Alternatif olarak ekran kapalı başlamışsa ve `PrayerAlertActivity` öne gelmediyse `powerKeyReceiver`'ı hiç kaydetmemek (ekran zaten kapalı/kısa süre uyandırılmışken güç tuşu beklemek mantıksızdır).

### `A-03` [KRİTİK] Android 14+ Temiz Kurulumda Kesin Alarm İzni Yokken 2 Dakikalık `MAX_LATE_GRACE_MS` Alarmları Sessizce Çöpe Atıyor
- **Dosyalar:** `app/src/main/AndroidManifest.xml:10`, `app/src/main/java/com/example/alarm/PrayerAlarmScheduler.kt:734-736`, `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:231, 251-254`
- **Gerçek Dünya Senaryosu:** Android 14+ (`targetSdk = 37`) cihazlarda `SCHEDULE_EXACT_ALARM` izni ilk kurulumda **varsayılan olarak kapalı** gelir. Kullanıcı izni henüz vermediyse `PrayerAlarmScheduler` mecburen `setAndAllowWhileIdle` (kesin olmayan alarm) kullanır. Doze modunda Android bu alarmları 3 ila 15 dakika gecikmeli gruplar. Alarm örneğin 4 dakika gecikmeli ulaştığında `PrayerAlarmReceiver` içindeki `latenessMs > MAX_LATE_GRACE_MS` (`2 * 60_000L`) kontrolü alarmı **"bayat/geç"** sayıp (`SKIP_STALE_LATE`) tamamen çöpe atar — kullanıcıya ses de bildirim de gitmez!
- **Kök Neden:** Gecikme toleransı (`2 dk`) kesin alarm varsayımıyla sabitlenmiş; `canScheduleExactAlarms() == false` durumu hesaba katılmamış.
- **Çözüm Planı:**
  - `canScheduleExactAlarms()` kapalıyken `MAX_LATE_GRACE_MS` değerini ana vakitler için dinamik olarak genişletmek (ör. 15 dakika) veya `PrayerAlarmReceiver` içinde gecikmeli gelen ana vakit için hiç yoktan sesli/sessiz bildirim göstermeyi garanti etmek.
  - Kurulum sihirbazında ve ana ekranda `canScheduleExactAlarms() == false` iken belirgin, tek dokunuşla `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` açan uyarı banner'ı göstermek. (Not: `USE_EXACT_ALARM` yalnızca sistem saati/takvim uygulamalarına özel sıkı Google Play politikasına tabi olduğundan `SCHEDULE_EXACT_ALARM` korunmalıdır.)

### `A-04` [KRİTİK] Bildirim İzni (`POST_NOTIFICATIONS`) Reddedilirse Ezan Sesi de Hiç Çalmıyor
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:95`
- **Gerçek Dünya Senaryosu:** Kullanıcı Android 13+ cihazda bildirim iznini yanlışlıkla reddederse veya sistem ayarlarından bildirimleri kapatırsa, `PrayerNotificationHelper.showPrayerNotification()` 95. satırda `if (!hasNotificationPermission(context)) return false` diyerek **en baştan döner**. Bu satır `EzanAudioFocusPlayer.play(...)` ve `PrayerAlertActivity` başlatma kodlarından **önce** yer aldığı için ezan sesi de hiç çalmaz!
- **Kök Neden:** Ses oynatma mantığı, bildirim gösterme iznine sıkı sıkıya bağlanmış.
- **Çözüm Planı:** Bildirim izni olmasa bile kullanıcının ses/titreşim tercihi açıksa `EzanAudioFocusPlayer.play(...)` çağrısını bağımsız yürütmek; bildirim gösterilemediği durumda yalnızca `NotificationManager.notify(...)` adımını atlamak ve durumu `EzanHealthChecker` üzerinden kullanıcıya net uyarıyla raporlamak.

### `A-05` [KRİTİK] `tryClaimDispatch` Anahtarında Şehir veya Hedef Saat Yok — Aynı Gün Şehir/Temkin Değişince Kalan Vakitler Engelleniyor
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:291, 298-303`
- **Gerçek Dünya Senaryosu:** Kullanıcı doğu illerinden birindeyken (ör. Van'da Akşam 17:15'te okundu) aynı gün batıya seyahat edip İstanbul'u (Akşam 18:10) seçerse veya temkin/dakika ayarı yapıp ileri alırsa, `compoundKey = "$dateIso|$firedKey"` (`"2027-01-01|main:aksam"`) zaten kayıtlı olduğu için İstanbul'un Akşam ezanı **kopya alarm sanılıp sessizce iptal edilir**.
- **Kök Neden:** Çift tetiklemeyi önleme defteri (`vakit_alarm_dispatch_ledger`) yalnızca tarih + vakit türü saklıyor; şehir kimliğini ve planlanan saat/dakikayı (`scheduledTriggerMillis / 60_000`) içermiyor.
- **Çözüm Planı:** Ledger anahtarını `"$dateIso|$firedKey|${cityCacheKey}|${scheduledTriggerMinute}"` biçimine çekmek (veya şehir/temkin değiştiğinde ilgili günün gelecek vakit kayıtlarını temizlemek).

### `A-06` [KRİTİK] `AndroidManifest.xml` İçinde `<queries>` Eksik — Android 11–16'da Tüm OEM Pil/Otomatik Başlatma/Kilit Ekranı Butonları Sessizce Başarısız Oluyor
- **Dosyalar:** `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/example/alarm/BatteryHealthHelper.kt:286-297, 305-362`
- **Gerçek Dünya Senaryosu:** Xiaomi (MIUI/HyperOS), Samsung, Huawei, Oppo veya Vivo kullanan biri "Otomatik Başlatma", "Pil Ayarını Aç" veya "Diğer İzinleri Aç (Kilit ekranında göster)" butonlarına bastığında doğru MIUI Güvenlik ekranına gitmek yerine genel Uygulama Bilgileri sayfasına düşer.
- **Kök Neden:** `targetSdk = 37` nedeniyle Android 11+ **Package Visibility** kuralı devrededir. `AndroidManifest.xml` içinde `<queries>` bloğu tanımlanmadığı için `BatteryHealthHelper.kt:289`'daki `pm.resolveActivity(intent, 0)` çağrısı `com.miui.securitycenter`, `com.miui.powerkeeper`, `com.samsung.android.lool`, `com.huawei.systemmanager`, `com.coloros.safecenter`, `com.oplus.battery`, `com.iqoo.secure`, `com.vivo.permissionmanager` paketlerini **sistemde kurulu olsalar bile `null` döndürür** ve döngü hiçbir OEM intent'ini denemeden fallback'e düşer.
- **Çözüm Planı (Play Policy Uyumlu):**
  - `AndroidManifest.xml` içine yalnızca bu spesifik OEM ayar paketlerini/intent'lerini listeleyen dar kapsamlı bir `<queries>` bloğu eklemek (`QUERY_ALL_PACKAGES` kesinlikle kullanılmadan).
  - Ayrıca `openOemStepSetting` içinde explicit `ComponentName` intent'leri için `resolveActivity` ön filtresine takılmadan `runCatching { context.startActivity(intent); true }` denemesi yapmak (`ActivityNotFoundException` / `SecurityException` yakalanarak güvenli sıradaki adaya geçilir).

### `A-07` [YÜKSEK] `PrayerAlarmReceiver` 10 Saniyelik `goAsync()` ANR Riski
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:29-37, 150-152, 168-224`
- **Gerçek Dünya Senaryosu:** Düşük/orta segment bir telefonda süreç gece tamamen öldürülmüşken vakit girer. Soğuk başlatmada `VakitApplication.onCreate` + DataStore okuma + 2x Room SQLite sorgusu + `delay(earlyWaitMs)` (en fazla **5.000 ms**) + özel MP3 için senkron `MediaPlayer.prepare()` + 14 adet `AlarmManager` IPC çağrısı + `LiveCountdownNotificationHelper` + 3 Widget güncellemesi aynı `goAsync()` bloğu içinde sırayla çalıştırılır. WakeLock 18 sn ayarlı olsa da Android'in `BroadcastReceiver` ANR sınırı **10 saniyedir**; sınır aşılırsa sistem ANR ile süreci öldürür ve ezan kesilir.
- **Kök Neden:** Ağır yeniden planlama (`scheduleUpcomingAlarms` x 14, widget bitmap üretimi, canlı bildirim) ve uzun erken bekleme (`5 sn`) tek bir `BroadcastReceiver` penceresine sıkıştırılmış.
- **Çözüm Planı:**
  - Erken geliş beklemesini `<= 3.000 ms` ile sınırlandırmak veya 2 saniyeden erken gelen alarmlar için `AlarmManager` üzerinden tam saniyesine tek atışlık telafi alarmı kurup receiver'ı anında bitirmek.
  - Sesi ve tam ekran alarmı `EzanPlaybackService` (Foreground Service) üzerinden başlatıp ağır yeniden planlama + widget yenileme işini receiver'ın 10 sn penceresini bloklamadan ayrı bir `WorkManager` / `Service` coroutine'ine devretmek.

### `A-08` [YÜKSEK] Erken Geliş Beklemesi Sonrası Canlı Bildirime Eski `now` Geçiliyor + Gece Yarısı `todayIso` Kayması
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:59, 140, 150-152, 193, 207-213`
- **Gerçek Dünya Senaryosu:** Alarm hedeften 2–3 saniye erken (`18:54:57`) uyanır. Receiver `delay(earlyWaitMs)` ile `18:55:00`'ı bekler. Satır 193'te `rescheduleNow` tazelenir ama satır 212'deki `LiveCountdownNotificationHelper.syncNotification(..., now = now)` çağrısına hâlâ bekleme **öncesindeki** eski `now` (`18:54:57`) gönderilir! Sonuç: Vakit girmiş ve ezan çalıyor olmasına rağmen kalıcı canlı bildirim bir sonraki dakika tikine kadar geçmiş vakte **"1 dk kaldı"** göstermeye devam eder. Aynı eski `todayIso` gece 23:59:58'de gelen bir alarmda `00:00:00` geçişinde yanlış tarihle ledger kaydı oluşturur.
- **Kök Neden:** `delay(earlyWaitMs)` sonrasında zaman değişkeni (`now`, `todayIso`) tek kaynaktan yenilenmemiş.
- **Çözüm Planı:** `delay(earlyWaitMs)` bitiminde `val effectiveNow = DiyanetPrayerCalculator.nowInTurkey()` ve `effectiveTodayIso` hesaplayıp `tryClaimDispatch`, `scheduleUpcomingAlarms` ve `LiveCountdownNotificationHelper.syncNotification` çağrılarının tamamına bu güncel zamanı geçmek.

### `A-09` [YÜKSEK] Süreli Susturma (`mutedUntilEpochMillis`) Arka Planda Bitince Alarmlar Yeniden Kurulmuyor + Parmak İzi Süre Dolumunu Fark Etmiyor + Cuma İstisnası
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerAlarmScheduler.kt:86-89, 296, 394, 623, 678`, `app/src/main/java/com/example/alarm/LiveCountdownReceiver.kt:120-123`
- **Gerçek Dünya Senaryosu:** Kullanıcı toplantı için "2 saat sessiz" seçer. `PrayerAlarmScheduler` tüm alarmları iptal eder. 2 saat dolduğunda kullanıcı uygulamayı açmazsa:
  1. Susturma bitişinde alarmları yeniden kuracak hiçbir zamanlanmış alarm yoktur (tüm günün kalan vakitleri çalmaz!).
  2. Canlı bildirim açıksa `LiveCountdownReceiver:120-123` süresi dolan `mutedUntilEpochMillis` alanını temizler ama `PrayerAlarmScheduler.scheduleUpcomingAlarms(...)` çağırmaz!
  3. Üstelik `buildScheduleFingerprint` içinde `prefs.mutedUntilEpochMillis` yalnızca ham zaman damgası olarak yer alır; süre dolduktan sonra `scheduleUpcomingAlarms(forceReschedule = false)` çağrılsa bile parmak izi değişmediği için erken `return false` ile yeniden kurulumu atlar!
  4. `scheduleFridaySpecialReminder` (satır 394) `mutedUntilEpochMillis` kontrolü yapmadığı için kullanıcı 2 saatliğine susturmuş olsa bile Cuma hatırlatıcısı çalabilir.
- **Kök Neden:** Süreli susturma sona erdiğinde tetiklenecek bir "Susturma Bitiş / Yeniden Planlama" alarmı yok ve parmak izi "şu an susturma aktif mi?" durumunu içermiyor.
- **Çözüm Planı:**
  - `mutedUntilEpochMillis > nowMs` olduğunda tam bitiş anına özel bir tekil yeniden-planlama alarmı (`ACTION_MUTE_EXPIRED_RESCHEDULE`) kurmak.
  - `buildScheduleFingerprint` içine `isCurrentlyTimedMuted` boolean değerini eklemek.
  - `LiveCountdownReceiver` süreli susturmayı temizlediğinde `PrayerAlarmScheduler.scheduleUpcomingAlarms(..., forceReschedule = true)` çağırmak.
  - `scheduleFridaySpecialReminder` içine `mutedUntilEpochMillis` kontrolü eklemek.

### `A-10` [YÜKSEK] `AUDIOFOCUS_LOSS_TRANSIENT` Telefon Görüşmesi Yokken Bile Ezanı Kesiyor
- **Dosyalar:** `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:197-206`
- **Gerçek Dünya Senaryosu:** Ezan çalarken Google Haritalar sesli yönlendirme verirse, kısa bir WhatsApp/SMS sesli uyarısı veya sesli asistan tonu kısa süreli `AUDIOFOCUS_LOSS_TRANSIENT` isterse, telefon görüşmesi olmadığı halde `if (activePauseDuringCall || callActive)` koşulu (`activePauseDuringCall` varsayılanı `true`) devreye girip ezanı **tamamen durdurur** (`EzanStopReason.CALL_INTERRUPTED`).
- **Kök Neden:** `activePauseDuringCall` kullanıcı tercihi "görüşme sırasında sustur" anlamına gelmesine rağmen `||` ile yazıldığı için `callActive == false` iken bile her geçici ses odağı kaybında ezanı kalıcı olarak kapatıyor.
- **Çözüm Planı:** `AUDIOFOCUS_LOSS_TRANSIENT` olayında yalnızca gerçekten aktif telefon/VoIP görüşmesi varsa (`activePauseDuringCall && callActive`) durdurmak; diğer geçici ses odağı kayıplarında (navigasyon, kısa uyarı) ezanı tamamen öldürmek yerine geçici olarak `pause()` yapıp `AUDIOFOCUS_GAIN` geldiğinde `start()` ile devam ettirmek (veya kısa süre kısmak).

### `A-11` [YÜKSEK] Direct Boot (`LOCKED_BOOT_COMPLETED`) Desteği Yok — Gece Güncellemesi/Yeniden Başlatma Sonrası Sabah Ezanı Kurulmuyor
- **Dosyalar:** `app/src/main/AndroidManifest.xml`, `app/src/main/java/com/example/alarm/BootCompletedReceiver.kt`
- **Gerçek Dünya Senaryosu:** Telefon gece şarjdayken sistem güncellemesi yapar ve yeniden başlar; sabah kullanıcı PIN/desen girip ekran kilidini açana kadar cihaz **Direct Boot** modunda kalır. `BootCompletedReceiver` yalnızca `BOOT_COMPLETED` dinlediği (ve `directBootAware="true"` olmadığı) için kullanıcı uyanana kadar İmsak/Sabah alarmları hiç kurulmaz!
- **Kök Neden:** `LOCKED_BOOT_COMPLETED` ve Device-Protected Storage (`createDeviceProtectedStorageContext()`) yansıması mevcut değil.
- **Çözüm Planı:** Minimal alarm özetini (seçili şehir, bugünün/yarının vakit saatleri, aktif alarm bayrakları) Device-Protected SharedPreferences'a ayna olarak yazmak ve `android:directBootAware="true"` + `LOCKED_BOOT_COMPLETED` ile PIN girilmeden önce de kritik sabah/imsak alarmlarının kurulmasını sağlamak.

### `A-12` [YÜKSEK] Kilit Açıkken Arka Plandan `startActivity` (BAL) Engeli + DND Altında Donanım Sesi `0` İse Tamamen Sessiz Çalma + Eski Şehir Doğrulaması Eksikliği
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerNotificationHelper.kt:348`, `app/src/main/java/com/example/audio/EzanAudioFocusPlayer.kt:780-797`, `app/src/main/java/com/example/alarm/PrayerAlarmReceiver.kt:118-129`
- **Gerçek Dünya Senaryosu:**
  1. Android 10–16'da ekran kilidi açıkken başka bir uygulamadaki kullanıcıya `BroadcastReceiver` içinden doğrudan `context.startActivity(alertIntent)` çağırmak sistem tarafından **Background Activity Launch (BAL)** engeline takılır (sessizce düşer); tam ekran akışı yalnızca `fullScreenIntent` yüksek öncelikli heads-up bildirimi üzerinden güvenilir çalışır.
  2. Rahatsız Etme (DND) modu açıkken ve donanım ses düzeyi `0` iken `am.setStreamVolume(...)` `SecurityException` fırlatır; `MediaPlayer.setVolume(1f, 1f)` donanım `0` düzeyini aşamadığı için ezan "çalıyor" görünür ama hoparlörden hiç ses çıkmaz ve kullanıcı uyarılmaz.
  3. Kullanıcı hızlıca şehir değiştirdiğinde eski şehrin iptal edilememiş bir `PendingIntent`'i 2 dakika içinde çalarsa `PrayerAlarmReceiver` `cityNameExtra` / şehir kimliğini mevcut `prefs.selectedCityId` ile doğrulamaz ve eski şehrin vaktiyle ezan okunur.
- **Çözüm Planı:**
  - Ekran açıkken `startActivity` BAL başarısızlığında yüksek öncelikli heads-up bildirimi ("Tam Ekran Aç" & "Sustur" eylemli) ve titreşimle kullanıcıya kesin bildirim ulaştırmak; kilit ekranında `fullScreenIntent` + `EzanPlaybackService` kullanmak.
  - `setStreamVolume` `SecurityException` fırlatıp donanım sesi `0` kalırsa eğer `USAGE_ALARM` kanalında ses varsa ona geçmek, yoksa titreşimi zorunlu kılıp `EzanHealthChecker` kaydına DND/ses uyarısı düşmek.
  - `PrayerAlarmReceiver` içinde `EXTRA_CITY_CACHE_KEY` taşıyıp mevcut seçili şehirle eşleşmeyen bayat alarmları reddetmek ve güncel şehri yeniden planlamak.

### `A-13` [ORTA] 14 Eşzamanlı `setAlarmClock` Kaydı — Durum Çubuğunda Yanlış Alarm Saati ve OEM Kısıtlama Riski + `triggerAtMillis <= 0L` Koruması Eksik
- **Dosyalar:** `app/src/main/java/com/example/alarm/PrayerAlarmScheduler.kt:720-731`
- **Gerçek Dünya Senaryosu:** Planlayıcı, ön hatırlatmalar ve ertesi gün vakitleri dahil aynı anda 14'e kadar alarmı `setAlarmClock` olarak kaydediyor. Android durum çubuğundaki alarm simgesi en yakın `AlarmClock` saatini (ör. 15 dk erken ön hatırlatmayı) kullanıcıya "çalar saat" gibi gösterir; ayrıca bazı OEM'ler (Samsung/Xiaomi) aşırı `AlarmClock` kaydını kısıtlayabilir. Ek olarak `scheduleSingle` içinde `if (triggerAtMillis <= 0L) return` savunması yoktur.
- **Çözüm Planı:** Yalnızca sıradaki **en yakın tekil ana vakit/sahur alarmını** `setAlarmClock` ile kurmak, geriye kalan takipçi slotları ve ön hatırlatmaları `setExactAndAllowWhileIdle` ile kurmak (her vakit çaldığında bir sonraki vakit otomatik `setAlarmClock`'a terfi eder). `triggerAtMillis <= nowMs` / `<= 0L` güvenlik kontrolü eklemek.

### `A-14` [ORTA] Kurulum Sihirbazı Xiaomi MIUI/HyperOS İçin Kritik İzinleri Atlayıp "Tamamlandı 4/4" Gösteriyor
- **Dosyalar:** `app/src/main/java/com/example/ui/screens/OnboardingWizardSteps.kt:412-452`
- **Gerçek Dünya Senaryosu:** Xiaomi/Redmi/POCO cihazlarda kurulum sihirbazı standart 4 izni (Bildirim, Kesin Alarm, Tam Ekran Bildirim, Pil Optimizasyonu) yeşil tikle **"4/4 Tamamlandı"** gösterir. Oysa Xiaomi cihazlarda **Otomatik Başlatma (Autostart)** ve **Kilit Ekranında Göster / Arka Planda Açılır Pencere** izinleri verilmediği sürece ezan ne arka planda kararlı çalar ne de kilit ekranında tam ekran açılır.
- **Kök Neden:** `OnboardingWizardSteps` agresif OEM'ler için `BatteryHealthHelper.detectCurrentOemProfile().isAggressiveOem` kartını kurulum akışına dahil etmiyor.
- **Çözüm Planı:** `isAggressiveOem == true` olan cihazlarda kurulumun izinler adımında (A-06 düzeltmesiyle çalışan) tek dokunuşlu MIUI/HyperOS/OneUI/ColorOS kısayol kartını doğrudan göstermek.

### `A-15` [ORTA] Ön Plan Yakalama Sahur/Cuma'yı Kapsamıyor + Resmi Diyanet Önbelleği Sadece Şarj+Wi-Fi'da Yenileniyor
- **Dosyalar:** `app/src/main/java/com/example/ui/VakitViewModel.kt:716-848`, `app/src/main/java/com/example/work/DiyanetCacheRefreshWorker.kt:92-96`
- **Gerçek Dünya Senaryosu:**
  1. Kullanıcı uygulama açıkken Sahur veya Cuma özel hatırlatma dakikasına girerse `maybeDispatchForegroundArrivalAlert` yalnızca 6 ana vakit + 6 ön hatırlatmayı kontrol ettiği için bu ikisini ön planda yakalayamaz.
  2. `DiyanetCacheRefreshWorker` kısıtlarında **hem `NetworkType.UNMETERED` (Wi-Fi) hem de `setRequiresCharging(true)` (Şarjda)** şartı var. Sadece mobil veri kullanan kullanıcılar (ör. evde Wi-Fi olmayan veya sürekli dışarıda olanlar) 30 gün sonra resmi Diyanet verisi tükendiğinde sessizce astronomik çevrimdışı hesaba düşer ve 1–3 dakikalık resmi temkin sapması yaşar!
- **Çözüm Planı:**
  - `maybeDispatchForegroundArrivalAlert` kapsamına Sahur ve Cuma hatırlatmasını eklemek.
  - `DiyanetCacheRefreshWorker` için `NetworkType.CONNECTED` (veri boyutu zaten yalnızca ~5–15 KB JSON) ve `setRequiresBatteryNotLow(true)` kullanarak şarj+Wi-Fi zorunluluğunu kaldırmak.

---

## Bölüm 2: Performans, Kasma, Pil & ANR ("Uygulama Kasıyor / Takılıyor")

### `P-01` [KRİTİK] `LiveVakitHeroCard` ve `ElderlyHeroCard` 1 Saniyelik Ticker'ı Dış Sarmalayıcıda Topluyor — Tüm 664 Satırlık Kart Her Saniye Recompose Oluyor
- **Dosyalar:** `app/src/main/java/com/example/ui/screens/VakitlerScreen.kt:445-488`, `app/src/main/java/com/example/ui/components/VakitHeroCard.kt:482-510`, `app/src/main/java/com/example/ui/screens/ElderlyVakitlerView.kt:253-288`
- **Gerçek Dünya Senaryosu:** Ana ekranda hiçbir yere dokunulmasa bile her 1.000 ms'de bir tüm hero kartı (atmosfer gradyanı, 4 adet `animateColorAsState`, şehir hapı, senkronizasyon göstergesi, sessiz butonu, gün değiştirici, ikonlar) baştan compose edilir ve çizilir. Özellikle düşük/orta segment telefonlarda kaydırma sırasında belirgin takılma (frame drop) ve gereksiz pil tüketimi yaratır.
- **Kök Neden:** `VakitHeroCard` içinde izole edilmiş `HeroLiveCountdownSlot(liveTickerFlow = ...)` yuvası zaten yazılmış olmasına rağmen, dış sarmalayıcı `LiveVakitHeroCard` `liveTickerFlow.collectAsStateWithLifecycle()` çağrısını dışarıda yapıp `countdown` değerini ham parametre olarak geçiyor (içerideki `liveTickerFlow`'u `null` bırakıyor)! Aynı desen `ElderlyHeroCard` içinde de mevcut.
- **Çözüm Planı:** `liveTickerFlow`'u doğrudan `HeroLiveCountdownSlot` içine (ve `ElderlyHeroCard`'da yalnızca sayaç metni/çubuğu sarmalayıcısına) indirgeyip dış `VakitHeroCard` gövdesinin yalnızca vakit/şehir/gün değiştiğinde (günde ~6 kez) recompose olmasını sağlamak.

### `P-02` [KRİTİK] `NextHolidaySpotlightCard` Sonsuz Animasyon Değerlerini Composition İçinde Okuyor — 60–120 FPS Recomposition Fırtınası
- **Dosyalar:** `app/src/main/java/com/example/ui/screens/ReligiousHolidaysSection.kt:232-268, 290, 295, 330`
- **Gerçek Dünya Senaryosu:** Dini Günler sekmesi açıkken telefon saniyede 60–120 kez 450 satırlık tüm `NextHolidaySpotlightCard` bileşenini (`Surface`, `BorderStroke`, `Brush.linearGradient`, 3 ayrı `Canvas`, metinler, madalyon) baştan compose eder; 120 Hz ekranlı cihazlarda CPU kullanımı fırlar ve liste kaydırma bariz kasar.
- **Kök Neden:** `val auraPhase by infinite.animateFloat(...)` ve benzeri `by` delegeleri doğrudan `@Composable` gövdesinde okunuyor; değerler `drawBehind` / `graphicsLayer` / `Canvas` fazına ertelenmemiş.
- **Çözüm Planı:** Animasyon `State<Float>` nesnelerini `by` ile açmak yerine `.value` okumalarını yalnızca `Modifier.drawBehind { ... }`, `Modifier.graphicsLayer { ... }` ve `Canvas { ... }` bloklarının içine almak; `DevicePerformanceProfile.isReducedMotion` aktifse veya kart görünür değilse animasyonu durdurmak.

### `P-03` [KRİTİK] `WelcomeLogoMorphLoop` Animasyon Değerlerini Composition İçinde Okuyor — Kurulum Ekranında 60–120 FPS Recomposition Fırtınası
- **Dosyalar:** `app/src/main/java/com/example/ui/branding/logo_morph/LogoMorphView.kt:470-494, 570-586`
- **Gerçek Dünya Senaryosu:** Uygulama ilk açıldığında (kurulum ekranı) `levitation`, `sheen` ve `rawProgress.value` değerleri her VSync karesinde doğrudan composition içinde okunduğu için giriş ekranı 3–4 GB RAM cihazlarda ağır takılmalarla açılır.
- **Kök Neden:** Animasyon durumu doğrudan `Modifier.offset(y = levitation.dp)` ve parametre geçişiyle composition aşamasına bağlanmış.
- **Çözüm Planı:** `Modifier.graphicsLayer { translationY = levitationState.value * density }` ve `Canvas` içinde `rawProgressState.value` / `sheenState.value` lambda/state okumasına geçirerek composition sayısını saniyede 60–120'den **1'e** düşürmek.

### `P-04` [YÜKSEK] `QiblaScreen` Pusula Akışında Saniyede 30 Kez `LaunchedEffect` İptal/Başlatma + Her Frame'de `Brush.radialGradient` ve 36x Trigonometri
- **Dosyalar:** `app/src/main/java/com/example/ui/screens/QiblaScreen.kt:378-391, 544-567`
- **Gerçek Dünya Senaryosu:** Kıble pusulası açıldığında sensör her ~33 ms'de yeni açı gönderir. `LaunchedEffect(targetDialAngle)` her 33 ms'de önceki coroutine'i iptal edip yenisini başlatır; aynı anda `Canvas` her 60–120 Hz draw karesinde 2 yeni `Brush.radialGradient` nesnesi tahsis eder ve 36 kez `Math.toRadians` / `cos` / `sin` hesaplar. Düşük RAM cihazlarda GC duraklamaları (jank) ve belirgin ısınma oluşur.
- **Kök Neden:** Sensör açısı composition key'i olarak `LaunchedEffect`'e verilmiş ve `Canvas` içi çizim kaynakları/trigonometri tablosu önbelleğe alınmamış.
- **Çözüm Planı:**
  - `LaunchedEffect(Unit)` içinde `snapshotFlow { targetDialAngle }` veya `withFrameNanos` tabanlı tek bir yay/damping döngüsü kullanmak (saniyede 30 coroutine iptalini sıfıra indirmek).
  - 36 kadran çizgisinin `cos`/`sin` birim vektörlerini `remember` ile bir kez hesaplamak ve `Brush.radialGradient` nesnelerini boyut değişmedikçe önbellekte tutmak.

### `P-05` [YÜKSEK] Monolitik `VakitUiState` + Sıfır `@Immutable`/`@Stable` + Main Thread Başlangıç Hesabı + Saniyelik `Calendar.clone()` Tahsisleri
- **Dosyalar:** `app/src/main/java/com/example/ui/VakitViewModel.kt:72-89, 206, 239-278, 693-849`, `app/src/main/java/com/example/MainActivity.kt:197`
- **Gerçek Dünya Senaryosu:**
  1. `MainActivity.kt:197` tüm `VakitUiState`'i kök seviyede gözlemler; üstelik kod tabanının tamamında **tek bir `@Immutable` veya `@Stable` anotasyonu yoktur**. `playingSoundId`, `isSyncing`, `statusMessage` veya `placeSearchQuery` değiştiğinde Compose `List`/`Map` alanlarını kararsız (`unstable`) sayarak kök `Scaffold` + `NavHost` + `VakitFluidBottomNavBar` ağacını gereksiz yere recompose eder.
  2. `VakitUiState` varsayılan yapıcısı ViewModel oluşturulurken **Main Thread üzerinde 3 kez** `DiyanetPrayerCalculator.calculateDay` çalıştırır (soğuk başlatma gecikmesi).
  3. `countdownTickerJob` her 1 saniyede bir `maybeDispatchForegroundArrivalAlert` içinde 6x `Calendar.clone()` + `String.split(":")` tahsisi üretir.
- **Çözüm Planı:**
  - `DayPrayerTimes`, `TurkishCity`, `CountdownSnapshot`, `PrayerAlertConfig`, `UserPreferences`, `VakitUiState` veri sınıflarına `@Immutable` eklemek ve `List`/`Map` alanlarını stabil sarmalayıcı veya immutable koleksiyon politikasıyla yönetmek (veya `compose_compiler_config.conf` tanımlamak).
  - Başlangıç 3 gün hesabını arka plan (`Dispatchers.Default`) başlangıç yüklemesine almak.
  - `maybeDispatchForegroundArrivalAlert` için gün değişmedikçe 6 vaktin epoch-milisaniye hedeflerini bellekte önbelleğe almak (saniyelik `Calendar.clone()` ve `split` tahsisini sıfıra indirmek).

### `P-06` [YÜKSEK] `VakitFluidBottomNavBar` Sürükleme Sırasında Saniyede 60–240 Coroutine Başlatıyor
- **Dosyalar:** `app/src/main/java/com/example/ui/components/VakitFluidBottomNavBar.kt:349`
- **Gerçek Dünya Senaryosu:** Kullanıcı alt gezinme çubuğunda parmağını sürüklerken 120–240 Hz dokunmatik örnekleme hızında her hareket olayında `scope.launch { indicatorAnim.snapTo(frac) }` yeni bir coroutine başlatır; düşük donanımlı cihazlarda alt bar sürüklemesi takılır.
- **Kök Neden:** `pointerInput` bloğu zaten bir `CoroutineScope` içindeyken veya senkron `mutableFloatStateOf` kullanılabilirken her `onHorizontalDrag` adımında `scope.launch` çağrılmış.
- **Çözüm Planı:** Sürükleme sırasında `dragFraction: MutableFloatState` değerini senkron güncellemek, yalnızca parmak kalktığında (`onDragEnd`) tek bir `animateTo` coroutine'i çalıştırmak.

### `P-07` [YÜKSEK] `PrayerAudioPreviewPlayer` ve `SystemAudioVolumeGuard` Main Thread Üzerinde `synchronized(lock)` + SAF Dosya Açma + Senkron Disk `commit()` Yapıyor
- **Dosyalar:** `app/src/main/java/com/example/audio/PrayerAudioPreviewPlayer.kt:32-34, 137-237, 258`, `app/src/main/java/com/example/audio/SystemAudioVolumeGuard.kt:25-46`
- **Gerçek Dünya Senaryosu:** Kullanıcı Ses Ayarları ekranında bir ezan/zil veya telefondan seçtiği özel bir MP3 dosyasını önizlemek için dokunduğunda, `PrayerAudioPreviewPlayer` `Dispatchers.Main.immediate` üzerinde `synchronized(lock)` tutarken hem SAF `ContentResolver` üzerinden `setDataSource(context, uri)` çağırır hem de `SystemAudioVolumeGuard.recordBeforeOverride` içindeki senkron `SharedPreferences.edit().commit()` ile Main Thread'de disk `fsync()` yaptırır. Bulut/SD kart kaynaklı özel seslerde veya yavaş eMMC depolamalı telefonlarda 200–1500 ms UI donması (jank/ANR) oluşur.
- **Kök Neden:** `MediaPlayer` kurulumu ve `SharedPreferences.commit()` Main Thread üzerinde çalıştırılmış.
- **Çözüm Planı:** `PrayerAudioPreviewPlayer` ses hazırlama/durdurma ve `SystemAudioVolumeGuard` disk işlemlerini özel tek-iş-parçacıklı bir `Dispatchers.IO.limitedParallelism(1)` (veya `HandlerThread`) üzerine taşımak; UI durumunu yalnızca `StateFlow` üzerinden güncellemek.

### `P-08` [ORTA] `VakitlerScreen` ("Vakit Girdi" Penceresi) ve `MosqueLaunchCanvas` DrawScope İçinde Frame Başına `Brush` Tahsisleri
- **Dosyalar:** `app/src/main/java/com/example/ui/screens/VakitlerScreen.kt:731-758`, `app/src/main/java/com/example/ui/branding/mosque_launch/MosqueLaunchCanvas.kt:105-150, 244-252, 568-635, 691-699`
- **Gerçek Dünya Senaryosu:** Vakit girdikten sonraki 5 dakikalık pencerede ana ekrandaki vakit satırı her draw karesinde 2 `Brush.horizontalGradient` + `listOf(...)` tahsis eder. Açılış animasyonundaki `MosqueLaunchCanvas` da her karede birden fazla `Brush.radialGradient`/`linearGradient` nesnesi oluşturur; bütçe dostu telefonlarda açılışta kare atlamasına yol açar.
- **Kök Neden:** `drawWithCache` kullanılmadan `onDraw` içinde renk listeleri ve `Brush` örnekleri her karede yeniden üretilmiş.
- **Çözüm Planı:** `Modifier.drawWithCache` kullanarak sabit gradyanları yalnızca boyut/renk değiştiğinde üretmek; hareketli parıltılar için `Brush` yeniden oluşturmak yerine önceden oluşturulmuş `Brush`'ı `translate(left = shift)` ile kaydırmak.

### `P-09` [ORTA] `VakitWidgetProvider` Tek Güncellemede 4 Responsive Tier + 6 Bitmap Üretiyor ve 3 Widget Provider'ı Eşzamanlı DB/DataStore Sorgusuna Sokuyor
- **Dosyalar:** `app/src/main/java/com/example/widget/VakitWidgetProvider.kt:278-286, 380-421`
- **Gerçek Dünya Senaryosu:** Kullanıcının ana ekranında tek bir küçük widget olsa bile Android 12+ üzerinde her güncellemede 4 farklı boyut için 4 adet ARGB_8888 hero bitmap + 2 progress bitmap (~450 KB+ sıkıştırılmamış piksel verisi) üretilip Binder IPC üzerinden gönderilir. Ayrıca `requestUpdateAll` 3 farklı widget provider'ına eşzamanlı yayın atarak her birinin bağımsız DataStore + 2x Room sorgusu çalıştırmasına yol açar.
- **Kök Neden:** `RemoteViews(Map<SizeF, RemoteViews>)` 4 tier'ın tamamını koşulsuz üretiyor ve provider'lar arası paylaşılan anlık veri önbelleği yok.
- **Çözüm Planı:** Widget'ın `AppWidgetManager.getAppWidgetOptions(id)` boyutuna göre yalnızca gerekli tier'ı (veya 2 kompakt/geniş tier'ı) üretmek, düşük bellekli cihazlarda `RGB_565` veya daha kompakt render ölçeği kullanmak ve `requestUpdateAll` içinde kurulu widget ID'si `0` olan provider'ları hiç uyandırmamak.

### `P-10` [ORTA] `PrayerRepository.syncMonthViaAlAdhan` İçinde N+1 SQLite Sorgusu + `MainActivity` Main-Thread `SharedPreferences` Okumaları
- **Dosyalar:** `app/src/main/java/com/example/data/PrayerRepository.kt:487`, `app/src/main/java/com/example/MainActivity.kt:127, 157, 163, 227`
- **Gerçek Dünya Senaryosu:**
  1. 12 aylık yedek senkronizasyonda `syncMonthViaAlAdhan` 30 günlük döngünün **içinde** her gün için ayrı ayrı `dao.getByDate(city.cacheKey, iso)` çağırır -> toplam **360 ayrı SQLite `SELECT`** sorgusu!
  2. `MainActivity` açılışında ve `onResume` akışında `AppBrightnessController.readMirror(this)` doğrudan Main Thread'de `SharedPreferences` dosyası okur (ilk soğuk başlatmada disk I/O gecikmesi).
- **Çözüm Planı:**
  - `PrayerDayDao` içine tek sorguda ilgili ayın resmi kayıt tarihlerini döndüren `getOfficialDateIsosForMonth(cityKey, prefix)` metodu ekleyip 360 sorguyu **12 sorguya** düşürmek.
  - Parlaklık yansımasını `VakitApplication` arka plan önbelleğine yükleyip Main Thread'de disk erişimi yapmadan okumak.

### `P-11` [DÜŞÜK] Ölü Kod `LiveMapTileCache.kt` (303 Satır) Bellek Baskısı Anında Boşuna Başlatılıyor + `moshi-kotlin` (`kotlin-reflect`) APK Yükü
- **Dosyalar:** `app/src/main/java/com/example/VakitApplication.kt:111`, `app/src/main/java/com/example/ui/components/LiveMapTileCache.kt:59`, `app/build.gradle.kts:126-127`
- **Gerçek Dünya Senaryosu:** Harita artık saf vektör olduğu için `LiveMapTileCache` hiçbir ekrandan kullanılmıyor; fakat `VakitApplication.onTrimMemory` 111. satırda `LiveMapTileCache.clearMemoryCache()` çağırdığı için **tam cihaz bellek sıkıştığında** bu ölü singleton nesnesi ve içindeki `LruCache` ilk kez başlatılıp bellek ayırıyor! Ayrıca `app/build.gradle.kts` içinde `ksp(libs.moshi.kotlin.codegen)` bulunmasına rağmen hâlâ `libs.moshi.kotlin` (ağır `kotlin-reflect` bağımlılığı) ve release'de bile `libs.logging.interceptor` derleniyor.
- **Çözüm Planı:** `LiveMapTileCache.kt` dosyasını ve `VakitApplication.kt:111` referansını silmek; tüm Moshi DTO'larına `@JsonClass(generateAdapter = true)` ekleyerek `moshi-kotlin` + `kotlin-reflect` yükünü tamamen kaldırıp APK boyutunu ve soğuk başlatma süresini azaltmak; `logging-interceptor` bağımlılığını yalnızca `debugImplementation` veya kaldırılmış duruma getirmek.

---

## Bölüm 3: Çökme, Bellek, Veri Kaybı & Release APK Riskleri ("Uygulama Çöküyor")

### `C-01` [YÜKSEK] `VakitDatabase` ve `PrayerRepository.getDayImmediate` İçinde Bozuk SQLite / Disk Dolu (`SQLiteException`) Koruması Yok
- **Dosyalar:** `app/src/main/java/com/example/data/local/VakitDatabase.kt:201-300`, `app/src/main/java/com/example/data/PrayerRepository.kt:112-126`
- **Gerçek Dünya Senaryosu:** Depolaması %99 dolu veya ani güç kesintisi sonrası SQLite WAL dosyası bozulmuş bir telefonda `PrayerRepository.getDayImmediate()` çağrıldığında Room `SQLiteDatabaseCorruptException`, `SQLiteFullException` veya `SQLiteCantOpenDatabaseException` fırlatır. `getDayImmediate()` içinde `try/catch` bulunmadığı için hem `VakitViewModel` (ana ekran açılırken anında crash) hem de `PrayerAlarmReceiver` (tam ezan saatinde crash!) çöker.
- **Kök Neden:** `VakitDatabase` yalnızca `fallbackToDestructiveMigrationOnDowngrade()` tanımlamış; çalışma zamanı SQLite bozulma/disk dolu hataları yakalanıp çevrimdışı astronomik hesaba (`DiyanetPrayerCalculator.calculateDay`) düşülmüyor.
- **Çözüm Planı:** `PrayerRepository` içindeki tüm Room okuma/yazma noktalarını (`getDayImmediate`, `observeMonth`, `syncMonth*`, `cleanup`) `runCatching` ile sarıp `SQLiteException` durumunda anında çevrimdışı `DiyanetPrayerCalculator.calculateDay` sonucunu döndürmek; `SQLiteDatabaseCorruptException` tespit edilirse bozuk önbellek veritabanını güvenli şekilde silip yeniden oluşturmak.

### `C-02` [YÜKSEK] `TurkeyBoundaryRepository` Sınırsız HTTP Gövdesi (`resp.body?.string()`) + Full-DOM `JSONObject` ve `onTrimMemory` Temizliği Eksikliği — 3–4 GB RAM Cihazlarda OOM Zirvesi
- **Dosyalar:** `app/src/main/java/com/example/data/TurkeyBoundaryRepository.kt:195-218, 528, 675-682`, `app/src/main/java/com/example/VakitApplication.kt:105-120`
- **Gerçek Dünya Senaryosu:** Kullanıcı şehir/ilçe haritasında Konya, İstanbul, Ankara veya Antalya gibi geniş/girintili sınırları olan iller arasında gezinirken Overpass API 5–15 MB büyüklüğünde JSON döndürebilir. `resp.body?.string()` tüm metni tek blok String olarak heap'e alır, ardından `JSONObject(jsonText)` DOM ağacını oluşturarak tek hamlede **30–60 MB RAM zirvesi** yaratır. Üstelik `TurkeyBoundaryRepository` içindeki 4 adet LRU önbellek (`hdProvinceLru`, `districtLru`, `subLocalityLru`, `localityLru`) `VakitApplication.onTrimMemory()` içinde hiç temizlenmez! 3–4 GB RAM cihazlarda bu durum `OutOfMemoryError` veya MIUI'nin uygulamayı anında öldürmesiyle sonuçlanır.
- **Kök Neden:** Yanıt boyut üst sınırı (`MAX_RESPONSE_BYTES`), akış (streaming) `JsonReader` ayrıştırması ve `onTrimMemory` önbellek tahliyesi eksik.
- **Çözüm Planı:**
  - HTTP gövdesi okumasına kesin üst sınır (ör. `4 MB` bounded read) koymak ve `JSONObject` DOM yerine bellek dostu `android.util.JsonReader` / Moshi streaming okuması kullanmak.
  - `TurkeyBoundaryRepository.clearMemoryCaches()` metodu ekleyip `VakitApplication.onTrimMemory()` içinden çağırmak.

### `C-03` [YÜKSEK] `PathMorphEngine.kt` İçinde Force-Unwrap (`!!`) ve Sınır Kontrolsüz `tokens[i++].toFloat()` Çökme Riski
- **Dosyalar:** `app/src/main/java/com/example/ui/branding/logo_morph/PathMorphEngine.kt:119, 285-317`
- **Gerçek Dünya Senaryosu:** `PathMorphEngine.kt:119`'da `coreSpec.slotCPathData!!` doğrudan force-unwrap yapılıyor ve `parseSvgPath` içinde (285–317. satırlar) `tokens[i++].toFloat()` çağrıları liste boyutu (`i + k < tokens.size`) veya geçerli sayı (`toFloatOrNull()`) kontrolü olmadan çalışıyor. Herhangi bir SVG veri güncellemesinde veya beklenmedik parametre kombinasyonunda `NullPointerException`, `IndexOutOfBoundsException` veya `NumberFormatException` ile açılış ekranında doğrudan crash üretir.
- **Kök Neden:** Savunmasız dizi indeksleme ve `!!` kullanımı.
- **Çözüm Planı:** `!!` kullanımını kaldırıp güvenli `?.let` kontrolü koymak; `parseSvgPath` içinde güvenli `nextFloat(): Float?` yardımcısı ile tüm komutları sınır ve sayı kontrolüyle ayrıştırmak.

### `C-04` [YÜKSEK] `android:allowBackup="true"` Yedekleme Filtresi Yok — Yeni Cihaza Geçişte/Yeniden Kurulumda SAF `SecurityException`, Hayalet Sessiz Mod ve Bloklı Alarmlar
- **Dosyalar:** `app/src/main/AndroidManifest.xml:29`
- **Gerçek Dünya Senaryosu:** Kullanıcı yeni telefon aldığında veya uygulamayı silip yeniden yüklediğinde Google Auto Backup tüm `SharedPreferences` ve `DataStore` dosyalarını yeni cihaza geri yükler:
  1. Özel seçilmiş MP3 sesinin `customSoundUri` değeri geri gelir ama SAF `takePersistableUriPermission` izni yeni cihazda **yoktur** -> `SecurityException` riski / sessiz kalma.
  2. `vakit_audio_volume_guard` veya `vakit_auto_silent_state` geri yüklenirse yeni cihazda ses/zil seviyesi beklenmedik şekilde değiştirilebilir.
  3. `vakit_alarm_dispatch_ledger` geri yüklenirse yeni cihazda bugünün vakitleri "zaten çaldı" sayılır.
- **Kök Neden:** `android:allowBackup="true"` açık ancak `android:dataExtractionRules` (API 31+) ve `android:fullBackupContent` (API 24–30) dışlama kuralları tanımlanmamış.
- **Çözüm Planı:** `res/xml/data_extraction_rules.xml` ve `res/xml/backup_rules.xml` oluşturup cihaza özgü geçici durum dosyalarını (`vakit_audio_volume_guard.xml`, `vakit_auto_silent_state.xml`, `vakit_alarm_dispatch_ledger.xml`, `vakit_ezan_health.xml`, `vakit_brightness_mirror.xml` ve önbellek DB'si) yedeklemeden hariç tutmak; `customSoundUri` erişilemez olduğunda `SecurityException` yakalayıp otomatik varsayılan ezana güvenli geri dönüş yapmak.

### `C-05` [ORTA] `PreferencesRepository` Yazma (`dataStore.edit`) İşlemlerinde Disk Dolu / `IOException` Koruması Yok
- **Dosyalar:** `app/src/main/java/com/example/data/PreferencesRepository.kt`
- **Gerçek Dünya Senaryosu:** Okuma tarafında `ReplaceFileCorruptionHandler` ve `catch(IOException)` varken, yazma (`dataStore.edit { ... }`) metodlarının çoğu doğrudan çağrılıyor. Telefon depolaması tamamen dolduğunda kullanıcının herhangi bir ayar anahtarına, şehir seçimine veya susturma butonuna basması `IOException` fırlatarak ViewModel / Receiver coroutine'ini çökertebilir.
- **Kök Neden:** Yazma işlemlerinde merkezi güvenli sarmalayıcı (`safeEdit`) yok.
- **Çözüm Planı:** `PreferencesRepository` içinde tek bir `private suspend inline fun safeEdit(crossinline block: (MutablePreferences) -> Unit): Boolean` yardımcısı yazıp `IOException` hatalarını yakalamak ve kullanıcıya çökme yerine nazik "Depolama alanı dolu, ayar kaydedilemedi" mesajı göstermek.

### `C-06` [ORTA] `VakitWidgetProvider` `TransactionTooLargeException` Fallback Yolunda Önceki 6 Bitmap Henüz Serbest Kalmadan 7. Bitmap Tahsis Ediliyor
- **Dosyalar:** `app/src/main/java/com/example/widget/VakitWidgetProvider.kt:138-161, 380-421`
- **Gerçek Dünya Senaryosu:** Binder IPC boyutu aşıldığında (`TransactionTooLargeException`), `catch` bloğu `fallbackViews` oluşturup yeni bir bitmap daha üretir; ancak `try` bloğundaki `views` nesnesi hâlâ kapsamda olduğundan 4+2 önceki bitmap GC'ye uygun değildir ve 3 GB RAM cihazlarda widget servisinde ani bellek patlaması yaratabilir.
- **Çözüm Planı:** `P-09` ile birlikte widget başına bitmap sayısını azaltmak; `fallbackViews` oluşturmadan önce önceki `RemoteViews` referansını serbest bırakmak ve fallback görünümünü saf XML drawable/renk (sıfır bitmap) ile çizmek.

### `C-07` [ORTA] `DiyanetCacheRefreshWorker` ve `AutoSilentRestoreWorker` İçinde Yakalanmayan `SQLiteException` / `IOException`
- **Dosyalar:** `app/src/main/java/com/example/work/DiyanetCacheRefreshWorker.kt:34-80`, `app/src/main/java/com/example/work/AutoSilentRestoreWorker.kt`
- **Gerçek Dünya Senaryosu:** Arka plan worker'ları çalışırken beklenmedik bir `SQLiteException` veya `SecurityException` oluşursa yakalanmadan yukarı çıkıp WorkManager'ın işi kalıcı `FAILED` durumuna çekmesine veya gereksiz yeniden deneme döngüsüne girmesine yol açabilir.
- **Çözüm Planı:** Her iki worker'ın `doWork()` gövdesini `CancellationException`'ı yeniden fırlatacak şekilde `try/catch` ile zırhlayıp ağ/geçici hatalarda kontrollü `Result.retry()` (üst `runAttemptCount` sınırlı), kalıcı hatalarda güvenli `Result.failure()` döndürmek.

### `C-08` [DÜŞÜK] `VakitQuickSettingsTileService` Zaman Damgası Tutarsızlığı & `EzanStopReceiver` / `PrayerAlertActivity` Kapanış Senkronizasyonu
- **Dosyalar:** `app/src/main/java/com/example/shortcuts/VakitQuickSettingsTileService.kt:57`, `app/src/main/java/com/example/alarm/EzanStopReceiver.kt:16-23`
- **Gerçek Dünya Senaryosu:**
  1. `VakitQuickSettingsTileService.kt:57`'de `prefs.isGloballyMuted(todayIso)` çağrısı `now.timeInMillis` geçmiyor (aynı dosyanın 99 ve 163. satırlarında geçiliyor).
  2. Tam ekran `PrayerAlertActivity` açıkken kullanıcı bildirim çubuğundan "Sustur"a (`EzanStopReceiver`) basarsa ses durur ancak sessiz/görsel modda açık kalan `PrayerAlertActivity` ekranda asılı kalabilir.
- **Çözüm Planı:** `isGloballyMuted(todayIso, now.timeInMillis)` tutarlılığını sağlamak ve `EzanStopReceiver` tetiklendiğinde bir `EzanAudioFocusPlayer` / `AlertDismissBus` olayı yayınlayarak açık `PrayerAlertActivity` örneğini de temiz şekilde kapatmak.

---

## Bölüm 4: Sonraki Komut İçin Öncelikli Düzeltme Yol Haritası

Bir sonraki onayınızla değişiklikleri riskten arındırılmış 3 faz halinde uygulayabiliriz:

1. **Faz 1 — Alarm & Ezan Çalma Zırhlaması (En Yüksek Öncelik):**
   - `A-01` (`EzanPlaybackService` `mediaPlayback` Foreground Service), `A-02` (`ACTION_SCREEN_OFF` 4 sn katil bug'ı), `A-03` (Android 14+ gecikme toleransı), `A-04` (`POST_NOTIFICATIONS` reddedilse bile ses çalma), `A-05` (şehir+saat bazlı dispatch ledger), `A-06` (`<queries>` + Xiaomi/OEM kısayol düzeltmesi), `A-07`, `A-08`, `A-09`, `A-10`, `A-11`, `A-12`, `A-13`, `A-14`, `A-15`.
2. **Faz 2 — Akıcılık, 60/120 FPS Recomposition & Main-Thread Temizliği:**
   - `P-01` (`LiveVakitHeroCard` & `ElderlyHeroCard` ticker izolasyonu), `P-02` (`NextHolidaySpotlightCard` draw/graphicsLayer ertelemesi), `P-03` (`WelcomeLogoMorphLoop`), `P-04` (`QiblaScreen` pusula döngüsü & önbellekli kadran), `P-05` (`@Immutable` + başlangıç hesabı + ticker önbelleği), `P-06` (`VakitFluidBottomNavBar`), `P-07` (`PrayerAudioPreviewPlayer` / `SystemAudioVolumeGuard` IO thread), `P-08`, `P-09`, `P-10`, `P-11`.
3. **Faz 3 — Çökme, Bellek & Yedekleme Güvenliği:**
   - `C-01` (`SQLiteException` zırhı), `C-02` (`TurkeyBoundaryRepository` boyut sınırı + streaming + `onTrimMemory`), `C-03` (`PathMorphEngine` null/bounds güvenliği), `C-04` (`backup_rules` / `data_extraction_rules`), `C-05` (`PreferencesRepository.safeEdit`), `C-06`, `C-07`, `C-08`.
