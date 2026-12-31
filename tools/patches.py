"""Apply context-checked changes to the in-memory Java source tree."""
def integrate(java, patch):
    """Apply small version-specific edits to the shared sources before the API substitutions."""
    lines = patch.read_text("utf8").splitlines()
    i = 0
    while i < len(lines):
        old = lines[i].removeprefix("--- a/")
        if lines[i + 1] != "+++ b/" + old:
            raise ValueError("Invalid patch header")
        i += 2
        original = java[old].decode("utf8")
        source = original.splitlines()
        out = []
        index = 0
        while i < len(lines) and lines[i].startswith("@@ "):
            start = int(lines[i].split()[1][1:].split(",")[0]) - 1
            if start < index:
                raise ValueError(old)
            out.extend(source[index:start])
            index = start
            i += 1
            while i < len(lines) and not lines[i].startswith(("@@ ", "--- a/")):
                row = lines[i]
                if row[0] in " -":
                    if source[index] != row[1:]:
                        raise ValueError(f"Check changes in {patch.name} for {old} at line {index + 1}")
                    index += 1
                if row[0] in " +":
                    out.append(row[1:])
                i += 1
        out.extend(source[index:])
        java[old] = ("\n".join(out) + ("\n" if original.endswith("\n") else "")).encode("utf8")


