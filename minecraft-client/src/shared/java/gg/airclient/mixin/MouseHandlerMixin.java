package gg.airclient.mixin;

import gg.airclient.compat.Keys;
import gg.airclient.modules.CameraMods;
import gg.airclient.track.Clicks;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes mouse button presses for the CPS counter and keystrokes. Never cancels or alters input. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"))
	private void air$onButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
		Clicks.onButton(Keys.mouse(info.button()), action == 1);
	}

	/** Zoom: scrolling while zoomed changes the zoom level instead of the hotbar slot. */
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void air$onScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
		if (CameraMods.Zoom.onScroll(vertical)) ci.cancel();
	}
}
