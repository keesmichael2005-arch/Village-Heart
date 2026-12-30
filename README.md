# Village Heart

Village Heart is a Fabric mod for Minecraft. Craft a Village Heart, place it by a village bell, and that one village becomes yours. Hire villagers, mark their workplaces, share a stockpile, and grow a Hamlet into a Town. Think of a small settlement manager inside a vanilla village.

How to play is in the [player guide](docs/PLAYER_GUIDE.md): claiming, ranks, buildings, jobs, food and wages, tiers, the market, the builder, guards, gates, and lamps. Raids and sieges, wall damage and repair, the blacksmith and iron golems, and population growth are all in 1.0, as is the art pass. The village has three tiers: Hamlet, Village, and Town. What changed in each version is in [CHANGELOG.md](CHANGELOG.md).

## Requirements

To play:

- Minecraft **1.21.11**
- Fabric Loader **0.20.1** or newer
- Fabric API for 1.21.11 (this project is built against **0.141.6+1.21.11**)
- Java **21** or newer

## Install

1. Install Minecraft 1.21.11.
2. Install Fabric Loader for that version, and add Fabric API to your mods folder.
3. Download the jar from [Releases](https://github.com/keesmichael2005-arch/Village-Heart/releases): a `vX.Y.Z` release is stable, and a `-dev.N` pre-release is the newest playtest build. Put it in your mods folder (`.minecraft/mods`, or the mods folder of the instance). Use the jar whose name does not end in `-sources`.
4. Launch the game with the Fabric profile. The Village Heart recipe appears in the crafting book once you have the ingredients. From there, follow the [player guide](docs/PLAYER_GUIDE.md).

If you built the mod yourself, the jar is `build/libs/village-heart-<version>.jar` (the version comes from `gradle.properties`).

## Build from source

Gradle and Loom need **Java 25**. The mod still targets Java 21. `scripts/verify.sh` installs Mojang's Java 25 runtime to `~/.jdk25` if it is missing, then builds and runs the checks.

```bash
python3 scripts/install-java25.py
export JAVA_HOME=~/.jdk25
scripts/verify.sh
```

To compile and pack the jar without tests:

```bash
export JAVA_HOME=~/.jdk25
./gradlew --no-daemon build -x test
```

In cloud or CI sessions, keep `--no-daemon` on every Gradle call.

## Bugs and ideas

[File an issue](https://github.com/keesmichael2005-arch/Village-Heart/issues/new/choose) (Bug, Idea or Balance). How issues become fixes and releases: [docs/WORKFLOW.md](docs/WORKFLOW.md).

## Credits

- **[Fresh Animations](https://modrinth.com/resourcepack/fresh-animations)** by FreshLX: the resource pack that gives villagers a mouth and a brow to talk with. It is not part of this mod: the mod downloads it from its page on Modrinth on the first start.
- **[Entity Model Features](https://github.com/Traben-0/Entity_Model_Features)** and **[Entity Texture Features](https://github.com/Traben-0/Entity_Texture_Features)** by Traben, both under the [LGPL-3.0](https://www.gnu.org/licenses/lgpl-3.0.html) (source at those links), are inside our jar, unchanged, to play that pack's animations. To use another version, put it in your `mods` folder: Fabric loads the newest.

## License

[CC0 1.0](LICENSE).
