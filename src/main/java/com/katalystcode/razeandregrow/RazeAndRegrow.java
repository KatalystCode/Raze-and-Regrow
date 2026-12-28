package com.katalystcode.razeandregrow;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;

import java.io.File;
import java.util.*;

@Mod("razeandregrow")
public final class RazeAndRegrow {
    public static final GameRules.Key<GameRules.BooleanValue> RULE = GameRules.register("regrowMobDamage", GameRules.Category.MOBS, GameRules.BooleanValue.create(true));
    static final List<EnderMan> EMPTY_HANDS = new ArrayList<>();
    private final Map<Holes, File> closing = new LinkedHashMap<>();

    public RazeAndRegrow() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Settings.SPEC);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent public void tick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        Holes.of(level).tick(level);
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD && level.getGameTime() % 100 == 0) MobList.refresh();
        for (EnderMan man : EMPTY_HANDS) man.setCarriedBlock(null);
        EMPTY_HANDS.clear();
    }

    @SubscribeEvent public void starting(ServerAboutToStartEvent e) { Culprit.clear(); MobList.refresh(); }
    @SubscribeEvent public void started(ServerStartedEvent e) { for (ServerLevel l : e.getServer().getAllLevels()) Holes.of(l).afterLoading(l); }

    @SubscribeEvent public void stopping(ServerStoppingEvent e) {
        closing.clear();
        for (ServerLevel l : e.getServer().getAllLevels()) closing.put(Holes.of(l), Holes.file(l));
    }

    @SubscribeEvent public void stopped(ServerStoppedEvent e) { closing.forEach(Holes::closed); closing.clear(); Culprit.clear(); EMPTY_HANDS.clear(); }

    @SubscribeEvent(priority = EventPriority.HIGHEST) public void join(EntityJoinLevelEvent e) {
        if (!e.getLevel().isClientSide && Holes.noDrops && e.getEntity() instanceof ItemEntity) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public void placed(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof Player) || !(e.getLevel() instanceof ServerLevel level)) return;
        Holes h = Holes.of(level);
        if (e instanceof BlockEvent.EntityMultiPlaceEvent m) m.getReplacedBlockSnapshots().forEach(s -> h.playerTouched(level, s.getPos()));
        h.playerTouched(level, e.getPos());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) public void dug(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel level) Holes.of(level).playerTouched(level, e.getPos());
    }

    /** Last in line, so whatever other mods have taken off the list stays off. */
    @SubscribeEvent(priority = EventPriority.LOWEST) public void blast(ExplosionEvent.Detonate e) {
        if (!(e.getLevel() instanceof ServerLevel level) || !level.getGameRules().getBoolean(RULE) || !e.getExplosion().interactsWithBlocks() || !regrows(e.getExplosion())) return;
        Holes h = Holes.of(level);
        List<BlockPos> list = new ArrayList<>(e.getAffectedBlocks());
        list.sort(Comparator.comparingInt((BlockPos p) -> -p.getY()));
        Set<BlockPos> ours = new HashSet<>();
        for (BlockPos p : list) switch (Rules.judge(level, p, level.getBlockState(p))) {
            case STAYS_WHOLE -> ours.add(p);
            case REGROWS -> { h.raze(level, p); ours.add(p); }
            case NOT_OURS -> { }
        }
        e.getAffectedBlocks().removeIf(ours::contains);
        if (Settings.PICTURES.get()) e.getAffectedEntities().removeIf(x -> x instanceof HangingEntity);
    }

    private static boolean regrows(Explosion x) {
        Entity direct = x.getDirectSourceEntity(), behind = x.getIndirectSourceEntity();
        boolean tnt = direct instanceof PrimedTnt || direct instanceof MinecartTNT;
        if (behind instanceof Player) return tnt ? Settings.TNT_PLAYER.get() : Settings.OTHER_BLASTS.get();
        Mob mob = Culprit.mob(behind);
        if (mob == null) mob = Culprit.mob(direct);
        if (mob == null && !tnt) mob = Culprit.now(); // many mods don't say who it was, but it is somebody's turn
        if (mob != null) return MobList.regrows(mob, true, null);
        return tnt ? Settings.TNT_OTHER.get() : Settings.OTHER_BLASTS.get();
    }

    // ------------------------------------------------------------ operators

    @SubscribeEvent public void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("razeandregrow").requires(s -> s.hasPermission(2))
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("now").executes(c -> now(c.getSource()))));
    }

    private static int say(CommandSourceStack s, String t, int n) { s.sendSuccess(() -> Component.literal(t), false); return n; }

    private static int status(CommandSourceStack s) {
        Holes h = Holes.of(s.getLevel());
        int n = h.count();
        return say(s, (s.getLevel().getGameRules().getBoolean(RULE) ? "" : "Switched off (gamerule regrowMobDamage). ") + (n == 0 ? "Nothing is waiting to grow back here." : n + " blocks in " + h.wounds.size() + " places are waiting to grow back in this dimension."), n);
    }

    private static int now(CommandSourceStack s) {
        ServerLevel level = s.getLevel();
        Holes h = Holes.of(level);
        int back = 0;
        for (Holes.Wound w : new ArrayList<>(h.wounds.values())) { w.now = true; Money.charge(level, w, h.count(w.id)); back += h.growAll(level, w); }
        h.soon();
        int wait = h.count();
        return say(s, back + " blocks are back." + (wait > 0 ? " " + wait + " more come back as soon as nobody stands there and the land is loaded." : ""), back);
    }
}
