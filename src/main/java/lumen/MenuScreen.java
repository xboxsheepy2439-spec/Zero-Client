package lumen;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

public class MenuScreen extends Screen {
    private final long opened = Util.getMeasuringTimeMs();
    private Lumen.Module selected = Lumen.ALL[0];
    private Lumen.Setting dragging;
    private long clickTime; private int clickX, clickY;

    MenuScreen() { super(Text.literal("Lumen")); }
    @Override public boolean shouldPause() { return false; }
    @Override public void removed() { Lumen.save(); }

    private int left() { return width / 2 - 160; }
    private int top() { return height / 2 - 108; }

    private static void glass(DrawContext c, int x, int y, int w, int h, int color) {
        int r = 4;
        for (int i = 0; i < r; i++) {
            int in = r - (int) Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5));
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        float t = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 220f);
        float ease = 1 - (1 - t) * (1 - t) * (1 - t);
        int a = Math.max(8, (int) (255 * ease)) << 24;
        int x = left(), y = top() + (int) ((1 - ease) * 14);
        glass(c, x, y, 320, 216, (int) (70 * ease) << 24 | 0xFFFFFF);
        c.drawTextWithShadow(textRenderer, "LUMEN", x + 10, y + 8, a | 0xFFFFFF);
        for (int i = 0; i < Lumen.ALL.length; i++) {
            Lumen.Module m = Lumen.ALL[i];
            int ry = y + 22 + i * 17;
            glass(c, x + 8, ry, 120, 15, m == selected ? 0x60FFFFFF : 0x28FFFFFF);
            c.drawTextWithShadow(textRenderer, m.name, x + 14, ry + 4, a | (m.on ? 0xFFFFFF : 0x999999));
            glass(c, x + 112, ry + 3, 10, 9, m.on ? 0xFF7CFFB2 : 0x50000000);
        }
        c.drawTextWithShadow(textRenderer, selected.name, x + 142, y + 26, a | 0xFFFFFF);
        for (int i = 0; i < selected.settings.length; i++) {
            Lumen.Setting s = selected.settings[i];
            int ry = y + 44 + i * 28;
            String value = s.name.equals("Color") ? Lumen.COLOR_NAMES[s.val] : String.valueOf(s.val);
            c.drawTextWithShadow(textRenderer, s.name + ": " + value, x + 142, ry, a | 0xDDDDDD);
            glass(c, x + 142, ry + 12, 166, 8, 0x50000000);
            int knob = x + 142 + (s.val - s.min) * 158 / (s.max - s.min);
            glass(c, knob, ry + 11, 8, 10, a | 0xFFFFFF);
        }
        float k = (Util.getMeasuringTimeMs() - clickTime) / 250f;
        if (k < 1) {
            int r = 3 + (int) (k * 12);
            glass(c, clickX - r, clickY - r, r * 2, r * 2, (int) (90 * (1 - k)) << 24 | 0xFFFFFF);
        }
    }

    private void slide(double mx) {
        double f = Math.max(0, Math.min(1, (mx - left() - 146) / 158.0));
        dragging.val = dragging.min + (int) Math.round(f * (dragging.max - dragging.min));
    }

    @Override public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        clickTime = Util.getMeasuringTimeMs(); clickX = (int) mx; clickY = (int) my;
        int x = left(), y = top();
        for (int i = 0; i < Lumen.ALL.length; i++) {
            int ry = y + 22 + i * 17;
            if (mx >= x + 8 && mx < x + 128 && my >= ry && my < ry + 15) {
                selected = Lumen.ALL[i];
                if (mx >= x + 108 || click.button() == 1) selected.on = !selected.on;
                return true;
            }
        }
        for (int i = 0; i < selected.settings.length; i++) {
            int ry = y + 54 + i * 28;
            if (mx >= x + 142 && mx <= x + 308 && my >= ry && my <= ry + 14) { dragging = selected.settings[i]; slide(mx); return true; }
        }
        return super.mouseClicked(click, doubled);
    }
    @Override public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging != null) { slide(click.x()); return true; }
        return super.mouseDragged(click, dx, dy);
    }
    @Override public boolean mouseReleased(Click click) { dragging = null; return super.mouseReleased(click); }
    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) { close(); return true; }
        return super.keyPressed(input);
    }
}
