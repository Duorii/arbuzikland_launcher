package fun.arbuzikland.client.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;

/**
 * Текстурированный прямоугольник с цветом в каждом углу: градиент рисуется одним квадом,
 * а не десятками полос (раньше стеклянная панель стоила ~450 квадов за кадр).
 * Углы: tl — левый верх, bl — левый низ, br — правый низ, tr — правый верх.
 */
record GradQuad(RenderPipeline pipeline, TextureSetup textureSetup, Matrix3x2f pose,
                float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2,
                int tl, int bl, int br, int tr, ScreenRect scissorArea, ScreenRect bounds)
        implements SimpleGuiElementRenderState {

    @Override
    public void setupVertices(VertexConsumer vc) {
        vc.vertex(pose, x1, y1).texture(u1, v1).color(tl);
        vc.vertex(pose, x1, y2).texture(u1, v2).color(bl);
        vc.vertex(pose, x2, y2).texture(u2, v2).color(br);
        vc.vertex(pose, x2, y1).texture(u2, v1).color(tr);
    }
}
