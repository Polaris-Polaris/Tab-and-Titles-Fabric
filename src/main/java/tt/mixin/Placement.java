package tt.mixin;
import tt.Titles;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class Placement {
    @Inject(method="placeBlock", at=@At("RETURN"))
    private void placed(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> result) {
        if (Titles.active != null && result.getReturnValue() && context.getPlayer() instanceof ServerPlayer player) {
            Titles.active.event(player,"PLACED:*");
            Titles.active.event(player,"PLACED:"+BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }
    }
}

