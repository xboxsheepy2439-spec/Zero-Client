package lumen;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** The title screen, plus its own theme editor (Right Shift). */
public class MainMenu extends Screen {
    private static final String[] BUTTONS = {"Singleplayer", "Multiplayer", "Options", "Quit"};
    private static final String[] BACKS = {"Midnight", "Sunset", "Ocean"};
    private static final int[][] SKY = {{0xFF0B0D17, 0xFF241B45}, {0xFF2A1130, 0xFF9A4A3C}, {0xFF04121F, 0xFF0F4C63}};
    private boolean editing;
    private final float[] hover = new float[4];

    MainMenu() { super(Text.literal("Lumen")); }
    @Override public void renderBackground(DrawContext c, int mx, int my, float delta) {
        int[] g = SKY[Lumen.TITLE.get(1)];
        c.fillGradient(0, 0, width, height, g[0], g[1]);
        long now = System.currentTimeMillis();
        for (int i = 0; i < 40; i++) {
            int px = (int) ((i * 97 + now / (60 + i % 5 * 20)) % (width + 10)), py = i * 53 % height;
            MenuScreen.round(c, px, py, 2 + i % 3, 2 + i % 3, 2, 0x50FFFFFF);
        }
    }
    @Override public void render(DrawContext c, int mx, int my, float delta) {
        int cx = width / 2, y = height / 2 - 50, accent = 0xFF000000 | Lumen.rgb(Lumen.TITLE.get(0));
        c.drawCenteredTextWithShadow(textRenderer, "MINECRAFT", cx, y - 34, 0xFFFFFFFF);
        MenuScreen.round(c, cx - 20, y - 20, 40, 2, 1, accent);
        for (int i = 0; i < 4; i++) {
            int by = y + i * 28;
            boolean over = Math.abs(mx - cx) <= 90 && my >= by && my < by + 22;
            hover[i] += ((over ? 1 : 0) - hover[i]) * 0.2f;
            int grow = (int) (hover[i] * 6);
            MenuScreen.round(c, cx - 91 - grow, by - 1, 182 + grow * 2, 24, 9, over ? accent : 0x40FFFFFF);
            MenuScreen.round(c, cx - 90 - grow, by, 180 + grow * 2, 22, 8, over ? 0xE0242838 : 0xB0151822);
            c.drawCenteredTextWithShadow(textRenderer, BUTTONS[i], cx, by + 7, 0xFFFFFFFF);
        }
        if (editing) {
            MenuScreen.round(c, width - 150, 20, 130, 90, 10, 0xD010121A);
            c.drawTextWithShadow(textRenderer, "Theme editor", width - 140, 30, accent);
            c.drawTextWithShadow(textRenderer, "Accent: " + Lumen.COLOR_NAMES[Lumen.TITLE.get(0)], width - 140, 56, 0xFFFFFFFF);
            c.drawTextWithShadow(textRenderer, "Sky: " + BACKS[Lumen.TITLE.get(1)], width - 140, 82, 0xFFFFFFFF);
        } else c.drawTextWithShadow(textRenderer, "Right Shift to customize", 8, height - 14, 0x90FFFFFF);
    }
    @Override public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        if (editing && mx >= width - 150 && my >= 46 && my < 100) {
            Lumen.Setting s = Lumen.TITLE.settings[my < 74 ? 0 : 1];
            s.val = (s.val + 1) % (s.max + 1);
            Lumen.save();
            return true;
        }
        int y = height / 2 - 50;
        for (int i = 0; i < 4; i++) {
            if (Math.abs(mx - width / 2.0) > 90 || my < y + i * 28 || my >= y + i * 28 + 22) continue;
            if (i == 0) client.setScreen(new SelectWorldScreen(this));
            else if (i == 1) client.setScreen(new MultiplayerScreen(this));
            else if (i == 2) client.setScreen(new OptionsScreen(this, client.options));
            else client.scheduleStop();
            return true;
        }
        return false;
    }
    @Override public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_RIGHT_SHIFT) { editing = !editing; return true; }
        return super.keyPressed(input);
    }
    @Override public boolean shouldCloseOnEsc() { return false; }
}
