## Snows Ancient Finder 1.4.4

- Miner detects ghost blocks (block that cannot be broken within ~5 s): marks them bad, routes around them or skips the ore

## Snows Ancient Finder 1.4.3

- Miner accounts for the 3x3 drill: avoids lava within 2 blocks of anything it breaks, skips ores with lava next to them

## Snows Ancient Finder 1.4.2

- Miner now always uses the item you hold when starting it (your drill), never switches tools

## Snows Ancient Finder 1.4.1

- Miner prefers an item named "Drill"/"Bohrer" in the hotbar (falls back to best pickaxe)
- Human-like aiming (smooth head turns, waits until aimed), short random pauses between blocks, no extra swings

## Snows Ancient Finder 1.4.0

- NEW: **Ancient Miner** (key N, `/ancient miner [on|off]`, menu toggle): walks/digs to the nearest seed-computed ancient debris, avoids lava, eats a golden apple on lava damage, then moves on. Needs a pickaxe and golden apples in the hotbar/inventory. Experimental.

## Snows Ancient Finder 1.3.2

- Menu rebuilt in the Snow Crystal style: two columns, round switches, thin sliders, colour dots, hotkey rebinding
- Menu keys are now **,** and **;** (rebindable in the menu)

## Snows Ancient Finder 1.3.1

- Menu rebuilt: simpler single page, fixed layout, plain GUI-pixel rendering (no pixel-matrix tricks), fewer elements

## Snows Ancient Finder 1.3.0

- Renamed to **Snows Ancient Finder**, now ancient debris only (diamonds removed)
- New liquid-glass menu: smooth rounded corners at every GUI scale, single clean page, drag sliders, colour dots + hex
- Command is now `/ancient` (`/oresim` still works)

## Santa OreSim 1.2.1

- Boxes now disappear when you mine the block inside them (a block that was solid and turns into air is hidden)
- Still purely seed-based otherwise: nothing is hidden just because the server shows a different block (anti-xray / wrong seed)

## Santa OreSim 1.2.0

- Menu now has two tabs: **General** and **Colors**
- Pick your own colour for diamonds and ancient debris (colour picker, 12 presets, hex input)
- Fill opacity (0–100 %) and line width (1–6 px) sliders
- Toggles for fill, see-through-walls and an animated rainbow mode
- Live 3D box preview; the menu accent colour follows your diamond colour

## Santa OreSim 1.1.0

- New settings menu (glass style) – open it with **O**, `/oresim menu` or the gear button in **Mod Menu**
- Toggles for ESP, diamonds and ancient debris, seed input (numbers or text seeds), radius 16–256 blocks
- Live status (number of boxes), "Recalculate" button
- German and English translations
