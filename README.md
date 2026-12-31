# ArchUI 0.1.0-alpha.3

Client-side mod — no server-side installation required. Features that rely on server data may be limited.

Enable the inventory module and container previews to use the 9×3 shulker grid. Keep native item tooltips off for this feature.

[Українською](README.uk.md)

ArchUI is a client-side Fabric mod. Use Studio to arrange the HUD, choose widgets, switch profiles and edit how inventories and containers look. Item movement still uses Minecraft’s own menus and server rules.

**Alpha notice** · This is an early build. Back up your settings and worlds.

ArchUI is an unofficial Minecraft mod and is not affiliated with or endorsed by Mojang or Microsoft.

[Quick start](GUIDE.md) · [Compatibility](DESCRIPTION.md#compatibility)

## Choose a build

Use Fabric Loader 0.20.1, the Java runtime and Fabric API shown below, and **one** ArchUI binary for your game. The matching `-sources.jar` is a source archive. ArchUI retains the mod ID `hudinfo`.

| Minecraft Java Edition | Java | Fabric API at runtime | Binary |
| --- | --- | --- | --- |
| 26.1 | 25 | 0.145.1+26.1 | `ArchUI-0.1.0-alpha.3+mc26.1.jar` |
| 26.1.1 | 25 | 0.145.4+26.1.1 | `ArchUI-0.1.0-alpha.3+mc26.1.jar` |
| 26.1.2 | 25 | 0.155.5+26.1.2 | `ArchUI-0.1.0-alpha.3+mc26.1.jar` |
| 26.2 | 25 | 0.161.2+26.2 | `ArchUI-0.1.0-alpha.3+mc26.2.jar` |
| 26.3 | 25 | 0.165.2+26.3 | `ArchUI-0.1.0-alpha.3+mc26.3.jar` |
| 26.4 | 25 | 0.169.4+26.4 | `ArchUI-0.1.0-alpha.3+mc26.4.jar` |
| 26.4.1 | 25 | 0.170.1+26.4.1 | `ArchUI-0.1.0-alpha.3+mc26.4.1.jar` |
| 1.21.11 | 21 | 0.141.7+1.21.11 | `ArchUI-0.1.0-alpha.3+mc1.21.11.jar` |
| 1.21.1 | 21 | 0.116.19+1.21.1 | `ArchUI-0.1.0-alpha.3+mc1.21.1.jar` |
| 1.20.1 | 17 | 0.92.13+1.20.1 | `ArchUI-0.1.0-alpha.3+mc1.20.1.jar` |

The three 26.1 releases share the `+mc26.1.jar` binary. Match Fabric API to your actual game version. Each other game version in the table has its own binary.

## First steps

1. Press **F7** in a world to open Studio. This default shortcut is rebindable under Controls. Check for a conflict or an unbound key if it does not open. **F8** returns from Try preview by default.
2. Open **Widget profiles**, select a profile and preview it. Choose **Apply widget profile** and confirm with **Apply** to update the draft. **Save** writes it to disk. **Cancel** discards the draft.
3. Press **E** for your inventory. The enhanced inventory is off by default. To try it, find the inventory module in Studio, enable it and save. Open the inventory again to switch layouts.

Custom is a widget profile. Demo data is only for preview. During play, widgets use the data the client receives. Some target values may be unavailable. Your settings live in `config/hudinfo.json` in the game directory. Back up that file before switching builds.

The interface includes English, Ukrainian, German, French, Spanish, Brazilian Portuguese, Polish, Russian, Simplified Chinese and Japanese.

## Build from source

Use Python 3.11 or later and JDK 25 with `java` and `javac` on your PATH. From the repository root, choose the command for your version.

```sh
python build.py 1.21.11
python build.py 1.21.1
python build.py 1.20.1
python build.py 26.1
python build.py 26.2
python build.py 26.3
python build.py 26.4
python build.py 26.4.1
```

Both `python build.py 26.1.1` and `python build.py 26.1.2` also build the shared binary against the 26.1 dependencies and write it to `build/26.1/`.

The first build downloads the chosen version’s dependencies over HTTPS and checks the SHA-256 values in `versions/<version>/dependencies.lock`. Use a licensed copy of Minecraft and follow its [EULA](https://www.minecraft.net/en-us/eula). Neither the game nor third-party mod binaries are part of this repository. JEI, Jade and WTHIT are optional integrations. The compiler resolves their APIs even if you do not use them in game.

The binary and matching source archive go to a **new** `build/<version>/` directory. Use `--out build/another` for a later build. Pass `--jdk` with a JDK home if needed. After the first build, `--offline` uses the local cache. For example, `python build.py 26.3 --offline --out build/rebuilt`. The same JDK, Python and zlib versions give the most reproducible results.

Common code and resources live in `src/main`. The builder applies adapters in memory and writes changed sources to a temporary directory. Versions 26.1 and 26.2 share keyboard, cursor and HUD support under `versions/glfw`. The `versions/26.1` layer handles text input, screen rendering and menus specific to that branch. Version 26.3 uses the base implementation. Versions 26.4 and 26.4.1 share the adapter in `versions/26.4.1` and have separate dependency locks. Fabric’s access changes are mirrored only on the compiler classpath. The archives exclude game classes. The source JAR contains adapted code and resources. The full repository also includes the builder and font download specification.

For the 1.x builds use **JDK 25** for the tools. The compiler targets Java 21 or Java 17 according to the table. The standalone builder joins Mojang names with Fabric Intermediary using Mapping IO 0.8.0 and Tiny Remapper 0.14.0, then remaps the finished mod and its mixins. The game and mappings stay outside the archives. Do not distribute local build caches. Older versions share the `versions/legacy` adapters. The immediate drawing and input adapters live in `versions/1.21.1`. The 1.20.1 build adds `versions/1.20.1` for NBT item data, texture coordinates and older game methods.

## Alpha limitations

- The checked workflow covers the HUD, Survival inventory, opening Studio and saving a widget profile. The 26.3 build relies on earlier checks of this workflow. Reloading a saved profile after restarting the other versions is unverified.
- Older builds were checked in a local world with the inventory module enabled. The Studio search field accepted Latin and Ukrainian characters. Other scripts, keyboard layouts and input methods remain unverified.
- On 1.x, chat filters keep messages visible if sender information is ambiguous. Third-party recipe and target integrations were compiled against their APIs. These integrations still need testing with the corresponding mods installed.
- On 1.21.1 and 1.20.1, vanilla lists use a uniform row height. Studio cannot replay every native HUD layer. A compact preview of the Custom profile can clip the left edge of cards. Bundle actions use the native menu.
- In 1.20.1, titles and action-bar text keep the native rendering path. The experience bar and level move together. The game does not provide the newer component-based tooltip flags. Older item previews use the available NBT fields.
- On 26.1 and 26.2, older JEI APIs expose the ingredient under the pointer. Missing button bounds can cause overlapping controls.
- On very small screens a mode tooltip may overlap the title. Some inventory history controls can be hard to reach by keyboard.
- Other inventory mods can reserve controls or move items through their own commands. Slot locks cannot guarantee protection from those commands. Back up valuable worlds before testing a new mod combination.
- External target displays may disagree. This release does not certify every mod combination or long multiplayer sessions.

## License

Copyright © 2026 Algerino. Original ArchUI work is licensed under [Apache-2.0](LICENSE). See [NOTICE](NOTICE) for attribution. The unmodified Noto Sans font in the binary uses the [SIL Open Font License 1.1](src/main/resources/licenses/NotoSans-OFL.txt).

Generative AI was used during development.

## Screenshots

[View original in-game screenshots](screenshots/README.md).

