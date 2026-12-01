package gg.airclient.mixin;

import gg.airclient.modules.Personal;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Name Changer: your own row in the tab list. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabNameMixin {
	@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
	private void air$tabName(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		Component renamed = Personal.renameTab(info, cir.getReturnValue());
		if (renamed != cir.getReturnValue()) cir.setReturnValue(renamed);
	}
}
