package com.katalystcode.razeandregrow;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Everything broken in one dimension: remembered, saved with the world, put back. */
public final class Holes extends SavedData {
    static final Logger LOG = LoggerFactory.getLogger("RazeAndRegrow");
    static final String FILE = "razeandregrow";
    /** Place only, tell clients, no reactions of neighbours, no drops. */
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    /** While this is set, nothing may fall on the ground as an item. */
    static boolean noDrops;
    /** We are at work ourselves: changes of blocks are not somebody's damage. */
    static boolean busy;

    enum State { OPEN, BACK, YIELDED }

    static final class Part {
        final BlockPos pos; final BlockState state; final CompoundTag data;
        Part(BlockPos pos, BlockState state, CompoundTag data) { this.pos = pos; this.state = state; this.data = data; }
    }

    /** One thing that comes back in one go: a block, or both halves of a door. */
    static final class Piece {
        final UUID wound; final int order; final List<Part> parts = new ArrayList<>();
        State state = State.OPEN; int settledFor; long taken; boolean checkAfterStart;
        Piece(UUID wound, int order) { this.wound = wound; this.order = order; }
        int bottom() { int y = Integer.MAX_VALUE; for (Part p : parts) y = Math.min(y, p.pos.getY()); return y; }
    }

    /** Damage that belongs together: near each other, one soon after the other. */
    static final class Wound {
        final UUID id; final BlockPos middle; final long first; long last, nextAt; boolean now, paid; UUID payer;
        Wound(UUID id, BlockPos middle, long first) { this.id = id; this.middle = middle; this.first = first; this.last = first; }
        boolean near(BlockPos p) { return middle.distSqr(p) <= 16 * 16; }
    }

    /** Somebody (a raid) keeps the holes around a place open for now. */
    static final class Hold {
        final UUID id; final BlockPos middle; final int radius; long until;
        Hold(UUID id, BlockPos middle, int radius, long until) { this.id = id; this.middle = middle; this.radius = radius; this.until = until; }
        boolean covers(BlockPos p) { return middle.distSqr(p) <= (double) radius * radius; }
    }

    final Map<UUID, Wound> wounds = new LinkedHashMap<>();
    final Map<UUID, Hold> holds = new LinkedHashMap<>();
    final List<Piece> pieces = new ArrayList<>();
    final Map<BlockPos, Piece> at = new HashMap<>();
    private long written;
    private int counter;
    private boolean urgent;

    public static Holes of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(Holes::new, Holes::new, FILE); }

    public Holes() { }

    // ---------------------------------------------------------------- breaking

    private Wound woundAt(ServerLevel level, BlockPos pos) {
        long t = level.getGameTime();
        for (Wound w : wounds.values()) if (w.nextAt == 0 && !w.now && w.near(pos) && (t - w.first < Settings.WAIT_MOST.get() * 20L || held(w))) { w.last = t; return w; }
        Wound w = new Wound(UUID.randomUUID(), pos.immutable(), t);
        var near = level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 128, false);
        if (near != null) w.payer = near.getUUID();
        wounds.put(w.id, w);
        return w;
    }

    private boolean held(Wound w) { for (Hold h : holds.values()) if (h.covers(w.middle)) return true; return false; }

    /** Takes the block out with everything that hangs on it and remembers it all. false = it stays, nothing has changed. */
    boolean raze(ServerLevel level, BlockPos where) {
        BlockPos pos = where.immutable();
        if (Rules.judge(level, pos, level.getBlockState(pos)) != Rules.Verdict.REGROWS) return false;
        List<Piece> made = new ArrayList<>();
        List<Part> gone = new ArrayList<>();
        List<BlockPos> loose = new ArrayList<>();
        Wound wound = woundAt(level, pos);
        boolean before = noDrops, was = busy;
        noDrops = busy = true;
        try {
            if (!takeOut(level, wound.id, pos, made, gone, loose)) {
                for (int i = gone.size() - 1; i >= 0; i--) put(level, gone.get(i), QUIET);
                return false;
            }
            noDrops = false;
            if (Settings.DROPS.get()) for (Part p : gone) Block.dropResources(p.state, level, p.pos);
            for (BlockPos p : loose) if (!level.getBlockState(p).isAir()) level.destroyBlock(p, true); // hung on it, but doesn't come back: falls off as always
            for (Piece p : made) p.parts.replaceAll(q -> Contents.sort(level, new Part(q.pos, Rules.asItReturns(q.state), q.data)));
            noDrops = true;
            for (Part p : gone) {
                level.updateNeighborsAt(p.pos, p.state.getBlock());
                level.getBlockState(p.pos).updateNeighbourShapes(level, p.pos, Block.UPDATE_CLIENTS);
            }
        } finally { noDrops = before; busy = was; }
        for (Piece p : made) {
            for (Part q : p.parts) {
                Piece older = at.put(q.pos, p);
                if (older != null) { older.parts.removeIf(o -> o.pos.equals(q.pos)); if (older.parts.isEmpty()) pieces.remove(older); }
            }
            p.taken = level.getGameTime();
            pieces.add(p);
        }
        soon();
        return true;
    }

    private boolean takeOut(ServerLevel level, UUID wound, BlockPos start, List<Piece> made, List<Part> gone, List<BlockPos> loose) {
        Map<BlockPos, Piece> done = new HashMap<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        Piece one = new Piece(wound, counter++);
        made.add(one);
        if (!remove(level, start, one, gone)) return false;
        done.put(start, one); todo.add(start);
        while (!todo.isEmpty()) {
            BlockPos hole = todo.poll();
            Block was = null;
            for (Part p : gone) if (p.pos.equals(hole)) was = p.state.getBlock();
            for (Direction d : Direction.values()) {
                BlockPos n = hole.relative(d);
                if (done.containsKey(n) || !level.isLoaded(n) || gone.size() >= 256) continue;
                BlockState s = level.getBlockState(n);
                if (s.isAir() || s.getBlock() instanceof LiquidBlock || s.getBlock() instanceof BaseFireBlock) continue;
                boolean slides = d == Direction.UP && s.getBlock() instanceof Fallable;    // sand and gravel come down with it, and come back
                BlockState after = s.updateShape(d.getOpposite(), level.getBlockState(hole), level, n, hole);
                boolean hangs = slides || !s.canSurvive(level, n) || after.isAir() || (after != s && (s.getBlock() instanceof VineBlock || s.getBlock() instanceof MultifaceBlock));
                if (!hangs) continue;
                Rules.Verdict v = Rules.judge(level, n, s);
                if (v == Rules.Verdict.STAYS_WHOLE) return false;
                if (v == Rules.Verdict.NOT_OURS) { loose.add(n); continue; }
                Piece piece = done.get(hole);
                if (slides || s.getBlock() != was) { piece = new Piece(wound, counter++); made.add(piece); }
                if (!remove(level, n, piece, gone)) return false;
                done.put(n, piece); todo.add(n);
            }
        }
        if (Settings.PICTURES.get()) for (Part p : gone) if (!level.getEntitiesOfClass(HangingEntity.class, new AABB(p.pos).inflate(.1)).isEmpty()) return false;
        return true;
    }

    private boolean remove(ServerLevel level, BlockPos pos, Piece piece, List<Part> gone) {
        BlockState s = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        Part p = new Part(pos.immutable(), s, be == null ? null : be.saveWithFullMetadata());
        if (be != null) level.removeBlockEntity(pos); // or a chest would spill what we have just written down
        if (!level.setBlock(pos, s.getFluidState().createLegacyBlock(), QUIET)) return false;
        piece.parts.add(p); gone.add(p);
        return true;
    }

    private static void put(ServerLevel level, Part p, int flags) {
        level.setBlock(p.pos, p.state, flags);
        if (p.data != null) {
            BlockEntity be = level.getBlockEntity(p.pos);
            if (be != null) { be.load(p.data); be.setChanged(); level.sendBlockUpdated(p.pos, p.state, p.state, Block.UPDATE_CLIENTS); }
        }
    }

    // ---------------------------------------------------------------- growing back

    void tick(ServerLevel level) {
        long time = level.getGameTime();
        if (time % 20 == 0 && !pieces.isEmpty()) look(level);
        if (holds.values().removeIf(h -> h.until <= time)) soon();
        for (Wound w : new ArrayList<>(wounds.values())) {
            if (!w.now && (held(w) || time < w.last + Settings.DELAY.get() * 20L || time < w.nextAt)) continue;
            List<Piece> open = open(w);
            if (open.isEmpty()) { wounds.remove(w.id); setDirty(); continue; }
            Money.charge(level, w, open.size());
            if (w.now || Settings.ORDER.get() == Settings.Order.ALL_AT_ONCE) { w.now = true; if (time % 20 == 0) growAll(level, w); continue; }
            int pace = Settings.PACE.get();
            grow(level, open, Math.max(1, (int) Math.ceil(open.size() * (double) pace / (Settings.LONGEST.get() * 20.0))), Integer.MAX_VALUE);
            w.nextAt = time + pace;
        }
        if (urgent && time - written >= 20) { urgent = false; written = time; write(level); }
    }

    /** What is still missing here, in the order in which it returns. */
    private List<Piece> open(Wound w) {
        List<Piece> open = new ArrayList<>();
        for (Piece p : pieces) if (p.state == State.OPEN && p.wound.equals(w.id)) open.add(p);
        Comparator<Piece> by = switch (Settings.ORDER.get()) {
            case TOP_DOWN -> Comparator.comparingInt(p -> -p.bottom());
            case OUTSIDE_IN -> Comparator.comparingDouble(p -> -p.parts.get(0).pos.distSqr(w.middle));
            case INSIDE_OUT -> Comparator.comparingDouble(p -> p.parts.get(0).pos.distSqr(w.middle));
            case RANDOM -> Comparator.comparingInt(p -> (p.order * 0x9E3779B9) >>> 7);
            default -> Comparator.comparingInt(Piece::bottom);
        };
        open.sort(by.thenComparingInt(p -> p.order));
        return open;
    }

    boolean justTaken(ServerLevel level, BlockPos pos) { Piece p = at.get(pos); return p != null && p.state == State.OPEN && level.getGameTime() - p.taken <= 1; }

    int count(UUID wound) { int n = 0; for (Piece p : pieces) if (p.state == State.OPEN && p.wound.equals(wound)) n++; return n; }
    int count() { int n = 0; for (Piece p : pieces) if (p.state == State.OPEN) n++; return n; }

    /** All at once. Returns how many came back; the rest waits for whoever stands there, or for its land to load. */
    int growAll(ServerLevel level, Wound w) {
        int n = 0;
        for (int more = 1; more > 0; n += more) more = grow(level, open(w), Integer.MAX_VALUE, Math.max(0, 24 - n));
        return n;
    }

    private int grow(ServerLevel level, List<Piece> open, int most, int show) {
        int n = 0;
        for (Piece p : open) { if (n >= most) break; if (p.state == State.OPEN && grow(level, p, n < show)) n++; }
        return n;
    }

    private boolean grow(ServerLevel level, Piece piece, boolean show) {
        for (Part p : piece.parts) if (!level.isLoaded(p.pos)) return false;
        for (Part p : piece.parts)
            if (p.state.isAir() || !Rules.empty(level.getBlockState(p.pos)) || HordeTweaks.owns(level, p.pos)) { yield_(level, piece); return false; }
        for (Part p : piece.parts) if (occupied(level, p)) return false;
        for (Part p : piece.parts) if (p.state.getBlock() instanceof Fallable) {
            Piece under = at.get(p.pos.below());
            if (under != null && under != piece && under.state == State.OPEN) return false; // or it would fall down again
        }
        boolean stands = false;
        for (Part p : piece.parts) stands |= p.state.canSurvive(level, p.pos);
        if (!stands) {
            for (Part p : piece.parts) for (Direction d : Direction.values()) {
                Piece n = at.get(p.pos.relative(d));
                if (n != null && n != piece && n.state == State.OPEN) return false; // its support is still to come
            }
            yield_(level, piece); // somebody took its support away
            return false;
        }
        boolean before = noDrops, was = busy;
        noDrops = busy = true;
        try {
            for (Part p : piece.parts) put(level, p, QUIET);
            piece.state = State.BACK; piece.settledFor = 0;
            for (Part p : piece.parts) {
                level.updateNeighborsAt(p.pos, p.state.getBlock());
                p.state.updateNeighbourShapes(level, p.pos, Block.UPDATE_CLIENTS);
                settle(level, p.pos);
                for (Direction d : Direction.values()) settle(level, p.pos.relative(d));
            }
        } finally { noDrops = before; busy = was; }
        if (show) for (Part p : piece.parts) shine(level, p);
        soon();
        return true;
    }

    /** Fences, stairs and panes come back exactly as they were; once all neighbours are there, they fit themselves to what is there now. */
    private void settle(ServerLevel level, BlockPos pos) {
        Piece piece = at.get(pos);
        if (piece == null || piece.state != State.BACK) return;
        for (Direction d : Direction.values()) { Piece n = at.get(pos.relative(d)); if (n != null && n.state == State.OPEN) return; }
        BlockState now = level.getBlockState(pos), fit = Block.updateFromNeighbourShapes(now, level, pos);
        if (fit != now && fit.is(now.getBlock())) {
            level.setBlock(pos, fit, QUIET);
            List<Part> parts = piece.parts;
            for (int i = 0; i < parts.size(); i++) if (parts.get(i).pos.equals(pos)) parts.set(i, new Part(pos.immutable(), fit, parts.get(i).data));
        }
    }

    private static boolean occupied(ServerLevel level, Part p) {
        VoxelShape shape = p.state.getCollisionShape(level, p.pos);
        if (shape.isEmpty()) return false;
        AABB box = new AABB(p.pos).expandTowards(0, Math.max(0, shape.max(Direction.Axis.Y) - 1), 0);
        return !level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator()
                && (e instanceof LivingEntity || e instanceof Boat || e instanceof AbstractMinecart || e instanceof HangingEntity)).isEmpty();
    }

    private static void shine(ServerLevel level, Part p) {
        double x = p.pos.getX() + .5, y = p.pos.getY() + .5, z = p.pos.getZ() + .5;
        float v = Settings.VOLUME.get().floatValue();
        if (v > 0) {
            SoundType s = p.state.getSoundType(level, p.pos, null);
            level.playSound(null, p.pos, s.getPlaceSound(), SoundSource.BLOCKS, v, s.getPitch() * .9f);
            level.playSound(null, p.pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, v * .8f, .9f + level.random.nextFloat() * .3f);
        }
        ParticleOptions o = switch (Settings.EFFECT.get()) {
            case NONE -> null; case GLOW -> ParticleTypes.GLOW; case SPARKLE -> ParticleTypes.END_ROD; case GREEN -> ParticleTypes.HAPPY_VILLAGER; case SOUL -> ParticleTypes.SCULK_SOUL;
            case DUST -> new BlockParticleOption(ParticleTypes.BLOCK, p.state);
        };
        if (o != null) level.sendParticles(o, x, y, z, Settings.EFFECT.get() == Settings.Effect.SOUL ? 2 : 10, .42, .42, .42, 0);
    }

    // ---------------------------------------------------------------- the player wins; what is saved may be forgotten

    void playerTouched(ServerLevel level, BlockPos pos) {
        Piece p = at.get(pos);
        if (p == null) return;
        if (p.state == State.OPEN) yield_(level, p); else forget(p);
        soon();
    }

    private void yield_(ServerLevel level, Piece p) {
        p.state = State.YIELDED; p.settledFor = 0;
        for (Part q : p.parts) for (Direction d : Direction.values()) settle(level, q.pos.relative(d));
        soon();
    }

    private void forget(Piece p) {
        pieces.remove(p);
        for (Part q : p.parts) at.remove(q.pos, p);
        setDirty();
    }

    /**
     * Once a second. A place somebody has filled is given up at once. A place that is finished stays on the list until its chunk has been
     * written to disk: after a crash the chunk may be older than our list, and the hole would be open again with nobody remembering it.
     */
    private void look(ServerLevel level) {
        for (Piece p : new ArrayList<>(pieces)) {
            if (p.checkAfterStart) { check(level, p); continue; }
            boolean loaded = true, saved = true, there = true;
            for (Part q : p.parts) {
                LevelChunk c = level.getChunkSource().getChunkNow(q.pos.getX() >> 4, q.pos.getZ() >> 4);
                if (c == null) { loaded = false; continue; }
                saved &= !c.isUnsaved();
                there &= level.getBlockState(q.pos).is(q.state.getBlock());
                if (p.state == State.OPEN && (!Rules.empty(level.getBlockState(q.pos)) || HordeTweaks.owns(level, q.pos))) { yield_(level, p); break; }
            }
            if (p.state == State.OPEN) continue;
            if (loaded && p.state == State.BACK && !there) { forget(p); continue; }
            if (saved || !loaded) { if (++p.settledFor > 10) forget(p); } else p.settledFor = 0;
        }
    }

    /** After a start: did everything that was finished really reach the disk? */
    void afterLoading(ServerLevel level) {
        int open = 0;
        for (Piece p : pieces) if (p.state == State.OPEN) open++;
        if (open > 0) LOG.info("{} broken blocks from last time will still grow back in {}", open, level.dimension().location());
    }

    /** Finished before the last stop, but is it there? If the chunk on disk is older, the hole is open again and goes back on the list. */
    private void check(ServerLevel level, Piece p) {
        boolean hole = true;
        for (Part q : p.parts) { if (!level.isLoaded(q.pos)) return; hole &= Rules.empty(level.getBlockState(q.pos)); }
        p.checkAfterStart = false;
        if (!hole) return;
        p.state = State.OPEN;
        wounds.computeIfAbsent(p.wound, id -> new Wound(id, p.parts.get(0).pos, level.getGameTime()));
        soon();
    }

    // ---------------------------------------------------------------- disk

    /** Write at the end of this tick, not at the next autosave: a crash must not make a hole permanent. */
    void soon() { setDirty(); urgent = true; }

    static File file(ServerLevel level) {
        return DimensionType.getStorageFolder(level.dimension(), level.getServer().getWorldPath(LevelResource.ROOT)).resolve("data").resolve(FILE + ".dat").toFile();
    }

    void write(ServerLevel level) { save(file(level)); }

    @Override public void save(File f) {
        if (!isDirty()) return;
        try {
            CompoundTag out = new CompoundTag();
            out.put("data", save(new CompoundTag()));
            NbtUtils.addCurrentDataVersion(out);
            Path to = f.toPath(), tmp = to.resolveSibling(FILE + ".tmp");
            Files.createDirectories(to.getParent());
            NbtIo.writeCompressed(out, tmp.toFile());
            try { Files.move(tmp, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException e) { Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING); }
            setDirty(false);
        } catch (IOException e) { LOG.error("The list of broken blocks could not be saved", e); }
    }

    /** The world has been closed in good order: only real holes stay on the list. */
    void closed(File f) {
        for (Piece p : new ArrayList<>(pieces)) if (p.state != State.OPEN) forget(p);
        save(f);
    }

    @Override public CompoundTag save(CompoundTag tag) {
        ListTag rl = new ListTag(), pl = new ListTag();
        for (Wound w : wounds.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", w.id); t.putLong("middle", w.middle.asLong()); t.putLong("first", w.first); t.putLong("last", w.last);
            t.putBoolean("now", w.now); t.putBoolean("paid", w.paid);
            if (w.payer != null) t.putUUID("payer", w.payer);
            rl.add(t);
        }
        ListTag hl = new ListTag();
        for (Hold h : holds.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", h.id); t.putLong("middle", h.middle.asLong()); t.putInt("radius", h.radius); t.putLong("until", h.until);
            hl.add(t);
        }
        tag.put("holds", hl);
        for (Piece p : pieces) {
            CompoundTag t = new CompoundTag();
            t.putUUID("wound", p.wound); t.putInt("order", p.order); t.putString("state", p.state.name());
            ListTag l = new ListTag();
            for (Part q : p.parts) {
                CompoundTag b = new CompoundTag();
                b.putLong("pos", q.pos.asLong()); b.put("block", NbtUtils.writeBlockState(q.state));
                if (q.data != null) b.put("data", q.data);
                l.add(b);
            }
            t.put("parts", l); pl.add(t);
        }
        tag.put("wounds", rl); tag.put("pieces", pl); tag.putInt("counter", counter);
        return tag;
    }

    public Holes(CompoundTag tag) {
        counter = tag.getInt("counter");
        for (Tag x : tag.getList("wounds", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            Wound w = new Wound(t.getUUID("id"), BlockPos.of(t.getLong("middle")), t.getLong("first"));
            w.last = t.getLong("last"); w.now = t.getBoolean("now"); w.paid = t.getBoolean("paid");
            if (t.hasUUID("payer")) w.payer = t.getUUID("payer");
            wounds.put(w.id, w);
        }
        for (Tag x : tag.getList("holds", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            holds.put(t.getUUID("id"), new Hold(t.getUUID("id"), BlockPos.of(t.getLong("middle")), t.getInt("radius"), t.getLong("until")));
        }
        for (Tag x : tag.getList("pieces", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            Piece p = new Piece(t.getUUID("wound"), t.getInt("order"));
            p.state = State.valueOf(t.getString("state"));
            p.checkAfterStart = p.state == State.BACK;
            boolean known = true;
            for (Tag y : t.getList("parts", Tag.TAG_COMPOUND)) {
                CompoundTag b = (CompoundTag) y;
                CompoundTag block = b.getCompound("block");
                if (!BuiltInRegistries.BLOCK.containsKey(new ResourceLocation(block.getString("Name")))) { known = false; break; } // its mod is gone
                p.parts.add(new Part(BlockPos.of(b.getLong("pos")), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), block), b.contains("data") ? b.getCompound("data") : null));
            }
            if (!known || p.parts.isEmpty()) continue;
            pieces.add(p);
            for (Part q : p.parts) at.put(q.pos, p);
        }
    }
}
