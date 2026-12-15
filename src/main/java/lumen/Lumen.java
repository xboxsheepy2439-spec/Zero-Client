package lumen;

import com.google.gson.Gson;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class Lumen implements ClientModInitializer {
    public static final String[] COLOR_NAMES = {"White", "Yellow", "Red", "Blue", "Pink", "Cyan", "Purple", "Rainbow"};
    static final int[] COLORS = {0xFFFFFF, 0xFFE55C, 0xFF3344, 0x4C8DFF, 0xFF7AC8, 0x5CF2FF, 0xA66BFF};

    public static class Setting {
        final String name; final int min, max; int val;
        Setting(String n, int min, int max, int def) { name = n; this.min = min; this.max = max; val = def; }
    }
    public static class Module {
        public final String name; public boolean on; final Setting[] settings;
        Module(String n, Setting... s) { name = n; settings = s; }
        public int get(int i) { return settings[i].val; }
    }
    static Setting s(String n, int a, int b, int d) { return new Setting(n, a, b, d); }
    static Setting color(int d) { return s("Color", 0, 7, d); }
    static int rgb(int i) { return i == 7 ? java.awt.Color.HSBtoRGB(System.currentTimeMillis() % 4000 / 4000f, 0.65f, 1f) & 0xFFFFFF : COLORS[i]; }

    static final Module HALO = new Module("Halo", color(1), s("Radius %", 20, 80, 40), s("Height %", 0, 80, 35));
    static final Module WINGS = new Module("Wings", color(0), s("Size %", 50, 200, 100), s("Flap speed", 0, 10, 4));
    static final Module HAT = new Module("China Hat", color(2), s("Radius %", 30, 150, 70), s("Cone height %", 5, 80, 30), s("Rings", 2, 8, 5), s("Spin", 0, 10, 2), s("Opacity %", 10, 100, 60));
    static final Module JUMP = new Module("Jump Rings", color(0), s("Size %", 50, 300, 130));
    static final Module WALK = new Module("Walk Tiles", color(5), s("Fade ticks", 5, 60, 25));
    static final Module BLOCK = new Module("Block Highlight", color(0));
    static final Module HIT = new Module("Hit Ripple", color(3), s("Size %", 50, 200, 100));
    static final Module KILL = new Module("Kill Effect", s("Red / White blade", 0, 1, 0));
    public static final Module VIEW = new Module("View Model", s("X", -100, 100, 0), s("Y", -100, 100, 0), s("Z", -100, 100, 0));
    static final Module WIND = new Module("Wind Ambience", s("Volume %", 5, 100, 25));
    static final Module KEYS = new Module("Key Sounds", s("Clicky / Clacky / Quiet", 0, 2, 0));
    static final Module PLANET = new Module("Planet Sky", s("Planet", 0, 6, 0), s("Size", 8, 60, 28), s("Elevation", 10, 80, 35), s("Direction", 0, 360, 45));
    static final Module RAIN = new Module("Rain FX", color(3), s("Ripple amount", 1, 4, 2), s("Puddles", 0, 1, 1), s("Even when dry", 0, 1, 0));
    public static final Module FOG = new Module("Clear Water/Lava");
    static final Module PLACE = new Module("Place Pop", color(0));
    public static final Module ASPECT = new Module("Aspect Ratio", s("Ratio x100", 100, 250, 133));
    static final Module TITLE = new Module("Clean Title Screen", color(5), s("Background", 0, 2, 0));
    static final Module BLUR = new Module("Motion Blur", s("Strength", 1, 5, 2));
    static final Module JTILES = new Module("Jump Tiles", color(5));
    static final Module FINDER = new Module("Base Finder", s("Storage", 0, 1, 1), s("Spawners", 0, 1, 1), s("Other blocks", 0, 1, 0), s("Tracers", 0, 1, 1), s("Fill %", 0, 80, 25));
    static final Module TRAIL = new Module("Trail", color(7), s("Length", 5, 60, 25));
    static final Module TARGET = new Module("Target Ring", color(2));
    static final Module FIREFLY = new Module("Fireflies", color(1), s("Amount", 20, 200, 80));
    static final java.util.ArrayDeque<net.minecraft.util.math.Vec3d> trail = new java.util.ArrayDeque<>();
    record Mark(net.minecraft.util.math.Vec3d pos, int color) {}
    static final List<Mark> marks = new ArrayList<>();
    static final List<Tile> jumpTiles = new ArrayList<>();
    static final List<BlockPos> found = new ArrayList<>();
    public static final Module FREECAM = new Module("Freecam");
    static KeyBinding freecamKey;
    static final Module[] ALL = {FREECAM, TRAIL, TARGET, FIREFLY, BLUR, JTILES, FINDER, HALO, WINGS, HAT, JUMP, WALK, BLOCK, HIT, KILL, VIEW, WIND, KEYS, PLANET, RAIN, FOG, PLACE, ASPECT, TITLE};
    record Pop(BlockPos pos, long start) {}
    static final List<Pop> pops = new ArrayList<>();

    record Ring(double x, double y, double z, int color, double size, long start, boolean facing) {}
    record Tile(BlockPos pos, long until) {}
    record Blade(double x, double y, double z, long start) {}
    static final List<Ring> rings = new ArrayList<>();
    static final List<Tile> tiles = new ArrayList<>();
    static final List<Blade> blades = new ArrayList<>();
    static LivingEntity target; static long targetUntil, ticks; static boolean grounded = true;

    @Override public void onInitializeClient() {
        TITLE.on = true;
        load();
        FREECAM.on = false;
        freecamKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.lumen.freecam", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_UNKNOWN, KeyBinding.Category.create(Identifier.of("lumen", "freecam"))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (freecamKey.wasPressed()) FREECAM.on = !FREECAM.on;
            if (mc.world == null || mc.player == null || mc.player.isDead()) FREECAM.on = false;
            if (!FREECAM.on) Freecam.active = false;
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((p, w, hand, hr) -> {
            if (w.isClient() && PLACE.on && p.getStackInHand(hand).getItem() instanceof net.minecraft.item.BlockItem)
                pops.add(new Pop(hr.getBlockPos().offset(hr.getSide()), ticks));
            return ActionResult.PASS;
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (TITLE.on && screen instanceof net.minecraft.client.gui.screen.TitleScreen) mc.execute(() -> mc.setScreen(new MainMenu()));
        });
        Visuals.register();
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.lumen.menu", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, KeyBinding.Category.create(Identifier.of("lumen", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.wasPressed()) mc.setScreen(new MenuScreen());
            if (mc.player != null && mc.world != null && !mc.isPaused()) tick(mc);
        });
        AttackEntityCallback.EVENT.register((p, w, hand, e, hr) -> {
            if (w.isClient() && e instanceof LivingEntity le) {
                target = le; targetUntil = ticks + 100;
                if (HIT.on) rings.add(new Ring(e.getX(), e.getY() + e.getHeight() / 2, e.getZ(), HIT.get(0), HIT.get(1) / 100.0, ticks, true));
            }
            return ActionResult.PASS;
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenKeyboardEvents.afterKeyPress(screen).register((sc, in) -> {
            if (!KEYS.on || mc.player == null) return;
            int t = KEYS.get(0);
            mc.player.playSound(t == 1 ? SoundEvents.BLOCK_WOOD_HIT : t == 2 ? SoundEvents.BLOCK_WOOL_HIT : SoundEvents.BLOCK_STONE_BUTTON_CLICK_ON,
                    t == 2 ? 0.3f : 0.5f, 1.6f + (float) Math.random() * 0.2f);
        }));
    }

    static void dot(MinecraftClient mc, ParticleEffect p, double x, double y, double z) {
        mc.world.addParticleClient(p, x, y, z, 0, 0, 0);
    }
    static DustParticleEffect dust(int c, float size) { return new DustParticleEffect(rgb(c), size); }
    static void circle(MinecraftClient mc, ParticleEffect p, double x, double y, double z, double r, int n, double spin) {
        for (int i = 0; i < n; i++) {
            double a = spin + Math.PI * 2 * i / n;
            dot(mc, p, x + Math.cos(a) * r, y, z + Math.sin(a) * r);
        }
    }

    static void tick(MinecraftClient mc) {
        ticks++;
        ClientPlayerEntity p = mc.player;
        double x = p.getX(), y = p.getY(), z = p.getZ(), top = y + p.getHeight();
        boolean now = p.isOnGround();
        if (JTILES.on && grounded && !now && p.getVelocity().y > 0) {
            BlockPos c = BlockPos.ofFloored(x, y - 0.1, z);
            for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++)
                jumpTiles.add(new Tile(c.add(i, 0, j), ticks + Math.max(Math.abs(i), Math.abs(j)) * 3));
        }
        jumpTiles.removeIf(t -> ticks - t.until > 16);
        trail.addFirst(new net.minecraft.util.math.Vec3d(x, y, z));
        while (trail.size() > TRAIL.get(1)) trail.removeLast();
        extras(mc);
        if (JUMP.on && grounded && !now && p.getVelocity().y > 0) rings.add(new Ring(x, y + 0.05, z, JUMP.get(0), JUMP.get(1) / 100.0, ticks, false));
        grounded = now;
        pops.removeIf(o -> ticks - o.start >= 8);
        if (RAIN.on && ticks % 2 == 0 && (RAIN.get(3) == 1 || mc.world.getRainGradient(1f) > 0.2f))
            for (int i = 0; i < RAIN.get(1); i++) {
                int rx = (int) Math.floor(x + Math.random() * 20 - 10), rz = (int) Math.floor(z + Math.random() * 20 - 10);
                int ry = mc.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, rx, rz);
                rings.add(new Ring(rx + Math.random(), ry + 0.03, rz + Math.random(), RAIN.get(0), 0.35, ticks, false));
            }
        rings.removeIf(r -> ticks - r.start >= 12);
        if (WALK.on && now) {
            BlockPos below = BlockPos.ofFloored(x, y - 0.1, z);
            if (tiles.stream().noneMatch(t -> t.pos.equals(below))) tiles.add(new Tile(below, ticks + WALK.get(1)));
        }
        tiles.removeIf(t -> t.until <= ticks);
        if (target != null && (target.isDead() || ticks > targetUntil)) {
            if (target.isDead() && HIT.on) {
                double mid = target.getY() + target.getHeight() / 2;
                for (int i = 0; i < 3; i++) rings.add(new Ring(target.getX(), mid, target.getZ(), HIT.get(0), 1 + i * 0.8, ticks + i * 3, true));
                for (int i = 0; i < 60; i++)
                    mc.world.addParticleClient(ParticleTypes.FIREWORK, target.getX(), mid, target.getZ(),
                            (Math.random() - 0.5) * 0.5, (Math.random() - 0.5) * 0.5, (Math.random() - 0.5) * 0.5);
            }
            if (target.isDead() && KILL.on) blades.add(new Blade(target.getX(), target.getY(), target.getZ(), ticks));
            target = null;
        }
        for (Blade b : blades) {
            long age = ticks - b.start;
            boolean white = KILL.get(0) == 1;
            double tip = b.y + Math.max(0, 8 - age * 1.6);
            ParticleEffect core = white ? ParticleTypes.END_ROD : dust(2, 1.2f);
            if (age % 2 == 0) {
                for (double h = 0; h < 3; h += 0.2) dot(mc, core, b.x, tip + h, b.z);
                double dx = p.getX() - b.x, dz = p.getZ() - b.z, len = Math.max(0.001, Math.hypot(dx, dz));
                for (double w = -0.6; w <= 0.6; w += 0.15) dot(mc, core, b.x - dz / len * w, tip + 2.3, b.z + dx / len * w);
                if (white) circle(mc, dust(1, 1f), b.x, b.y + 0.1, b.z, 0.5 + age * 0.05, 24, age * 0.1);
            }
            if (age >= 6 && age < 15) {
                double f = (age - 5) / 10.0;
                circle(mc, dust(white ? 1 : 2, (float) Math.max(0.2, 0.8 * (1 - f))), b.x, b.y + 0.1, b.z, 2 * (1 - Math.pow(1 - f, 3)), 40, 0);
            }
        }
        blades.removeIf(b -> ticks - b.start > 25);
        if (WIND.on && ticks % 100 == 1) p.playSound(SoundEvents.ITEM_ELYTRA_FLYING, WIND.get(0) / 100f, 0.6f);
    }

    /** Your own world, or a server where you are in creative or spectator. */
    static boolean allowed(MinecraftClient mc) {
    if (mc.player == null) return false;
    var server = mc.getCurrentServerEntry();
    boolean ourServer = server != null && server.address.equalsIgnoreCase("Donutsmp.net");
    return mc.isInSingleplayer() || ourServer
            || mc.player.getAbilities().creativeMode || mc.player.isSpectator();
}

    static void extras(MinecraftClient mc) {
        var renderer = (lumen.mixin.BlurAccessor) mc.gameRenderer;
        Identifier current = renderer.lumen$postId();
        boolean ours = current != null && current.getNamespace().equals("lumen");
        if (BLUR.on) {
            Identifier want = Identifier.of("lumen", "blur" + BLUR.get(0));
            if (!want.equals(current) && (current == null || ours)) renderer.lumen$setPost(want);
        } else if (ours) mc.gameRenderer.clearPostProcessor();

        marks.clear();
        if (!FINDER.on || !allowed(mc)) { found.clear(); return; }
        if (ticks % 20 == 0 || found.isEmpty()) {
            found.clear();
            var center = mc.player.getChunkPos();
            for (int cx = -4; cx <= 4; cx++) for (int cz = -4; cz <= 4; cz++)
                found.addAll(mc.world.getChunk(center.x + cx, center.z + cz).getBlockEntities().keySet());
        }
        for (BlockPos pos : found) {
            var be = mc.world.getBlockEntity(pos);
            if (be == null) continue;
            boolean storage = be instanceof net.minecraft.block.entity.LootableContainerBlockEntity
                    || be instanceof net.minecraft.block.entity.EnderChestBlockEntity;
            boolean spawner = be instanceof net.minecraft.block.entity.MobSpawnerBlockEntity;
            if (FINDER.get(storage ? 0 : spawner ? 1 : 2) == 0) continue;
            int c = spawner ? 0xFF4D6A : storage ? 0xFFC94D : 0x5CF2FF;
            double in = storage ? 0.0625 : 0, high = storage ? 0.875 : 1;
            var box = new net.minecraft.util.math.Box(pos.getX() + in, pos.getY(), pos.getZ() + in,
                    pos.getX() + 1 - in, pos.getY() + high, pos.getZ() + 1 - in);
            int pulse = (int) (50 + 30 * Math.sin(ticks * 0.2));
            net.minecraft.world.debug.gizmo.GizmoDrawing.box(box.expand(0.02),
                    net.minecraft.client.render.DrawStyle.stroked(pulse << 24 | c, 7f)).ignoreOcclusion();
            net.minecraft.world.debug.gizmo.GizmoDrawing.box(box, net.minecraft.client.render.DrawStyle.filledAndStroked(
                    0xFF000000 | c, 1.5f, (FINDER.get(4) * 255 / 100) << 24 | c)).ignoreOcclusion();
            if (FINDER.get(3) == 1) marks.add(new Mark(box.getCenter(), c));
        }
    }

    static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("lumen.json"); }
    static void save() {
        Map<String, int[]> m = new HashMap<>();
        for (Module mod : ALL) {
            int[] a = new int[mod.settings.length + 1];
            a[0] = mod.on ? 1 : 0;
            for (int i = 0; i < mod.settings.length; i++) a[i + 1] = mod.get(i);
            m.put(mod.name, a);
        }
        try { Files.writeString(file(), new Gson().toJson(m)); } catch (Exception e) { System.err.println("Lumen save failed: " + e); }
    }
    static void load() {
        if (!Files.exists(file())) return;
        try {
            var json = new Gson().fromJson(Files.readString(file()), com.google.gson.JsonObject.class);
            for (Module mod : ALL) {
                if (!json.has(mod.name)) continue;
                var a = json.getAsJsonArray(mod.name);
                mod.on = a.get(0).getAsInt() == 1;
                for (int i = 0; i < mod.settings.length && i + 1 < a.size(); i++) mod.settings[i].val = a.get(i + 1).getAsInt();
            }
        } catch (Exception e) { System.err.println("Lumen load failed: " + e); }
    }
}
