1.0.0
---
- Initial release. Takes over the Rogue class abilities from Player Abilities: Reverie under new `pa_classes:*` ids: Stealth, Shadow Sight, Shadow Step, Smoke Bomb and Pickpocket, the "Class" category (`pa_classes:class`), the `pa_classes:stealth_backstab_damage` attribute and the `pa_classes:pickpocket_immune` / `pa_classes:smoke_bomb_immune` entity tags.
- Shadow Sight is now its own three-level Rogue class passive instead of part of Stealth. Stealth alone no longer grants it: packs must grant `pa_classes:shadow_sight` alongside Stealth (level 1 with Stealth 1, level 2 with Stealth 2) to keep the old behaviour.
  - Levels 1 and 2 work as before: while hidden in the dark (light 8 or lower) you get a night-vision glow with a blue fog at 24/18/12 blocks at light 6–8/3–5/0–2, doubled at level 2 and pulled back to twice those distances at a full concealment bar.
  - Level 3 is new: the glow has no fog or tint and works in the dark whether or not you are stealthed.
  - It is no longer a mob effect, so it has no icon in the effect list and cannot be removed by milk or effect-clearing commands. Like any passive it can be toggled off.
