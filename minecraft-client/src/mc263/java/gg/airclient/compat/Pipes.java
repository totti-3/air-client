package gg.airclient.compat;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Air Client's own render types on 26.3 (renderpearl pipelines): glow quads, solid models made of
 * coloured quads, the glass player and the shade looks. Shared code only asks for the render type;
 * every Minecraft version builds it with its own pipeline API.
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

	/** Additive glow quads (position + colour), depth tested without writing depth. */
	public static RenderType glowAdditive() {
		if (glowAdd == null) glowAdd = glow("glow_add", BlendFunction.LIGHTNING);
		return glowAdd;
	}

	/** Alpha-blended glow quads, depth tested without writing depth. */
	public static RenderType glowSolid() {
		if (glowSolid == null) glowSolid = glow("glow_solid", BlendFunction.TRANSLUCENT);
		return glowSolid;
	}

	private static RenderType glow(String name, BlendFunction blend) {
		RenderPipeline p = RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET)
				.withLocation(id("pipeline/" + name))
				.withColorTargetState(new ColorTargetState(blend))
				.withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), false))
				.withCull(false)
				.build();
		return RenderType.create("airclient_" + name, RenderSetup.builder(p).sortOnUpload().createRenderSetup());
	}

	/** Opaque models made of coloured quads, writing depth. */
	public static RenderType glowModel() {
		if (glowModel == null) {
			RenderPipeline p = RenderPipeline.builder(RenderPipelines.LIGHTNING_SNIPPET)
					.withLocation(id("pipeline/glow_model"))
					.withColorTargetState(ColorTargetState.DEFAULT)
					.withDepthStencilState(DepthStencilState.DEFAULT)
					.withCull(false)
					.build();
			glowModel = RenderType.create("airclient_glow_model", RenderSetup.builder(p).createRenderSetup());
		}
		return glowModel;
	}

	/** The glass player look for one skin texture. */
	public static RenderType glass(Identifier skin) {
		if (glass == null) {
			glass = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
					.withLocation(id("pipeline/glass"))
					.withVertexShader(id("core/glass"))
					.withFragmentShader(id("core/glass"))
					.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
					.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
					.withCull(true)
					.build();
		}
		return types.computeIfAbsent("glass|" + skin,
				k -> RenderType.create("airclient_glass", RenderSetup.builder(glass).withTexture("Sampler0", skin).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
	}

	/**
	 * A shade look (Shader ESP, Shader Hands, afterimage ghosts) for one texture. The look is baked
	 * into the shader with defines; each distinct look is one pipeline.
	 */
	public static RenderType shade(int mode, float opacity, float edge, int c1, int c2, Identifier texture) {
		String key = mode + "/" + Math.round(opacity * 100) + "/" + Math.round(edge * 100) + "/" + Integer.toHexString(c1) + "/" + Integer.toHexString(c2);
		RenderPipeline p = shades.get(key);
		if (p == null) {
			if (shades.size() > 24) {
				shades.clear();
				types.keySet().removeIf(k -> k.startsWith("shade|"));
			}
			p = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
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
					.withBindGroupLayout(BindGroupLayouts.SAMPLER1)
					.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
					.withCull(true)
					.build();
			shades.put(key, p);
		}
		RenderPipeline pipe = p;
		return types.computeIfAbsent("shade|" + key + "|" + texture,
				k -> RenderType.create("airclient_shade", RenderSetup.builder(pipe).withTexture("Sampler0", texture).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));
	}
}
