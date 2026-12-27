<img src="docs/icon.png" width="160" align="right" alt="Logo">

# Create: Switchgear

Control cabinets, protection, motors and automation for [Create: Electro Energetics](https://github.com/george8188625/Create-Electro-Energetics).

> **This mod is in alpha.** Many models and textures are placeholders and will change. Make a backup of your world before you add it, and tell us what breaks.

## What is in it

- **Cabinets:** standing cabinets with doors, DIN rails, fans, lamps, locks and labels. A cabinet that gets too hot explodes.
- **Protection:** circuit breakers, moulded case breakers, fuses, residual current devices, thermal relays, surge arresters.
- **Switching:** contactors, auxiliary and time relays, star-delta, soft starters, frequency converters, a transfer switch.
- **Motors:** three phase from 1.5 to 90 kW, single phase, with brakes, for 690 V, servos, and a reducer with an adjustable ratio.
- **Automation:** a PLC with ready-made programs, expansion modules, a touch panel, and sensors for items, metal, light, liquid and heat.
- **Power:** transformers, power supplies, UPS, capacitors and power factor correction.
- Every item has a ponder scene. English and Turkish.

![A cabinet with an operator panel and an energy meter](docs/screenshot_1.png)
![Motors for 690 V with reducers](docs/screenshot_4.png)

## Needs

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.219 or newer |
| Create | 6.0.7 or newer (tested with 6.0.10) |
| Create: Electro Energetics | 1.1.5 |

For three phase motors to turn, set `microTicks` in the server config of Electro Energetics to 8 or more.

## Good to know

- Three phase motors in star, or with only three wires, burn above 420 V. The red 690 V motors are made for more.
- The goggles show a short text. Sneak to see all of it.

## Building

Needs a JDK for Java 21. `gradlew build` makes the jar in `build/libs`. The tests run with `gradlew runGameTestFirst runGameTestSecond runGameTestMicro`.

Licensed under the [MIT license](LICENSE). Not an official part of Create or of Electro Energetics.

---

# Türkçe

[Create: Electro Energetics](https://github.com/george8188625/Create-Electro-Energetics) için elektrik panosu, koruma, motor ve otomasyon eklentisi.

> **Bu mod alpha sürümündedir.** Birçok model ve texture placeholder'dır (geçici), ileride değişecek. Eklemeden önce dünyanı yedekle, bozulan bir şey görürsen bize yaz.

- **Pano:** kapaklı dikili pano, DIN rayı, fan, lamba, kilit ve etiket. Çok ısınan pano patlar.
- **Koruma:** otomatik sigorta, kompakt şalter, bıçaklı sigorta, kaçak akım ve termik röle, parafudr.
- **Kumanda:** kontaktör, yardımcı ve zaman rölesi, yıldız-üçgen, yumuşak yol verici, frekans konvertörü, transfer şalteri.
- **Motor:** 1,5-90 kW trifaze, monofaze, frenli, 690 V, servo ve oranı ayarlanan redüktör.
- **Otomasyon:** hazır programlı PLC, genişletme modülü, dokunmatik operatör paneli, eşya, metal, ışık, sıvı ve sıcaklık sensörleri.
- **Güç:** trafo, SMPS, UPS, kondansatör ve kompanzasyon.

Trifaze motorların dönmesi için Electro Energetics sunucu ayarında `microTicks` 8 veya üstü olmalı.