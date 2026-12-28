package com.katalystcode.razeandregrow;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/**
 * For other mods. Not needed for ordinary mobs: what they break is noticed by itself. Server side only; ask ModList for "razeandregrow" first.
 */
public final class RazeApi {
    /** Breaks a block that will grow back, with everything that hangs on it, dropping nothing. false = it stays (protected, or nothing there). */
    public static boolean raze(ServerLevel level, BlockPos pos) { return Holes.of(level).raze(level, pos); }

    /** Could raze work here? What hangs on the block is not looked at. */
    public static boolean canRaze(ServerLevel level, BlockPos pos) { return Rules.judge(level, pos, level.getBlockState(pos)) == Rules.Verdict.REGROWS; }

    /** Keeps all holes around a place open, for a raid or a boss fight. Say it again now and then: after 30 minutes without a word it ends by itself. */
    public static void hold(ServerLevel level, UUID id, BlockPos middle, int radius) {
        Holes h = Holes.of(level);
        h.holds.put(id, new Holes.Hold(id, middle.immutable(), radius, level.getGameTime() + 36000));
        h.soon();
    }

    /** The fight is over. The wait before growing back starts now. */
    public static void release(ServerLevel level, UUID id) {
        Holes h = Holes.of(level);
        Holes.Hold was = h.holds.remove(id);
        if (was == null) return;
        for (Holes.Wound w : h.wounds.values()) if (was.covers(w.middle)) w.last = level.getGameTime();
        h.soon();
    }

    /** How many things within the radius are still missing. */
    public static int missing(ServerLevel level, BlockPos middle, int radius) {
        int n = 0;
        Holes h = Holes.of(level);
        for (Holes.Piece p : h.pieces) if (p.state == Holes.State.OPEN && p.parts.get(0).pos.distSqr(middle) <= (double) radius * radius) n++;
        return n;
    }

    private RazeApi() { }
}
