package gg.airclient.compat;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Air Client's own render types on 1.21.11 (blaze3d pipelines): the same set as on 26.3 - glow
 * quads, solid models, the glass player and the shade looks - built with this version's API.
 */
public final class Pipes {
	private Pipes() {
	}

	private static RenderType glowAdd, glowSolid, glowModel;
	private static RenderPipeline glass;
	private static final Map<String, RenderPipeline> shades = new HashMap<>();
	private static final Map<String, RenderType> types = new HashMap<>();

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("airclient", path);
	}

	/** Position + colour quads, like the vanilla lightning pipeline. */
	private static RenderPipeline.Builder quads(String name) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
				.withLocation(id("pipeline/" + name))
				.withVertexShader("core/rendertype_lightning")
				.withFragmentShader("core/rendertype_lightning")
				.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
				.withCull(false);
	}

	public static RenderType glowAdditive() {
		if (glowAdd == null) glowAdd = RenderType.create("airclient_glow_add", RenderSetup.builder(quads("glow_add").withBlend(BlendFunction.LIGHTNING).withDepthWrite(false).build()).sortOnUpload().createRenderSetup());
		return glowAdd;
	}

	public static RenderType glowSolid() {
		if (glowSolid == null) glowSolid = RenderType.create("airclient_glow_solid", RenderSetup.builder(quads("glow_solid").withBlend(BlendFunction.TRANSLUCENT).withDepthWrite(false).build()).sortOnUpload().createRenderSetup());
		return glowSolid;
	}

	public static RenderType glowModel() {
		if (glowModel == null) glowModel = RenderType.create("airclient_glow_model", RenderSetup.builder(quads("glow_model").withoutBlend().withDepthWrite(true).build()).createRenderSetup());
		return glowModel;
	}

	public static RenderType glass(Identifier skin) {
		if (glass == null) {
			glass = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
					.withLocation(id("pipeline/glass"))
					.withVertexShader(id("core/glass"))
					.withFragmentShader(id("core/glass"))
					.withSampler("Sampler1")
					.withBlend(BlendFunction.TRANSLUCENT)
					.withCull(true)
					.build();
		}
		return types.computeIfAbsent("glass|" + skin,
				k -> RenderType.create("airclient_glass", RenderSetup.builder(glass).withTexture("Sampler0", skin).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
	}

	public static RenderType shade(int mode, float opacity, float edge, int c1, int c2, Identifier texture) {
		String key = mode + "/" + Math.round(opacity * 100) + "/" + Math.round(edge * 100) + "/" + Integer.toHexString(c1) + "/" + Integer.toHexString(c2);
		RenderPipeline p = shades.get(key);
		if (p == null) {
			if (shades.size() > 24) {
				shades.clear();
				types.keySet().removeIf(k -> k.startsWith("shade|"));
			}
			// the shade shader reads the game time and screen size from the Globals block
			p = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
					.withLocation(id("pipeline/shade_" + shades.size() + "_" + Math.abs(key.hashCode())))
					.withVertexShader(id("core/glass"))
					.withFragmentShader(id("core/shade"))
					.withShaderDefine("AIR_MODE", mode)
					.withShaderDefine("AIR_OPACITY", Math.round(opacity * 100) / 100f)
					.withShaderDefine("AIR_EDGE", Math.round(edge * 100) / 100f)
					.withShaderDefine("AIR_C1R", ((c1 >> 16) & 255) / 255f)
					.withShaderDefine("AIR_C1G", ((c1 >> 8) & 255) / 255f)
					.withShaderDefine("AIR_C1B", (c1 & 255) / 255f)
					.withShaderDefine("AIR_C2R", ((c2 >> 16) & 255) / 255f)
					.withShaderDefine("AIR_C2G", ((c2 >> 8) & 255) / 255f)
					.withShaderDefine("AIR_C2B", (c2 & 255) / 255f)
					.withSampler("Sampler1")
					.withBlend(BlendFunction.TRANSLUCENT)
					.withCull(true)
					.build();
			shades.put(key, p);
		}
		RenderPipeline pipe = p;
		return types.computeIfAbsent("shade|" + key + "|" + texture,
				k -> RenderType.create("airclient_shade", RenderSetup.builder(pipe).withTexture("Sampler0", texture).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
	}
}
