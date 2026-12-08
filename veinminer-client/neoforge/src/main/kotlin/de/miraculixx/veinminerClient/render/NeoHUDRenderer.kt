package de.miraculixx.veinminerClient.render

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.neoforged.neoforge.client.gui.GuiLayer

object NeoHUDRenderer : HUDRenderer(), GuiLayer {
    override fun render(graphics: GuiGraphicsExtractor) {
        renderCrosshair(graphics)
    }
}
