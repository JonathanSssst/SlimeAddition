"""Regenerate the optional InfinityExpansion acquisition index from the isolated server JAR."""
from pathlib import Path
import json
import re
import subprocess

root = Path(__file__).resolve().parents[1]
assets = root / "src/main/resources/assets/slimeaddition2"
jar = next((root / "run/recipe-server/plugins").glob("InfinityExpansion-*.jar"))
raw = subprocess.check_output(["javap", "-classpath", str(jar), "-p", "-c",
    "io.github.mooy1.infinityexpansion.items.mobdata.MobData"]).decode("ascii", "replace")
labels = {r["output"]: re.sub("§.", "", r["outputName"]) for r in
          json.loads((assets / "mfha.json").read_text("utf8"))["recipes"]}
drops = {}
card = field = None
for line in raw.splitlines():
    match = re.search(r"// Field ([a-zA-Z0-9_/.]+):", line)
    if match:
        field = match[1]
    if "MobDataTier." in line and "getstatic" in line:
        card = last.split(".")[-1].lower()

    if "MobDataCard.addDrop:" in line:
        assert field and card and "slimefun:" + card + "_data_card" in labels, card
        name = field.split(".")[-1].lower()
        if field.startswith("org/bukkit/Material."):
            key = "minecraft:" + name
        else:
            key = "slimefun:" + {"ender_essence": "end_essence"}.get(name, name)
            assert key in labels, key
        drops.setdefault(key, []).append(card)
    if match:
        last = field

assert drops["minecraft:nether_star"] == ["wither"]
assert len(set(sum(drops.values(), []))) == 22
(assets / "simulation.json").write_text(json.dumps(drops, indent=2, sort_keys=True) + "\n", "utf8")
print(len(drops), "outputs,", sum(map(len, drops.values())), "routes")
