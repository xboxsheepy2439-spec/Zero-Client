package lumen;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

final class Visuals {
    private static VertexConsumer out;
    private static Matrix4f mat;
    private static Vec3d cam;
    private static final double TAU = Math.PI * 2;

    static void register() {
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ctx -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || ctx.matrices() == null || ctx.consumers() == null) return;
            out = ctx.consumers().getBuffer(RenderLayers.debugQuads());
            mat = ctx.matrices().peek().getPositionMatrix();
            cam = ctx.worldState().cameraRenderState.pos;
            draw(mc, mc.getRenderTickCounter().getTickProgress(false));
        });
    }

    private static int argb(int color, double alpha) {
        return (int) (MathHelper.clamp(alpha, 0, 1) * 255) << 24 | Lumen.COLORS[color];
    }
    private static void v(Vec3d p, int c) {
        out.vertex(mat, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(c);
    }
    private static void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ab, int cd) {
        v(a, ab); v(b, ab); v(c, cd); v(d, cd);
    }
    private static Vec3d polar(Vec3d o, Vec3d u, Vec3d w, double r, double a) {
        return o.add(u.multiply(Math.cos(a) * r)).add(w.multiply(Math.sin(a) * r));
    }
    /** A band between two radii in the plane (u, w), shading from one alpha to the other. */
    private static void band(Vec3d o, Vec3d u, Vec3d w, double r1, double r2, int c1, int c2) {
        for (int i = 0; i < 64; i++) {
            double a = TAU * i / 64, b = TAU * (i + 1) / 64;
            quad(polar(o, u, w, r1, a), polar(o, u, w, r1, b), polar(o, u, w, r2, b), polar(o, u, w, r2, a), c1, c2);
        }
    }
    private static void glowRing(Vec3d o, Vec3d u, Vec3d w, double r, double width, int color, double alpha) {
        int core = argb(color, alpha), none = argb(color, 0);
        band(o, u, w, Math.max(0, r - width * 4), r - width / 2, none, argb(color, alpha * 0.35));
        band(o, u, w, r - width / 2, r + width / 2, core, core);
        band(o, u, w, r + width / 2, r + width * 4, argb(color, alpha * 0.35), none);
    }
    private static final Vec3d X = new Vec3d(1, 0, 0), Z = new Vec3d(0, 0, 1);

    private static void draw(MinecraftClient mc, float delta) {
        ClientPlayerEntity p = mc.player;
        double time = Lumen.ticks + delta;
        if (!mc.options.getPerspective().isFirstPerson() && !p.isInvisible()) {
            Vec3d feet = p.getLerpedPos(delta);
            Vec3d head = feet.add(0, p.getHeight(), 0);
            if (Lumen.HALO.on) halo(head, time);
            if (Lumen.HAT.on) hat(head, time);
            if (Lumen.WINGS.on) wings(feet, Math.toRadians(MathHelper.lerpAngleDegrees(delta, p.lastBodyYaw, p.bodyYaw)), time);
        }
        for (Lumen.Ring r : Lumen.rings) {
            double f = MathHelper.clamp((time - r.start()) / 12.0, 0, 1), ease = 1 - Math.pow(1 - f, 3);
            Vec3d o = new Vec3d(r.x(), r.y(), r.z()), u = X, w = Z;
            if (r.facing()) {
                Vec3d n = cam.subtract(o).normalize();
                u = n.crossProduct(new Vec3d(0, 1, 0)).normalize();
                w = u.crossProduct(n);
            }
            glowRing(o, u, w, r.size() * ease, 0.05 * (1 - f) + 0.01, r.color(), 1 - f);
            if (f > 0.2) glowRing(o, u, w, r.size() * ease * 0.6, 0.02, r.color(), (1 - f) * 0.7);
        }
        if (Lumen.WALK.on) for (Lumen.Tile t : Lumen.tiles) {
            double fade = MathHelper.clamp((t.until() - time) / Lumen.WALK.get(1), 0, 1);
            Vec3d o = Vec3d.of(t.pos()).add(0, 1.005, 0);
            box(o.add(0.04, 0, 0.04), o.add(0.96, 0.004, 0.96), Lumen.WALK.get(0), fade * 0.3, fade);
        }
        if (Lumen.BLOCK.on && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            Vec3d o = Vec3d.of(hit.getBlockPos());
            double pulse = 0.14 + 0.06 * Math.sin(time * 0.15);
            box(o.add(-0.003, -0.003, -0.003), o.add(1.003, 1.003, 1.003), Lumen.BLOCK.get(0), pulse, 0.95);
        }
    }

    private static void cuboid(Vec3d a, Vec3d b, int c) {
        Vec3d p000 = a, p100 = new Vec3d(b.x, a.y, a.z), p101 = new Vec3d(b.x, a.y, b.z), p001 = new Vec3d(a.x, a.y, b.z);
        Vec3d up = new Vec3d(0, b.y - a.y, 0);
        Vec3d[] low = {p000, p100, p101, p001};
        quad(p000, p100, p101, p001, c, c);
        quad(p000.add(up), p100.add(up), p101.add(up), p001.add(up), c, c);
        for (int i = 0; i < 4; i++) quad(low[i], low[(i + 1) % 4], low[(i + 1) % 4].add(up), low[i].add(up), c, c);
    }
    private static void box(Vec3d a, Vec3d b, int color, double fill, double edge) {
        cuboid(a, b, argb(color, fill));
        double t = 0.012;
        int c = argb(color, edge);
        for (int i = 0; i < 4; i++) {
            double x = (i & 1) == 0 ? a.x : b.x, y = (i & 2) == 0 ? a.y : b.y, z = (i & 2) == 0 ? a.z : b.z;
            double y2 = (i & 2) == 0 ? a.y : b.y;
            cuboid(new Vec3d(a.x, y2 - t, (i & 1) == 0 ? a.z - t : b.z - t), new Vec3d(b.x, y2 + t, (i & 1) == 0 ? a.z + t : b.z + t), c);
            cuboid(new Vec3d(x - t, y - t, a.z), new Vec3d(x + t, y + t, b.z), c);
            double px = (i & 1) == 0 ? a.x : b.x;
            cuboid(new Vec3d(px - t, a.y, z - t), new Vec3d(px + t, b.y, z + t), c);
        }
    }

    private static void halo(Vec3d head, double time) {
        int color = Lumen.HALO.get(0);
        double r = Lumen.HALO.get(1) / 100.0;
        Vec3d o = head.add(0, Lumen.HALO.get(2) / 100.0 + Math.sin(time * 0.08) * 0.03, 0);
        for (int i = 0; i < 64; i++) for (int j = 0; j < 10; j++) {
            double a = TAU * i / 64, b = TAU * (i + 1) / 64, c = TAU * j / 10, d = TAU * (j + 1) / 10;
            double shine = 0.7 + 0.3 * Math.max(0, Math.sin(a - time * 0.12));
            v(torus(o, r, a, c), argb(color, shine)); v(torus(o, r, b, c), argb(color, shine));
            v(torus(o, r, b, d), argb(color, shine)); v(torus(o, r, a, d), argb(color, shine));
        }
        glowRing(o, X, Z, r, 0.04, color, 0.45);
    }
    private static Vec3d torus(Vec3d o, double r, double a, double c) {
        double tube = 0.028, rr = r + Math.cos(c) * tube;
        return o.add(Math.cos(a) * rr, Math.sin(c) * tube, Math.sin(a) * rr);
    }

    private static void hat(Vec3d head, double time) {
        int color = Lumen.HAT.get(0), rings = Lumen.HAT.get(3);
        double r = Lumen.HAT.get(1) / 100.0, h = Lumen.HAT.get(2) / 100.0, alpha = Lumen.HAT.get(5) / 100.0;
        double spin = time * Lumen.HAT.get(4) * 0.02;
        Vec3d rim = head.add(0, 0.02, 0), tip = rim.add(0, h, 0);
        for (int i = 0; i < 64; i++) {
            double a = TAU * i / 64, b = TAU * (i + 1) / 64;
            double shade = 0.75 + 0.25 * Math.sin(a * 2 + spin);
            quad(tip, tip, polar(rim, X, Z, r, b), polar(rim, X, Z, r, a), argb(color, alpha), argb(color, alpha * shade * 0.7));
        }
        for (int i = 1; i < rings; i++) {
            double f = (double) i / rings;
            band(rim.add(0, h * (1 - f) + 0.004, 0), X, Z, r * f - 0.006, r * f + 0.006, argb(color, 0.8), argb(color, 0.8));
        }
        glowRing(rim, X, Z, r, 0.018, color, 1);
    }

    private static void wings(Vec3d feet, double yaw, double time) {
        int color = Lumen.WINGS.get(0);
        double size = Lumen.WINGS.get(1) / 100.0;
        Vec3d fwd = new Vec3d(-Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3d(-fwd.z, 0, fwd.x);
        double flap = 0.45 + Math.sin(time * Lumen.WINGS.get(2) * 0.05) * 0.3;
        for (int side = -1; side <= 1; side += 2) {
            Vec3d span = right.multiply(side * Math.cos(flap)).subtract(fwd.multiply(Math.sin(flap)));
            Vec3d root = feet.add(fwd.multiply(-0.22)).add(right.multiply(side * 0.08)).add(0, 1.2, 0);
            // two layers of feathers: long outer ones, then short bright ones on top
            for (int layer = 0; layer < 2; layer++) {
                int count = layer == 0 ? 14 : 10;
                for (int i = 0; i < count; i++) {
                    double f = (i + 0.5) / count;
                    Vec3d start = bone(root, span, size, f).add(fwd.multiply(-0.012 * layer));
                    double len = size * (layer == 0 ? 0.35 + 0.65 * f : 0.2 + 0.2 * f);
                    Vec3d end = start.add(span.multiply(f * f * len * 0.8)).add(0, -len * (1 - f * 0.45), 0);
                    Vec3d mid = start.lerp(end, 0.55), wide = span.multiply(size * (layer == 0 ? 0.065 : 0.055));
                    int solid = argb(color, layer == 0 ? 0.55 : 0.8), faint = argb(color, layer == 0 ? 0.12 : 0.4);
                    quad(start, start, mid.add(wide), mid.subtract(wide), solid, solid);
                    quad(mid.subtract(wide), mid.add(wide), end, end, solid, faint);
                }
            }
            for (int i = 0; i < 16; i++) {
                Vec3d a = bone(root, span, size, i / 16.0), b = bone(root, span, size, (i + 1) / 16.0);
                Vec3d t = new Vec3d(0, 0.03 * (1 - i / 20.0), 0);
                quad(a.subtract(t), b.subtract(t), b.add(t), a.add(t), argb(color, 1), argb(color, 1));
            }
        }
    }
    private static Vec3d bone(Vec3d root, Vec3d span, double size, double f) {
        return root.add(span.multiply(f * size * 1.25)).add(0, Math.sin(f * 2.4) * 0.55 * size, 0);
    }
}
