"""API differences shared by the GLFW releases."""
import json


def adapt(java, resources):
    for path, source in java.items():
        source = source.replace(b"com.mojang.renderpearl.api.pipeline.", b"com.mojang.blaze3d.pipeline.")
        source = source.replace(b"com/mojang/renderpearl/api/pipeline/", b"com/mojang/blaze3d/pipeline/")
        source = source.replace(b"InputConstants.isKeyDown(",
                                b"InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow(),")
        java[path] = source
    mixins = json.loads(resources["hudinfo.mixins.json"])
    mixins["client"].extend(["AdvancementNodeAccess", "AdvancementProgressAccess", "PlayerDropMixin"])
    resources["hudinfo.mixins.json"] = (json.dumps(mixins, indent=2) + "\n").encode("utf8")
