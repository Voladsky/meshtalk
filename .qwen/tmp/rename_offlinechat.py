import os

roots = [r"app\src"]
files = [r"app\build.gradle.kts", r"QWEN.md", r"NOTES.md", r"PROTOCOL.md"]
exts = {".kt", ".xml", ".md", ".kts"}
pairs = [("OfflineChat", "Meshtalk"), ("offlinechat", "meshtalk")]

changed = []


def process(path):
    with open(path, "r", encoding="utf-8", newline="") as f:
        text = f.read()
    new = text
    for a, b in pairs:
        new = new.replace(a, b)
    if new != text:
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write(new)
        changed.append(path)


for root in roots:
    for dirpath, dirnames, filenames in os.walk(root):
        for fn in filenames:
            if os.path.splitext(fn)[1] in exts:
                process(os.path.join(dirpath, fn))

for f in files:
    if os.path.exists(f):
        process(f)

print("\n".join(changed))
print("total changed:", len(changed))
