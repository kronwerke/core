"""What the mockups show. The stages, their items, weights and amounts are the server's
(pack: config/kronwerke/goals.json, at 30 players, so the base amounts); item and villager
names are the game's and the mods' (de_de and en_us); the sorceress's two quests are the ones
in npc/sorceress/quests.json. The other villagers have no quests yet: theirs here are made up
in the same form, to fill the book the way it will be filled. Player names are made up, the
heads are Minecraft's default skins. Amounts handed in are a moment in stage 2.
"""

VILLAGERS = {
    # kind: (German, English) as in talk.json or lines.json; the scientist's file still says "Scientist"
    'sorceress': ('Magierin', 'Sorceress'),
    'mechanic': ('Mechaniker', 'Mechanic'),
    'scientist': ('Forscher', 'Scientist'),
    'smith': ('Schmied', 'Smith'),
    'clockmaker': ('Uhrmacher', 'Clockmaker'),
    'huntress': ('Jägerin', 'Huntress'),
    'innkeeper': ('Wirtin', 'Innkeeper'),
    'gardener': ('Gärtnerin', 'Gardener'),
    'cartographer': ('Kartografin', 'Cartographer'),
}

# the villagers this player has met, in the order the journal lists them
KNOWN = ['sorceress', 'mechanic', 'smith', 'clockmaker', 'huntress', 'innkeeper', 'gardener']


def T(de, en):
    return {'de': de, 'en': en}


# a task: label, have, need, icon (an item id, or one of the ink signs for what is no item)
QUESTS = {
    'sorceress': [
        dict(id='first_light', title=T('Ein erstes Licht', 'A first light'), state='done',
             text=T('Die Magierin braucht Glowstonestaub für ihr Siegel und will Ruhe vor den Untoten.',
                    'The sorceress needs glowstone dust for her seal and wants peace from the undead.'),
             tasks=[(T('Abgeben: Leuchtsteinstaub', 'Hand over: Glowstone Dust'), 8, 8, 'minecraft:glowstone_dust'),
                    (T('Besiegen: Untote', 'Defeat: undead'), 3, 3, 'sword')],
             rewards=[('item', T('4x Erfahrungsfläschchen', '4x Bottle o\' Enchanting'), 'minecraft:experience_bottle')]),
        dict(id='the_gate', title=T('Das Siegel', 'The seal'), state='running',
             text=T('Sieh dich in der Welt um und bring der Magierin zwei Enderperlen. Dann öffnet sie den Weg nach Eternal Starlight.',
                    'Look around the world and bring the sorceress two ender pearls. Then she opens the way to Eternal Starlight.'),
             tasks=[(T('Abgeben: Enderperle', 'Hand over: Ender Pearl'), 1, 2, 'minecraft:ender_pearl'),
                    (T('Erkunden: Oberwelt (Chunks)', 'Explore: Overworld (chunks)'), 98, 150, 'compass')],
             rewards=[('unlock', T('Freischaltung: Eternal Starlight', 'Unlock: Eternal Starlight'), 'key')]),
    ],
    'smith': [
        dict(id='forge', title=T('Feuer im Schnee', 'Fire in the snow'), state='ready',
             text=T('Die Esse des Schmieds ist kalt geworden. Bring ihm Kohle für das Feuer und Eisen für neue Werkzeuge, dann schmiedet er dir etwas.',
                    'The smith\'s forge has gone cold. Bring him coal for the fire and iron for new tools, and he will forge you something.'),
             tasks=[(T('Abgeben: Kohle', 'Hand over: Coal'), 32, 32, 'minecraft:coal'),
                    (T('Abgeben: Eisenbarren', 'Hand over: Iron Ingot'), 16, 16, 'minecraft:iron_ingot')],
             rewards=[('item', T('1x Eisenspitzhacke', '1x Iron Pickaxe'), 'minecraft:iron_pickaxe'),
                      ('buff', T('Dauerhaft: Eile', 'Lasting: Haste'), 'star')]),
    ],
    'mechanic': [
        dict(id='frozen_wheel', title=T('Räder im Eis', 'Wheels in the ice'), state='running',
             text=T('Das Wasserrad am Fluss ist eingefroren. Hilf dem Mechaniker beim Bau eines neuen und bring Andesitlegierung für die Welle.',
                    'The water wheel by the river has frozen. Help the mechanic build a new one and bring andesite alloy for the shaft.'),
             tasks=[(T('Herstellen: Wasserrad', 'Craft: Water Wheel'), 1, 2, 'create:water_wheel'),
                    (T('Abgeben: Andesitlegierung', 'Hand over: Andesite Alloy'), 20, 64, 'create:andesite_alloy')],
             rewards=[('item', T('8x Zahnrad', '8x Cogwheel'), 'create:cogwheel')]),
    ],
    'clockmaker': [],
    'huntress': [
        dict(id='tracks', title=T('Spuren im Schnee', 'Tracks in the snow'), state='running',
             text=T('', ''), tasks=[], rewards=[]),
    ],
    'innkeeper': [
        dict(id='soup', title=T('Suppe für den Winter', 'Soup for the winter'), state='done',
             text=T('', ''), tasks=[], rewards=[]),
    ],
    'gardener': [],
}
OFFERS = {'clockmaker', 'gardener'}
FOLLOWED = 'sorceress/the_gate'
POINTS = [(T('Forschungspunkte', 'Research points'), 15)]
UNLOCKS = 1
BUFFS = 1

# ---- the stages ------------------------------------------------------------------------------

STAGES = [
    # short name, the goal's title, its description (the pack's lang files)
    dict(id='stage1', name=T('Steinwerk', 'Stone Works'), title=T('Das Fundament des Kronwerks', 'The Foundation of the Kronwerk'),
         desc=T('Stein für die Mauern, Legierung für die Maschinen, Juwelen für die Zauber. Ist der Obelisk voll, öffnet sich der Nether.',
                'Stone for the walls, alloy for the machines, gems for the spells. Once the obelisk is full, the Nether opens.'),
         state='done', percent=100),
    dict(id='stage2', name=T('Messingwerk', 'Brass Works'), title=T('Das Messingwerk', 'The Brass Works'),
         desc=T('Messing und Mana. Maschinen, die arbeiten, während du schläfst.', 'Brass and mana. Machines that work while you sleep.'),
         state='running'),
    dict(id='stage3', name=T('Stahlwerk', 'Steel Works'), title=T('Der Ofen schläft nie', 'The Furnace Never Sleeps'),
         desc=T('Stahl zu Tausenden, Schaltkreise, Elfenmetall und Rituale am Fließband.', 'Steel by the thousand, circuits, elementium and rituals on the assembly line.'),
         state='locked'),
    dict(id='stage4', name=T('Sternwerk', 'Star Works'), title=T('Das Licht des Drachen', 'The Light of the Dragon'),
         desc=T('', ''), state='locked'),
    dict(id='stage5', name=T('Chaoswerk', 'Chaos Works'), title=T('Der Chaoswächter', 'The Chaos Guardian'),
         desc=T('', ''), state='locked'),
]

# stage 2's items: pillar, id, German and English name, handed in, needed, points a piece
STAGE2 = [
    ('tech', 'create:brass_ingot', T('Messingbarren', 'Brass Ingot'), 1734, 2000, 1),
    ('tech', 'create:precision_mechanism', T('Präzisionsgetriebe', 'Precision Mechanism'), 118, 150, 5),
    ('tech', 'kronwerke:brass_heart', T('Messingherz', 'Brass Heart'), 5, 8, 300),
    ('magic', 'botania:mana_pearl', T('Manaperle', 'Mana Pearl'), 452, 600, 2),
    ('magic', 'botania:terrasteel_ingot', T('Terrastahlbarren', 'Terrasteel Ingot'), 29, 50, 20),
    ('magic', 'kronwerke:rune_core', T('Runenkern', 'Rune Core'), 4, 8, 300),
]
PILLARS = {'tech': T('Technik', 'Tech'), 'magic': T('Magie', 'Magic'), 'stone': T('Stein', 'Stone')}


def stage2_percent():
    have = sum(min(h, n) * w for _, _, _, h, n, w in STAGE2)
    need = sum(n * w for _, _, _, h, n, w in STAGE2)
    return int(have * 100 // need)


# ---- the people -------------------------------------------------------------------------------

ME = 'Tannenfux'
# name, skin, points at the running goal
# points are pieces times weight, so all hands together hold what the obelisk holds (6 508 of 9 750 at this moment)
TOP = [('Frostbart', 'steve', 842), ('ZahnradZoe', 'alex', 731), ('KupferKarl', 'efe', 655), ('Nordlicht', 'noor', 590),
       ('MiaMessing', 'sunny', 512), ('Eiszapfen', 'kai', 448), ('Tannenfux', 'ari', 391), ('Rostfrei', 'makena', 344),
       ('Funkenflug', 'zuri', 297), ('Schneeflocke', 'steve', 251)]
MY_POINTS = 391
MY_PLACE = 7
HANDS = 31
STREAK = 4
CHAMPIONS = [('tech', 'KupferKarl', 'efe', 402), ('magic', 'Nordlicht', 'noor', 371)]
