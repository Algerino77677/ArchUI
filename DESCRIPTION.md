Client-side mod — no server-side installation required.

Features that rely on server data may be limited.

# ArchUI 0.1.0-alpha.3

**Alpha notice** — Expect rough edges. Back up your settings and worlds before testing. Compatibility checks cover selected workflows.

## Set up your screen

Open Studio with **F7** by default. The shortcut is rebindable in Options → Controls → Key Binds. If it does not open, look for ArchUI and check for a conflict or an unbound entry. **F8** returns from a Try preview by default.

Choose a widget profile, move a panel, change its scale, or adjust its colors. Preview the result before saving. Demo shows sample information in the editor. Actual uses the information available to your client. Cancel discards the draft.

With the inventory module and container previews enabled, hover over a shulker box to see its 27 slots. The grid uses the contents your client receives. Native tooltips and other tooltip providers may keep the text view.

## What you can customize

- Arrange health, armor, hunger, equipment durability, effects, the crosshair and other HUD elements.
- Inspect blocks, tools, crops and entities. The information shown depends on the target and what the game makes available.
- Enable the inventory module to search items, browse categories, see counts, protect slots and adjust layouts. Container previews depend on the item data sent to your client.
- Choose themes, switch widget profiles and adjust how tooltips, chat, menus and advancements look.

Install one matching Fabric build and the corresponding Fabric API. Keep the internal mod ID `hudinfo` in mind when looking for the configuration file.

## Compatibility

Optional integrations include JEI, Jade, WTHIT and AppleSkin. Coverage varies by version. Testing has been partial. Check settings when you combine mods that display the same information.

Inventory HUD+ can overlap equipment and inventory panels. AppleSkin can overlap food information. Jade and WTHIT can duplicate target details. Shulker Box Tooltip, Better Advancements and Dynamic Crosshair share parts of the preview, advancement and crosshair interfaces. ArchUI does not replace every feature of these mods or guarantee conflict-free combinations.

**Inventory Essentials, Inventory Sorting and Inventory Profiles Next (IPN)** may move items through separate shortcuts or commands. Those actions can bypass client-side slot protection. Test with spare items before relying on locks.

Older versions have fewer native display options. Compact previews can clip some cards. The full range of inventory gestures, mod combinations and multiplayer sessions remains unverified.

ArchUI is an unofficial Minecraft mod and is not affiliated with or endorsed by Mojang or Microsoft.

Generative AI was used during development.
