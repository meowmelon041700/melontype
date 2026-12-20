import hashlib
from pathlib import Path
import re
import sys
from zipfile import ZipFile

apk, user = Path(sys.argv[1]), Path(sys.argv[2]).resolve()

def write(relative, data):
    path = (user / relative).resolve()
    if not path.is_relative_to(user):
        raise ValueError(relative)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)

with ZipFile(apk) as archive:
    for entry in archive.infolist():
        if entry.filename.startswith("assets/rime/") and not entry.is_dir():
            write(entry.filename.removeprefix("assets/rime/"), archive.read(entry))
    for line in archive.read("assets/rime-bundled-manifest.tsv").decode().splitlines():
        if line and not line.startswith("#"):
            sha, size, source, dest = line.split("\t")
            data = archive.read("assets/" + source)
            if len(data) != int(size) or hashlib.sha256(data).hexdigest() != sha:
                raise ValueError(source)
            write(dest, data)
    defaults = archive.read("assets/default.custom.yaml").decode()
    defaults, count = re.subn(r"(?ms)^  schema_list:\s*\n.*?(?=^  [A-Za-z_]|\Z)",
                              "  schema_list:\n    - schema: cyime_english_t9\n\n", defaults, count=1)
    if count != 1:
        raise ValueError("Cannot restrict deployment to cyime_english_t9")
    write("default.custom.yaml", defaults.encode())
