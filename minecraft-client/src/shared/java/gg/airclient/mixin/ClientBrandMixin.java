package gg.airclient.mixin;

import net.minecraft.client.ClientBrandRetriever;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reports the client brand as "AIR" (shown in F3 and sent to servers) instead of "fabric". */
@Mixin(value = ClientBrandRetriever.class, priority = 2000)
public abstract class ClientBrandMixin {
	@Inject(method = "getClientModName", at = @At("RETURN"), cancellable = true)
	private static void air$brand(CallbackInfoReturnable<String> cir) {
		cir.setReturnValue("AIR");
	}
}
