# RecXMc Rituals – Console & Name Height Fix

## Console warning
The warning indicates a particle effect is being spawned with a particle type that requires extra data (`org.bukkit.Color`, commonly the DUST particle), while the code is using the no-data spawnParticle overload. The ritual particle code now checks the particle's required data type and falls back to END_ROD when extra data is required. It also catches unsupported particle arguments so they cannot flood the console.

Note: the exact prefix `[AltarPedestal]` may be emitted by a different plugin/build than this RecXMc source. If it continues after replacing this JAR, check the AltarPedestal plugin's own particle configuration or update that plugin too.

## Nameplate
Reduced the nameplate offset from 2.10 to 1.70 blocks above the display position (0.40 blocks lower than the previous build).

## Build
Use Java 21 and the included GitHub Actions workflow, or run `mvn clean package`.


## Update notes (1.0.4 source update)
- Ritual weapon visuals now use a stationary `ItemDisplay`; no bobbing, spinning, gravity, or pickup while the ritual is active.
- The weapon label anchor is positioned 0.25 blocks above the display entity.
- Per-weapon name colours and fallback GUI icon materials are configurable in `config.yml`.
- All configured weapons receive a visible fallback icon in the recipe GUIs before their original Altar item has been captured.
- The `/giveweapon` capture step now removes all inventory changes caused by the temporary grant. The real weapon is dropped as the reward only after the ritual completes.


## Ritual timing (1.0.5)

Ritual duration is now controlled separately from `config.yml` in
`plugins/RecXMcRituals/ritual-times.yml`. The plugin creates this file automatically
on first startup. All weapon rituals default to **30 minutes**. Edit the values
in minutes and restart the server to apply changes.

Example:
```yml
default-duration-minutes: 30
weapons:
  bloodlust: 30
  hyperion: 45
```

A weapon-specific value overrides the default. Any weapon not listed uses the
default duration. The old `ritual.duration-seconds` setting in `config.yml` is
no longer used.


## Version 1.0.6 updates
- Ritual BossBars are now global for all online players, including players in other worlds and dimensions.
- Ritual and bounty timers display as `MM:SS` rather than raw seconds.
- Ritual weapon display receives a slight pitch tilt and rotates during the ritual.
- Once the original Altar weapon is captured during a ritual, its full ItemStack is saved in `config.yml` and reused as the recipe GUI icon after restarts.
- The recipe book lists every weapon configured under `weapons` (the supplied config contains 13 weapon IDs).
- GitHub Actions retries Maven builds to help with temporary Maven Central HTTP 429 rate limits.


## Version 1.0.7 fixes
- `/recxmc rituals stop <weapon>` now stops every active ritual matching that weapon; `/recxmc rituals stop all` stops all active rituals.
- Ritual cleanup is idempotent and removes its BossBar, scheduled tasks, floating weapon, and floating name.
- Ritual and bounty BossBar titles include the actual world name and coordinates. BossBars remain global to online players across dimensions.


## 1.0.8 weapon display fixes
- All ritual weapon ItemDisplays use a compact 0.38 scale and a subtle 8-degree lean.
- Display yaw rotates smoothly while pitch stays level.
- Weapon and name displays are persistent and tagged so they reappear after chunk reloads.
- Ritual timers no longer force-load their chunks; particles only spawn while the ritual chunk is loaded.
- Cancelled ritual display entities are cleaned up when their chunks next load.


## Version 1.0.9 – Display cleanup
- Reduced all ritual weapon displays to 16% scale and kept them upright with only a subtle local tilt.
- Slowed the rotation to avoid a rapid/spinning-disc appearance.
- Enforces one weapon display and one name display per active ritual, removing duplicate tagged entities.
- Ritual stop removes every matching display entity in loaded chunks; entities left in unloaded chunks are removed by the chunk-load cleanup handler.


## 1.1.1 weapon display orientation fix

Ritual weapon ItemDisplays now use Bukkit/Paper `ItemDisplayTransform.GROUND`, matching Minecraft dropped-item rendering. The extra local Z tilt has been removed, a uniform 0.30 scale is applied to every weapon, and the existing slow yaw rotation remains for a gentle spin.


### 1.1.1 display-size adjustment
- Increased the ritual weapon ItemDisplay scale from 0.30 to 0.60 while keeping the GROUND item transform and vertical-axis rotation. This changes the size only; it does not reintroduce the FIXED/slanted pose.

## Version 1.1.2 display and reconnect updates
- Ritual weapon display scale increased from 0.60 to 0.90 (50% larger).
- Kept the GROUND item display transform and added a subtle 7-degree tilt.
- Added a gentle vertical floating animation and faster vertical-axis rotation.
- Weapon name follows the floating display.
- Active ritual BossBars are explicitly reattached to players on join; active bounty bars are also restored when their target is online.


## Version 1.1.3 display fixes
- Uses upright `NONE` item-display transform so swords stand vertically with the handle down and blade up.
- Keeps 0.90 scale, slight 4-degree tilt, floating animation and vertical-axis rotation.
- Removes orphaned displays from previous builds on chunk load and during active display refresh; keeps active ritual display tags.
- Recreates a missing display when its ritual chunk loads.
