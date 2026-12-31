# Changelog

## 0.31.1-alpha

Bug fix only. If you come from 0.30.3 or older, read the part about star and delta of the motors in 0.31.0 first.

### Fixed

- The voltage and the frequency that one reads at a terminal jumped around and were wrong for AC that is not 20 or 40 Hz, such as the 50 Hz of the creative three phase source. With `microTicks` at 1, the default of Electro Energetics, it showed about 5 Hz and any voltage. Now it shows a steady 230.9 V and 50 Hz.
- The same for the frequency meter of Electro Energetics.
- The source itself was right all the time: 400 V between two phases are 231 V between a phase and N, which is what one reads at a single terminal.
## 0.31.0-alpha

Lamps for houses, ladder diagrams for the PLC, tidy wires, motor cooling and a pendant control.

**Back up your world first, and check your motors with six wires,** see right below.

Works with Electro Energetics 1.1.5 and with its dev build 1.2.0-132. The same file fits both.

### Important: star and delta of the motors changed

Three phase motors with six wires are joined as on real motors now, and as their name plate says. **A motor that is still joined the old way burns or is weak.**

| Motor | Before | Now |
|---|---|---|
| up to 3 kW | delta at 400 V | **star at 400 V**, delta at 230 V |
| above 3 kW | delta at 400 V and at 690 V | **delta at 400 V, star at 690 V** |
| red, 690 V | star at 690 V, delta at 400 V | **delta at 690 V**, star only for the start |

- Small motors in delta at 400 V, and those above 3 kW in delta at 690 V, burn now. Change them to star.
- Red motors in star at 690 V, or in delta at 400 V, are weak. Give them delta at 690 V. They can start with star-delta now, with a third of the current.
- Star-delta starters for motors above 3 kW at 400 V stay as they are.
- Motors with only U, V and W wired stay as they are.
- Slip ring, synchronous, two speed and single phase motors stay as they are.
- Click the plate of a motor with an empty hand to see how to wire it. The goggles warn when the voltage does not fit.

### New: lamps and light switches
- Ceiling lamp (24 W), hanging lamp (15 W), wall lamp (10 W) and floor lamp (15 W) for 230 V, AC or DC. With less voltage they get darker, and they do not flicker with AC.
- The ceiling lamp also fits on walls and floors. The floor lamp is two blocks high, and takes the plug of the single phase socket.
- Light switch, 10 A. Two of them can switch the same lamp from two places.
- Double light switch, 10 A, with a key for each of two lamps.
- Dimmer, 2 A. A click switches it, hold right-click to set the brightness from 10 to 100 %. It needs N as well.
- Too much current for too long switches them off.
- Three looks: Modern, Brass and Wood. Hold Left Alt to choose, or right-click a lamp with another look to change it.

### New: ladder diagrams for the PLC
- A dark window to draw the program: normally open and closed contacts, edges, branches, coils, timers (TON, TOF, TP) and counters. Pick a part, then click on the rung. Drag over several contacts to go around all of them.
- It shows live what is on, how far timers and counters are, and whether the PLC has power.
- Names for addresses and titles for rungs. It warns when an output is in two rungs.
- Ctrl+Z takes back, and it asks before you leave without saving.
- Ladder and text are the same program, so old programs open as ladder diagrams. A line that has no ladder form stays as text. The ready-made programs are still there.

### New: tidy wires
- Slotted wire duct. It goes to the edge of a panel, between the devices, and takes no place from them. Wires near it go through it by themselves, also those that were there before. An empty hand opens the cover, sneaking opens all that are joined.
- White and yellow wire numbers. Both ends of a wire get the same number, and the next wire the next one. Letters such as L1 are possible, too.
- Cables with two cores (L, N), three cores (L, N, PE) and four cores (L1, L2, L3, PE), thinner than the one with five.
- Slim terminal block, slim busbar (N or PE) and slim cable entry. They are half as high, so two rows fit into one panel.

### New: motors
- Cooling fan. Right-click a motor to put it on. It takes the look of its motor, needs 230 V, and lets the motor stand more load and cool down sooner.
- Temperature sensor (PTC) for the winding, and a thermistor relay for 24 V. It opens before the winding burns, at 60 to 95 % as you choose, and also when a wire to the sensor breaks or touches the other one.
- Name plates that can be read. Click one with an empty hand to see power, voltage, current and speed, and a picture of how to wire the motor for each voltage.

### New: pendant control
- It hangs below a ceiling, up to 16 blocks down, with four buttons and an emergency stop. Take it into the hand and use the arrow keys, with Backspace for the emergency stop, or enlarge it and use the mouse. The keys can be changed in the controls.
- A 24 V card for the panel with a relay for each button. Click the card with a pendant to link them.

### New: ponder
- Scenes for everything above, and new ones for the wiring duct and for the name plates.

### Changed
- Star and delta of the motors, see the top.
- The goggles and tooltips of motors tell which voltage is right for the way they are joined.
- The 230/24 V transformer can be crafted again.
- The Wiring Guide knows the slim terminal block and the slim busbar.

### Fixed
- Schematics lost the buttons, switches, LEDs, fans and meters of panel doors, the settings of sensors, and the direction of motors and of the creative three phase source. The schematicannon asks for the parts of the doors now.
- Schematics lost the devices in the consumer unit, the apartment panel and the load center.
- The controller of a copied elevator still belonged to the original one. Now it finds the shaft next to it, and never one that another controller runs.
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
