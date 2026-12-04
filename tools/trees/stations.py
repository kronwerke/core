"""What must stand there for a recipe type to run: the machine, its parts, a catalyst block.

The game has no list of this on a server (the recipe viewers know it only on a client), so
this table is written by hand, mod by mod, and checked against the dump when it is loaded: an
id that is no item of the pack is reported (Stations.unknown). A type that is not listed and
whose id is also an item's id (ae2:inscriber, nuclearcraft:melter) needs that item. Every
other type is taken to need nothing, and is listed in the coverage as "station not known".

"a + b" needs a and b, "a|b" a or b, "#tag" any item of a tag, "*" stands for any run of
characters in an item id. Multiblocks are reduced to their key blocks.
"""
import json
import re

from .nodes import Group

APPARATUS = ("ars_nouveau:enchanting_apparatus + ars_nouveau:arcane_core + ars_nouveau:arcane_pedestal"
             " + ars_nouveau:source_jar")
POOL = "botania:mana_pool|botania:diluted_mana_pool|botania:fabulous_mana_pool"


def _ns(ns, **types):
    """Entries for one mod: requirements split by " + ", ids without a namespace get ns."""
    fix = lambda x: x if ":" in x or x.startswith("#") else ns + ":" + x
    return {ns + ":" + t: ["|".join(fix(a) for a in req.split("|")) for req in v.split(" + ") if req]
            for t, v in types.items()}


MACHINES = {
    **_ns("minecraft", smelting="furnace", blasting="blast_furnace", smoking="smoker",
        campfire_cooking="campfire|soul_campfire", stonecutting="stonecutter", smithing_transform="smithing_table",
        smithing_trim="smithing_table", smithing="smithing_table"),
    **_ns("create", mixing="mechanical_mixer + basin", compacting="mechanical_press + basin",
        pressing="mechanical_press", cutting="mechanical_saw", milling="millstone", crushing="crushing_wheel",
        deploying="deployer", filling="spout", emptying="item_drain", splashing="encased_fan",
        haunting="encased_fan + minecraft:soul_campfire|minecraft:soul_sand|minecraft:soul_soil",
        sandpaper_polishing="sand_paper|red_sand_paper",
        mechanical_crafting="mechanical_crafter", item_application="", sequenced_assembly=""),
    **_ns("create_dragons_plus", ending="create:encased_fan + minecraft:dragon_head|minecraft:dragon_breath",
        freezing="create:encased_fan + minecraft:powder_snow_bucket"),
    **_ns("create_enchantment_industry", grinding="mechanical_grindstone", infusing="infuser"),
    **_ns("createaddition", charging="tesla_coil", rolling="rolling_mill"),
    **_ns("createdieselgenerators", basin_fermenting="create:basin + basin_lid", bulk_fermenting="bulk_fermenter",
        distillation="distillation_controller", hammering="create:mechanical_press",
        compression_molding="create:mechanical_press + create:basin", wire_cutting="create:deployer",
        casting="create:basin"),
    **_ns("createoreexcavation", drilling="drilling_machine", extracting="extractor", vein=""),
    **_ns("create_mechanical_spawner", spawner="mechanical_spawner"),
    **_ns("mekanism", enriching="enrichment_chamber", crushing="crusher", sawing="precision_sawmill",
        combining="combiner", injecting="chemical_injection_chamber", purifying="purification_chamber",
        compressing="osmium_compressor", metallurgic_infusing="metallurgic_infuser", painting="painting_machine",
        pigment_extracting="pigment_extractor", pigment_mixing="pigment_mixer", oxidizing="chemical_oxidizer",
        chemical_conversion="metallurgic_infuser|chemical_injection_chamber|purification_chamber|osmium_compressor",
        dissolution="chemical_dissolution_chamber", washing="chemical_washer", crystallizing="chemical_crystallizer",
        chemical_infusing="chemical_infuser", reaction="pressurized_reaction_chamber",
        separating="electrolytic_separator",
        evaporating="thermal_evaporation_controller + thermal_evaporation_valve",
        activating="solar_neutron_activator", centrifuging="isotopic_centrifuge",
        nucleosynthesizing="antiprotonic_nucleosynthesizer", rotary="rotary_condensentrator", energy_conversion=""),
    **_ns("mekmm", planting="planting_station", stamper="cnc_stamper", lathe="cnc_lathe",
        rolling_mill="cnc_rolling_mill", pressing="presser"),
    # Mekanism More Machine registers some of its types under mekanism's name
    **_ns("mekanism", planting="mekmm:planting_station|mekmm:*_planting_factory", stamping="mekmm:cnc_stamper|mekmm:*_stamping_factory",
        lathing="mekmm:cnc_lathe|mekmm:*_lathing_factory", rolling_mill="mekmm:cnc_rolling_mill|mekmm:*_rolling_mill_factory",
        pressing="mekmm:presser|mekmm:*_pressing_factory", recycling="mekmm:recycler|mekmm:*_recycling_factory"),
    **_ns("pneumaticcraft", thermo_plant="thermopneumatic_processing_plant",
        pressure_chamber="pressure_chamber_wall + pressure_chamber_valve + pressure_chamber_interface",
        amadron="amadron_tablet", heat_frame_cooling="heat_frame"),
    **_ns("aether", enchanting="altar", ambrosium_enchanting="altar", freezing="freezer", incubation="incubator"),
    **_ns("undergarden", infusing="infuser"),
    **_ns("botania", mana_infusion=POOL + " + mana_spreader", petal_apothecary="petal_apothecary|*_petal_apothecary",
        runic_altar="runic_altar + mana_spreader", runic_altar_head="runic_altar + mana_spreader",
        terrestrial_agglomeration_plate="terrestrial_agglomeration_plate + mana_spreader",
        elven_trade="elven_gateway_core + natura_pylon + " + POOL,
        elven_trade_lexicon="elven_gateway_core + natura_pylon + " + POOL,
        pure_daisy="pure_daisy|floating_pure_daisy", orechid="orechid|floating_orechid",
        orechid_ignem="orechid_ignem|floating_orechid_ignem", marimorphosis="marimorphosis|floating_marimorphosis",
        brew="botanical_brewery"),
    **_ns("ars_nouveau", enchanting_apparatus=APPARATUS, enchantment=APPARATUS, armor_upgrade=APPARATUS,
        reactive_enchantment=APPARATUS, spell_write=APPARATUS, imbuement="imbuement_chamber + source_jar",
        glyph="scribes_table", crush="glyph_crush", budding_conversion="glyph_intangible|glyph_crush",
        summon_ritual="ritual_brazier", dispel_entity="glyph_dispel", alakarkinos_conversion="alakarkinos_charm"),
    **_ns("sauce", armor_upgrade=APPARATUS),
    **_ns("ars_elemental", netherite_upgrade=APPARATUS),
    **_ns("ars_additions", charm_charging="ars_nouveau:enchanting_apparatus + ars_nouveau:arcane_core"),
    **_ns("occultism", ritual="", crystallize="", spirit_trade="", spirit_fire="datura + minecraft:flint_and_steel",
        miner="dimensional_mineshaft",
        crushing="|".join("ritual_dummy/summon_%s_crusher" % s for s in ("foliot", "djinni", "afrit", "marid"))),
    **_ns("naturesaura", altar="nature_altar", tree_ritual="wood_stand", offering="offering_table"),
    **_ns("theurgy", calcination="calcination_oven", liquefaction="liquefaction_cauldron", distillation="distiller",
        incubation="incubator", digestion="digestion_vat", fermentation="fermentation_vat",
        accumulation="sal_ammoniac_accumulator", catalysation="mercury_catalyst",
        reformation="reformation_target_pedestal + reformation_source_pedestal + reformation_result_pedestal"),
    **_ns("malum", spirit_infusion="spirit_altar", spirit_focusing="spirit_crucible",
        spirit_repair="spirit_crucible + repair_pylon", runeworking="runic_workbench",
        soul_binding="soulbinding_brazier", void_favor="void_conduit",
        node_smelting="spirit_catalyzer|spirit_crucible", node_blasting="spirit_catalyzer|spirit_crucible"),
    **_ns("eidolon_repraised", ritual_brazier="brazier",
        ritual_brazier_crafting="brazier", ritual_brazier_summoning="brazier", athame_foraging="athame"),
    **_ns("hexerei", mixingcauldron="mixing_cauldron", fluid_mixing="mixing_cauldron",
        cauldron_filling="mixing_cauldron", cauldron_emptying="mixing_cauldron", dipper="candle_dipper",
        drying_rack="herb_drying_rack|*_drying_rack"),
    **_ns("forbidden_arcanus", clibano_combustion="clibano_core"),
    # the accumulator of a dark temple cannot be taken along (breaking it gives its core); the sanguinary one made
    # from that core runs the same recipes on blood
    **_ns("evilcraft", environmental_accumulator="environmental_accumulator|sanguinary_environmental_accumulator"),
    **_ns("irons_spellbooks", alchemist_cauldron_brew="alchemist_cauldron",
        alchemist_cauldron_fill="alchemist_cauldron", alchemist_cauldron_empty="alchemist_cauldron"),
    **_ns("reliquary", alkahestry_crafting="alkahestry_tome"),
    **_ns("eternal_starlight", alloy="alloy_furnace", drying="drying_rack", ether_conversion="ether_bucket"),
    **_ns("undergarden", infuser_conversion="infuser", item_infusing="infuser"),
    **_ns("mysticalagriculture", infusion="infusion_altar + infusion_pedestal",
        awakening="awakening_altar + awakening_pedestal", reprocessor="seed_reprocessor|*_reprocessor",
        soul_extraction="soul_extractor|*_soul_extractor", farmland_till=""),
    **_ns("ae2", entropy="entropy_manipulator", transform="", storage_cell_disassembly=""),
    **_ns("advanced_ae", reaction="reaction_chamber"),
    **_ns("powah", energizing="energizing_orb + #powah:energizing_rods|energizing_rod_starter"),
    **_ns("draconicevolution", fusion_crafting="crafting_core + basic_crafting_injector"),
    **_ns("immersiveengineering", metal_press="heavy_engineering + hammer", crusher="light_engineering + hammer",
        sawmill="light_engineering + heavy_engineering + hammer",
        arc_furnace="heavy_engineering + rs_engineering + graphite_electrode + hammer", alloy="alloybrick + hammer",
        blast_furnace="blastbrick + hammer", coke_oven="cokebrick + hammer",
        bottling_machine="light_engineering + hammer", mixer="light_engineering + hammer",
        squeezer="light_engineering + hammer", fermenter="light_engineering + hammer",
        refinery="heavy_engineering + hammer", hammer_crushing="hammer",
        mineral_mix="heavy_engineering + rs_engineering + hammer", blueprint="workbench"),
    **_ns("enderio", sag_milling="sag_mill", alloy_smelting="alloy_smelter", slicing="slice_and_splice",
        soul_binding="soul_binder", vat_fermenting="vat", painting="painting_machine", enchanting="enchanter",
        tank="fluid_tank|pressurized_fluid_tank", fire_crafting="minecraft:flint_and_steel"),
    **_ns("industrialforegoing", laser_drill_ore="ore_laser_base + laser_drill",
        laser_drill_fluid="fluid_laser_base + laser_drill", stonework_generate="material_stonework_factory",
        crusher="material_stonework_factory"),
    **_ns("oritech", pulverizer="pulverizer_block", grinder="fragment_forge_block", centrifuge="centrifuge_block",
        centrifuge_fluid="centrifuge_block", foundry="foundry_block", assembler="assembler_block",
        atomic_forge="atomic_forge_block", refinery="refinery_block", deep_drill="deep_drill_block",
        particle_collision="particle_collector_block", laser="laser_arm_block", cooler="reactor_controller"),
    **_ns("nuclearcraft", fission_reactor="fission_reactor_controller", fusion_reactor="fusion_reactor_core",
        target_chamber="target_chamber_controller", collision_chamber="collision_chamber_controller",
        decay_chamber="decay_chamber_controller", kugelblitz_chamber="ring_accelerator_controller",
        heat_exchanger="heat_exchanger_controller", turbine="turbine_controller", nc_ore_veins="",
        fusion_coolant="fusion_reactor_core", accelerator_coolant="linear_accelerator_controller",
        fission_boiling="fission_reactor_controller"),
    **_ns("productivemetalworks", item_melting="*_foundry_controller", fluid_alloying="*_foundry_controller",
        item_casting="casting_table", block_casting="casting_basin"),
    **_ns("productivebees", centrifuge="centrifuge|powered_centrifuge|heated_centrifuge",
        advanced_beehive="#productivebees:advanced_beehives|advanced_oak_beehive", bee_breeding="",
        bee_conversion="", bee_spawning="", bee_fishing=""),
    **_ns("justdirethings", goospread="gooblock_tier1|gooblock_tier2|gooblock_tier3|gooblock_tier4",
        goospread_tag="gooblock_tier1|gooblock_tier2|gooblock_tier3|gooblock_tier4", fluiddrop=""),
    **_ns("silentgear", salvaging="salvager",
        **{"alloy_making/metal": "alloy_forge", "alloy_making/gem": "recrystallizer",
           "pressing/material": "metal_press",
           "salvaging/gear": "salvager", "salvaging/compound_part": "salvager",
           "smithing/upgrade": "minecraft:smithing_table", "smithing/coating": "minecraft:smithing_table"}),
    **_ns("ironfurnaces", generator_blasting="*_furnace"),
    **_ns("farmersdelight", cutting="cutting_board", cooking="cooking_pot"),
    **_ns("apotheosis", salvaging="salvaging_table", reforging="reforging_table|simple_reforging_table"),
    **_ns("apothic_enchanting", infusion="minecraft:enchanting_table|apothic_enchanting_table",
        keep_nbt_infusion="minecraft:enchanting_table|apothic_enchanting_table"),
    **_ns("cataclysm", weapon_fusion="mechanical_fusion_anvil"),
    **_ns("powergrid", boost_recipe="basin_heater"),
    **_ns("framedblocks", frame="framing_saw|powered_framing_saw"),
    **_ns("farmingforblockheads", market="market"),
    **_ns("botanypots", crop="#botanypots:all_botany_pots|terracotta_botany_pot"),
}

# Types that need no block: done by hand, in the world, or in a grid.
NONE = {
    "minecraft:crafting", "create:item_application", "create:sequenced_assembly", "occultism:ritual",
    "ae2:transform", "productivebees:bee_breeding", "productivebees:bee_conversion", "productivebees:bee_spawning",
    "productivebees:bee_fishing", "mekanism:energy_conversion", "mysticalagriculture:farmland_till",
}

_known = {}


def _alts(req, book):
    key = req
    if key in _known:
        return _known[key]
    out, missing = set(), []
    for a in req.split("|"):
        if a.startswith("#"):
            members = book.f.tag("minecraft:item", a[1:])
            out |= set(members)
            if not members:
                missing.append(a)
        elif "*" in a:
            rx = re.compile(re.escape(a).replace(r"\*", ".*") + "$")
            found = {i for i in book.items if rx.match(i)}
            out |= found
            if not found:
                missing.append(a)
        elif a in book.items:
            out.add(a)
        else:
            missing.append(a)
    for m in missing:
        unknown.add(m)
    _known[key] = Group(frozenset(out), 1, req) if out else None
    return _known[key]


unknown = set()       # ids of the table that are no items of the pack
not_known = set()     # recipe types whose station is not known


def of(rtype, r, book):
    """The groups of blocks a recipe of this type needs to stand there."""
    reqs = MACHINES.get(rtype)
    if reqs is None:
        if rtype in book.items:
            reqs = [rtype]
        else:
            if rtype not in NONE:
                not_known.add(rtype)
            reqs = []
    reqs = list(reqs)
    j = r.get("json") if isinstance(r.get("json"), dict) else {}
    heat = j.get("heat_requirement") or j.get("heatRequirement")
    if rtype in ("create:mixing", "create:compacting") and heat in ("heated", "superheated"):
        reqs.append("create:blaze_burner")
        if heat == "superheated":
            reqs.append("create:blaze_cake")
    out = [g for g in (_alts(q, book) for q in reqs) if g]
    if rtype == "occultism:ritual":
        out += pentacle(j.get("pentacle_id", ""), book)
    return out


_multiblocks = None


def pentacle(pid, book):
    """Chalks, candles and bowls of an Occultism pentacle, from its multiblock file."""
    global _multiblocks
    if _multiblocks is None:
        _multiblocks = {}
        for d in book.f.data_files:
            m = re.match(r"([a-z0-9_.-]+):modonomicon/multiblocks/(.+)\.json$", d["file"])
            if m and isinstance(d.get("json"), dict):
                _multiblocks[m.group(1) + ":" + m.group(2)] = d["json"]
    groups = [g for g in [_alts("occultism:golden_sacrificial_bowl", book)] if g]
    mb = _multiblocks.get(pid)
    if not mb:
        return groups
    used = set(json.dumps(mb.get("pattern", [])))
    for ch, m in mb.get("mapping", {}).items():
        if ch not in used or not isinstance(m, dict) or m.get("type") == "modonomicon:display":
            continue
        blocks = {m["block"]} if "block" in m else set(book.f.tag("minecraft:block", str(m.get("tag", "")).lstrip("#")))
        items = {re.sub(r"chalk_glyph_", "chalk_", b) for b in blocks} & set(book.items)
        if items:
            groups.append(Group(frozenset(items), 1, "pentacle"))
    return groups
