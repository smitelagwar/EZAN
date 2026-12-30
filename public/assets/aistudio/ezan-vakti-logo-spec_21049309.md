# ezan vakti: logo teknik dosyası (“Gün”)

## Entegrasyonu yapacak yapay zekaya talimat

- Aşağıdaki path verilerini birebir kullan. Logoyu yeniden çizme; gölge, gradyan veya kontur ekleme.
- En-boy oranını, iki parça arasındaki boşluğu ve kaymayı değiştirme (tek istisna: küçük boyut varyantı).
- Uygulama adı küçük harfle yazılır: **ezan vakti**

## Renkler

| Rol | HEX | RGB | HSL |
|---|---|---|---|
| Mürekkep | `#181A1B` | 24, 26, 27 | 200°, %6, %10 |
| Kırık beyaz | `#E8E5DE` | 232, 229, 222 | 42°, %18, %89 |

- Açık tema: zemin `#E8E5DE`, logo `#181A1B`
- Koyu tema: zemin `#181A1B`, logo `#E8E5DE`
- Kontrast oranı: yaklaşık 13,9:1

## Geometri (100×100 tuval, başlangıç sol üst)

İki eş yarım daire, yarıçap **26**.

| Parça | Merkez | Düz kenar | Kavis yönü |
|---|---|---|---|
| A (sol üst) | 48, 40 | x=48, y=14→66 | sola |
| B (sağ alt) | 52, 60 | x=52, y=34→86 | sağa |

- Simetri: (50, 50) noktası etrafında 180° dönel
- Yatay boşluk: 4 birim
- Dikey kayma: 20 birim
- Düz kenarların karşılıklı örtüşmesi: 32 birim
- Sınır kutusu: x=22→78, y=14→86 (56×72, oran 7:9)
- Koruma alanı: her yönde en az 13 birim

## Ana SVG (zeminsiz)

```svg
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">
  <path fill="#181A1B" d="M48 14C33.6 14 22 25.6 22 40C22 54.4 33.6 66 48 66Z"/>
  <path fill="#181A1B" d="M52 86C66.4 86 78 74.4 78 60C78 45.6 66.4 34 52 34Z"/>
</svg>
```

## Uygulama ikonu (App Store 1024×1024, Google Play 512×512)

Köşeleri yuvarlatma (sistem maskeler), şeffaf zemin kullanma.

```svg
<svg xmlns="http://www.w3.org/2000/svg" viewBox="-10 -10 120 120" width="1024" height="1024">
  <rect x="-10" y="-10" width="120" height="120" fill="#E8E5DE"/>
  <path fill="#181A1B" d="M48 14C33.6 14 22 25.6 22 40C22 54.4 33.6 66 48 66Z"/>
  <path fill="#181A1B" d="M52 86C66.4 86 78 74.4 78 60C78 45.6 66.4 34 52 34Z"/>
</svg>
```

## Android adaptive icon

Ön plan (zemin rengi: `#E8E5DE`). Logo güvenli alanın içinde kalır.

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
  <group android:scaleX="0.75" android:scaleY="0.75"
         android:translateX="16.5" android:translateY="16.5">
    <path android:fillColor="#181A1B"
          android:pathData="M48,14C33.6,14 22,25.6 22,40C22,54.4 33.6,66 48,66Z"/>
    <path android:fillColor="#181A1B"
          android:pathData="M52,86C66.4,86 78,74.4 78,60C78,45.6 66.4,34 52,34Z"/>
  </group>
</vector>
```

## Android bildirim ikonu (tek renk beyaz, şeffaf zemin)

```xml
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp" android:height="24dp"
    android:viewportWidth="80" android:viewportHeight="80">
  <group android:translateX="-10" android:translateY="-10">
    <path android:fillColor="#FFFFFF"
          android:pathData="M48,14C33.6,14 22,25.6 22,40C22,54.4 33.6,66 48,66Z"/>
    <path android:fillColor="#FFFFFF"
          android:pathData="M52,86C66.4,86 78,74.4 78,60C78,45.6 66.4,34 52,34Z"/>
  </group>
</vector>
```

## Küçük boyut varyantı (32 px ve altı, favicon)

Boşluk kaybolmasın diye 4 yerine 6 birim.

```svg
<svg xmlns="http://www.w3.org/2000/svg" viewBox="14 14 72 72">
  <path fill="#181A1B" d="M47 14C32.6 14 21 25.6 21 40C21 54.4 32.6 66 47 66Z"/>
  <path fill="#181A1B" d="M53 86C67.4 86 79 74.4 79 60C79 45.6 67.4 34 53 34Z"/>
</svg>
```

## Yazılı logo (dikey)

Yazı tipi: **Poppins SemiBold (600)**, Google Fonts, SIL OFL lisansı. Yayına almadan önce metni path’e çevir veya yazı tipini uygulamaya göm.

```svg
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 118">
  <path fill="#181A1B" d="M48 14C33.6 14 22 25.6 22 40C22 54.4 33.6 66 48 66Z"/>
  <path fill="#181A1B" d="M52 86C66.4 86 78 74.4 78 60C78 45.6 66.4 34 52 34Z"/>
  <text x="50" y="110.8" text-anchor="middle" font-family="Poppins" font-weight="600" font-size="10.4" fill="#181A1B">ezan vakti</text>
</svg>
```

## Kontrol listesi

- [ ] İki parça arasındaki boşluk her boyutta görünüyor
- [ ] Oran bozulmamış
- [ ] Açık ve koyu tema renkleri doğru
- [ ] Bildirim ikonu tek renk beyaz
