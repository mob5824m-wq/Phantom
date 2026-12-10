package net.minecraft.client.gui;

import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * 26.x-era stand-in for the removed vanilla {@code GuiGraphics}. Minecraft 26 is unobfuscated
 * and renamed the class to {@link GuiGraphicsExtractor} in its extract-render-state rework, so
 * the shared Phantom code (which keeps the historical {@code GuiGraphics} signatures) cannot
 * reference the real type there. This wrapper is compiled into 26.x builds only; era glue
 * (NeoRenderEvents, FabricRenderHook, PhantomScreen) wraps the extractor vanilla hands over
 * before it reaches the shared code.
 */
public final class GuiGraphics {
    private final GuiGraphicsExtractor delegate;

    public GuiGraphics(GuiGraphicsExtractor delegate) { this.delegate = delegate; }

    /** Wraps the extractor given by vanilla's render events/screens; null-safe. */
    public static GuiGraphics wrap(GuiGraphicsExtractor graphics) {
        return graphics == null ? null : new GuiGraphics(graphics);
    }

    /** The vanilla extractor backing this wrapper, for era glue calling the 26.x API. */
    public GuiGraphicsExtractor unwrap() { return delegate; }

    public void fill(int x0, int y0, int x1, int y1, int color) { delegate.fill(x0, y0, x1, y1, color); }

    public void drawString(Font font, String text, int x, int y, int color, boolean shadow) {
        delegate.text(font, text, x, y, color, shadow);
    }

    public Matrix3x2fStack pose() { return delegate.pose(); }

    public int guiWidth() { return delegate.guiWidth(); }
    public int guiHeight() { return delegate.guiHeight(); }

    public void enableScissor(int x0, int y0, int x1, int y1) { delegate.enableScissor(x0, y0, x1, y1); }
    public void disableScissor() { delegate.disableScissor(); }

    public void renderItem(ItemStack stack, int x, int y) { delegate.item(stack, x, y); }
}
