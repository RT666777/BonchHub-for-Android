"""Check the repository: private data, comments, documentation links, app data."""
import json
import re
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
listing = subprocess.check_output(
    ["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"], cwd=root)
names = [n for n in listing.decode().split("\0") if n and (root / n).is_file()]
problems = []


def kotlin_comments(text):
    """Return line numbers of comments, skipping string literals."""
    found, stack, i = [], [], 0
    while i < len(text):
        if stack and stack[-1] in ('"', '"""'):
            quote = stack[-1]
            if quote == '"' and text[i] == "\\":
                i += 2
            elif text.startswith("${", i):
                stack.append(0)
                i += 2
            elif text.startswith(quote, i):
                stack.pop()
                i += len(quote)
                while quote == '"""' and text.startswith('"', i):
                    i += 1
            else:
                i += 1
            continue
        if text.startswith(("//", "/*"), i):
            found.append(text.count("\n", 0, i) + 1)
            end = text.find("\n" if text[i + 1] == "/" else "*/", i)
            i = len(text) if end < 0 else end + 1
        elif text[i] == "'":
            i += 1
            while text[i] != "'":
                i += 2 if text[i] == "\\" else 1
            i += 1
        elif text[i] == "`":
            i = text.index("`", i + 1) + 1
        elif text[i] == '"':
            stack.append('"""' if text.startswith('"""', i) else '"')
            i += len(stack[-1])
        else:
            if stack and text[i] == "{":
                stack[-1] += 1
            elif stack and text[i] == "}":
                if stack[-1] == 0:
                    stack.pop()
                else:
                    stack[-1] -= 1
            i += 1
    return found


private_files = re.compile(r"(^|/)local\.properties$|\.(jks|keystore|p12|pem|env)$|google-services\.json$|^\.idea/")
private_text = re.compile(r"/Users/\w+/|/home/\w+/|://profile/admin|\"availability\": *\"admin\"|AIza[\w-]{35}")
for name in names:
    path = root / name
    if path.is_symlink() or private_files.search(name):
        problems.append(f"{name}: must not be in the repository")
        continue
    if path.suffix not in {".kt", ".kts", ".xml", ".json", ".toml", ".properties", ".pro", ".md", ".sh", ".yml"}:
        continue
    text = path.read_text(encoding="utf-8")
    match = private_text.search(text)
    if match and name != "Scripts/check_sources.py":
        problems.append(f"{name}: private data near {match[0]!r}")
    if path.suffix == ".json":
        json.loads(text)
    if path.suffix in {".kt", ".kts"}:
        problems += [f"{name}:{line}: remove the comment" for line in kotlin_comments(text)]
    if path.suffix == ".xml" and "<!--" in text:
        problems.append(f"{name}: remove the comment")

documents = [n for n in names if n.endswith(".md")]
for name in documents:
    text = (root / name).read_text(encoding="utf-8")
    targets = re.findall(r"\]\(([^)\s]+)\)", text) + re.findall(r'(?:src|srcset|href)="([^"]+)"', text)
    for target in targets:
        if re.match(r"[a-z]+:|#", target):
            continue
        if not (root / name).parent.joinpath(target.split("#")[0]).exists():
            problems.append(f"{name}: broken link {target}")

assets = root / "app/src/main/assets"
entries = json.loads((assets / "search/catalog.json").read_text(encoding="utf-8"))["entries"]
routes = {e["link"].split("://", 1)[1].split("?")[0] for e in entries if e.get("link")}
features = root / "Documentation/Features.md"
if features.exists():
    for route in re.findall(r"^\| [^|]+ \| `([a-z/-]+)` \|", features.read_text(encoding="utf-8"), re.M):
        if route not in routes:
            problems.append(f"Documentation/Features.md: unknown route {route}")
for campus in ("b22", "m61"):
    places = json.loads((assets / f"navigator/{campus}_places.json").read_text(encoding="utf-8"))["places"]
    if not any(p.get("contacts") for p in places):
        problems.append(f"navigator/{campus}_places.json: contacts are missing")

if problems:
    sys.exit("\n".join(problems))
print(f"Checked {len(names)} files, {len(documents)} documents and {len(entries)} search entries.")
