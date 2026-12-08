package de.miraculixx.veinminerClient.render

import com.mojang.renderpearl.api.pipeline.BlendFunction
import com.mojang.renderpearl.api.pipeline.ColorTargetState
import com.mojang.renderpearl.api.pipeline.CompareOp
import com.mojang.renderpearl.api.pipeline.DepthStencilState
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology
import com.mojang.blaze3d.pipeline.RenderPipeline
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import de.miraculixx.veinminer.data.BlockPosition
import de.miraculixx.veinminerClient.ClientLifecycle
import de.miraculixx.veinminerClient.KeyBindManager
import de.miraculixx.veinminerClient.network.NetworkManager
import net.minecraft.client.renderer.BindGroupLayouts
import net.minecraft.client.renderer.OrderedSubmitNodeCollector
import net.minecraft.client.renderer.oit.OitStage
import net.minecraft.client.renderer.pipeline.RenderPipelines
import net.minecraft.client.renderer.rendertype.LayeringTransform
import net.minecraft.client.renderer.rendertype.RenderSetup
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
import net.minecraft.resources.Identifier
import net.minecraft.util.ARGB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape


object BlockHighlightingRenderer {
    private var highlightingShape: VoxelShape = Shapes.empty()

    // Translucent lines that ignore depth, so the highlight shows through blocks. Also needs OIT stages, 'fabulous' renders translucent submits via OIT
    private fun highlightPipeline(stage: OitStage?): RenderPipeline = RenderPipelines.dynamicPipeline(stage, "${ClientLifecycle.MOD_ID}_highlight") { oitStage ->
        val builder = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withVertexShader("core/rendertype_lines")
            .withFragmentShader("core/rendertype_lines")
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
            .withPrimitiveTopology(PrimitiveTopology.LINES)
        when (oitStage) {
            null -> builder.withColorTargetState(ColorTargetState(BlendFunction.TRANSLUCENT))
            OitStage.DEPTH_BOUNDS -> builder.withSnippet(RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET)
            OitStage.TRANSMITTANCE -> builder.withSnippet(RenderPipelines.OIT_TRANSMITTANCE_SNIPPET)
            OitStage.ACCUMULATE -> builder.withSnippet(RenderPipelines.OIT_ACCUMULATE_SNIPPET)
        }
        val prefix = oitStage?.let { "oit_${it.name.lowercase()}_" } ?: ""
        builder.withDepthStencilState(DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withLocation(Identifier.fromNamespaceAndPath(ClientLifecycle.MOD_ID, "pipeline/${prefix}highlight"))
            .build()
    }

    private val renderHighlightingTranslucent: RenderType by lazy {
        RenderType.create(
            "${ClientLifecycle.MOD_ID}:highlight_translucent",
            RenderSetup.builder(::highlightPipeline)
                .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING)
                .createRenderSetup()
        )
    }

    fun render(stack: PoseStack, collector: OrderedSubmitNodeCollector, camPos: Vec3) {
        val targetBlock = KeyBindManager.lastTarget
        if (highlightingShape.isEmpty || targetBlock == null) return

        stack.pushPose()
        try {
            stack.translate(targetBlock.x - camPos.x, targetBlock.y - camPos.y, targetBlock.z - camPos.z)

            collector.submitShapeOutline(stack, highlightingShape, RenderTypes.lines(), ARGB.white(255), 1.0f, false)
            if (NetworkManager.settings.client.translucentBlockHighlight) {
                collector.submitShapeOutline(stack, highlightingShape, renderHighlightingTranslucent, ARGB.white(50), 1.0f, true)
            }
        } finally {
            stack.popPose()
        }
    }

    fun setShape(positions: List<BlockPosition>) {
        val source = KeyBindManager.lastTarget
        if (positions.isEmpty() || source == null) {
            highlightingShape = Shapes.empty()
            return
        }

        val baseBox = Shapes.box(-0.010, -0.010, -0.010, 1.010, 1.010, 1.010)
        highlightingShape = positions.fold(Shapes.empty()) { acc, pos ->
            val dx = (pos.x - source.x).toDouble()
            val dy = (pos.y - source.y).toDouble()
            val dz = (pos.z - source.z).toDouble()

            val movedBox = if (dx == 0.0 && dy == 0.0 && dz == 0.0) {
                baseBox
            } else {
                baseBox.move(dx, dy, dz)
            }

            Shapes.joinUnoptimized(acc, movedBox, BooleanOp.OR)
        }
    }
}
