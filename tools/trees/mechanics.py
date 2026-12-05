"""Game rules that are no recipes, written down by hand.

Each entry: (id, kind, inputs, tools, outputs, note). Inputs are used up, tools must be there.
A part is "node", ("node", count), "a|b" for either, "#tag" for any item of a tag. An entry
whose ids are not all things of the pack is left out and counted (World.notes), so a mod that
leaves the pack does not leave a rule behind that claims something.

Everything here is a statement of mine about the game or a mod, not something the dump says.
Keep it short and say why.
"""
import re

from .nodes import BEE, BLOCK, CHEM, DIM, FLUID, MOB

OVERWORLD, NETHER, END = DIM + "minecraft:overworld", DIM + "minecraft:the_nether", DIM + "minecraft:the_end"

# Loot tables of structures the game builds by code (no structure file names them), and where they stand.
TABLE_DIMS = {
    "minecraft:chests/nether_bridge": "minecraft:the_nether",
    "minecraft:chests/abandoned_mineshaft": "minecraft:overworld",
    "minecraft:chests/stronghold_corridor": "minecraft:overworld",
    "minecraft:chests/stronghold_crossing": "minecraft:overworld",
    "minecraft:chests/stronghold_library": "minecraft:overworld",
    "minecraft:chests/desert_pyramid": "minecraft:overworld",
    "minecraft:chests/jungle_temple": "minecraft:overworld",
    "minecraft:chests/jungle_temple_dispenser": "minecraft:overworld",
    "minecraft:chests/simple_dungeon": "minecraft:overworld",
    "minecraft:chests/buried_treasure": "minecraft:overworld",
    "minecraft:chests/woodland_mansion": "minecraft:overworld",
    "minecraft:chests/underwater_ruin_big": "minecraft:overworld",
    "minecraft:chests/underwater_ruin_small": "minecraft:overworld",
    "minecraft:chests/spawn_bonus_chest": "minecraft:overworld",
    "minecraft:chests/end_city_treasure": "minecraft:the_end",
    "minecraft:archaeology/desert_pyramid": "minecraft:overworld",
    "minecraft:archaeology/desert_well": "minecraft:overworld",
    "minecraft:archaeology/ocean_ruin_cold": "minecraft:overworld",
    "minecraft:archaeology/ocean_ruin_warm": "minecraft:overworld",
    "minecraft:archaeology/trail_ruins_common": "minecraft:overworld",
    "minecraft:archaeology/trail_ruins_rare": "minecraft:overworld",
    # the Aether builds its three dungeons by code (CODE_STRUCTURES); their chests and the reward chest behind the boss
    "aether:chests/dungeon/bronze/bronze_dungeon": "aether:the_aether",
    "aether:chests/dungeon/bronze/bronze_dungeon_reward": "aether:the_aether",
    "aether:chests/dungeon/silver/silver_dungeon": "aether:the_aether",
    "aether:chests/dungeon/silver/silver_dungeon_reward": "aether:the_aether",
    "aether:chests/dungeon/gold/gold_dungeon": "aether:the_aether",
    "aether:chests/dungeon/gold/gold_dungeon_reward": "aether:the_aether",
}

# Structures whose pieces are built by code (no structure file names their blocks): what stands in them,
# blocks by their id and mobs with "mob:". The bosses are the ones the mods' books and names give.
CODE_STRUCTURES = {
    "malum:weeping_well": ["malum:void_conduit", "malum:primordial_soup", "malum:weeping_well_center", "malum:weeping_well_side",
                           "malum:weeping_well_corner", "malum:weeping_well_column", "malum:weeping_well_flagstone"],
    "aether:bronze_dungeon": [MOB + "aether:slider", "aether:carved_stone", "aether:sentry_stone"],
    "aether:silver_dungeon": [MOB + "aether:valkyrie_queen", MOB + "aether:valkyrie", "aether:angelic_stone", "aether:light_angelic_stone"],
    "aether:gold_dungeon": [MOB + "aether:sun_spirit", "aether:hellfire_stone", "aether:light_hellfire_stone"],
    "cataclysm:burning_arena": [MOB + "cataclysm:ignis"],
    "cataclysm:sunken_city": [MOB + "cataclysm:the_leviathan"],
    "cataclysm:cursed_pyramid": [MOB + "cataclysm:ancient_remnant"],
    "cataclysm:ruined_citadel": [MOB + "cataclysm:ender_guardian"],
}

RULES = [
    # --- entering a dimension ---
    ("travel:minecraft:the_nether", "travel", [], ["minecraft:obsidian", "minecraft:flint_and_steel|minecraft:fire_charge"], [NETHER],
     "a portal of obsidian, lit"),
    ("travel:minecraft:the_end", "travel", [("minecraft:ender_eye", 12)], [OVERWORLD], [END], "eyes of ender in a stronghold's portal"),
    ("travel:aether:the_aether", "travel", [], ["minecraft:glowstone", "minecraft:water_bucket"], [DIM + "aether:the_aether"],
     "a portal of glowstone, filled with water"),
    ("travel:undergarden:undergarden", "travel", [], ["#minecraft:stone_bricks", "undergarden:catalyst"], [DIM + "undergarden:undergarden"],
     "a portal of stone bricks, lit with the catalyst"),
    ("travel:deeperdarker:otherside", "travel", [], ["minecraft:reinforced_deepslate", "deeperdarker:heart_of_the_deep"],
     [DIM + "deeperdarker:otherside"], "the frame of an ancient city, opened with the heart of the deep"),

    ("travel:eternal_starlight:starlight", "travel", [], [OVERWORLD], [DIM + "eternal_starlight:starlight"],
     "the portal ruins stand in the overworld; their gatekeeper hands out the orb that lights the portal"),

    # --- the world ---
    ("mechanic:stone_from_lava", "mechanic", [], [FLUID + "minecraft:water", FLUID + "minecraft:lava"],
     ["minecraft:cobblestone", "minecraft:stone", "minecraft:obsidian"], "lava meets water"),
    ("mechanic:basalt", "mechanic", [], [FLUID + "minecraft:lava", "minecraft:blue_ice", "minecraft:soul_soil"], ["minecraft:basalt"],
     "lava flows over soul soil next to blue ice"),
    ("mechanic:water_bottle", "mechanic", ["minecraft:glass_bottle"], [FLUID + "minecraft:water"], ["minecraft:potion"], "a bottle filled with water"),
    ("mechanic:mud", "mechanic", ["#minecraft:convertable_to_mud"], ["minecraft:potion"], ["minecraft:mud"], "a water bottle on dirt"),
    ("mechanic:bee_nest", "mechanic", [], [OVERWORLD], [BLOCK + "minecraft:bee_nest", MOB + "minecraft:bee"],
     "nests hang on trees that world generation grows; the tree decorator names no block"),
    ("mechanic:honey_bottle", "mechanic", ["minecraft:glass_bottle"], [BLOCK + "minecraft:bee_nest|" + BLOCK + "minecraft:beehive", MOB + "minecraft:bee"],
     ["minecraft:honey_bottle"], "a full hive"),
    ("mechanic:honeycomb", "mechanic", [], [BLOCK + "minecraft:bee_nest|" + BLOCK + "minecraft:beehive", MOB + "minecraft:bee", "minecraft:shears"],
     ["minecraft:honeycomb"], "a full hive, sheared"),
    ("mechanic:milk", "mechanic", ["minecraft:bucket"], [MOB + "minecraft:cow|" + MOB + "minecraft:mooshroom|" + MOB + "minecraft:goat"],
     ["minecraft:milk_bucket"], "milking"),
    ("mechanic:carved_pumpkin", "mechanic", ["minecraft:pumpkin"], ["minecraft:shears"], ["minecraft:carved_pumpkin", "minecraft:pumpkin_seeds"],
     "shears on a pumpkin"),
    ("mechanic:wool", "mechanic", [], [MOB + "minecraft:sheep", "minecraft:shears"], ["minecraft:white_wool"], "shearing"),
    ("mechanic:powder_snow", "mechanic", ["minecraft:bucket"], [BLOCK + "minecraft:powder_snow"], ["minecraft:powder_snow_bucket"],
     "a bucket on powder snow"),
    ("mechanic:anvil_wear", "mechanic", ["minecraft:anvil"], [], ["minecraft:chipped_anvil", "minecraft:damaged_anvil"], "an anvil wears with use"),
    ("mechanic:enchanted_book", "mechanic", ["minecraft:book", "minecraft:lapis_lazuli"], ["minecraft:enchanting_table"], ["minecraft:enchanted_book"],
     "enchanting a book"),
    ("mechanic:splash_potion", "mechanic", ["minecraft:potion", "minecraft:gunpowder"], ["minecraft:brewing_stand"], ["minecraft:splash_potion"], "brewing"),
    ("mechanic:lingering_potion", "mechanic", ["minecraft:splash_potion", "minecraft:dragon_breath"], ["minecraft:brewing_stand"],
     ["minecraft:lingering_potion"], "brewing"),
    ("mechanic:filled_map", "mechanic", ["minecraft:map"], [], ["minecraft:filled_map"], "a map, opened"),
    ("mechanic:written_book", "mechanic", ["minecraft:writable_book"], [], ["minecraft:written_book"], "a book, signed"),

    # --- mobs no biome list spawns ---
    ("mechanic:villagers", "spawn", [], [OVERWORLD],
     [MOB + "minecraft:villager", MOB + "minecraft:wandering_trader", MOB + "minecraft:iron_golem", MOB + "minecraft:pillager",
      MOB + "minecraft:vindicator", MOB + "minecraft:evoker", MOB + "minecraft:ravager", MOB + "minecraft:witch", MOB + "minecraft:vex",
      MOB + "minecraft:cat", MOB + "minecraft:zombie_villager"],
     "villages, the wandering trader, patrols and raids"),
    ("mechanic:deep_overworld", "spawn", [], [OVERWORLD], [MOB + "minecraft:warden", MOB + "minecraft:elder_guardian", MOB + "minecraft:guardian",
                                                           MOB + "minecraft:silverfish", MOB + "minecraft:breeze", MOB + "minecraft:bogged"],
     "ancient cities, ocean monuments, strongholds, trial chambers"),
    ("mechanic:end_mobs", "spawn", [], [END], [MOB + "minecraft:ender_dragon", MOB + "minecraft:shulker", MOB + "minecraft:endermite"],
     "the dragon and the end cities"),
    ("mechanic:wither", "spawn", [("minecraft:wither_skeleton_skull", 3), ("minecraft:soul_sand|minecraft:soul_soil", 4)], [], [MOB + "minecraft:wither"],
     "built from skulls and soul sand"),
    ("mechanic:snow_golem", "spawn", [("minecraft:snow_block", 2), "minecraft:carved_pumpkin"], [], [MOB + "minecraft:snow_golem"], "built"),
    ("mechanic:dragon_egg", "mechanic", [], [MOB + "minecraft:ender_dragon"], ["minecraft:dragon_egg"], "the first dragon leaves an egg"),
    ("mechanic:dragon_breath", "mechanic", ["minecraft:glass_bottle"], [MOB + "minecraft:ender_dragon"], ["minecraft:dragon_breath"],
     "a bottle in the dragon's breath"),
    ("mechanic:mob_heads", "mechanic", [], [MOB + "minecraft:creeper"],
     ["minecraft:zombie_head", "minecraft:skeleton_skull", "minecraft:creeper_head", "minecraft:piglin_head"], "a charged creeper's blast"),

    # --- mods (from the pack's earlier progression check, tools/check_progression.py) ---
    ("mechanic:create_blaze_burner", "mechanic", ["create:empty_blaze_burner"], [MOB + "minecraft:blaze"], ["create:blaze_burner"],
     "an empty burner catches a blaze"),
    ("mechanic:mekanism_antimatter", "mechanic", [CHEM + "mekanism:polonium"], ["mekanism:sps_casing", "mekanism:sps_port", "mekanism:supercharged_coil"],
     [CHEM + "mekanism:antimatter"], "the supercritical phase shifter"),
    ("mechanic:mekanism_nuclear_waste", "mechanic", [CHEM + "mekanism:fissile_fuel"],
     ["mekanismgenerators:fission_reactor_casing", "mekanismgenerators:fission_fuel_assembly", "mekanismgenerators:control_rod_assembly"],
     [CHEM + "mekanism:nuclear_waste"], "the fission reactor"),
    ("mechanic:hexerei_blood", "mechanic", ["hexerei:blood_sigil"], ["hexerei:mixing_cauldron"], [FLUID + "hexerei:blood_fluid"], "a blood sigil in the cauldron"),
    ("mechanic:apotheosis_gem_dust", "mechanic", ["apotheosis:gem"], ["minecraft:anvil|minecraft:chipped_anvil|minecraft:damaged_anvil"],
     ["apotheosis:gem_dust"], "an anvil falls on a gem"),
    ("mechanic:naturesaura_aura_bottle", "mechanic", ["naturesaura:bottle_two_the_rebottling"], [], ["naturesaura:aura_bottle"],
     "an empty aura bottle used in the open air fills with the aura of the place"),
    ("mechanic:ae2_matter_condenser", "mechanic", ["minecraft:cobblestone"], ["ae2:condenser"], ["ae2:matter_ball", "ae2:singularity"],
     "the matter condenser turns anything into matter balls and singularities"),
    ("mechanic:ae2_meteorite", "world", [], [OVERWORLD],
     [BLOCK + "ae2:sky_stone_block", BLOCK + "ae2:mysterious_cube", BLOCK + "ae2:flawless_budding_quartz", BLOCK + "ae2:flawed_budding_quartz",
      BLOCK + "ae2:chipped_budding_quartz", BLOCK + "ae2:damaged_budding_quartz", BLOCK + "ae2:quartz_block"],
     "meteorites are built by code, the dump has no file of them"),
    ("mechanic:ae2_buds", "mechanic", [],
     [BLOCK + "ae2:flawless_budding_quartz|" + BLOCK + "ae2:flawed_budding_quartz|" + BLOCK + "ae2:chipped_budding_quartz|" + BLOCK + "ae2:damaged_budding_quartz"],
     [BLOCK + "ae2:quartz_cluster", BLOCK + "ae2:small_quartz_bud", BLOCK + "ae2:medium_quartz_bud", BLOCK + "ae2:large_quartz_bud"],
     "buds grow on budding quartz"),
    ("mechanic:extendedae_entro_budding", "mechanic", ["extendedae:entro_seed"], ["ae2:fluix_block"],
     [BLOCK + "extendedae:entro_budding_fully", BLOCK + "extendedae:entro_budding_mostly", BLOCK + "extendedae:entro_budding_half",
      BLOCK + "extendedae:entro_budding_hardly"], "an entro seed used on a fluix block (the mod's own description)"),
    ("mechanic:extendedae_entro_buds", "mechanic", [], [BLOCK + "extendedae:entro_budding_fully|" + BLOCK + "extendedae:entro_budding_mostly"],
     [BLOCK + "extendedae:entro_cluster", BLOCK + "extendedae:entro_cluster_small", BLOCK + "extendedae:entro_cluster_medium",
      BLOCK + "extendedae:entro_cluster_large"], "buds grow on budding entroized fluix"),
    ("mechanic:apotheosis_gems", "mechanic", [], [OVERWORLD], ["apotheosis:gem"],
     "gems drop from mobs and lie in chests through a loot modifier that names no item"),
    ("mechanic:malum_spirits", "mechanic", [], ["malum:crude_scythe|malum:soul_stained_steel_scythe"],
     ["malum:sacred_spirit", "malum:wicked_spirit", "malum:arcane_spirit", "malum:eldritch_spirit", "malum:aerial_spirit", "malum:aqueous_spirit",
      "malum:earthen_spirit", "malum:infernal_spirit"],
     "a mob killed with a scythe leaves its spirits; which mob leaves which is in the mod's own files, not in the dump, so every kind is taken as there"),
    ("mechanic:draconic_dragon_heart", "mechanic", [], [MOB + "minecraft:ender_dragon"], ["draconicevolution:dragon_heart"],
     "Draconic Evolution lets the dragon drop its heart, by code"),
    ("mechanic:forbidden_arcanus_edelwood", "grow", [], [BLOCK + "forbidden_arcanus:growing_edelwood"],
     [BLOCK + "forbidden_arcanus:edelwood_log", BLOCK + "forbidden_arcanus:carved_edelwood_log", BLOCK + "forbidden_arcanus:edelwood_branch"],
     "growing edelwood grows the feature forbidden_arcanus:edelwood, whose blocks are named in its code (EdelwoodFeature), not in data"),
    ("mechanic:ars_nouveau_chimera", "spawn", ["ars_nouveau:wilden_horn", "ars_nouveau:wilden_spike", "ars_nouveau:wilden_wing"],
     ["ars_nouveau:ritual_wilden_summon", "ars_nouveau:ritual_brazier"], [MOB + "ars_nouveau:wilden_boss"],
     "the ritual of wilden summoning takes a horn, a spike and a wing (RitualWildenSummoning)"),
    ("mechanic:ars_nouveau_wilden_tribute", "kill", [], [MOB + "ars_nouveau:wilden_boss"], ["ars_nouveau:wilden_tribute"],
     "the wilden chimera drops its tribute by code"),
    ("mechanic:botania_diluted_ender_essence", "mechanic", ["botania:alfglass_flask"],
     ["botania:pure_daisy|botania:floating_pure_daisy", "minecraft:end_stone"], ["botania:diluted_ender_essence"],
     "end stone purified by the pure daisy leaves a cloud that a flask catches (the lexicon's page on ender essence)"),
    ("mechanic:botania_pure_ender_essence", "mechanic", ["botania:alfglass_flask"],
     ["botania:vinculotus|botania:floating_vinculotus", MOB + "minecraft:enderman"], ["botania:pure_ender_essence"],
     "the vinculotus strips an enderman of its essence, a flask catches the cloud (the lexicon's page on ender essence)"),
    ("mechanic:mysticalagriculture_cognizant_dust", "kill", [],
     [MOB + "minecraft:wither|" + MOB + "minecraft:ender_dragon",
      "mysticalagriculture:inferium_sword|mysticalagriculture:prudentium_sword|mysticalagriculture:tertium_sword|"
      "mysticalagriculture:imperium_sword|mysticalagriculture:supremium_sword"],
     ["mysticalagriculture:cognizant_dust"],
     "the wither and the dragon drop it when killed with an essence weapon enchanted with Mystical Enlightenment (the mod's guide)"),
    ("mechanic:mysticalagriculture_soulium_ore", "world", [], [BLOCK + "mysticalagriculture:soulstone"], [BLOCK + "mysticalagriculture:soulium_ore"],
     "soulium ore lies in the soulstone veins of the nether (the mod's guide; its feature places it by code)"),
    ("mechanic:naturesaura_birth_spirit", "mechanic", [],
     [MOB + "minecraft:cow|" + MOB + "minecraft:sheep|" + MOB + "minecraft:pig|" + MOB + "minecraft:chicken", "naturesaura:aura_bottle"],
     ["naturesaura:birth_spirit"],
     "animals bred where there is an excess of aura leave spirits of birthing (the mod's book); the bottle stands for having aura to spare"),
    # Industrial Foregoing's machines that make fluids by code (the mod's book)
    ("mechanic:if_slaughter", "mechanic", [], ["industrialforegoing:mob_slaughter_factory", MOB + "minecraft:cow|" + MOB + "minecraft:zombie"],
     [FLUID + "industrialforegoing:meat", FLUID + "industrialforegoing:pink_slime"], "the slaughter factory grinds mobs into meat and some pink slime"),
    ("mechanic:if_sewer", "mechanic", [], ["industrialforegoing:sewer", MOB + "minecraft:cow|" + MOB + "minecraft:pig"],
     [FLUID + "industrialforegoing:sewage"], "the sewer collects sewage from the animals above it"),
    ("mechanic:if_plant_gatherer", "mechanic", [], ["industrialforegoing:plant_gatherer", BLOCK + "minecraft:wheat"],
     [FLUID + "industrialforegoing:sludge"], "the plant gatherer leaves sludge when it harvests"),
    ("mechanic:draconic_chaos_islands", "world", [], [END], [MOB + "draconicevolution:draconic_guardian", BLOCK + "draconicevolution:chaos_crystal"],
     "Draconic Evolution builds the chaos islands of the outer end by its own code"),
    ("mechanic:draconic_chaos_shard", "mechanic", [], [BLOCK + "draconicevolution:chaos_crystal", MOB + "draconicevolution:draconic_guardian"],
     ["draconicevolution:chaos_shard"], "the chaos crystal breaks into shards once its guardian is dead (by code; its loot table is empty)"),
    ("mechanic:firework_star", "mechanic", ["minecraft:gunpowder", "#c:dyes"], [], ["minecraft:firework_star"],
     "a firework star, a crafting recipe made by code"),
    ("mechanic:aquaculture_fillet", "mechanic", ["#minecraft:fishes"],
     ["aquaculture:wooden_fillet_knife|aquaculture:stone_fillet_knife|aquaculture:iron_fillet_knife|aquaculture:gold_fillet_knife|"
      "aquaculture:diamond_fillet_knife|aquaculture:neptunium_fillet_knife"],
     ["aquaculture:fish_fillet_raw"], "a fish cut with a fillet knife, a crafting recipe made by code"),
    ("mechanic:evilcraft_blood", "mechanic", [], ["evilcraft:blood_extractor", MOB + "minecraft:zombie|" + MOB + "minecraft:cow"],
     [FLUID + "evilcraft:blood"], "the blood extractor fills when its bearer slays mobs (its tooltip)"),
    ("mechanic:evilcraft_blood_stain", "mechanic", [], ["evilcraft:sanguinary_pedestal_0|evilcraft:sanguinary_pedestal_1",
                                                        MOB + "minecraft:zombie|" + MOB + "minecraft:cow"],
     [FLUID + "evilcraft:blood"], "mobs falling to death leave blood stains, the sanguinary pedestal drains them (its tooltip)"),
    ("mechanic:botania_gaia_guardian", "spawn", ["botania:terrasteel_ingot"],
     [("botania:gaia_pylon", 8), "minecraft:beacon"], [MOB + "botania:gaia_guardian"],
     "a terrasteel ingot on an active beacon ringed by eight gaia pylons calls the guardian (the lexicon)"),
    ("mechanic:evilcraft_dark_power_gem", "mechanic", ["evilcraft:dark_gem", FLUID + "evilcraft:blood"], [], ["evilcraft:dark_power_gem"],
     "a dark gem thrown into blood"),

    # --- read from the mods' jars: things their code makes that no recipe or loot table names ---
    ("mechanic:forbidden_arcanus_forge", "mechanic", ["forbidden_arcanus:mundabitur_dust"],
     ["minecraft:smithing_table", "forbidden_arcanus:polished_darkstone", "forbidden_arcanus:gilded_chiseled_polished_darkstone",
      "forbidden_arcanus:chiseled_arcane_polished_darkstone", "forbidden_arcanus:darkstone_pedestal|forbidden_arcanus:magnetized_darkstone_pedestal"],
     [BLOCK + "forbidden_arcanus:hephaestus_forge_tier_1"],
     "mundabitur dust on a smithing table set in polished darkstone with gilded and arcane chiseled darkstone and pedestals around "
     "(MundabiturInteractions, ModBlockPatterns.HEPHAESTUS_PATTERN)"),
    ("mechanic:forbidden_arcanus_soul_extractor", "mechanic", [], ["forbidden_arcanus:soul_extractor", BLOCK + "minecraft:soul_sand"],
     [BLOCK + "forbidden_arcanus:soulless_sand", "forbidden_arcanus:soul"], "the soul extractor draws a soul out of soul sand (SoulExtractorItem)"),
    ("mechanic:forbidden_arcanus_skull_cracks", "mechanic", ["forbidden_arcanus:obsidian_skull"], [],
     ["forbidden_arcanus:cracked_obsidian_skull"], "an obsidian skull worn on the head cracks with time (ObsidianSkullItem.NEXT_SKULL_STAGE)"),
    ("mechanic:forbidden_arcanus_skull_fragments", "mechanic", ["forbidden_arcanus:cracked_obsidian_skull"], [],
     ["forbidden_arcanus:fragmented_obsidian_skull"], "a cracked obsidian skull worn on the head breaks further (ObsidianSkullItem.NEXT_SKULL_STAGE)"),
    ("mechanic:forbidden_arcanus_skull_fades", "mechanic", ["forbidden_arcanus:fragmented_obsidian_skull"], [],
     ["forbidden_arcanus:fading_obsidian_skull"], "a fragmented obsidian skull worn on the head fades (ObsidianSkullItem.NEXT_SKULL_STAGE)"),
    ("mechanic:powah_player_aerial_pearl", "mechanic", ["powah:aerial_pearl"], [MOB + "minecraft:zombie|" + MOB + "minecraft:husk"],
     ["powah:player_aerial_pearl"], "an aerial pearl used on a zombie or husk (the mod's info page, AerialPearlItem)"),
    ("mechanic:powah_binding_card_dim", "mechanic", ["powah:binding_card"], [MOB + "minecraft:enderman|" + MOB + "minecraft:endermite"],
     ["powah:binding_card_dim"], "a binding card used on an enderman or endermite (the mod's info page, BindingCardItem)"),
    ("mechanic:powah_lens_of_ender", "mechanic", ["powah:photoelectric_pane"], [MOB + "minecraft:enderman|" + MOB + "minecraft:endermite"],
     ["powah:lens_of_ender"], "a photoelectric pane used on an enderman or endermite (the mod's info page)"),
    ("mechanic:if_sewage_composter", "mechanic", [FLUID + "industrialforegoing:sewage"], ["industrialforegoing:sewage_composter"],
     ["industrialforegoing:fertilizer"], "the sewage composter turns sewage into fertilizer (SewageComposterTile)"),
    ("mechanic:if_latex_processing", "mechanic", [FLUID + "industrialforegoing:latex", FLUID + "minecraft:water"],
     ["industrialforegoing:latex_processing_unit"], ["industrialforegoing:dryrubber"],
     "the latex processing unit turns latex and water into dry rubber (LatexProcessingUnitTile)"),
    ("mechanic:mekmm_unstable_dimensional_gas", "mechanic", [], ["mekmm:ambient_gas_collector"], [CHEM + "mekmm:unstable_dimensional_gas"],
     "the ambient gas collector gathers it with open sky above (the mod's info page)"),
    ("mechanic:pneumaticcraft_empty_spawner", "mechanic", [], ["pneumaticcraft:spawner_extractor", BLOCK + "minecraft:spawner"],
     [BLOCK + "pneumaticcraft:empty_spawner"], "a spawner extractor guts a spawner (the block's tooltip)"),
    ("mechanic:pneumaticcraft_tag_filter", "mechanic", ["minecraft:paper"], ["pneumaticcraft:tag_workbench"], ["pneumaticcraft:tag_filter"],
     "written in the tag workbench (the item's tooltip)"),
    ("mechanic:pneumaticcraft_etching", "mechanic", ["pneumaticcraft:empty_pcb"],
     ["pneumaticcraft:uv_light_box", "pneumaticcraft:etching_tank", FLUID + "pneumaticcraft:etching_acid"],
     ["pneumaticcraft:unassembled_pcb", "pneumaticcraft:failed_pcb"],
     "an empty PCB exposed in the UV light box and etched in the tank, the acid used up slowly (EtchingTankBlockEntity, EmptyPCBItem)"),
    ("mechanic:undergarden_gwibling_bucket", "mechanic", ["minecraft:water_bucket"], [MOB + "undergarden:gwibling"],
     ["undergarden:gwibling_bucket"], "a gwibling caught in a bucket of water (the mod's advancement)"),
    ("mechanic:undergarden_cloggrum_battleaxe", "kill", [], [MOB + "undergarden:forgotten"], ["undergarden:cloggrum_battleaxe"],
     "a forgotten carrying one drops it (the mod's advancement)"),
    ("mechanic:ars_nouveau_bookwyrm_charm", "mechanic", ["minecraft:writable_book"], ["ars_nouveau:ritual_awakening", "ars_nouveau:ritual_brazier"],
     ["ars_nouveau:bookwyrm_charm"], "the ritual of awakening augmented with a book and quill (the item's tooltip)"),
    ("mechanic:ars_nouveau_scryer_scroll", "mechanic", ["ars_nouveau:blank_parchment"], ["ars_nouveau:scryers_crystal"],
     ["ars_nouveau:scryer_scroll"], "blank parchment used on a scryer's crystal (the mod's book)"),
    ("mechanic:ars_nouveau_spell_parchment", "mechanic", ["ars_nouveau:blank_parchment"], ["ars_nouveau:scribes_table"],
     ["ars_nouveau:spell_parchment"], "a spell written on blank parchment at the scribe's table"),
    ("mechanic:enderio_enderman_head", "kill", [], [MOB + "minecraft:enderman", "enderio:dark_steel_sword"], ["enderio:enderman_head"],
     "an enderman killed with the dark steel sword can drop its head (DarkSteelSwordItem)"),
    ("mechanic:evilcraft_broom", "mechanic", [("evilcraft:broom_part", 3)], [], ["evilcraft:broom"],
     "a rod, a brush and a cap combined in a grid, a crafting recipe made by code (the mod's book)"),
    ("mechanic:immersiveengineering_coresample", "mechanic", [], ["immersiveengineering:sample_drill"], ["immersiveengineering:coresample"],
     "the core sample drill brings up a sample"),
    ("mechanic:productivebees_gene_bottle", "mechanic", ["minecraft:glass_bottle"], ["productivebees:bottler", MOB + "minecraft:bee"],
     ["productivebees:gene_bottle"], "a bee squashed in the bottler over a glass bottle (BottlerBlockEntity)"),
    ("mechanic:productivebees_gene", "mechanic", ["productivebees:gene_bottle"],
     ["productivebees:centrifuge|productivebees:powered_centrifuge|productivebees:heated_centrifuge"], ["productivebees:gene"],
     "a gene bottle spun in a centrifuge gives genes (CentrifugeBlockEntity, the item's tooltip)"),
    ("mechanic:deeperdarker_code_features", "world", [], [DIM + "deeperdarker:otherside"],
     [BLOCK + "deeperdarker:porous_sculk_gleam", BLOCK + "deeperdarker:ice_lily"],
     "features of the mod's own type place them (SculkGleamFeature, OthersidePoolFeature)"),
    ("mechanic:deeperdarker_gleam_gel", "mechanic", [], ["minecraft:shears", BLOCK + "deeperdarker:porous_sculk_gleam"], ["deeperdarker:gleam_gel"],
     "porous sculk gleam scraped with shears (PorousSculkGleamBlock)"),
    ("mechanic:justdirethings_time_buds", "mechanic", [], [BLOCK + "justdirethings:time_crystal_budding_block"],
     [BLOCK + "justdirethings:time_crystal_cluster_small", BLOCK + "justdirethings:time_crystal_cluster_medium",
      BLOCK + "justdirethings:time_crystal_cluster_large", BLOCK + "justdirethings:time_crystal_cluster"],
     "time crystals grow on the budding block like amethyst"),
    ("mechanic:evilcraft_dark_temple", "world", [], [OVERWORLD], [BLOCK + "evilcraft:environmental_accumulator"],
     "dark temples stand in the overworld with an environmental accumulator on top (the block's info: found at dark temples)"),
    ("mechanic:create_connected_charged_battery", "mechanic", ["create_connected:kinetic_battery"], [], ["create_connected:charged_kinetic_battery"],
     "a kinetic battery charged by rotation"),
    ("mechanic:botania_dice_of_fate", "mechanic", ["botania:dice_of_fate"], [],
     ["botania:ring_of_thor", "botania:ring_of_loki", "botania:ring_of_odin", "botania:key_of_the_kings_law", "botania:eye_of_the_flugel"],
     "the dice of fate rolled gives one of the relics (the lexicon)"),
    ("mechanic:botania_mana_enchanter", "mechanic", ["minecraft:lapis_block"],
     ["botania:wand_of_the_forest", ("botania:mana_pylon", 6), ("minecraft:obsidian", 17), ("#botania:small_mystical_flowers", 10)],
     ["botania:mana_enchanter"],
     "a lapis block in a ring of obsidian, mystical flowers and six mana pylons, struck with the wand of the forest (the lexicon)"),
    ("mechanic:naturesaura_ancient_tree", "grow", [], [BLOCK + "naturesaura:ancient_sapling"],
     [BLOCK + "naturesaura:ancient_log", BLOCK + "naturesaura:ancient_leaves"], "the ancient sapling grows into an ancient tree by code"),
    ("mechanic:forbidden_arcanus_edelwood_water", "mechanic", ["forbidden_arcanus:edelwood_bucket"], [FLUID + "minecraft:water"],
     ["forbidden_arcanus:edelwood_water_bucket"], "an edelwood bucket filled like a bucket (CapacityBucketItem)"),
    ("mechanic:forbidden_arcanus_edelwood_lava", "mechanic", ["forbidden_arcanus:edelwood_bucket"], [FLUID + "minecraft:lava"],
     ["forbidden_arcanus:edelwood_lava_bucket"], "an edelwood bucket filled like a bucket (CapacityBucketItem)"),
    ("mechanic:forbidden_arcanus_edelwood_milk", "mechanic", ["forbidden_arcanus:edelwood_bucket"], [MOB + "minecraft:cow|" + MOB + "minecraft:goat"],
     ["forbidden_arcanus:edelwood_milk_bucket"], "an edelwood bucket used on a cow (CapacityMilkBucketItem)"),
    ("mechanic:forbidden_arcanus_edelwood_snow", "mechanic", ["forbidden_arcanus:edelwood_bucket"], [BLOCK + "minecraft:powder_snow"],
     ["forbidden_arcanus:edelwood_powder_snow_bucket"], "an edelwood bucket used on powder snow (SolidCapacityBucketItem)"),
    ("mechanic:evilcraft_blood_dries", "mechanic", [], [FLUID + "evilcraft:blood"], [BLOCK + "evilcraft:hardened_blood"],
     "blood set down dries out in a dry place (the mod's book, BlockFluidBlood)"),
    ("mechanic:evilcraft_hardened_blood_shard", "mechanic", [], [BLOCK + "evilcraft:hardened_blood", "minecraft:flint_and_steel"],
     ["evilcraft:hardened_blood_shard"], "hardened blood broken with flint and steel (the item's info)"),
    ("mechanic:mysticalagradditions_withering_soul", "kill", [], [MOB + "minecraft:wither"], ["mysticalagradditions:withering_soul"],
     "dropped by the wither (the mod's info page)"),
    ("mechanic:mysticalagradditions_dragon_scale", "kill", [], [MOB + "minecraft:ender_dragon"], ["mysticalagradditions:dragon_scale"],
     "dropped by the ender dragon (the mod's info page)"),
    ("mechanic:mysticalagriculture_fertilized_essence", "mechanic", [],
     [BLOCK + "mysticalagriculture:stone_crop|" + BLOCK + "mysticalagriculture:dirt_crop|" + BLOCK + "mysticalagriculture:wood_crop|"
      + BLOCK + "mysticalagriculture:water_crop|" + BLOCK + "mysticalagriculture:air_crop|" + BLOCK + "mysticalagriculture:fire_crop|"
      + BLOCK + "mysticalagriculture:earth_crop|" + BLOCK + "mysticalagriculture:coal_crop|" + BLOCK + "mysticalagriculture:iron_crop"],
     ["mysticalagriculture:fertilized_essence"], "resource crops but inferium drop it now and then (the mod's book)"),
    ("mechanic:silentgear_crude_alloy", "mechanic", [("#c:ingots", 2)], ["silentgear:crude_mixer"], ["silentgear:crude_alloy"],
     "the crude mixer mixes any two materials (the mod's book)"),
    ("mechanic:fluxnetworks_flux_dust", "mechanic", ["minecraft:redstone"], [BLOCK + "minecraft:bedrock", "minecraft:obsidian"],
     ["fluxnetworks:flux_dust"], "redstone compressed with bedrock and obsidian (the item's tooltip)"),
    ("mechanic:ars_nouveau_amethyst_golem", "mechanic", [], ["ars_nouveau:ritual_awakening", "ars_nouveau:ritual_brazier",
                                                            BLOCK + "minecraft:budding_amethyst"],
     [MOB + "ars_nouveau:amethyst_golem", "ars_nouveau:amethyst_golem_charm"],
     "the ritual of awakening wakes an amethyst golem out of budding amethyst; dispelled, it leaves its charm (the mod's book)"),
    ("mechanic:undergarden_carved_gloomgourd", "mechanic", ["undergarden:gloomgourd"], ["minecraft:shears"],
     ["undergarden:carved_gloomgourd", "undergarden:gloomgourd_seeds"], "shears on a gloomgourd, like a pumpkin (GloomgourdBlock)"),
    ("mechanic:forbidden_arcanus_black_hole", "mechanic", ["forbidden_arcanus:dark_matter", "forbidden_arcanus:corrupti_dust"], [],
     [BLOCK + "forbidden_arcanus:black_hole"], "dark matter thrown down next to corrupti dust opens a black hole (DarkMatterItem)"),
    ("mechanic:forbidden_arcanus_xpetrified_orb", "mechanic", [], [BLOCK + "forbidden_arcanus:black_hole", MOB + "minecraft:zombie"],
     ["forbidden_arcanus:xpetrified_orb"], "the black hole draws experience orbs in and turns them into xpetrified orbs (BlackHoleBlockEntity)"),
    ("mechanic:powergrid_circuit_schematic", "mechanic", ["create:empty_schematic"], ["powergrid:circuit_design_table"],
     ["powergrid:circuit_schematic"], "a design written onto an empty schematic at the circuit design table (CircuitDesignCategory)"),
    ("mechanic:ae2_facade", "mechanic", ["ae2:cable_anchor", "#c:stones"], [], ["ae2:facade"],
     "a cable anchor and a block in a grid, a crafting recipe made by code (ae2:special/facade)"),
    ("mechanic:mahoutsukai_mystic_staff", "mechanic", [], ["mahoutsukai:scroll_mystic_staff"], ["mahoutsukai:mystic_staff"],
     "the scroll of the mystic staff summons it for mana (MysticStaffSpellScroll)"),
] + [
    # the weapons a spell makes out of what it is cast with (MahouWeaponEmiRecipe)
    ("mechanic:mahoutsukai_" + out.split(":")[1], "mechanic", ins, [scroll], [out], "made by casting the scroll (the mod's EMI page)")
    for scroll, ins, out in (
        ("mahoutsukai:scroll_presence_concealment", ["mahoutsukai:dagger"], "mahoutsukai:theripper"),
        ("mahoutsukai:scroll_treasury_projection", [], "mahoutsukai:treasury_projection_gauntlet"),
        ("mahoutsukai:scroll_spatial_disorientation", [], "mahoutsukai:spatial_disorientation_staff"),
        ("mahoutsukai:scroll_proximity_projection", [], "mahoutsukai:proximity_projection_keys"),
        ("mahoutsukai:scroll_probability_alter", [], "mahoutsukai:rule_breaker"),
        ("mahoutsukai:scroll_weapon_shooter", [], "mahoutsukai:weapon_projectile_bow"),
        ("mahoutsukai:scroll_strengthening", ["minecraft:stick"], "mahoutsukai:staff_emrys"),
    )
] + [
    ("mechanic:occultism_bound_book_" + s, "mechanic", ["occultism:book_of_binding_" + s, "occultism:dictionary_of_spirits"], [],
     ["occultism:book_of_binding_bound_" + s], "binding a book, a crafting recipe made by code")
    for s in ("foliot", "djinni", "afrit", "marid")
]


# Items that are no finding when nothing gives them: not meant to be had, checked in the mods' jars. The report sets
# them aside with the reason instead of listing them as holes; a pattern matches the whole id.
NOT_MEANT = [
    (r"immersiveengineering:(advanced_blast_furnace|alloy_smelter|arc_furnace|assembler|auto_workbench|blast_furnace|bottling_machine|"
     r"bucket_wheel|coke_oven|crusher|diesel_generator|excavator|fermenter|lightning_rod|metal_press|mixer|refinery|sawmill|silo|"
     r"squeezer|tank)", "the formed block of a multiblock"),
    (r"immersiveengineering:fake_icon_.*|theurgy:.*_icon", "an icon of a guide or a recipe viewer"),
    (r"ae2:(cable_bus|matrix_frame|paint|wrapped_generic_stack)|integrateddynamics:invisible_light|integratedtunnels:dummy_pickaxe|"
     r"productivebees:invisible_redstone_block|evilcraft:invisible_redstone|mekanism:bounding_block|draconicevolution:structure_block|"
     r"nuclearcraft:.*_proxy|nuclearcraft:dummy_turbine_blade|quarryplus:(frame|soft_block)",
     "a block or item a machine or mod uses inside, not a thing to hold"),
    (r"aether:(boss_doorway|treasure_doorway|locked|trapped)_.*|aether:chest_mimic|aether:aether_portal_frame|malum:weeping_well_.*",
     "a dungeon's or portal's own block, unbreakable or made by the dungeon"),
    (r"megacells:.*(mana|source|soul|experience)_.*|ironfurnaces:.*(allthemodium|vibranium|unobtainium).*|pneumaticcraft:thaumcraft_upgrade|"
     r"hostilenetworks:twilight_prediction|create_connected:fan_(chocolate_coating|enriched|exploding|glooming|honey_coating|purifying|"
     r"resonance|sculking|seething|soul_stripping|transmutation)_catalyst", "for a mod that is not in the pack"),
    (r"create_connected:fan_withering_catalyst", "switched off in the mod itself"),
    (r"create_connected:copycat_.*", "replaced by Copycats+, which takes Create Connected's copycats over"),
    (r"evilcraft:environmental_accumulator", "stands only in dark temples; breaking it gives its core"),
    (r".*_placeable", "the block form of an item that is set down"),
    (r"rftoolsbase:(smartwrench_select|tablet_filled)", "a mode of an item, switched in the hand"),
    # the pack's own datapack takes these ores out of world generation (kubejs/data/draconicevolution/neoforge/biome_modifier)
    (r"draconicevolution:(overworld|nether)_draconium_ore", "an ore the pack does not generate on purpose"),
]


# Where something is taken to be when nothing but its name says so: the dimension a mod is about, or a word in the path.
NAMESPACE_DIMS = {"aether": "aether:the_aether", "undergarden": "undergarden:undergarden", "deeperdarker": "deeperdarker:otherside",
                  "eternal_starlight": "eternal_starlight:starlight", "incendium": "minecraft:the_nether", "nullscape": "minecraft:the_end"}
PATH_DIMS = [(r"nether|bastion|fortress|piglin|blaze|crimson|warped|soul_sand", "minecraft:the_nether"),
             (r"end_city|the_end|(^|[/_:])end([/_]|$)|ender|shulker|chorus", "minecraft:the_end"),
             (r"otherside", "deeperdarker:otherside"), (r"aether", "aether:the_aether"), (r"undergarden", "undergarden:undergarden")]


def guess_dim(name, dims):
    ns, _, path = name.partition(":")
    if ns in NAMESPACE_DIMS and NAMESPACE_DIMS[ns] in dims:
        return NAMESPACE_DIMS[ns]
    for pattern, dim in PATH_DIMS:
        if re.search(pattern, path) and dim in dims:
            return dim
    return None


def exists(node, facts):
    if node.startswith(FLUID):
        return node[len(FLUID):] in facts.fluids
    if node.startswith(BLOCK):
        return node[len(BLOCK):] in facts.blocks
    if node.startswith(MOB):
        return node[len(MOB):] in facts.entities
    if node.startswith(DIM):
        return node[len(DIM):] in (facts.worldgen or {}).get("dimensions", {})
    if node.startswith(CHEM):
        return node[len(CHEM):] in facts.ids.get("mekanism:chemical", [])
    if node.startswith(BEE):
        return True
    return node.split("[")[0] in facts.items


def expand(alt, facts):
    if alt.startswith("#"):
        return set(facts.tag("minecraft:item", alt[1:]))
    return {alt}


# Malum's reaping data (data/malum/reaping_data/*.json in its jar, not in the dump): a mob reaped with a scythe drops these.
MALUM_REAPING = {
    "minecraft:skeleton": "malum:grim_talc", "minecraft:stray": "malum:grim_talc", "minecraft:bogged": "malum:grim_talc",
    "minecraft:wither_skeleton": "malum:grim_talc", "minecraft:zombie": "malum:rotting_essence", "minecraft:husk": "malum:rotting_essence",
    "minecraft:zombie_villager": "malum:rotting_essence", "minecraft:zombified_piglin": "malum:rotting_essence",
    "minecraft:zoglin": "malum:rotting_essence", "minecraft:enderman": "malum:warp_flux", "minecraft:ghast": "malum:astral_weave",
    "minecraft:phantom": "malum:astral_weave", "minecraft:breeze": "malum:wind_nucleus",
}
SCYTHES = "malum:crude_scythe|malum:soul_stained_steel_scythe"

# Ars Nouveau's bound scripts: the ritual of binding near the creature (the mod's book on familiars)
ARS_FAMILIARS = {
    "ars_nouveau:familiar_starbuncle": "ars_nouveau:starbuncle", "ars_nouveau:familiar_wixie": "ars_nouveau:wixie",
    "ars_nouveau:familiar_whirlisprig": "ars_nouveau:whirlisprig", "ars_nouveau:familiar_drygmy": "ars_nouveau:drygmy",
    "ars_nouveau:familiar_bookwyrm": "ars_nouveau:bookwyrm", "ars_nouveau:familiar_amethyst_golem": "ars_nouveau:amethyst_golem",
    "ars_elemental:firenando_familiar": "ars_elemental:firenando_entity", "ars_elemental:flashjack_familiar": "ars_elemental:flashjack_entity",
    "ars_elemental:siren_familiar": "ars_elemental:siren_entity",
}

# Productive Trees: a sapling grows into another species one time in twenty (mutation_info in data/productivetrees/trees.json
# of its jar, not in the dump); that tree's leaves drop its saplings
TREE_MUTATIONS = {"beech": "copper_beech", "blackthorn": "purple_blackthorn", "ipe": "white_ipe", "white_ipe": "pink_ipe",
                  "pink_ipe": "purple_ipe", "purple_crepe_myrtle": "red_crepe_myrtle", "red_crepe_myrtle": "tuscarora_crepe_myrtle",
                  "tuscarora_crepe_myrtle": "moonlight_magic_crepe_myrtle"}

COLORS = ("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue",
          "brown", "green", "red", "black")


def rules(facts, book):
    out = list(RULES)
    items = facts.items
    axes = "#minecraft:axes"
    for mob, drop in MALUM_REAPING.items():
        out.append(("reap:" + mob, "kill", [], [MOB + mob, SCYTHES], [drop],
                    "reaped with a scythe (malum's reaping_data/%s.json)" % mob.split(":")[1]))
    for src, dst in TREE_MUTATIONS.items():
        out.append(("mutate:productivetrees:" + dst, "grow", [], [BLOCK + "productivetrees:%s_sapling" % src],
                    ["productivetrees:%s_sapling" % dst], "the sapling grows into this species one time in twenty"))
    # a charm used on the ground sets its creature free (the mod's book); the creature dispelled gives the charm back
    for charm, mob in (("ars_nouveau:starbuncle_charm", "ars_nouveau:starbuncle"), ("ars_nouveau:wixie_charm", "ars_nouveau:wixie"),
                       ("ars_nouveau:whirlisprig_charm", "ars_nouveau:whirlisprig"), ("ars_nouveau:drygmy_charm", "ars_nouveau:drygmy"),
                       ("ars_nouveau:bookwyrm_charm", "ars_nouveau:bookwyrm"), ("ars_nouveau:amethyst_golem_charm", "ars_nouveau:amethyst_golem"),
                       ("ars_elemental:firenando_charm", "ars_elemental:firenando_entity"),
                       ("ars_elemental:flashjack_charm", "ars_elemental:flashjack_entity"), ("ars_elemental:siren_charm", "ars_elemental:siren_entity")):
        out.append(("charm:" + charm, "spawn", [charm], [], [MOB + mob], "a charm used sets its creature free"))
    for script, mob in ARS_FAMILIARS.items():
        out.append(("bind:" + script, "mechanic", [], ["ars_nouveau:ritual_binding", "ars_nouveau:ritual_brazier", MOB + mob], [script],
                    "the ritual of binding near the creature (the mod's book on familiars)"))
    # Mahou Tsukai: a circle drawn in one's own blood (cut with the dagger, then the draw key), three powders thrown in pick
    # the spell, a spell cloth laid on it takes the scroll (MahoujinRecipeRegistrar, KeyPressPacket, the mod's EMI pages);
    # which three powders make which spell is in code, so any powder stands for them
    powders = "|".join(i for i in items if i.startswith("mahoutsukai:powdered_"))
    for item in items:
        if item.startswith("mahoutsukai:scroll_") and powders:
            out.append(("circle:" + item, "mechanic", ["mahoutsukai:spell_cloth", (powders, 3)], ["mahoutsukai:dagger"], [item],
                        "a spell cloth on a blood circle with the spell's three powders"))
    # Immersive Engineering: a shader bag opens to a shader of its rarity; which shader has which rarity is in code
    bags = "|".join(i for i in items if i.startswith("immersiveengineering:shader_bag"))
    if bags:
        for item in items:
            if item.startswith("immersiveengineering:shader_"):
                if not item.startswith("immersiveengineering:shader_bag"):
                    out.append(("shader:" + item, "mechanic", [bags], [], [item], "a shader bag opened (any bag is taken: the rarities are in code)"))
    # Applied Energistics: a P2P tunnel takes its kind from what it is used with (the item tags p2p_attunements/<tunnel>)
    for tag in (facts.tags.get("minecraft:item") or {}):
        ns, _, path = tag.partition(":")
        if path.startswith("p2p_attunements/"):
            tunnel = "%s:%s" % (ns, path[len("p2p_attunements/"):])
            if tunnel in items and tunnel != "ae2:me_p2p_tunnel":
                out.append(("attune:" + tunnel, "mechanic", ["ae2:me_p2p_tunnel"], ["#" + tag], [tunnel], "an ME P2P tunnel attuned with " + tag))
    # patterns are encoded at a terminal from blank ones (PatternEncodingTermMenu)
    for pattern in ("ae2:crafting_pattern", "ae2:processing_pattern", "ae2:smithing_table_pattern", "ae2:stonecutting_pattern"):
        out.append(("encode:" + pattern, "mechanic", ["ae2:blank_pattern"], ["ae2:pattern_encoding_terminal"], [pattern],
                    "a blank pattern encoded at the pattern encoding terminal"))
    out.append(("encode:advanced_ae:adv_processing_pattern", "mechanic", ["ae2:processing_pattern"], ["advanced_ae:adv_pattern_encoder"],
                ["advanced_ae:adv_processing_pattern"], "a processing pattern run through the advanced pattern encoder"))
    # Create: a casing used on a shaft, cogwheel or cross connector encases it in the world (EncasingRegistry)
    for casing in ("andesite", "brass"):
        for part, base in (("encased_shaft", "create:shaft"), ("encased_cogwheel", "create:cogwheel"),
                           ("encased_large_cogwheel", "create:large_cogwheel"),
                           ("encased_cross_connector", "create_connected:cross_connector")):
            ns = base.split(":")[0]
            out.append(("encase:%s:%s_%s" % (ns, casing, part), "mechanic", [base, "create:%s_casing" % casing], [],
                        ["%s:%s_%s" % (ns, casing, part)], "a casing used on it in the world"))
    # Steam 'n' Rails: the variants of a smokestack or a headstock are picked with the cycle menu key (the blocks' tooltips)
    for item in items:
        if item.startswith("railways:") and ("smokestack_" in item or "_headstock_" in item):
            base = item
            while "_" in base.split(":")[1]:
                base = base.rsplit("_", 1)[0]
                if base in items:
                    out.append(("cycle:" + item, "mechanic", [base], [], [item], "picked with the cycle menu key"))
                    break
    # dyed in a grid by recipes made by code
    for c in COLORS:
        out.append(("dye:minecraft:%s_shulker_box" % c, "mechanic", ["minecraft:shulker_box", "minecraft:%s_dye" % c], [],
                    ["minecraft:%s_shulker_box" % c], "a shulker box dyed in a grid, a recipe made by code"))
        out.append(("dye:create:%s_toolbox" % c, "mechanic", ["create:brown_toolbox", "#c:dyes/" + c], [],
                    ["create:%s_toolbox" % c], "a toolbox dyed in a grid, a recipe made by code"))
    # Farmer's Delight: a feast set down is served into bowls (FeastBlock)
    for item in items:
        if item.startswith("farmersdelight:") and item.endswith("_block") and item[:-len("_block")] in items:
            dish = item[:-len("_block")]
            out.append(("serve:" + dish, "mechanic", ["minecraft:bowl"], [BLOCK + items[item].get("block", item)], [dish],
                        "a feast set down and served with a bowl"))
    # Malum: an impetus that wears out in the spirit crucible leaves its fractured form (data map fractured_impetus_variant)
    for d in facts.data_files:
        if d["file"].endswith("data_maps/item/fractured_impetus_variant.json") and isinstance(d.get("json"), dict):
            for src, v in (d["json"].get("values") or {}).items():
                dst = v.get("other_impetus") if isinstance(v, dict) else None
                if isinstance(dst, str) and src in items and dst in items:
                    out.append(("wear:" + src, "mechanic", [src], ["malum:spirit_crucible"], [dst], "an impetus worn out in the spirit crucible"))
    for item in items:
        ns, path = item.split(":", 1)
        # stripping a log or a stem with an axe: the game keeps the pairs in code; the names are regular
        stripped = "%s:stripped_%s" % (ns, path)
        if stripped in items:
            out.append(("strip:" + item, "mechanic", [item], [axes], [stripped], "stripped with an axe"))
        # some mods put the word in the middle (productivetrees:alder_log, alder_stripped_log)
        m = re.match(r"(.+)_(log|wood|stem|hyphae)$", path)
        if m and "%s:%s_stripped_%s" % (ns, m.group(1), m.group(2)) in items:
            out.append(("strip:" + item, "mechanic", [item], [axes], ["%s:%s_stripped_%s" % (ns, m.group(1), m.group(2))], "stripped with an axe"))
        # concrete powder hardens in water
        if path.endswith("_concrete_powder") and item[:-len("_powder")] in items:
            out.append(("harden:" + item, "mechanic", [item], [FLUID + "minecraft:water"], [item[:-len("_powder")]], "concrete powder in water"))
        # Mystical Agriculture's crops drop by code (MysticalCropBlock), the essence named like the seeds
        if ns in ("mysticalagriculture", "mysticalagradditions") and path.endswith("_seeds") and items[item].get("block"):
            base = path[:-len("_seeds")]
            for ens in ("mysticalagriculture", "mysticalagradditions"):
                if "%s:%s_essence" % (ens, base) in items:
                    out.append(("crop:" + item, "mechanic", [], [BLOCK + items[item]["block"]], ["%s:%s_essence" % (ens, base), item],
                                "the crop drops its essence and seeds by code"))
                    break
    # a growing plant (kelp, vines) puts its body block behind the head that world generation places
    for b in facts.blocks:
        if b.endswith("_plant") and b[:-len("_plant")] in facts.blocks:
            out.append(("grow:" + b, "grow", [], [BLOCK + b[:-len("_plant")]], [BLOCK + b], "the plant grows its body behind its head"))
    # NeoForge's data map of what an axe strips, where the pack has it
    for d in facts.data_files:
        if d["file"].endswith("data_maps/block/strippables.json") and isinstance(d.get("json"), dict):
            for src, v in (d["json"].get("values") or {}).items():
                dst = v.get("stripped_block") if isinstance(v, dict) else None
                if isinstance(dst, str) and src in items and dst in items and "%s:stripped_%s" % tuple(src.split(":", 1)) != dst:
                    out.append(("strip:" + src, "mechanic", [src], [axes], [dst], "stripped with an axe"))
    # copper and its like (the game keeps the chain in code, WeatheringCopper): base, exposed_, weathered_,
    # oxidized_ age one into the next, an axe scrapes one back, honeycomb waxes each and an axe takes the wax off;
    # taken where the base and its oxidized_ form are both items
    steps = ("", "exposed_", "weathered_", "oxidized_")
    for item in items:
        ns, path = item.split(":", 1)
        if "%s:oxidized_%s" % (ns, path) not in items:
            continue
        chain = [c for c in ("%s:%s%s" % (ns, st, path) for st in steps) if c in items]
        for a, b in zip(chain, chain[1:]):
            out.append(("age:" + a, "mechanic", [a], [], [b], "ages in the open"))
            out.append(("scrape:" + b, "mechanic", [b], [axes], [a], "scraped with an axe"))
        for c in chain:
            cns, cpath = c.split(":", 1)
            waxed = "%s:waxed_%s" % (cns, cpath)
            if waxed in items:
                out.append(("wax:" + c, "mechanic", [c, "minecraft:honeycomb"], [], [waxed], "waxed"))
                out.append(("unwax:" + waxed, "mechanic", [waxed], [axes], [c], "the wax scraped off with an axe"))
    # copper ages and takes wax: NeoForge's data maps name the pairs
    for d in facts.data_files:
        m = re.search(r"data_maps/block/(oxidizables|waxables)\.json$", d["file"])
        if not m or not isinstance(d.get("json"), dict):
            continue
        for src, v in (d["json"].get("values") or {}).items():
            dst = v.get("next_oxidation_stage") or v.get("waxed") if isinstance(v, dict) else None
            if isinstance(dst, str) and src in items and dst in items:
                if m.group(1) == "waxables":
                    out.append(("wax:" + src, "mechanic", [src, "minecraft:honeycomb"], [], [dst], "waxed"))
                else:
                    out.append(("age:" + src, "mechanic", [src], [], [dst], "copper ages in the open"))
    return out
