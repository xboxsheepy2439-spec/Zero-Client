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

    /** Tracers are drawn on the HUD each frame, so they stay smooth and show through walls. */
    private static void tracers(net.minecraft.client.gui.DrawContext c) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (cam == null || mc.player == null || !Lumen.FINDER.on) return;
        var camera = mc.gameRenderer.getCamera();
        var proj = mc.gameRenderer.getBasicProjectionMatrix(mc.options.getFov().getValue());
        var inverse = new org.joml.Quaternionf(camera.getRotation()).conjugate();
        float cx = c.getScaledWindowWidth() / 2f, cy = c.getScaledWindowHeight() / 2f;
        for (Lumen.Mark m : Lumen.marks) {
            var v = new org.joml.Vector3f((float) (m.pos().x - cam.x), (float) (m.pos().y - cam.y), (float) (m.pos().z - cam.z)).rotate(inverse);
            float depth = Math.max(0.05f, Math.abs(v.z));
            float dx = v.x * proj.m00() / depth * cx, dy = -v.y * proj.m11() / depth * cy;
            if (v.z > 0) { float push = 4000f / Math.max(1f, (float) Math.hypot(dx, dy)); dx *= push; dy *= push; }
            c.getMatrices().pushMatrix();
            c.getMatrices().translate(cx, cy);
            c.getMatrices().rotate((float) Math.atan2(dy, dx));
            int length = (int) Math.min(3000, Math.hypot(dx, dy));
            c.fill(6, -1, length, 1, 0x30000000 | m.color());
            c.fill(6, 0, length, 1, 0xE0000000 | m.color());
            c.getMatrices().popMatrix();
        }
    }

    private static void diamond(Vec3d q, double size, int c) {
        Vec3d n = cam.subtract(q).normalize(), u = n.crossProduct(new Vec3d(0, 1, 0)).normalize().multiply(size);
        Vec3d w = u.crossProduct(n);
        quad(q.add(w), q.add(u), q.subtract(w), q.subtract(u), c, c);
    }

    static void register() {
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                net.minecraft.util.Identifier.of("lumen", "tracers"), (context, counter) -> tracers(context));
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ctx -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || ctx.matrices() == null || ctx.consumers() == null) return;
            out = ctx.consumers().getBuffer(RenderLayers.debugQuads());
            mat = ctx.matrices().peek().getPositionMatrix();
            cam = ctx.worldState().cameraRenderState.pos;
            float delta = mc.getRenderTickCounter().getTickProgress(false);
            glow = false;
            if (Lumen.PLANET.on) planet();
            draw(mc, delta);
            // second, additive pass gives every shape a bloom-like shine
            out = ctx.consumers().getBuffer(RenderLayers.lightning());
            glow = true;
            draw(mc, delta);
        });
    }

    private static int argb(int color, double alpha) {
        return (int) (MathHelper.clamp(alpha, 0, 1) * 255) << 24 | Lumen.rgb(color);
    }
    private static boolean glow;
    private static void v(Vec3d p, int c) {
        if (glow) c = ((c >>> 24) * 2 / 5) << 24 | (c & 0xFFFFFF);
        out.vertex(mat, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).color(c);
    }
    private static void quad(Vec3d a, Vec3d b, Vec3d c, Vec3d d, int ab, int cd) {
        v(a, ab); v(b, ab); v(c, cd); v(d, cd);
        if (glow) { v(d, cd); v(c, cd); v(b, ab); v(a, ab); }
    }
    private static Vec3d polar(Vec3d o, Vec3d u, Vec3d w, double r, double a) {
        return o.add(u.multiply(Math.cos(a) * r)).add(w.multiply(Math.sin(a) * r));
    }
    /** A band between two radii in the plane (u, w), shading from one alpha to the other. */
    private static void band(Vec3d o, Vec3d u, Vec3d w, double r1, double r2, int c1, int c2) {
        for (int i = 0; i < (r2 < 0.6 ? 20 : 72); i++) {
            double n = r2 < 0.6 ? 20 : 72, a = TAU * i / n, b = TAU * (i + 1) / n;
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
        if ((!mc.options.getPerspective().isFirstPerson() || Freecam.active) && !p.isInvisible()) {
            Vec3d feet = p.getLerpedPos(delta);
            Vec3d head = feet.add(0, p.getHeight(), 0);
            if (Lumen.HALO.on) halo(head, time);
            if (Lumen.HAT.on) hat(head, time);
            if (Lumen.WINGS.on) wings(feet, Math.toRadians(MathHelper.lerpAngleDegrees(delta, p.lastBodyYaw, p.bodyYaw)), time);
        }
        if (Lumen.TRAIL.on && (!mc.options.getPerspective().isFirstPerson() || Freecam.active)) {
            Vec3d last = p.getLerpedPos(delta);
            int i = 0, size = Lumen.trail.size();
            for (Vec3d next : Lumen.trail) {
                if (i++ == 0) continue;
                double a1 = 0.65 * (1 - (i - 1.0) / size), a2 = 0.65 * (1 - (double) i / size);
                quad(last.add(0, 0.15, 0), last.add(0, 1.1, 0), next.add(0, 1.1, 0), next.add(0, 0.15, 0),
                        argb(Lumen.TRAIL.get(0), a1), argb(Lumen.TRAIL.get(0), a2));
                last = next;
            }
        }
        if (Lumen.TARGET.on && Lumen.target != null && !Lumen.target.isDead()) {
            var t = Lumen.target;
            Vec3d base = t.getLerpedPos(delta);
            double r = t.getWidth() * 0.9, h = t.getHeight() * (0.5 + 0.5 * Math.sin(time * 0.15));
            glowRing(base.add(0, h, 0), X, Z, r, 0.035, Lumen.TARGET.get(0), 1);
            for (int i = 0; i < 3; i++)
                diamond(polar(base.add(0, t.getHeight() + 0.35, 0), X, Z, 0.35, time * 0.12 + TAU * i / 3), 0.09, argb(Lumen.TARGET.get(0), 0.95));
        }
        if (Lumen.FIREFLY.on) for (int i = 0; i < Lumen.FIREFLY.get(1); i++) {
            double px = i * 7.31 + Math.sin(time * 0.02 + i) * 1.5, py = i * 3.77 + Math.sin(time * 0.03 + i * 2) * 0.8,
                    pz = i * 11.93 + Math.cos(time * 0.017 + i) * 1.5;
            Vec3d q = cam.add(wrap(px - cam.x, 28), wrap(py - cam.y, 14), wrap(pz - cam.z, 28));
            double glowing = 0.4 + 0.6 * Math.abs(Math.sin(time * 0.07 + i * 1.7));
            diamond(q, 0.035, argb(Lumen.FIREFLY.get(0), glowing));
            diamond(q, 0.11, argb(Lumen.FIREFLY.get(0), glowing * 0.2));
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
        for (Lumen.Pop o : Lumen.pops) {
            if (mc.world.isAir(o.pos())) continue;
            double f = MathHelper.clamp((time - o.start()) / 8.0, 0, 1), g = 0.22 * Math.sin(f * Math.PI * 1.5) * (1 - f) + 0.004;
            Vec3d a = Vec3d.of(o.pos());
            box(a.add(-g, -g, -g), a.add(1 + g, 1 + g, 1 + g), Lumen.PLACE.get(0), 0.3 * (1 - f), 1 - f);
        }
        if (Lumen.RAIN.on && Lumen.RAIN.get(2) == 1 && (Lumen.RAIN.get(3) == 1 || mc.world.getRainGradient(1f) > 0.2f)) {
            int px = p.getBlockX(), pz = p.getBlockZ();
            for (int x = px - 10; x <= px + 10; x++) for (int z = pz - 10; z <= pz + 10; z++) {
                if (Math.floorMod(x * 73428767 ^ z * 912931, 29) != 0) continue;
                Vec3d o = new Vec3d(x + 0.5, mc.world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING, x, z) + 0.012, z + 0.5);
                band(o, X, Z, 0, 0.55, argb(Lumen.RAIN.get(0), 0.3), argb(Lumen.RAIN.get(0), 0.22));
                band(o, X, Z, 0.55, 0.75, argb(Lumen.RAIN.get(0), 0.22), argb(Lumen.RAIN.get(0), 0));
            }
        }
        for (Lumen.Tile t : Lumen.jumpTiles) {
            double f = (time - t.until()) / 14.0;
            if (f < 0 || f > 1) continue;
            Vec3d a = Vec3d.of(t.pos()).add(0.05, 1.01 + Math.sin(f * Math.PI) * 0.22, 0.05);
            box(a, a.add(0.9, 0.03, 0.9), Lumen.JTILES.get(0), 0.45 * (1 - f), 1 - f);
        }
        if (Lumen.BLOCK.on && mc.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            Vec3d o = Vec3d.of(hit.getBlockPos());
            double pulse = 0.14 + 0.06 * Math.sin(time * 0.15);
            box(o.add(-0.003, -0.003, -0.003), o.add(1.003, 1.003, 1.003), Lumen.BLOCK.get(0), pulse, 0.95);
        }
    }

    private static double wrap(double v, double span) {
        return v - span * Math.floor(v / span) - span / 2;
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

    // Saturn, Jupiter, Earth, Mars, Uranus, Pluto, Moon
    private static final int[][] SKY = {{0xE3CB8F, 0xC9A86A}, {0xD9B38C, 0x9C6B4A}, {0x2F6FD6, 0x3FA05A}, {0xC1552F, 0x8E3A22},
            {0x9FE3E8, 0x86CFDB}, {0xCDB9A5, 0x8F7A6B}, {0xD8D8D8, 0x999999}};
    private static void planet() {
        int k = Lumen.PLANET.get(0);
        double r = Lumen.PLANET.get(1), el = Math.toRadians(Lumen.PLANET.get(2)), az = Math.toRadians(Lumen.PLANET.get(3));
        Vec3d o = cam.add(Math.cos(el) * Math.cos(az) * 180, Math.sin(el) * 180, Math.cos(el) * Math.sin(az) * 180);
        Vec3d sun = new Vec3d(-0.5, 0.6, 0.6).normalize();
        for (int i = 0; i < 32; i++) for (int j = 0; j < 48; j++) {
            double lat = Math.PI * i / 32 - Math.PI / 2, lat2 = Math.PI * (i + 1) / 32 - Math.PI / 2, a = TAU * j / 48, b = TAU * (j + 1) / 48;
            Vec3d n = sphere((lat + lat2) / 2, (a + b) / 2);
            if (n.dotProduct(cam.subtract(o.add(n.multiply(r)))) <= 0) continue;
            double pattern = k == 2 || k >= 5 ? Math.sin(a * 3 + Math.sin(lat * 5) * 2) * Math.cos(lat * 4 + a) : Math.sin(lat * (k == 1 ? 14 : 9));
            int base = SKY[k][pattern > 0.2 ? 1 : 0];
            double light = 0.3 + 0.7 * Math.max(0, n.dotProduct(sun));
            int c = 0xFF000000 | (int) ((base >> 16 & 255) * light) << 16 | (int) ((base >> 8 & 255) * light) << 8 | (int) ((base & 255) * light);
            quad(o.add(sphere(lat, a).multiply(r)), o.add(sphere(lat, b).multiply(r)), o.add(sphere(lat2, b).multiply(r)), o.add(sphere(lat2, a).multiply(r)), c, c);
        }
        if (k == 0 || k == 4) {
            Vec3d u = new Vec3d(1, 0.25, 0).normalize(), w = new Vec3d(0, 0.35, 1).normalize();
            for (int i = 0; i < 6; i++) {
                int c = (i % 2 == 0 ? 0xC0000000 : 0x70000000) | SKY[k][i % 2];
                band(o, u, w, r * (1.35 + i * 0.13), r * (1.46 + i * 0.13), c, c);
            }
        }
    }
    private static Vec3d sphere(double lat, double a) {
        return new Vec3d(Math.cos(lat) * Math.cos(a), Math.sin(lat), Math.cos(lat) * Math.sin(a));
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
        for (int i = 0; i < 6; i++) {
            Vec3d q = polar(o, X, Z, r * 1.35, time * 0.06 + TAU * i / 6).add(0, Math.sin(time * 0.15 + i) * 0.06, 0);
            double sz = 0.025 + 0.012 * Math.sin(time * 0.3 + i * 2);
            int c = argb(color, 1);
            quad(q.add(0, sz * 2, 0), q.add(sz, 0, 0), q.add(0, -sz * 2, 0), q.add(-sz, 0, 0), c, c);
            quad(q.add(0, sz * 2, 0), q.add(0, 0, sz), q.add(0, -sz * 2, 0), q.add(0, 0, -sz), c, c);
        }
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
