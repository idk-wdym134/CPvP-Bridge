"""Patch native Invictus loadout, preserving Alpha 7 mode routing."""
PREFIX='data/cpvp/functions/'
TARGET='@p[tag=cp7_enemy,gamemode=survival'
def patch(data):
    def get(n): return data[PREFIX+n+'.mcfunction']
    def put(n,s): data[PREFIX+n+'.mcfunction']=s.rstrip()+'\n'
    def append(n,s): put(n,get(n).rstrip()+'\n'+s)
    append('load','''scoreboard objectives add cp7_hunger dummy
scoreboard objectives add cp7_sat dummy
scoreboard objectives add cp7_cheiro_cd dummy
tag @a[tag=cp7_ghastly] remove cp7_ghastly
tag @a[tag=cp7_cheiro_ready] remove cp7_cheiro_ready''')
    for role,name,burst,cooldown in [('diansu','Diansu',26,110),('syuspikee','SyuSpikee',18,130)]:
        root='internal/'+role+'/'
        f='cpvp:'+root
        old=get(root+'ready').splitlines()
        assert sum('golden_apple' in l for l in old)==2
        old=[l for l in old if 'golden_apple' not in l]
        cell='execute if score @s cp4_phase matches 0 if score @s cp4_heal matches ..0 if data entity @s Inventory[{Slot:3b,id:"diansu_prime:energy_cell"}]'
        cells=[cell+' if score @s cp7_hunger matches ..12 run function '+f+'eat',
               cell+' if score @s cp4_hp matches 1..180 if score @s cp7_hunger matches ..17 run function '+f+'eat',
               cell+' if score @s cp4_hp matches 1..180 if score @s cp7_sat matches ..30 run function '+f+'eat']
        common='execute if score @s cp4_phase matches 0 if entity @s[tag=cp7_cheiro_ready,tag=cp6_abilities] unless score #mode cp4_state matches 4 unless entity @s[team=cp7_allies] if score #difficulty cp4_state matches 2..3 if score @s cp7_cheiro_cd matches ..0'
        flame=common+' if data entity @s Inventory[{id:"minecraft:fire_charge"}] if entity '+TARGET+',distance=4..8] if score @s cp4_beat matches 0..19 run function '+f+'start_flame'
        shot=common+' if entity '+TARGET+',distance=9..24] if score @s cp4_beat matches 20..39 run function '+f+'start_ghastly'
        put(root+'ready','\n'.join(cells+[flame,shot]+old))
        put(root+'eat',get(root+'eat').replace('hotbar 5','hotbar 4').replace('Slot:4b','Slot:3b'))
        put(root+'eating',get(root+'eating').replace('Slot:4b','Slot:3b'))
        active=get(root+'active')
        marker='scoreboard players operation @s cp4_hold = @s cp4_phase'
        assert marker in active
        active=active.replace(marker,'''execute store result score @s cp7_hunger run data get entity @s foodLevel 1
execute store result score @s cp7_sat run data get entity @s foodSaturationLevel 10
execute unless score @s cp7_cheiro_cd matches 0.. run scoreboard players set @s cp7_cheiro_cd 0
execute if score @s cp7_cheiro_cd matches 1.. run scoreboard players remove @s cp7_cheiro_cd 1
'''+marker)
        marker='execute if score @s cp4_hold matches 0 run function '+f+'ready'
        assert marker in active
        put(root+'active',active.replace(marker,'execute if score @s cp4_hold matches 6 run function '+f+'flame_tick\nexecute if score @s cp4_hold matches 7 run function '+f+'ghastly_tick\n'+marker))
        start=f'''player {name} stop
player {name} unsneak
scoreboard players set @s cp4_move 0
scoreboard players set @s cp4_want 0
player {name} hotbar 2'''
        put(root+'start_flame',start+f'''
player {name} use continuous
scoreboard players set @s cp4_phase 6
scoreboard players set @s cp4_timer {burst}
scoreboard players set @s cp7_cheiro_cd {cooldown}''')
        put(root+'flame_tick',f'''scoreboard players set @s cp4_want 0
execute if entity {TARGET},distance=..3] run scoreboard players set @s cp4_want 3
execute unless score @s cp4_move = @s cp4_want run function {f}apply_move
execute if score @s cp4_phase matches 6 unless entity @s[tag=cp7_cheiro_ready] run function {f}finish_cheiro
execute if score @s cp4_phase matches 6 unless entity {TARGET},distance=..9] run function {f}finish_cheiro
execute if score @s cp4_phase matches 6 if score @s cp4_timer matches ..0 run function {f}finish_cheiro''')
        put(root+'start_ghastly',start+f'''
tag @s add cp7_ghastly
scoreboard players set @s cp4_phase 7
scoreboard players set @s cp4_timer 4
scoreboard players set @s cp7_cheiro_cd {cooldown}''')
        put(root+'ghastly_tick',f'execute if score @s cp4_timer matches ..0 run function {f}finish_cheiro')
        put(root+'finish_cheiro',f'''player {name} stop
player {name} unsneak
player {name} hotbar 1
tag @s remove cp7_ghastly
scoreboard players set @s cp4_move 0
scoreboard players set @s cp4_want 0
scoreboard players set @s cp4_phase 0
scoreboard players set @s cp4_timer 0
scoreboard players set @s cp4_cd 8''')
        for n in ['stop','remove']: append(root+n,'tag @s remove cp7_ghastly')
        append(root+'setup',f'''scoreboard players set @a[name={name},tag=cp4_bot,limit=1] cp7_cheiro_cd 0
tag @a[name={name},tag=cp4_bot,limit=1] remove cp7_ghastly
tag @a[name={name},tag=cp4_bot,limit=1] remove cp7_cheiro_ready''')
    append('invictus_debug','tellraw @s [{"text":"Cheirosiphon available: ","color":"aqua"},{"selector":"@a[tag=cp6_prime_bot,tag=cp7_cheiro_ready]"}]')
