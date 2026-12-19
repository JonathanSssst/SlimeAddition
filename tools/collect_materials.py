"""Read static item registrations from local plugin jars, without running a server."""
import json, re, subprocess, zipfile
from pathlib import Path
from collections import defaultdict

assets = Path('src/main/resources/assets/slimeaddition2')
entries = json.loads((assets/'mfha.json').read_text(encoding='utf8'))['recipes']
ids = {i['slimefunId'].strip() for i in entries if i['output'].startswith('slimefun:')}
sources = {'NetworksExpansion-*': ['ExpansionItemStacks','NetworksSlimefunItemStacks'],
           'Slimefun-*': ['SlimefunItems','SlimefunItemSetup'],
           'JustEnoughGuide-*': ['Models'],
           'InfinityExpansion-*': ['Machines','Materials','Generators','SlimefunExtension','MobData','MobDataTier','Gear','Quarries','Storage','Blocks','Oscillator','VoidHarvester','InfinityReactor']}
matches=defaultdict(set)
for jar, names in sources.items():
    path=next(Path('run/recipe-server/plugins').glob(jar+'.jar'))
    with zipfile.ZipFile(path) as z:
        classes=[n[:-6].replace('/','.') for n in z.namelist() if n.endswith('.class') and Path(n).stem in names]
    raw=subprocess.check_output(['javap','-c','-p','-classpath',str(path),*classes]).decode('utf8','replace')
    lines=[line.strip() for line in raw.splitlines() if line.strip()]
    for index,line in enumerate(lines):
        if '// String ' not in line: continue
        key=line.split('// String ')[1].strip()
        if key not in ids:continue
        after=lines[index+1:index+7]
        for ins in after:
            match=re.search(r'Field org/bukkit/Material\.([A-Z0-9_]+):',ins)
            if match:
                matches[key].add(match[1].lower())
                break
            if 'Field ' in ins and '/HeadTexture.' in ins:
                matches[key].add('player_head')
                break
            if not re.search(r'\b(dup|new|iconst_\d+|bipush|sipush)\b',ins):break
        first=after[0]
        if '/Skins.' in first or key=='TAPE_MEASURE':matches[key].add('player_head')
        if 'ColoredFireworkStar' in first:matches[key].add('firework_star')
        if 'org/bukkit/Color.' in first and 'potion/PotionEffect' in after[1]:matches[key].add('potion')
    if jar.startswith('InfinityExpansion'):
        tiers={}
        for i,l in enumerate(lines):
            if 'putstatic' in l and 'MobDataTier;' in l and '[]' not in l:
                tier=re.search(r'Field (\w+):L.*MobDataTier;',l)
                if not tier:continue
                for prev in reversed(lines[i-10:i]):
                    material=re.search(r'Material\.(\w+_CHESTPLATE):',prev)
                    if material:
                        tiers[tier[1]]=material[1].lower()
                        break
        for i,l in enumerate(lines):
            if 'MobDataCard.create:' not in l:continue
            tier=re.search(r'MobDataTier\.(\w+):',lines[i-1])
            name=lines[i-2].split('// String ')[-1].upper().replace(' ','_')+'_DATA_CARD'
            if name in ids and tier and tier[1] in tiers:matches[name].add(tiers[tier[1]])
        print('mob tiers',tiers)
    print(jar,len(classes),len(matches))
for key in ids:
    if key.startswith("ENDER_") and key.endswith("_TALISMAN"):
        matches[key].update(matches[key[6:]])
    if key.startswith("QUARRY_OSCILLATOR_"):
        matches[key].add(key.removeprefix("QUARRY_OSCILLATOR_").lower())
materials={'slimefun:' +id.lower():'minecraft:'+next(iter(values)) for id,values in sorted(matches.items()) if len(values)==1}
print('unmapped',len(ids)-len(materials),sorted(id for id in ids if 'slimefun:'+id.lower() not in materials)[:120])
print('mapped',len(materials))
for name,material in [('ntw_bridge','white_stained_glass'),('ntw_grid','note_block'),('ntw_optic_cable','string')]:
    assert materials['slimefun:'+name]=='minecraft:'+material
(assets/'materials.json').write_text(json.dumps(materials,indent=2,sort_keys=True)+'\n',encoding='utf8')
