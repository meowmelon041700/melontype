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
                              "  schema_list:\n    - schema: t9_pinyin\n\n", defaults, count=1)
    if count != 1:
        raise ValueError("Cannot restrict deployment to t9_pinyin")
    write("default.custom.yaml", defaults.encode())

# Fixture using the same table and options as CellDictionaryEnglish.Kind.T9.
source = Path("app/src/main/java/com/kingzcheung/xime/settings/CellDictionaryEnglish.kt").read_text(encoding="utf-8")
t9_options = re.search(r'T9\("user_cyime_cells_en9", "t9_english_translator",\s*"([^"]+)"\s*\+\s*"([^"]+)"', source)
if not t9_options:
    raise ValueError("Could not read the T9 cell translator options")
options = "".join(t9_options.groups())
dict_name = "user_cyime_cells_en9"
write("t9_pinyin.custom.yaml", f'''patch:
  "schema/dependencies/+": ["{dict_name}"]
  "engine/translators/@before last": "t9_english_translator@cyime_cells_en"
  cyime_cells_en: {{dictionary: {dict_name}, {options}}}
'''.encode())
write(f"{dict_name}.dict.yaml", f'''---
name: {dict_name}
version: "1"
sort: by_weight
...
Gemini\t436464\t100
AI\t24\t100
'''.encode())
write(f"{dict_name}.schema.yaml", f'''schema:
  schema_id: {dict_name}
  name: Imported English probe
  version: "1"
engine:
  processors: [speller, selector, express_editor]
  segmentors: [abc_segmentor]
  translators: [table_translator]
speller:
  alphabet: "zyxwvutsrqponmlkjihgfedcba9876543210"
  algebra: []
translator:
  dictionary: {dict_name}
  enable_completion: false
  enable_sentence: false
'''.encode())
