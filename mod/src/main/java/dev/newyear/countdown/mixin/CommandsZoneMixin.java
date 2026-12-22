package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.newyear.countdown.protect.Zones;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.ExecutionContext;
import org.spongepowered.asm.mixin.Mixin;

/** /setblock·/fill 같은 명령: 콘솔·명령 블록·함수는 구역 안도 고칠 수 있고, 사람은 편집 모드여야 한다. */
@Mixin(Commands.class)
abstract class CommandsZoneMixin {
    @WrapMethod(method = "executeCommandInContext")
    private static void newyear$trust(CommandSourceStack source, Consumer<ExecutionContext<CommandSourceStack>> run, Operation<Void> original) {
        boolean open = Zones.trusts(source);
        if (open) Zones.enter();
        try {
            original.call(source, run);
        } finally {
            if (open) Zones.exit();
        }
    }
}
