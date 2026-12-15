package lumen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

public final class Freecam {
    public static boolean active;
    public static Vec3d pos = Vec3d.ZERO;
    public static float yaw, pitch;
    private static double speed = 10;
    private static long last;

    /** Called every frame by the camera mixin: flies the camera. */
    public static void frame(Entity player, float delta) {
        long now = System.nanoTime();
        if (!active) {
            active = true;
            pos = player.getCameraPosVec(delta);
            yaw = player.getYaw();
            pitch = player.getPitch();
            last = now;
        }
        double dt = Math.min(0.1, (now - last) / 1e9);
        last = now;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null) return;
        var o = mc.options;
        double forward = axis(o.forwardKey.isPressed(), o.backKey.isPressed());
        double side = axis(o.rightKey.isPressed(), o.leftKey.isPressed());
        double up = axis(o.jumpKey.isPressed(), o.sneakKey.isPressed());
        double r = Math.toRadians(yaw);
        Vec3d move = new Vec3d(-Math.sin(r) * forward - Math.cos(r) * side, up, Math.cos(r) * forward - Math.sin(r) * side);
        if (move.lengthSquared() > 0) pos = pos.add(move.normalize().multiply(speed * dt));
    }
    private static double axis(boolean plus, boolean minus) {
        return (plus ? 1 : 0) - (minus ? 1 : 0);
    }
    public static void look(double dx, double dy) {
        yaw += (float) (dx * 0.15);
        pitch = Math.max(-90, Math.min(90, pitch + (float) (dy * 0.15)));
    }
    public static void scroll(double amount) {
        if (amount == 0) return;
        speed = Math.max(1, Math.min(100, speed * (amount > 0 ? 1.25 : 0.8)));
        var p = MinecraftClient.getInstance().player;
        if (p != null) p.sendMessage(Text.literal("Freecam speed: " + Math.round(speed)), true);
    }
}
