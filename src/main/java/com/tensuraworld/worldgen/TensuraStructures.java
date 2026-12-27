package com.tensuraworld.worldgen;

import com.mojang.logging.LogUtils;
import com.tensuraworld.TensuraWorldMod;
import com.tensuraworld.landmark.Landmarks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.slf4j.Logger;

/**
 * Takes control over two kinds of Tensura structures:
 *  - every Tensura "labyrinth" structure (the labyrinth tree with its entrance) no longer spawns on its own.
 *    It is generated only at the gate site on the Eldorado island.
 *  - the Tensura dwarf village additionally spawns in the dwarf city clusters of Dwargon.
 * The structures are found by name at runtime (the namespace must be "tensura"), so no id has to be guessed.
 * All Tensura structure sets are written to the log ("Tensura World: ...") to make wrong guesses easy to find.
 */
final class TensuraStructures {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final HolderOwner<StructureSet> OWNER = new HolderOwner<StructureSet>() {};

    /** True when a Tensura labyrinth structure exists (then the placeholder gate building is not built). */
    static volatile boolean labyrinthFound = false;

    private TensuraStructures() {}

    private static Set<Long> chunksOf(String type) {
        Set<Long> set = new HashSet<>();
        for (Landmarks.Site site : Landmarks.sites()) {
            if (site.type.equals(type)) {
                set.add(ChunkPos.asLong(site.x >> 4, site.z >> 4));
            }
        }
        return set;
    }

    private static boolean tensuraNameContains(ResourceLocation loc, String part) {
        return loc.getNamespace().equals("tensura") && loc.getPath().toLowerCase().contains(part);
    }

    private static boolean matches(Holder.Reference<StructureSet> ref, String part) {
        if (tensuraNameContains(ref.key().location(), part)) {
            return true;
        }
        for (StructureSet.StructureSelectionEntry entry : ref.value().structures()) {
            Optional<ResourceKey<net.minecraft.world.level.levelgen.structure.Structure>> key = entry.structure().unwrapKey();
            if (key.isPresent() && tensuraNameContains(key.get().location(), part)) {
                return true;
            }
        }
        return false;
    }

    private static Holder.Reference<StructureSet> make(String name, StructureSet value) {
        ResourceKey<StructureSet> key =
                ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(TensuraWorldMod.MOD_ID, name));
        Holder.Reference<StructureSet> ref = Holder.Reference.createStandAlone(OWNER, key);
        ref.bindValue(value);
        return ref;
    }

    static HolderLookup<StructureSet> wrap(HolderLookup<StructureSet> base) {
        List<Holder.Reference<StructureSet>> all = base.listElements().collect(Collectors.toList());
        List<Holder.Reference<StructureSet>> keep = new ArrayList<>();
        List<Holder.Reference<StructureSet>> extra = new ArrayList<>();
        Set<Long> gate = chunksOf("labyrinth_gate");
        Set<Long> dwarf = chunksOf("dwarf_pad");
        boolean foundLabyrinth = false;
        boolean dwarfAdded = false;

        for (Holder.Reference<StructureSet> ref : all) {
            ResourceLocation id = ref.key().location();
            if (id.getNamespace().equals("tensura")) {
                LOGGER.info("Tensura World: found Tensura structure set {}", id);
            }
            if (matches(ref, "labyrinth")) {
                foundLabyrinth = true;
                LOGGER.info("Tensura World: labyrinth structure set {} only spawns at the gate now", id);
                if (!gate.isEmpty()) {
                    extra.add(make("gate_" + extra.size(), new StructureSet(ref.value().structures(), new SitePlacement(gate))));
                }
                continue;
            }
            keep.add(ref);
            if (!dwarfAdded && !dwarf.isEmpty() && matches(ref, "dwarf_village")) {
                dwarfAdded = true;
                LOGGER.info("Tensura World: dwarf village set {} also spawns in {} city spots", id, dwarf.size());
                extra.add(make("dwarf_city", new StructureSet(ref.value().structures(), new SitePlacement(dwarf))));
            }
        }
        labyrinthFound = foundLabyrinth;
        if (!foundLabyrinth) {
            LOGGER.warn("Tensura World: no Tensura labyrinth structure found (is Tensura installed?)");
        }
        if (!dwarfAdded) {
            LOGGER.warn("Tensura World: no Tensura dwarf village structure found (is Tensura installed?)");
        }

        List<Holder.Reference<StructureSet>> result = new ArrayList<>(keep);
        result.addAll(extra);
        return new HolderLookup<StructureSet>() {
            @Override
            public Stream<Holder.Reference<StructureSet>> listElements() {
                return result.stream();
            }

            @Override
            public Stream<HolderSet.Named<StructureSet>> listTags() {
                return base.listTags();
            }

            @Override
            public Optional<Holder.Reference<StructureSet>> get(ResourceKey<StructureSet> key) {
                return result.stream().filter(r -> r.key().equals(key)).findFirst();
            }

            @Override
            public Optional<HolderSet.Named<StructureSet>> get(TagKey<StructureSet> tag) {
                return base.get(tag);
            }
        };
    }
}
