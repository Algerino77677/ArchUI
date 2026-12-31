package dev.hudinfo.vanilla;
import net.minecraft.network.chat.Component;
/** Read-only native lifecycle observation. Never a second timer or message queue. */
public interface HudMessageAccess {
 Component hudinfo$actionText();int hudinfo$actionTime();boolean hudinfo$actionRainbow();
 Component hudinfo$titleText();Component hudinfo$subtitleText();int hudinfo$titleTime();int hudinfo$fadeIn();int hudinfo$stay();int hudinfo$fadeOut();
 Object hudinfo$actionWorld();Object hudinfo$titleWorld();
}
