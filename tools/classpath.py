"""Compile-only class paths for the fields Fabric exposes at launch."""
import struct
import zipfile

GUI = "net/minecraft/client/gui/"
WIDGET = GUI + "components/AbstractWidget"
ENTRY = GUI + "components/AbstractSelectionList$Entry"
DRAW = GUI + "GuiGraphicsExtractor"
STACK = DRAW + "$ScissorStack"
CREATIVE = GUI + "screens/inventory/CreativeModeInventoryScreen"
EXTENSION = "net/fabricmc/fabric/api/client/creativetab/v1/FabricCreativeModeInventoryScreen"


def copy_access_view(client, output, extra, unified_gui=False, legacy=False, immediate=False, classic=False):
    """Expose only the declared Fabric access wideners to javac, outside the JAR."""
    draw = GUI + "GuiGraphics" if legacy else DRAW
    fields = {draw: {"guiRenderState", "scissorStack"}}
    if immediate:
        fields[draw].remove("guiRenderState")
    if extra:
        fields[WIDGET] = {"visible"}
    public = {ENTRY, draw + "$ScissorStack"}
    if unified_gui:
        public.update({GUI + "screens/advancements/AdvancementTabType", "net/minecraft/world/inventory/ArmorSlot"})
    if classic:
        public.discard("net/minecraft/world/inventory/ArmorSlot")
    owners = {name.split("$")[0] for name in public}
    with zipfile.ZipFile(client) as source:
        for name in sorted(public | owners | fields.keys() | (set() if classic else {CREATIVE})):
            path = name + ".class"
            original = bytearray(source.read(path))
            expose(original, name, public, fields.get(name, set()), legacy)
            target = output / path
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(original)


def expose(data, owner, public, fields, legacy):
    def u2(at):
        return struct.unpack_from(">H", data, at)[0]

    def u4(at):
        return struct.unpack_from(">I", data, at)[0]

    def visible(at):
        struct.pack_into(">H", data, at, (u2(at) & ~6) | 1)

    if u4(0) != 0xCAFEBABE:
        raise ValueError(owner)
    text, types = {}, {}
    signature = None
    pos, index = 10, 1
    while index < u2(8):
        tag = data[pos]
        pos += 1
        if tag == 1:
            size = u2(pos)
            text[index] = data[pos + 2:pos + size + 2].decode("utf8", "replace")
            if owner == CREATIVE and text[index].startswith("L" + GUI + "screens/inventory/AbstractContainerScreen<"):
                signature = (pos, size)
            pos += 2 + size
        elif tag in (5, 6):
            pos += 8
            index += 1
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (7, 8, 16, 19, 20):
            if tag == 7:
                types[index] = u2(pos)
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise ValueError("Unsupported class format")
        index += 1
    if text[types[u2(pos + 2)]] != owner:
        raise ValueError(owner)
    if owner == CREATIVE:
        # Fabric Creative Tab API's transitive-inject-interface declaration.
        # Only this compiler view has to model it. Fabric supplies it at runtime.
        extension = "net/fabricmc/fabric/api/client/itemgroup/v1/FabricCreativeInventoryScreen" if legacy else EXTENSION
        name = extension.encode("ascii")
        extra = struct.pack(">BH", 1, len(name)) + name + struct.pack(">BH", 7, index)
        count = u2(pos + 6)
        interface_end = pos + 8 + 2 * count
        data[interface_end:interface_end] = struct.pack(">H", index + 1)
        struct.pack_into(">H", data, pos + 6, count + 1)
        data[pos:pos] = extra
        struct.pack_into(">H", data, 8, index + 2)
        if signature:
            offset, size = signature
            suffix = b"L" + name + b";"
            end = offset + 2 + size
            data[end:end] = suffix
            struct.pack_into(">H", data, offset, size + len(suffix))
        return
    if owner in public:
        visible(pos)
    pos += 8 + 2 * u2(pos + 6)
    found = set()
    for kind in ("field", "method"):
        count = u2(pos)
        pos += 2
        for _ in range(count):
            field = text[u2(pos + 2)]
            if kind == "field" and field in fields:
                visible(pos)
                found.add(field)
            size = u2(pos + 6)
            pos += 8
            for _ in range(size):
                pos += 6 + u4(pos + 2)
    if found != fields:
        raise ValueError(f"{owner} missing {fields - found}")
    count = u2(pos)
    pos += 2
    for _ in range(count):
        if text[u2(pos)] == "InnerClasses":
            for row in range(pos + 8, pos + 8 + 8 * u2(pos + 6), 8):
                if text[types[u2(row)]] in public:
                    visible(row + 6)
        pos += 6 + u4(pos + 2)
    if pos != len(data):
        raise ValueError(owner)
