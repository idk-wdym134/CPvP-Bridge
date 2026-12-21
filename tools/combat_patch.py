"""Alpha 4.1: range-first melee, brief post-hit movement, role-specific pressure.

Retains Carpet fake-player inputs, the original attack/crit conditions, and
all native ability phases. No teleportation or extra per-tick Java hook.
"""
import re

PREFIX = 'data/cpvp/functions/'
TARGET = '@p[tag=cp7_enemy,gamemode=survival,distance=..'
# name, preferred melee spacing, sprint threshold, post-hit retreat threshold,
# and optional dodge window (remaining attack cooldown, ticks).
PROFILES = {
    'assassin': ('doctor4t', 2.55, 4.5, 1.65, '7..11'),
    'guardian': ('Luxintrus', 2.65, 6.0, 1.85, None),
    'swordsman': ('EightSidedSquare', 2.55, 4.5, 1.7, '6..9'),
    'invictus': ('ClownPierce', 2.45, 3.2, 1.4, '4..6'),
    'berserker': ('WinSweep', 2.7, 5.0, 2.0, None),
    'brimstone': ('MoriyaShiine', 2.65, 5.0, 2.15, None),
    'syuspikee': ('SyuSpikee', 2.6, 4.0, 1.7, '5..8'),
    'diansu': ('Diansu', 2.45, 3.7, 1.45, None),
}

def patch(data):
    def get(n): return data[PREFIX+n+'.mcfunction']
    def put(n,s): data[PREFIX+n+'.mcfunction'] = s.rstrip()+'\n'
    def append(n,s): put(n,get(n).rstrip()+'\n'+s)
    def near(d): return TARGET+str(d)+']'
    def set_move(conditions, value):
        return 'execute '+conditions+' run scoreboard players set @s cp4_want '+str(value)
    def movement_bounds(lines):
        start=lines.index('scoreboard players set @s cp4_want 0')
        end=next(i for i,line in enumerate(lines) if line.startswith('execute unless score @s cp4_move = @s cp4_want run function '))
        assert start<end
        return start,end

    append('load','scoreboard objectives add cp8_cycle dummy')
    for role,(name,spacing,sprint_at,retreat,dodge) in PROFILES.items():
        root='internal/'+role+'/'
        # Advance only when an actual attack routine is called, not every tick.
        # Two of every four attacks allow a short dodge, alternating direction.
        advance=('scoreboard players add @s cp8_cycle 1\n'
                 'execute if score @s cp8_cycle matches 4.. run scoreboard players set @s cp8_cycle 0')
        append(root+'attack',advance)
        critical=root+'critical_hit'
        if PREFIX+critical+'.mcfunction' in data:
            if 'function cpvp:'+root+'attack' not in get(critical):
                append(critical,advance)
        append(root+'setup',
            f'scoreboard players set @a[name={name},tag=cp4_bot,limit=1] cp8_cycle 0')

        lines=get(root+'melee').splitlines()
        start,end=movement_bounds(lines)
        motion=[
            'scoreboard players set @s cp4_want 0',
            set_move('unless entity '+near(spacing),1),
            set_move('unless entity '+near(sprint_at)+' if score #difficulty cp4_state matches 2..3',2),
        ]
        # Dodge only while already in reach and recovering on the attack clock.
        # Unlike the previous beat-driven strafing, never strafe instead of chasing.
        if dodge is not None:
            for cycle,direction in [(1,4),(3,5)]:
                motion.append(set_move('if entity '+near(spacing)+' if score #difficulty cp4_state matches 2..3'
                    +' if score @s cp4_cd matches '+dodge+' if score @s cp8_cycle matches '+str(cycle),direction))
        # At very close range briefly reset spacing after a swing. No retreat at
        # the edge of melee range, and no forced retreat when attack is ready.
        motion.append(set_move('if entity '+near(retreat)
            +' if score @s cp4_recover matches 1.. if score @s cp4_cd matches 4..',3))
        # A crowded bot can step aside for at most three cooldown ticks,
        # but only when its target is already in melee range.
        for cycle,direction in [(1,4),(3,5)]:
            motion.append(set_move('if entity '+near(spacing)+' if score @s cp4_near matches 1'
                +' if score @s cp4_cd matches 6..8 if score @s cp8_cycle matches '+str(cycle)
                +' if score @s cp4_want matches 0',direction))
        # A ready swing always wins over a dodge/retreat; preserve original
        # critical-start, weapon selection and attack distance logic below.
        assert all('cp4_beat' not in x for x in motion)
        put(root+'melee','\n'.join(lines[:start]+motion+lines[end:]))

        # Healing: retreat directly rather than changing lateral direction
        # every second. Preserve use duration, healing checks, and equipment.
        eating=get(root+'eating').splitlines()
        zigzag=[x for x in eating if re.search(r'cp4_beat matches .* cp4_want [89]$',x)]
        assert len(zigzag)==2, (role,zigzag)
        put(root+'eating','\n'.join(x for x in eating if x not in zigzag))

        # The sprint input must not persist into standing/retreating/dodging.
        move=get(root+'apply_move')
        marker=f'player {name} move\n'
        assert move.startswith(marker)
        put(root+'apply_move',move.replace(marker,marker+
            f'execute unless score @s cp4_want matches 2 run player {name} unsprint\n',1))

    # The sniper closes on distant targets, retreats if rushed, then aims and
    # fires without circling during every cooldown or charge.
    root='internal/brimstone/'
    lines=get(root+'ranged').splitlines()
    start,end=movement_bounds(lines)
    motion=[
        'scoreboard players set @s cp4_want 0',
        set_move('unless entity '+near(19),1),
        set_move('unless entity '+near(22)+' if score #difficulty cp4_state matches 2..3',2),
        set_move('if entity '+near(9),3),
    ]
    put(root+'ranged','\n'.join(lines[:start]+motion+lines[end:]))
    lines=get(root+'charging').splitlines()
    start,end=movement_bounds(lines)
    put(root+'charging','\n'.join(lines[:start]+[
        'scoreboard players set @s cp4_want 0',
        set_move('if entity '+near(9),3),
    ]+lines[end:]))
    print('Validated range-first combat movement for',len(PROFILES),'roles')
