package ruiseki.okbackpack.client.gui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

import org.jetbrains.annotations.NotNull;
import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.api.drawable.IIcon;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widget.sizer.Area;

// Adapted from GT5-Unofficial's RadialMenu for equal, client-only options.
public final class RadialMenu extends Widget<RadialMenu> implements Interactable {

    private static final double TAU = 2 * Math.PI;
    private static final double INNER = 0.25;
    private static final double OUTER = 0.60;
    private final List<Option> options = new ArrayList<>();

    private record Option(IIcon icon, String name, Runnable action) {}

    public void addOption(IIcon icon, String name, Runnable action) {
        options.add(new Option(icon, name, action));
    }

    private int hoveredIndex() {
        Area area = getArea();
        double x = getContext().getMouseX() - area.width / 2.0;
        double y = getContext().getMouseY() - area.height / 2.0;
        double scale = Math.min(area.width, area.height) / 2.0;
        double radius = Math.hypot(x, y) / scale;
        if (options.isEmpty() || radius < INNER || radius > OUTER) {
            return -1;
        }

        // The first sector is centered on the positive X axis.
        double angle = Math.atan2(y, x);
        return Math.floorMod((int) Math.round(angle * options.size() / TAU), options.size());
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        if (options.isEmpty()) {
            return;
        }
        Area area = getArea();
        double scale = Math.min(area.width, area.height) / 2.0;
        double cx = area.width / 2.0;
        double cy = area.height / 2.0;
        double step = TAU / options.size();
        int hovered = hoveredIndex();
        int segments = (int) Math.ceil(96.0 / options.size());

        // Darken the game world behind the radial menu.
        GuiDraw.drawVerticalGradientRect(0, 0, area.width, area.height, 0xC0101010, 0xD0101010);

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        for (int i = 0; i < options.size(); i++) {
            if (i == hovered) {
                GL11.glColor4f(0.25f, 0.25f, 0.25f, 1f);
            } else {
                GL11.glColor4f(0f, 0f, 0f, 0.4f);
            }
            GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
            for (int j = 0; j <= segments; j++) {
                double angle = (i - 0.5 + (double) j / segments) * step;
                double x = Math.cos(angle) * scale;
                double y = Math.sin(angle) * scale;
                GL11.glVertex2d(cx + x * OUTER, cy + y * OUTER);
                GL11.glVertex2d(cx + x * INNER, cy + y * INNER);
            }
            GL11.glEnd();
        }
        GL11.glPopAttrib();

        double distance = scale * (INNER + OUTER) / 2;
        // Limit the content by both the ring thickness and the distance to the sector edges.
        double sectorWidth = 2 * distance * Math.sin(Math.min(step, Math.PI) / 2);
        double space = Math.min(scale * (OUTER - INNER), sectorWidth);
        double iconSize = space * 0.50;
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        double labelHeight = Math.min(font.FONT_HEIGHT, space * 0.18);
        double labelWidth = space * 0.72;
        double gap = space * 0.05;
        double labelScale = labelHeight / font.FONT_HEIGHT;
        int maxWidth = (int) (labelWidth / labelScale);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        for (int i = 0; i < options.size(); i++) {
            Option option = options.get(i);
            double x = cx + Math.cos(i * step) * distance;
            double y = cy + Math.sin(i * step) * distance;
            GL11.glPushMatrix();
            GL11.glTranslated(x, y - (labelHeight + gap) / 2, 0);
            GL11.glScaled(iconSize / 16, iconSize / 16, 1);
            GL11.glColor4f(1, 1, 1, 1);
            option.icon.draw(context, -8, -8, 16, 16, WidgetTheme.whiteTextShadow(18, 18, null));
            GL11.glPopMatrix();

            String label = option.name;
            if (font.getStringWidth(label) > maxWidth) {
                label = font.trimStringToWidth(label, maxWidth - font.getStringWidth("...")) + "...";
                if (i == hovered) {
                    drawLabel(font, option.name, cx, cy - scale * 0.8,
                        Math.min(1, (area.width - 8.0) / font.getStringWidth(option.name)));
                }
            }
            drawLabel(font, label, x, y + (iconSize + gap - labelHeight) / 2, labelScale);
        }
        GL11.glPopAttrib();
    }

    private static void drawLabel(FontRenderer font, String text, double x, double y, double scale) {
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, 0);
        GL11.glScaled(scale, scale, 1);
        GL11.glDisable(GL11.GL_LIGHTING);
        font.drawStringWithShadow(text, -font.getStringWidth(text) / 2, 0, 0xFFFFFF);
        GL11.glPopMatrix();
    }

    @Override
    public @NotNull Result onMousePressed(int mouseButton) {
        int index = hoveredIndex();
        if (mouseButton != 0 || index < 0) {
            return Result.IGNORE;
        }
        options.get(index).action.run();
        return Result.SUCCESS;
    }
}
