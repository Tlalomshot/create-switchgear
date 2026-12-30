<img src="docs/icon.png" width="160" align="right" alt="Logo">

# Create: Switchgear

Control cabinets, protection, motors and automation for [Create: Electro Energetics](https://github.com/george8188625/Create-Electro-Energetics).

> **This mod is in alpha.** Many models and textures are placeholders and will change. Make a backup of your world before you add it, and tell us what breaks.

## What is in it

- **Cabinets:** standing cabinets with doors in eight looks, DIN rails, fans, lamps, locks and labels. A cabinet that gets too hot explodes.
- **Homes:** lamps, light switches and a dimmer in three looks, a consumer unit, an apartment panel, an American load center, sockets with plugs, and a GFCI outlet.
- **Protection:** circuit breakers, moulded case breakers, a main breaker for 1600 A, fuses, residual current devices, thermal relays up to 500 A, surge arresters.
- **Switching:** contactors up to 500 A, auxiliary and time relays, star-delta, soft starters, frequency converters, a transfer switch.
- **Wiring:** cables with two to five cores, wire ducts, cable trays, and numbers for wires.
- **Motors:** three phase from 1.5 to 160 kW, for 690 V up to 315 kW, single phase, with brakes, with two speeds, slip ring and synchronous motors, servos, a cooling fan, a temperature sensor, an encoder with a speed relay, and a reducer with an adjustable ratio.
- **Automation:** a PLC with ladder diagrams and ready-made programs, expansion modules, a touch panel, a pendant control, sensors for items, metal, light, liquid and heat, a controller for the elevator of Create, and a pulley that feels the weight of the car.
- **Power:** transformers, power supplies, a bridge rectifier, UPS, capacitors, power factor correction, and filters against harmonics.
- **Wiring Guide:** choose a circuit, and it shows every wire.
- Every item has a ponder scene. English and Turkish.

![A cabinet with an operator panel and an energy meter](docs/screenshot_1.png)
![Motors for 690 V with reducers](docs/screenshot_4.png)

## Needs

| | Version |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.219 or newer |
| Create | 6.0.7 or newer (tested with 6.0.10) |
| Create: Electro Energetics | 1.1.5, or the dev build 1.2.0-132 |

For three phase motors to turn, set `microTicks` in the server config of Electro Energetics to 8 or more.

## Good to know

- Click the plate of a motor to see how to wire it. Up to 3 kW it is star at 400 V, above that delta at 400 V and star at 690 V. The red motors are for delta at 690 V. With only three wires, a motor takes 400 V.
- The goggles show a short text. Sneak to see all of it.
- Hold Left Alt with a motor, contactor, breaker, lamp or another part in your hand to choose its size or look.
- Hold right-click on a button of a device to change its value with a slider.
- Relays, controllers and PLCs work with 24 V, AC or DC.
- The five core cable and plugs are connected terminal by terminal: L1, L2, L3, N and PE, and then in the same order at the other end.
- Copper wires melt at 170 A. Big motors need the thick copper bus.

What is new is in the [changelog](CHANGELOG.md).

## Building

Needs a JDK for Java 21. `gradlew build` makes the jar in `build/libs`. The tests run with `gradlew runGameTestFirst runGameTestSecond runGameTestMicro`.

Licensed under the [MIT license](LICENSE). Not an official part of Create or of Electro Energetics.

---

# Türkçe

[Create: Electro Energetics](https://github.com/george8188625/Create-Electro-Energetics) için elektrik panosu, koruma, motor ve otomasyon eklentisi.

> **Bu mod alpha sürümündedir.** Birçok model ve texture placeholder'dır (geçici), ileride değişecek. Eklemeden önce dünyanı yedekle, bozulan bir şey görürsen bize yaz.

- **Ev:** üç görünüşlü lambalar, ışık anahtarları ve dimmer, daire ve apartman panosu, Amerikan tipi pano, fişli prizler ve GFCI priz.
- **Pano:** sekiz görünüşlü kapaklı dikili pano, DIN rayı, fan, lamba, kilit ve etiket. Çok ısınan pano patlar.
- **Koruma:** otomatik sigorta, kompakt şalter, 1600 A yaylı ana şalter, bıçaklı sigorta, kaçak akım ve 500 A'ya kadar termik röle, parafudr.
- **Kumanda:** 500 A'ya kadar kontaktör, yardımcı ve zaman rölesi, yıldız-üçgen, yumuşak yol verici, frekans konvertörü, transfer şalteri.
- **Kablo:** 2-5 damarlı kablolar, kablo kanalı, kablo tavası ve kablo numaraları.
- **Motor:** 1,5-160 kW trifaze, 315 kW'a kadar 690 V, monofaze, frenli, çift devirli, bilezikli, senkron, servo, soğutma fanı, sıcaklık sensörü, enkoder ve devir rölesi ve oranı ayarlanan redüktör.
- **Otomasyon:** ladder ile de yazılan hazır programlı PLC, genişletme modülü, dokunmatik operatör paneli, asılı kumanda, eşya, metal, ışık, sıvı ve sıcaklık sensörleri, Create asansörü için kumanda kartı ve kabinin ağırlığına göre güç isteyen makara.
- **Güç:** trafo, SMPS, köprü diyot, UPS, kondansatör, kompanzasyon ve harmonik filtreleri.
- **Bağlantı Rehberi:** devreyi seçersin, her kabloyu tek tek gösterir.

Elindeki parçanın boyunu ya da görünüşünü Sol Alt'ı basılı tutarak, takılı cihazın ayarını düğmesine sağ tıkı basılı tutarak değiştirirsin.

Trifaze motorların dönmesi için Electro Energetics sunucu ayarında `microTicks` 8 veya üstü olmalı.