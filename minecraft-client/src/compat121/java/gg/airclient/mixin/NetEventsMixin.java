package gg.airclient.mixin;

import gg.airclient.modules.WorldFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Totem Particles and Explosion FX: both react to what the server already tells every client. */
@Mixin(ClientPacketListener.class)
public abstract class NetEventsMixin {
	// TAIL is only reached on the render thread; the network thread leaves the handler early
	@Inject(method = "handleEntityEvent", at = @At("TAIL"))
	private void air$totem(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (packet.getEventId() == 35 && mc.level != null) WorldFx.onTotem(packet.getEntity(mc.level));
	}

	@Inject(method = "handleExplosion", at = @At("TAIL"))
	private void air$explosion(ClientboundExplodePacket packet, CallbackInfo ci) {
		WorldFx.onExplosion(packet.center(), packet.radius());
	}
}
