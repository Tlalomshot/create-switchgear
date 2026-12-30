# Changelog

## 0.31.0-alpha

Lamps for houses, ladder diagrams for the PLC, tidy wires and motor cooling.

**Back up your world first, and check your motors with six wires.** Star and delta now work as on real motors, see "Changed". A motor that is joined the old way burns or is weak.

Works with Electro Energetics 1.1.5 and with its dev build 1.2.0-132.

### New: lamps and light switches
- Ceiling lamp, hanging lamp, wall lamp and floor lamp for 230 V. With less voltage they get darker. The floor lamp also takes the plug of the single phase socket.
- Light switch, double light switch and a dimmer. Two light switches can switch the same lamp from two places.
- All of them come in three looks: Modern, Brass and Wood. Hold Left Alt to choose.

### New: ladder diagrams
- The PLC can be programmed with a ladder diagram: place contacts, branches, coils, timers and counters with clicks. It shows live what is on, has undo, and works on the same program as the text.

### New: tidy wires
- Slotted wire duct. It lies between the devices and takes no place from them, and wires go through it by themselves.
- White and yellow wire numbers.
- Cables with two, three and four cores.
- Slim terminal block, busbar and cable entry, half as high as the others.

### New: motors
- Cooling fan for motors. With it, a motor stands more load and cools down sooner.
- Temperature sensor (PTC) for the winding, and a thermistor relay that stops the motor before it burns.
- Name plates that can be read. Click one with an empty hand to see its values and how to wire it.

### New: pendant control
- A control that hangs from the ceiling on its cable, and a 24 V card for the panel with a relay for each button. Take it into the hand and use the arrow keys.

### Changed
- Star and delta depend on the motor, as on its name plate:
  - up to 3 kW: star at 400 V, delta at 230 V
  - above 3 kW: delta at 400 V, star at 690 V
  - the red 690 V motors: delta at 690 V, and star only for the start
  - motors with only three wires are as before
- The 230/24 V transformer can be crafted again.

### Fixed
- Schematics keep the buttons, switches, LEDs and settings of panel doors, and the settings of other devices.
- The controller of a copied elevator finds the shaft next to it.
- The glass of a glass door stood away from its frame.
- With some renderers, thin parts of many models flickered in the color of the pixel next to them.
## 0.30.3-alpha

Bug fix only.

### Fixed

- The terminals of cable trays on floors and ceilings were in the air, away from the tray. Now they are at the cable, as they were on walls.
## 0.30.2-alpha

Bug fixes only.

### Fixed

- The car of the electric elevator pulley sometimes jumped a quarter of its way at once when it was called, flew past the pulley in tall shafts and snapped back at the floor. Only the picture was wrong, the car itself was where it should be.
- With three phases, the frequency converters showed the voltage of their DC link as the input, about 550 V at 400 V. Now they show the voltage between two phases.
## 0.30.1-alpha

Bug fixes only.

### Fixed

- Cable trays could only be clicked in the middle. Now the parts that reach the next tray and the cable that leaves the wall can be clicked, too.
- A click on the end of a cable tray makes it longer in the same direction, instead of putting the new piece on its side. Sneak to place it as before.
## 0.30.0-alpha

Elevators, special motors, panels for homes, new looks and easier wiring.

**Back up your world first**, and check your control circuits: relays, controllers, PLCs, clutches and valves that ran on 12 V, or on more than 36 V, need 24 V now.

### New: elevators
- Electric Elevator Pulley. Every block of the car takes 12 SU per RPM, so a bigger car needs a stronger motor. It only moves while an elevator controller drives it, stops gently when the controller loses its power, is up to 1.5 times as fast as the pulley of Create, and starts and stops more smoothly.

### New: motors
- Slip ring motors (20, 50 and 110 kW) and a rotor resistor bank to start them with.
- Synchronous motors (20, 50 and 110 kW) with a 24 V DC excitation.
- Motor encoder and speed relay, which switches when a motor is fast enough.
- Four more looks for motors: Cast, Windings, Classic and Heavy.
- Motors have sounds that follow their speed and load, and shake while they strain.

### New: panels for homes
- Consumer Unit, Apartment Panel and American Load Center, with a built-in rail and a door. Panels next to each other become one case.
- GFCI outlet, 20 A.

### New: cabinets
- Seven more looks for panel doors: Glass, Stainless, Louvred, Hazard, Rusty, Black and Blue. Right-click a closed door with another one to change the whole cabinet.
- Strong panel fans for 24 V DC, 120 V, 230 V and 400 V AC.
- Bridge rectifier, 25 A.

### New: cables and plugs
- The five core cable can be connected to any terminals: click on L1, L2, L3, N and PE at one end, then in the same order at the other. The colored cores can be seen at both ends.
- A second look for sockets and plugs.

### New: power quality
- Frequency converters, soft starters and power supplies distort the voltage of their line. This can burst plain capacitors and heats transformers. It can be turned off in the config.
- Line reactors, an active harmonic filter and detuned capacitor banks against it.
- Shunt reactors for lines with too many capacitors.

### New: other
- Wiring Guide: choose a circuit, click on your devices, and it shows every wire and marks wrong ones.
- Induction heaters (3 and 12 kW) that heat basins and boilers instead of a blaze burner.
- Bag of Ground, for when there is no soil near the panel. Technically grounded.

### Changed
- Relays, controllers, PLCs, clutches and valves now work with 24 V only, AC or DC. Anything from 18 to 36 V is fine, more keeps them off but does not break them.
- Panel transformers, power supplies and fans for 12, 36 and 48 V are marked as old, and so are the 230/24 V and 400/120 V transformers and the 230 V auxiliary relay. They stay in your world and keep working, but can no longer be crafted.
- Plugs are connected to the terminals of a machine one by one, L1, L2 and L3 or L and N, and then to the socket. Swap two phases and the motor turns the other way.
- New models for sockets and plugs that match Electro Energetics.

### Fixed
- The frame of a panel door could not be clicked from the sides.

## 0.29.1-alpha

Bug fixes only.

### Fixed

- Devices in panels that do not face north ignored clicks after the world was loaded again, and residual current devices tripped by themselves. Old panels repair themselves.
- The names of the terminals in a panel did not show until the first wire was connected to it.
- Terminals of the big contactors, the big thermal relay, the big soft starter, the big frequency converter and the main breakers were not where the model shows them.
- Terminals of motors, servos and valves were in the wrong place on floors, ceilings and walls.

## 0.29.0-alpha

Everything for big motors, a screen to choose variants, and sliders for all settings.

**Back up your world first.** Many recipes changed, see below. Items and blocks that you already have stay as they are.

### New: choosing and setting

- **Variant screen:** hold Left Alt with a motor, contactor, breaker, transformer, power supply, fan or fuse in your hand to see all of its sizes. Move the mouse and let go to choose. The key can be changed in the controls.
- **Sliders:** hold right-click on a button of a device to open a slider, like in Create. A short click no longer changes a value by accident.
- Motors are sorted by their color: gray, blue, green, red for 690 V, orange for single phase.

### New: high currents

- **Main breaker with a spring**, 200 to 1600 A, charged by hand or by a 24 V motor. Its current, short circuit release and delay can be set, so that the small breaker at the fault trips first.
- **Thick copper bus** for 1600 A, up to 16 blocks long.
- **Contactors** for 185, 300 and 500 A.
- **Big thermal relay**, 80 to 500 A.
- **Big soft starter** and **big frequency converter** for 500 A, with 400 or 690 V.

### New: motors

- Three phase motors with 75, 110 and 160 kW.
- Motors for 690 V with 132, 200 and 315 kW. They are three blocks long.
- **Two-speed motors (Dahlander)** with 5, 10 and 20 kW. Three contactors choose between 128 and 256 RPM, and a wrong one is a real short circuit.

### New: elevator

- **Elevator controller** and **call stations** for the elevator of Create. The pulley, the car and the floor contacts stay as they are.

### Changed

- There is only one UPS now. Its output is chosen on the front: 12 to 48 V DC, 120 or 230 V AC, or three phases with 400 V.
- Panels next to each other look like one cabinet when both have a DIN rail: the wall between them is gone, and the rail goes through.
- The phase relay can be set to 400 or 690 V.
- Too much voltage burns motors: above 420 V in star, 745 V in delta and 300 V for single phase. In a cabinet, more than 745 V arcs over between the terminals.
- The small soft starter is made for 100 A and trips when it is overloaded. It had no limit before.
- The siren has a new sound that rises and falls, and no longer glows.
- The countdown before a hot cabinet explodes is gone. Watch out for smoke and flames.

### Fixed

- Power supplies and frequency converters kept running after their input was cut.
- The surge arrester did not work.
- Terminals of sirens, sensors and signal towers were in the wrong place on floors and ceilings.

### Recipes

- Every family of variants has one recipe now. Craft one of them, then choose the size with the variant screen.
- Green motors are made from blue ones, and red motors from green ones.

## 0.28.1-alpha

First public test version.
