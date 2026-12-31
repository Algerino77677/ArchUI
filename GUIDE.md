# ArchUI · Alpha quick start

Client-side mod — no server-side installation required. Features that rely on server data may be limited.

Enable the inventory module and container previews to use the 9×3 shulker grid. Keep native item tooltips off for this feature.

In Survival, switch from Extended to Custom with the inventory mode button when the screen has room and no active effect panels. The extra grid alone keeps the original inventory. Use Container contents to include or exclude carried supplies. Hover over a result for exact sources. Counts are read-only and use the contents sent to the client.

1. Match your Minecraft version to the [build table](README.md#choose-a-build). Use Fabric Loader and Fabric API. Choose the regular mod file. The file ending in `-sources.jar` is for reading the code.
2. Join a world. **F7** is the default, rebindable shortcut for Studio. Check Options → Controls → Key Binds for an unbound key or a conflict if it does not open. **F8** is the default return key during a Try preview.
3. In Widget profiles, select a profile, choose Apply widget profile and confirm Apply. You can start with a preset and adjust individual widgets.
4. Use Actual to inspect available information. Use Demo for sample values. Save commits changes. Cancel discards the draft.
5. To use inventory tools, enable the inventory module in Studio, save and press E. Inventory actions still follow the game and server rules.
6. Back up `config/hudinfo.json` before changing builds. Slot locks cannot cover every third-party shortcut. See [compatibility notes](DESCRIPTION.md#compatibility).

ArchUI is an unofficial Minecraft mod and is not affiliated with or endorsed by Mojang or Microsoft.

Generative AI was used during development.
