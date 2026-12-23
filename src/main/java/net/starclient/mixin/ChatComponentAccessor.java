package net.starclient.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
    @Accessor("allMessages")
    List<GuiMessage> starclient$getAllMessages();

    @Accessor("trimmedMessages")
    List<GuiMessage.Line> starclient$getTrimmedMessages();

    @Accessor("chatScrollbarPos")
    int starclient$getChatScrollbarPos();
}
