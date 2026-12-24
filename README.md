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
