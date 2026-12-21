#!/usr/bin/env python3
"""Generate Alpha 7 from the original project pack; merge legacy intermediary classes
only AFTER Loom has remapped the newly compiled code. No third-party JARs are bundled."""
import base64, bz2, hashlib, io, json, pathlib, re, shutil, struct, sys, zipfile
from prime_patch import patch as patch_prime
from combat_patch import patch as patch_combat
ROOT = pathlib.Path(__file__).resolve().parents[1]
VERSION = '0.4.0-alpha.4.1'
PREFIX = 'data/cpvp/functions/'
PKG = 'dev/hafiz/cpvp/'
ROLES = {
    'swordsman':'EightSidedSquare', 'syuspikee':'SyuSpikee', 'diansu':'Diansu',
    'assassin':'doctor4t', 'berserker':'WinSweep', 'guardian':'Luxintrus',
    'brimstone':'MoriyaShiine', 'invictus':'ClownPierce',
}
LEGACY = {
    'amarite': ('bea383fd88ca58dcfb2bc704eb8417c9e71846832527ae4eacdcef9d44e17c9a', {'AmariteBridge.class','AmariteBridge$State.class'}),
    'invictus': ('798b29134a7becfb5da79eb8443dea810bf4f36dddc00b0896b66613c24bfb5f', {'InvictusBridge.class','InvictusBridge$Api.class'}),
}

def prepare():
    raw = (ROOT/'legacy/alpha6-data.b64').read_bytes()
    assert hashlib.sha256(raw).hexdigest() == '14d31d4a60cd6af4bd3f3b1157306a0d06536768025aeba5a2bd168645556d23'
    data = json.loads(bz2.decompress(base64.b64decode(raw)))
    assert len(data) == 243
    for path, text in list(data.items()):
        if not path.endswith('.mcfunction'):
            continue
        # Keep lowercase function/scoreboard IDs, but use the real account casing.
        text = text.replace('name=syuspikee', 'name=SyuSpikee')
        text = re.sub(r'\bplayer syuspikee(?=\s|$)', 'player SyuSpikee', text)
        text = text.replace('[Carpet PvP A6]', '[Carpet PvP A7]').replace('Content SMP | Invictus Engine Update', 'CPvP Bridge Alpha 4.1')
        role = re.match(PREFIX+r'internal/([^/]+)/', path)
        if role and role[1] in ROLES:
            text = text.replace('@p[tag=cp4_target,tag=!cp4_bot,gamemode=survival', '@p[tag=cp7_enemy,gamemode=survival')
            # Existing native bridge bytecode only accepts the human target.
            # In FFA or for allies, do not initiate legacy special abilities.
            if path.endswith('/ready.mcfunction'):
                lines = []
                for line in text.splitlines():
                    if ('run tag @s add cp5_amarite_ready' in line or
                        re.search(r'run function cpvp:internal/[^/]+/start_(?:slam|blast|ampe|rapier)$', line)):
                        line = line.replace('execute ', 'execute unless score #mode cp4_state matches 4 unless entity @s[team=cp7_allies] ', 1)
                    lines.append(line)
                text = '\n'.join(lines)+'\n'
        data[path] = text
    def put(name, text):
        data[PREFIX+name+'.mcfunction'] = text.rstrip()+'\n'
    def append(name, text):
        path = PREFIX+name+'.mcfunction'
        data[path] = data[path].rstrip()+'\n'+text.rstrip()+'\n'

    append('load', '''
execute unless score #mode cp4_state matches 0..4 run scoreboard players set #mode cp4_state 0
team add cp7_allies
team modify cp7_allies friendlyFire false
team modify cp7_allies color green
team add cp7_boss
team modify cp7_boss friendlyFire false
team modify cp7_boss color red
tag @a[tag=cp7_enemy] remove cp7_enemy
tag @a[tag=cp7_self] remove cp7_self
''')
    append('despawn', '''
team leave @a[team=cp7_allies,tag=!cp4_bot]
tag @a[tag=cp7_enemy] remove cp7_enemy
tag @a[tag=cp7_self] remove cp7_self
scoreboard players set #mode cp4_state 0
''')
    # Set team membership once it changes, rather than rewriting it every tick.
    put('internal/a7/teams', '''
execute if score #mode cp4_state matches 1..2 run team join cp7_allies @a[tag=cp4_target,tag=!cp4_bot,team=]
execute as @a[team=cp7_allies,tag=!cp4_bot,tag=!cp4_target] run team leave @s
execute unless score #mode cp4_state matches 1..2 run team leave @a[team=cp7_allies,tag=!cp4_bot]
execute if score #mode cp4_state matches 1..2 run team join cp7_allies @a[tag=cp4_bot,name=!Diansu,team=!cp7_allies]
execute if score #mode cp4_state matches 1..2 run team join cp7_boss @a[tag=cp4_bot,name=Diansu,team=!cp7_boss]
execute if score #mode cp4_state matches 0 run team join cp4_enemies @a[tag=cp4_bot,team=!cp4_enemies]
execute if score #mode cp4_state matches 3 run team join cp4_enemies @a[tag=cp4_bot,team=!cp4_enemies]
execute if score #mode cp4_state matches 4 run team leave @a[tag=cp4_bot,team=!]
''')
    put('internal/a7/target', '''
tag @a[tag=cp7_enemy] remove cp7_enemy
tag @s add cp7_self
execute if score #mode cp4_state matches 0 run tag @a[tag=cp4_target,tag=!cp4_bot] add cp7_enemy
execute if score #mode cp4_state matches 3 run tag @a[tag=cp4_target,tag=!cp4_bot] add cp7_enemy
execute if score #mode cp4_state matches 1..2 if entity @s[name=Diansu] run tag @a[tag=cp4_target,tag=!cp4_bot] add cp7_enemy
execute if score #mode cp4_state matches 1..2 if entity @s[name=Diansu] run tag @a[tag=cp4_bot,name=!Diansu,tag=!cp6_remove] add cp7_enemy
execute if score #mode cp4_state matches 1..2 unless entity @s[name=Diansu] run tag @a[tag=cp4_bot,name=Diansu,tag=!cp6_remove] add cp7_enemy
execute if score #mode cp4_state matches 4 run tag @a[tag=cp4_target,tag=!cp4_bot] add cp7_enemy
execute if score #mode cp4_state matches 4 run tag @a[tag=cp4_bot,tag=!cp7_self,tag=!cp6_remove] add cp7_enemy
tag @s remove cp7_enemy
tag @s remove cp7_self
''')
    for role, name in ROLES.items():
        put('internal/a7/'+role,
            'function cpvp:internal/a7/target\nfunction cpvp:internal/'+role+'/tick')
    active = ['function cpvp:internal/a7/teams']
    active += [f'execute as @a[name={name},tag=cp4_bot,tag=!cp6_remove,limit=1] at @s run function cpvp:internal/a7/{role}' for role,name in ROLES.items()]
    active += ['tag @a[tag=cp7_enemy] remove cp7_enemy',
               'scoreboard players add #clock cp4_state 1',
               'execute if score #clock cp4_state matches 100.. run function cpvp:internal/respawn_tick']
    put('internal/active_tick', '\n'.join(active))
    for idx, name in enumerate(('solo','team','raid','allvsplayer','ffa')):
        put('mode/'+name, f'scoreboard players set #mode cp4_state {idx}')
    append('status', 'tellraw @s [{"text":"Mode (0=solo,1=team,2=raid,3=all,4=FFA): "},{"score":{"name":"#mode","objective":"cp4_state"}}]')
    # Existing function menu remains available for old callers.
    append('menu', 'tellraw @s [{"text":"[OPEN CHEST MENU]","color":"aqua","clickEvent":{"action":"run_command","value":"/cpvp:menu"}}]')
    patch_prime(data)
    patch_combat(data)
    for path, text in data.items():
        assert path.startswith('data/') and '..' not in pathlib.PurePosixPath(path).parts
        if path.endswith('.json'):
            json.loads(text)
        if path.endswith('.mcfunction'):
            assert 'name=syuspikee' not in text
            assert not re.search(r'\bplayer syuspikee(?=\s|$)', text)
            for ref in re.findall(r'\bfunction cpvp:([a-z0-9_/]+)', text):
                assert PREFIX+ref+'.mcfunction' in data, (path, ref)
    out = ROOT/'build/generated/cpvp'
    if out.exists(): shutil.rmtree(out)
    for path, text in sorted(data.items()):
        p=out/path
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(text, encoding='utf-8')
    (out/'pack.mcmeta').write_text(json.dumps({'pack':{'pack_format':10,'description':'CPvP Training Alpha 7.2 - bundled'}}), encoding='utf-8')
    print('Validated and generated', len(data), 'Alpha 7 resources')

def package():
    src = ROOT/'build/libs'/f'cpvp-core-{VERSION}.jar'
    dest = ROOT/'build/libs'/f'CPvP-Bridge-{VERSION}.jar'
    with zipfile.ZipFile(src) as z:
        assert z.testzip() is None
        entries={n:z.read(n) for n in z.namelist() if not n.endswith('/')}
    for name,(sha,expected) in LEGACY.items():
        raw=base64.b64decode(b''.join((ROOT/f'legacy/{name}.jar.b64').read_bytes().split()),validate=True)
        assert hashlib.sha256(raw).hexdigest()==sha
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            found={n for n in z.namelist() if n.endswith('.class')}
            assert found=={PKG+n for n in expected}, (name, found)
            for n in found:
                assert n not in entries
                entries[n]=z.read(n)
    m=json.loads(entries['fabric.mod.json'])
    assert m['version']==VERSION and m['depends']['quilt_loader']=='>=0.29.1'
    for name in ('CPvPBridge','Training','TrainingMenu','LocatorHud','PrimeCombat'):
        assert PKG+name+'.class' in entries
    for name in ('load','tick','internal/a7/target','mode/ffa'):
        assert PREFIX+name+'.mcfunction' in entries
    assert all(n.startswith(PKG) and d[:4]==b'\xca\xfe\xba\xbe' and struct.unpack('>H',d[6:8])[0]==61 for n,d in entries.items() if n.endswith('.class'))
    with zipfile.ZipFile(dest,'w',zipfile.ZIP_DEFLATED,compresslevel=9) as z:
        for n,d in sorted(entries.items()):
            info=zipfile.ZipInfo(n,(1980,1,1,0,0,0))
            info.compress_type=zipfile.ZIP_DEFLATED
            z.writestr(info,d)
    with zipfile.ZipFile(dest) as z:
        assert z.testzip() is None and set(z.namelist())==set(entries)
    print(dest.name, hashlib.sha256(dest.read_bytes()).hexdigest())

if __name__=='__main__':
    if len(sys.argv)!=2 or sys.argv[1] not in ('prepare','package'):
        raise SystemExit('Usage: python3 tools/build.py prepare|package')
    globals()[sys.argv[1]]()
