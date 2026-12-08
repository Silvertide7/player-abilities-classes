# Player Abilities: Classes

Class abilities for NeoForge 1.21.1, built on the [Player Abilities](https://www.curseforge.com/minecraft/mc-mods/player-abilities) framework.

## Development

```bash
./gradlew runClient
```

## Releasing

1. Bump `mod_version` in `gradle.properties` and add the notes to the top of `CHANGELOG.md`.
2. Publish a GitHub release. The `Publish` workflow uploads the jar to CurseForge and announces it on Discord.

Run the `Publish` workflow manually with `dry_run` checked to rehearse a release without uploading.

The workflow needs the `CF_TOKEN`, `DISCORD_WEBHOOK_URL` and `DISCORD_WEBHOOK_TEST_URL` repository secrets.
