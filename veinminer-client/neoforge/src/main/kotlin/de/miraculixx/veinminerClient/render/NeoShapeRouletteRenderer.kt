package de.miraculixx.veinminerClient.render

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.neoforged.neoforge.client.gui.GuiLayer

object NeoShapeRouletteRenderer : GuiLayer {
    override fun render(graphics: GuiGraphicsExtractor) {
        ShapeRouletteOverlay.render(graphics)
    }
}
