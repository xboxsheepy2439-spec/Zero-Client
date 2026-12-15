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
    public static final String[] COLOR_NAMES = {"White", "Yellow", "Red", "Blue", "Pink", "Cyan", "Purple"};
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
    static Setting color(int d) { return s("Color", 0, 6, d); }

    static final Module HALO = new Module("Halo", color(1), s("Radius %", 20, 80, 40), s("Height %", 0, 80, 35));
    static final Module WINGS = new Module("Wings", color(0), s("Size %", 50, 200, 100), s("Flap speed", 0, 10, 4));
    static final Module HAT = new Module("China Hat", color(2), s("Radius %", 30, 150, 70), s("Cone height %", 5, 80, 30), s("Rings", 2, 8, 5), s("Spin", 0, 10, 2));
    static final Module JUMP = new Module("Jump Rings", color(0), s("Size %", 50, 300, 130));
    static final Module WALK = new Module("Walk Tiles", color(5), s("Fade ticks", 5, 60, 25));
    static final Module BLOCK = new Module("Block Highlight", color(0));
    static final Module HIT = new Module("Hit Ripple", color(3), s("Size %", 50, 200, 100));
    static final Module KILL = new Module("Kill Effect", s("Red / White blade", 0, 1, 0));
    public static final Module VIEW = new Module("View Model", s("X", -100, 100, 0), s("Y", -100, 100, 0), s("Z", -100, 100, 0));
    static final Module WIND = new Module("Wind Ambience", s("Volume %", 5, 100, 25));
    static final Module KEYS = new Module("Key Sounds", s("Clicky / Clacky / Quiet", 0, 2, 0));
    static final Module[] ALL = {HALO, WINGS, HAT, JUMP, WALK, BLOCK, HIT, KILL, VIEW, WIND, KEYS};

    record Ring(double x, double y, double z, int color, double size, long start) {}
    record Tile(BlockPos pos, long until) {}
    record Blade(double x, double y, double z, long start) {}
    static final List<Ring> rings = new ArrayList<>();
    static final List<Tile> tiles = new ArrayList<>();
    static final List<Blade> blades = new ArrayList<>();
    static LivingEntity target; static long targetUntil, ticks; static boolean grounded = true;

    @Override public void onInitializeClient() {
        load();
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.lumen.menu", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT, KeyBinding.Category.create(Identifier.of("lumen", "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.wasPressed()) mc.setScreen(new MenuScreen());
            if (mc.player != null && mc.world != null && !mc.isPaused()) tick(mc);
        });
        AttackEntityCallback.EVENT.register((p, w, hand, e, hr) -> {
            if (w.isClient() && e instanceof LivingEntity le) {
                target = le; targetUntil = ticks + 100;
                if (HIT.on) rings.add(new Ring(e.getX(), e.getY() + e.getHeight() / 2, e.getZ(), HIT.get(0), HIT.get(1) / 100.0, ticks));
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
    static DustParticleEffect dust(int c, float size) { return new DustParticleEffect(COLORS[c], size); }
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
        if (!mc.options.getPerspective().isFirstPerson() && ticks % 2 == 0) {
            if (HALO.on) circle(mc, dust(HALO.get(0), 0.5f), x, top + HALO.get(2) / 100.0, z, HALO.get(1) / 100.0, 28, ticks * 0.05);
            if (HAT.on) {
                int n = HAT.get(3);
                for (int i = 0; i <= n; i++) {
                    double f = (double) i / n;
                    circle(mc, dust(HAT.get(0), 0.45f), x, top + HAT.get(2) / 100.0 * (1 - f), z,
                            HAT.get(1) / 100.0 * f, 1 + i * 6, ticks * HAT.get(4) * 0.02);
                }
            }
            if (WINGS.on) {
                double yaw = Math.toRadians(p.bodyYaw), size = WINGS.get(1) / 100.0;
                double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -fz, rz = fx;
                double flap = 0.35 + Math.sin(ticks * WINGS.get(2) * 0.05) * 0.25;
                for (int side = -1; side <= 1; side += 2)
                    for (int i = 1; i <= 10; i++)
                        for (int j = 0; j <= 3; j++) {
                            double f = i / 10.0, out = f * size * Math.cos(flap), back = 0.25 + f * size * Math.sin(flap);
                            double up = 1.2 + Math.sin(f * Math.PI) * 0.5 * size - j * 0.22 * (1 - f * 0.5) * size;
                            dot(mc, dust(WINGS.get(0), 0.45f), x + rx * out * side - fx * back, y + up, z + rz * out * side - fz * back);
                        }
            }
        }
        boolean now = p.isOnGround();
        if (JUMP.on && grounded && !now && p.getVelocity().y > 0) rings.add(new Ring(x, y + 0.05, z, JUMP.get(0), JUMP.get(1) / 100.0, ticks));
        grounded = now;
        for (Ring r : rings) {
            double f = (ticks - r.start) / 10.0, ease = 1 - Math.pow(1 - f, 3);
            circle(mc, dust(r.color, (float) Math.max(0.2, 0.8 * (1 - f))), r.x, r.y, r.z, r.size * ease, 40, 0);
        }
        rings.removeIf(r -> ticks - r.start >= 10);
        if (WALK.on && now) {
            BlockPos below = BlockPos.ofFloored(x, y - 0.1, z);
            if (tiles.stream().noneMatch(t -> t.pos.equals(below))) tiles.add(new Tile(below, ticks + WALK.get(1)));
        }
        tiles.removeIf(t -> t.until <= ticks);
        if (ticks % 4 == 0) {
            if (WALK.on) for (Tile t : tiles) square(mc, dust(WALK.get(0), 0.4f), t.pos.getX(), t.pos.getY() + 1.02, t.pos.getZ());
            if (BLOCK.on && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                BlockPos b = hit.getBlockPos();
                square(mc, dust(BLOCK.get(0), 0.35f), b.getX(), b.getY() + 1.01, b.getZ());
                square(mc, dust(BLOCK.get(0), 0.35f), b.getX(), b.getY(), b.getZ());
            }
        }
        if (target != null && (target.isDead() || ticks > targetUntil)) {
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
                for (double w = -0.6; w <= 0.6; w += 0.15) dot(mc, core, b.x + w, tip + 2.3, b.z);
                if (white) circle(mc, dust(1, 1f), b.x, b.y + 0.1, b.z, 0.5 + age * 0.05, 24, age * 0.1);
            }
            if (age == 5) rings.add(new Ring(b.x, b.y + 0.1, b.z, white ? 1 : 2, 2, ticks));
        }
        blades.removeIf(b -> ticks - b.start > 25);
        if (WIND.on && ticks % 100 == 1) p.playSound(SoundEvents.ITEM_ELYTRA_FLYING, WIND.get(0) / 100f, 0.6f);
    }

    static void square(MinecraftClient mc, ParticleEffect p, double x, double y, double z) {
        for (double i = 0; i <= 1; i += 0.2) {
            dot(mc, p, x + i, y, z); dot(mc, p, x + i, y, z + 1);
            dot(mc, p, x, y, z + i); dot(mc, p, x + 1, y, z + i);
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
