package de.miraculixx.veinminerClient.render

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement
import net.minecraft.client.gui.GuiGraphicsExtractor

object FabricShapeRouletteRenderer : HudElement {
    override fun extractRenderState(graphics: GuiGraphicsExtractor) {
        ShapeRouletteOverlay.render(graphics)
    }
}
