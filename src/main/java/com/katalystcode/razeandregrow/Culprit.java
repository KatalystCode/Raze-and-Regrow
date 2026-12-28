package com.katalystcode.razeandregrow;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Deque;

/** Who is breaking this block? Whoever's turn it is right now: that finds nearly every mob of any mod, whatever way it breaks things. */
public final class Culprit {
    private static final Deque<Entity> TURN = new ArrayDeque<>();

    public static void begin(Entity e) { TURN.push(e); }
    public static void end() { TURN.poll(); }
    static void clear() { TURN.clear(); }

    /** The mob behind an entity: itself, or whoever shot, threw or placed it. Never a player. */
    static Mob mob(Entity e) {
        for (int i = 0; e != null && i < 5; i++) {
            if (e instanceof Mob m) return m;
            Entity owner = e instanceof Projectile p ? p.getOwner() : e instanceof TraceableEntity t ? t.getOwner() : null;
            if (owner == e) return null;
            e = owner;
        }
        return null;
    }

    static Mob now() { return mob(TURN.peek()); }

    /** null = not our business, go on as always. true = broken and remembered. false = this block stays whole. */
    public static Boolean breaks(ServerLevel level, BlockPos pos, BlockState to, Entity by) {
        if (Holes.busy || TURN.isEmpty() && by == null || !to.isAir() && !(to.getBlock() instanceof LiquidBlock) || !level.getServer().isSameThread()) return null;
        Mob mob = by != null ? mob(by) : now();
        if (mob == null || !level.isLoaded(pos)) return null;
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || s.getBlock() instanceof LiquidBlock || !level.getGameRules().getBoolean(RazeAndRegrow.RULE)) return null;
        Rules.Verdict v = Rules.judge(level, pos, s);
        if (v == Rules.Verdict.NOT_OURS || !MobList.regrows(mob, false, s)) return null;
        if (v == Rules.Verdict.STAYS_WHOLE) return false;
        boolean done = Holes.of(level).raze(level, pos);
        if (done && mob instanceof net.minecraft.world.entity.monster.EnderMan man) RazeAndRegrow.EMPTY_HANDS.add(man); // or there would be two of it
        return done;
    }

    /** Many mods drop a block's items themselves, right before or after they break it. What grows back must not be dropped as well. */
    public static boolean swallowsDrop(ServerLevel level, BlockPos pos) {
        if (Holes.busy || TURN.isEmpty() || Settings.DROPS.get() || !level.getServer().isSameThread() || !level.getGameRules().getBoolean(RazeAndRegrow.RULE)) return false;
        Mob mob = now();
        if (mob == null) return false;
        BlockState s = level.getBlockState(pos);
        if (Rules.empty(s)) return Holes.of(level).justTaken(level, pos);
        return Rules.judge(level, pos, s) != Rules.Verdict.NOT_OURS && MobList.regrows(mob, false, s);
    }

    private Culprit() { }
}
