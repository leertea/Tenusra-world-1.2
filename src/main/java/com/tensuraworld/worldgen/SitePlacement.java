package com.tensuraworld.worldgen;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/**
 * Places a structure in exactly the given chunks (instead of at random spacing).
 * Used for the Tensura labyrinth tree (only at the gate on the Eldorado island) and the Tensura dwarf villages (Dwargon).
 * It is only created at runtime and never saved, so it does not need to be registered.
 */
final class SitePlacement extends StructurePlacement {
    private static final StructurePlacementType<SitePlacement> TYPE =
            () -> MapCodec.unit(() -> new SitePlacement(Set.of()));

    private final Set<Long> chunks;

    SitePlacement(Set<Long> chunks) {
        super(Vec3i.ZERO, StructurePlacement.FrequencyReductionMethod.DEFAULT, 1.0F, 0, Optional.empty());
        this.chunks = chunks;
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState structureState, int x, int z) {
        return chunks.contains(ChunkPos.asLong(x, z));
    }

    @Override
    public StructurePlacementType<?> type() {
        return TYPE;
    }
}
