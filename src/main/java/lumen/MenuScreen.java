package lumen;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;
import java.util.HashMap;
import java.util.Map;

public class MenuScreen extends Screen {
    private static final String[] TABS = {"Cosmetics", "World", "Utility", "Client"};
    private static final Lumen.Module[][] GROUPS = {
            {Lumen.HALO, Lumen.WINGS, Lumen.HAT, Lumen.JTILES, Lumen.TRAIL, Lumen.FIREFLY},
            {Lumen.PLANET, Lumen.RAIN, Lumen.FOG, Lumen.JUMP, Lumen.WALK, Lumen.BLOCK, Lumen.PLACE, Lumen.WIND},
            {Lumen.HIT, Lumen.KILL, Lumen.FINDER, Lumen.TARGET, Lumen.FREECAM},
            {Lumen.BLUR, Lumen.VIEW, Lumen.ASPECT, Lumen.KEYS, Lumen.TITLE}};
    private static final String[] PLANETS = {"Saturn", "Jupiter", "Earth", "Mars", "Uranus", "Pluto", "Moon"};
    private static int tab;
    private final long opened = Util.getMeasuringTimeMs();
    private final Map<Object, Float> anim = new HashMap<>();
    private Lumen.Module selected = GROUPS[tab][0];
    private Lumen.Setting dragging;
    private boolean binding;
    private long clickTime; private int clickX, clickY;

    MenuScreen() { super(Text.literal("Lumen")); }
    @Override public boolean shouldPause() { return false; }
    @Override public void removed() { Lumen.save(); }
    private int left() { return width / 2 - 190; }
    private int top() { return height / 2 - 115; }

    static void round(DrawContext c, int x, int y, int w, int h, int r, int color) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            int in = r - (int) Math.round(Math.sqrt(r * r - (r - i - 0.5) * (r - i - 0.5)));
            c.fill(x + in, y + i, x + w - in, y + i + 1, color);
            c.fill(x + in, y + h - i - 1, x + w - in, y + h - i, color);
        }
        c.fill(x, y + r, x + w, y + h - r, color);
    }
    /** Eases a stored value toward its target each frame, for sliding highlights and toggles. */
    private float ease(Object key, float to) {
        float now = anim.getOrDefault(key, to);
        now += (to - now) * 0.25f;
        anim.put(key, now);
        return now;
    }

    @Override public void render(DrawContext c, int mx, int my, float delta) {
        float t = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 260f), e = 1 - (1 - t) * (1 - t) * (1 - t);
        int x = left(), y = top() + (int) ((1 - e) * 18), accent = 0xFF000000 | Lumen.rgb(Lumen.TITLE.get(0));
        round(c, x - 1, y - 1, 382, 232, 11, (int) (60 * e) << 24 | 0xFFFFFF);
        round(c, x, y, 380, 230, 10, (int) (200 * e) << 24 | 0x10121A);
        c.drawTextWithShadow(textRenderer, "LUMEN", x + 14, y + 12, accent);
        round(c, x + 8, (int) ease("tab", y + 34 + tab * 24), 72, 20, 6, 0x30FFFFFF);
        for (int i = 0; i < TABS.length; i++)
            c.drawTextWithShadow(textRenderer, TABS[i], x + 16, y + 40 + i * 24, i == tab ? 0xFFFFFFFF : 0xFF8A8F9C);
        for (int i = 0; i < GROUPS[tab].length; i++) {
            Lumen.Module m = GROUPS[tab][i];
            int ry = y + 10 + i * 26;
            boolean hover = mx >= x + 88 && mx < x + 222 && my >= ry && my < ry + 23;
            round(c, x + 88, ry, 134, 23, 7, m == selected ? 0x38FFFFFF : hover ? 0x24FFFFFF : 0x12FFFFFF);
            c.drawTextWithShadow(textRenderer, m.name, x + 95, ry + 8, m.on ? 0xFFFFFFFF : 0xFF9AA0AD);
            float on = ease(m, m.on ? 1 : 0);
            round(c, x + 200, ry + 6, 18, 11, 5, m.on ? accent : 0xFF3A3E4B);
            round(c, x + 201 + (int) (on * 7), ry + 7, 9, 9, 4, 0xFFFFFFFF);
        }
        round(c, x + 230, y + 8, 142, 214, 8, 0x14FFFFFF);
        c.drawTextWithShadow(textRenderer, selected.name, x + 238, y + 16, accent);
        for (int i = 0; i < selected.settings.length; i++) {
            Lumen.Setting s = selected.settings[i];
            int ry = y + 36 + i * 30;
            String value = s.name.equals("Color") ? Lumen.COLOR_NAMES[s.val] : s.name.equals("Planet") ? PLANETS[s.val] : String.valueOf(s.val);
            c.drawTextWithShadow(textRenderer, s.name, x + 238, ry, 0xFFC9CDD8);
            c.drawTextWithShadow(textRenderer, value, x + 364 - textRenderer.getWidth(value), ry + 10, 0xFFFFFFFF);
            int fill = (int) ease(s, (s.val - s.min) * 126f / (s.max - s.min));
            round(c, x + 238, ry + 21, 126, 4, 2, 0xFF2C303C);
            round(c, x + 238, ry + 21, Math.max(4, fill), 4, 2, accent);
            round(c, x + 234 + fill, ry + 19, 8, 8, 4, 0xFFFFFFFF);
        }
        if (selected == Lumen.FREECAM) {
            round(c, x + 238, y + 38, 126, 20, 6, binding ? 0x60FFFFFF : 0x28FFFFFF);
            String key = binding ? "Press any key..." : "Key: " + Lumen.freecamKey.getBoundKeyLocalizedText().getString();
            c.drawTextWithShadow(textRenderer, key, x + 244, y + 44, 0xFFFFFFFF);
            c.drawTextWithShadow(textRenderer, "Scroll = speed", x + 238, y + 68, 0xFF8A8F9C);
            c.drawTextWithShadow(textRenderer, "Creative on servers", x + 238, y + 80, 0xFF8A8F9C);
        }
        float k = (Util.getMeasuringTimeMs() - clickTime) / 300f;
        if (k < 1) {
            int r = 3 + (int) (k * 14);
            round(c, clickX - r, clickY - r, r * 2, r * 2, r, (int) (80 * (1 - k)) << 24 | 0xFFFFFF);
        }
    }

    private void bind(net.minecraft.client.util.InputUtil.Key key) {
        Lumen.freecamKey.setBoundKey(key);
        net.minecraft.client.option.KeyBinding.updateKeysByCode();
        client.options.write();
        binding = false;
    }
    private void slide(double mx) {
        double f = Math.max(0, Math.min(1, (mx - left() - 238) / 126.0));
        dragging.val = dragging.min + (int) Math.round(f * (dragging.max - dragging.min));
    }
    @Override public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        clickTime = Util.getMeasuringTimeMs(); clickX = (int) mx; clickY = (int) my;
        if (binding) { bind(net.minecraft.client.util.InputUtil.Type.MOUSE.createFromCode(click.button())); return true; }
        int x = left(), y = top();
        if (selected == Lumen.FREECAM && mx >= x + 238 && mx < x + 364 && my >= y + 38 && my < y + 58) { binding = true; return true; }
        for (int i = 0; i < TABS.length; i++)
            if (mx >= x + 8 && mx < x + 80 && my >= y + 34 + i * 24 && my < y + 54 + i * 24) { tab = i; selected = GROUPS[i][0]; anim.keySet().removeIf(o -> o != "tab"); return true; }
        for (int i = 0; i < GROUPS[tab].length; i++)
            if (mx >= x + 88 && mx < x + 222 && my >= y + 10 + i * 26 && my < y + 33 + i * 26) {
                selected = GROUPS[tab][i];
                if (mx >= x + 196 || click.button() == 1) selected.on = !selected.on;
                return true;
            }
        for (int i = 0; i < selected.settings.length; i++) {
            int ry = y + 52 + i * 30;
            if (mx >= x + 234 && mx <= x + 368 && my >= ry && my <= ry + 14) { dragging = selected.settings[i]; slide(mx); return true; }
        }
        return super.mouseClicked(click, doubled);
    }
    @Override public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging != null) { slide(click.x()); return true; }
        return super.mouseDragged(click, dx, dy);
    }
    @Override public boolean mouseReleased(Click click) { dragging = null; return super.mouseReleased(click); }
    @Override public boolean keyPressed(KeyInput input) {
        if (binding) {
            bind(input.key() == GLFW.GLFW_KEY_ESCAPE ? net.minecraft.client.util.InputUtil.UNKNOWN_KEY
                    : net.minecraft.client.util.InputUtil.fromKeyCode(input));
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) { close(); return true; }
        return super.keyPressed(input);
    }
}
