"""Reduce the local export to recipe fields. No plugin list or player data is bundled."""
import json
from pathlib import Path
import sys

raw = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
if raw["schema"] != 1:
    raise ValueError("Unknown schema")
entries = []
for row in raw["recipes"]:
    if row["workstation"] == "slimefun:null" and not row["ingredients"]:
        continue
    entry = {k: row[k] for k in ("slimefunId", "output", "outputName", "outputAmount", "workstation")}
    entry["ingredients"] = [
        {key: ingredient[key] for key in ("slot", "item", "name", "amount") if key in ingredient}
        for ingredient in row["ingredients"]
    ]
    entries.append(entry)
catalog = dict(schema=1, generatedAt=raw["generatedAt"], recipes=entries)
target = Path("src/main/resources/assets/slimeaddition2/mfha.json")
target.write_text(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
print(len(raw["recipes"]), "registry records ->", len(entries), "entries including acquisition hints")
