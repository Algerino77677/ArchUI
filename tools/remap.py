"""Prepare Mojang-named compilation views and Fabric Intermediary output for obfuscated releases."""
from pathlib import Path
import os
import re
import subprocess
import zipfile


def tool(jdk, name):
    return str(jdk / "bin" / name) if jdk else name


def run(jdk, paths, args):
    subprocess.run([tool(jdk, "java"), "-Xmx1350M", "-XX:ActiveProcessorCount=2", "-Dfile.encoding=UTF-8",
                    "-cp", os.pathsep.join(map(str, paths)), *map(str, args)], check=True)


def remap(jdk, classpath, source, target, table, start, end, libraries=(), mixin=False):
    args = ["net.fabricmc.tinyremapper.Main", source, target, table, start, end, *libraries, "--threads=2"]
    if mixin:
        args.append("--mixin")
    run(jdk, classpath, args)
    with zipfile.ZipFile(target) as jar:
        if not any(n.endswith(".class") for n in jar.namelist()):
            raise ValueError("No classes in remapped output")


def paths(cp):
    tools, libs, mods = [], [], []
    table = official = None
    for p in cp[1:]:
        n = p.name.lower()
        if n.startswith(("mapping-io-", "tiny-remapper-", "asm-")):
            tools.append(p)
        if n.startswith("intermediary-"):
            table = p
        elif n.endswith(".txt"):
            official = p
        elif n.startswith(("jade-", "wthit-", "jei-")) and "-common-api-" not in n:
            mods.append(p)
        elif n.startswith("fabric-") and not n.startswith("fabric-loader-"):
            mods.append(p)
        else:
            libs.append(p)
    if table is None or official is None or not tools or not mods:
        raise ValueError("Missing runtime mappings or Fabric modules")
    return tools, libs, mods, table, official


def prepare(jdk, cp, workspace):
    tools, libs, mods, inter, official = paths(cp)
    table = workspace / "mapping.tiny"
    client = workspace / "game.jar"
    api = workspace / "api.jar"
    run(jdk, tools, [Path(__file__).with_name("JoinMappings.java"), inter, official, table])
    remap(jdk, tools, cp[0], client, table, "official", "named", libs)
    combined = workspace / "interfaces.jar"
    with zipfile.ZipFile(combined, "x", compression=zipfile.ZIP_DEFLATED) as dest:
        for p in mods:
            with zipfile.ZipFile(p) as mod:
                for entry in mod.namelist():
                    if (entry.endswith(".class") and not entry.startswith("META-INF/")
                            and entry not in dest.NameToInfo and not entry.endswith("module-info.class")):
                        dest.writestr(entry, mod.read(entry))
    remap(jdk, tools, combined, api, table, "intermediary", "named", libs)
    return client, api, table


def mapped_output(jdk, cp, view, compiled, work, archive):
    client, api, table = view
    tools, libs, *_ = paths(cp)
    source, target = work / "input.jar", work / "output.jar"
    archive(source, compiled)
    remap(jdk, tools, source, target, table, "named", "intermediary", [client, api, *libs], mixin=True)
    with zipfile.ZipFile(target) as z:
        result = {n: z.read(n) for n in z.namelist() if n.endswith(".class")}
    if set(result) != set(compiled):
        raise ValueError("Unexpected class set after remapping")
    return result


def mapping(table):
    classes, fields = {}, {}
    with table.open(encoding="utf8") as f:
        for line in f:
            row = line.rstrip("\n").split("\t")
            if row[0] == "c":
                owner = row[3] or row[1]
                classes[owner] = row[2] or row[1]
            elif row[0:2] == ["", "f"]:
                fields[owner, row[5] or row[3]] = row[4] or row[3]
    return classes, fields


def runtime_names(java, table):
    """Match the same native-only adapters in the production Intermediary namespace."""
    classes, _ = mapping(table)
    names = {a.replace("/", "."): b.replace("/", ".") for a, b in classes.items()}

    def replace(match):
        original = match[1]
        if original.endswith("$"):
            return '"' + names[original[:-1]] + '$"'
        return '"' + names[original] + '"'

    for name, data in java.items():
        if b'"net.minecraft.' not in data or "/mixin/" in name:
            continue
        text = data.decode("utf8")
        text = text.replace('"net.minecraft.client.renderer.entity."', '"net.minecraft."')
        text = re.sub(r'"(net\.minecraft\.[\w.$]+)"', replace, text)
        java[name] = text.encode("utf8")


def widen(data, table):
    classes, fields = mapping(table)
    out = ["accessWidener v2 intermediary"]
    for line in data.decode("utf8").splitlines()[1:]:
        if not line.strip():
            continue
        access, kind, name, *rest = line.split()
        member = [access, kind, classes[name]]
        if kind == "field":
            field, desc = rest
            member += [fields[name, field], re.sub(r"L([^;]+);", lambda m: "L" + classes[m[1]] + ";", desc)]
        elif kind != "class":
            raise ValueError(line)
        out.append(" ".join(member))
    return ("\n".join(out) + "\n").encode("utf8")
