"""Build one ArchUI client variant with Python 3.11+ and JDK 25."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import runpy
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

sys.dont_write_bytecode = True
from tools.classpath import copy_access_view
from tools import remap
from tools.patches import integrate

ROOT = Path(__file__).resolve().parent
RELEASE = "0.1.0-alpha.3"
GAME = {"1.20.1": "0.92.13+1.20.1", "1.21.1": "0.116.19+1.21.1", "1.21.11": "0.141.7+1.21.11", "26.1": "0.145.1+26.1", "26.2": "0.161.2+26.2", "26.3": "0.165.0+26.3",
        "26.4": "0.169.4+26.4", "26.4.1": "0.170.1+26.4.1"}
EARLY = ["26.1", "26.1.1", "26.1.2"]
FONT = "assets/hudinfo/font/noto_sans.ttf"


def digest(file):
    with file.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def locate(cache, index, name, checksum, offline, url=None, contents=None):
    if not re.fullmatch(r"[\w.+-]+", name) or not re.fullmatch("[0-9a-f]{64}", checksum):
        raise ValueError(name)
    file = Path(index.get(checksum, cache / checksum / name))
    if not file.is_file():
        if offline or checksum in index:
            raise FileNotFoundError(f"{name} {checksum}")
        file.parent.mkdir(parents=True, exist_ok=True)
        if contents is None:
            if not url.startswith("https://"):
                raise ValueError(name)
            print("Fetching", name, flush=True)
            with urllib.request.urlopen(url, timeout=90) as response:
                if not response.geturl().startswith("https://"):
                    raise ValueError(url)
                contents = response.read(80 * 1024 * 1024)
        if hashlib.sha256(contents).hexdigest() != checksum:
            raise ValueError("Unexpected download for " + name)
        with file.open("xb") as stream:
            stream.write(contents)
    if digest(file) != checksum:
        raise ValueError("Dependency mismatch for " + name)
    return file.resolve()


def dependencies(args):
    folder = ROOT / "versions" / args.game
    index = json.loads(args.index.read_text("utf8")) if args.index else {}
    paths = []
    for row in (folder / "dependencies.lock").read_text("utf8").splitlines():
        name, checksum, url = row.split("\t")
        paths.append(locate(args.cache, index, name, checksum, args.offline, url=url))
    aggregate, client, *classpath, font = paths
    with zipfile.ZipFile(aggregate) as api:
        for name in sorted(api.namelist()):
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                data = api.read(name)
                sha = hashlib.sha256(data).hexdigest()
                classpath.append(locate(args.cache, index, Path(name).name, sha,
                                        args.offline and args.index is not None, contents=data))
    return [client] + classpath, font


def archive(file, entries):
    with zipfile.ZipFile(file, "x", compression=zipfile.ZIP_DEFLATED) as jar:
        for name, data in sorted(entries.items()):
            info = zipfile.ZipInfo(name, (1980, 1, 2, 0, 0, 0))
            info.create_system = 0
            info.external_attr = 0o100644 << 16
            jar.writestr(info, data, zipfile.ZIP_DEFLATED, compresslevel=9)
    print(file.name, len(entries), digest(file))


def collect(folder):
    return {p.relative_to(folder).as_posix(): p.read_bytes()
            for p in sorted(folder.rglob("*")) if p.is_file()}


def build(args, work, prepared=None):
    cp, font = dependencies(args)
    raw = cp
    obfuscated = args.game.startswith("1.")
    jvm = "17" if args.game == "1.20.1" else "21" if obfuscated else "25"
    if obfuscated:
        prepared = prepared or remap.prepare(args.jdk, raw, work)
        cp = list(prepared[:2]) + remap.paths(raw)[1]
    project = ROOT / "src/main"
    version = ROOT / "versions" / ("26.4.1" if args.game == "26.4" else args.game)
    java = collect(project / "java")
    resources = collect(project / "resources")
    layers = [version]
    if obfuscated:
        layers = [ROOT / "versions" / item for item in ("glfw", "26.1", "legacy")] + layers
    if args.game == "1.20.1":
        layers.insert(-1, ROOT / "versions" / "1.21.1")
    if args.game in ("26.1", "26.2"):
        layers.insert(0, ROOT / "versions" / "glfw")
    for layer in layers:
        if (layer / "integration.patch").exists():
            integrate(java, layer / "integration.patch")
        if (layer / "adapt.py").exists():
            runpy.run_path(str(layer / "adapt.py"))["adapt"](java, resources)
        java.update(collect(layer / "java"))
        resources.update(collect(layer / "resources"))

    if obfuscated:
        remap.runtime_names(java, prepared[2])
    target = args.game.encode("ascii")
    entry = "dev/hudinfo/HudInfoClient.java"
    java[entry] = java[entry].replace(b"HUD elements for Minecraft 26.3", b"HUD elements for Minecraft " + target)
    for path in resources:
        if path.startswith("assets/hudinfo/lang/") and path.endswith(".json"):
            resources[path] = resources[path].replace(b"26.3", target)

    for name in ("LICENSE", "NOTICE"):
        resources[name] = (ROOT / name).read_bytes()
    descriptor = resources["fabric.mod.json"].decode("utf8")
    descriptor = descriptor.replace("${minecraft}", args.game).replace("${fabric_api}", GAME[args.game])
    meta = json.loads(descriptor)
    if meta["depends"]["minecraft"] != args.game or meta["id"] != "hudinfo":
        raise ValueError("Incorrect target")
    if args.game == "26.1":
        meta["depends"]["minecraft"] = EARLY
        descriptor = json.dumps(meta, indent=2, ensure_ascii=False) + "\n"
    if obfuscated:
        meta["depends"]["java"] = ">=" + jvm
        descriptor = json.dumps(meta, indent=2, ensure_ascii=False) + "\n"
        mixins = json.loads(resources["hudinfo.mixins.json"])
        mixins["compatibilityLevel"] = "JAVA_" + jvm
        resources["hudinfo.mixins.json"] = (json.dumps(mixins, indent=2) + "\n").encode("utf8")
    resources["fabric.mod.json"] = descriptor.encode("utf8")
    if not all(n.startswith("dev/hudinfo/") and n.endswith(".java") for n in java):
        raise ValueError("Only Java sources belong under java/")
    if any(not n.endswith((".json", ".png", ".txt", ".accesswidener"))
           for n in resources if n not in ("LICENSE", "NOTICE")):
        raise ValueError("Unknown resource")
    view = work / "access"
    copy_access_view(cp[0], view, args.game in ("26.4", "26.4.1"), args.game == "26.1" or obfuscated, obfuscated,
                     args.game in ("1.21.1", "1.20.1"), args.game == "1.20.1")
    classes = work / "classes"
    sources = []
    for name, data in sorted(java.items()):
        original = project / "java" / name
        if original.is_file() and data == original.read_bytes():
            sources.append(original)
        else:
            target = work / "generated" / name
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
            sources.append(target)
    javac = args.jdk / "bin" / "javac" if args.jdk else shutil.which("javac")
    if not javac:
        raise SystemExit("JDK 25 is required")
    options = ["--release", jvm, "-encoding", "UTF-8", "-proc:none", "-Xmaxerrs", "3500",
               "-classpath", os.pathsep.join(path.as_posix() for path in [view] + cp),
               "-sourcepath", str(work / "empty"), "-d", str(classes),
               *[path.as_posix() for path in sources]]
    arguments = work / "javac.args"
    arguments.write_text("".join('"' + item.replace("\\", "/") + '"\n' for item in options), "utf8")
    subprocess.run([javac, "-J-Xmx1200m", "-J-XX:ActiveProcessorCount=2", "-J-Duser.language=en",
                    "-J-Dfile.encoding=UTF-8", "@" + str(arguments)], check=True)
    compiled = collect(classes)
    if not compiled or not all(n.startswith("dev/hudinfo/") and n.endswith(".class") for n in compiled):
        raise ValueError("Unexpected class output")
    if obfuscated:
        compiled = remap.mapped_output(args.jdk, raw, prepared, compiled, work, archive)
        resources["hudinfo.accesswidener"] = remap.widen(resources["hudinfo.accesswidener"], prepared[2])
    if meta["version"] != RELEASE + "+mc" + args.game:
        raise ValueError("Unexpected release version")
    prefix = "ArchUI-" + meta["version"]
    archive(args.out / (prefix + ".jar"), compiled | resources | {FONT: font.read_bytes()})
    archive(args.out / (prefix + "-sources.jar"), java | resources)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("game", choices=sorted(set(GAME) | set(EARLY)))
    parser.add_argument("--jdk", type=Path, help="JDK 25 home")
    parser.add_argument("--cache", type=Path, default=ROOT / ".cache")
    parser.add_argument("--offline", action="store_true")
    parser.add_argument("--index", type=Path, help="Local JSON map of SHA-256 to resolved files")
    parser.add_argument("--out", type=Path, help="New output directory")
    args = parser.parse_args()
    if args.game in EARLY:
        args.game = "26.1"
    args.out = (args.out or ROOT / "build" / args.game).resolve()
    args.out.mkdir(parents=True, exist_ok=False)
    with tempfile.TemporaryDirectory(dir=args.out) as temp:
        build(args, Path(temp))


if __name__ == "__main__":
    main()
