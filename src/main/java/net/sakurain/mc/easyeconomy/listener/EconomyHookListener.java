package net.sakurain.mc.easyeconomy.listener;

import net.milkbowl.vault.economy.Economy;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;

/**
 * 监听 Vault 经济服务的晚注册，解决插件启动顺序导致的错误退化。
 *
 * <p>部分经济插件（EssentialsX 等）会在自己的 onEnable 后期才把 Economy 服务
 * 注册到 Vault，而 EasyEconomy 在 POSTWORLD 阶段初始化时该服务可能尚未注册，
 * 导致 AUTO 模式误判为「无 Vault」并退化成内置货币。此监听器在服务真正注册时
 * 重新挂钩，把经济来源切回 Vault；服务被注销时同理退回内置货币，避免余额来源失效。</p>
 */
public class EconomyHookListener implements Listener {

    private final EasyEconomy plugin;

    public EconomyHookListener(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onServiceRegister(ServiceRegisterEvent event) {
        if (event.getProvider().getService() != Economy.class) {
            return;
        }
        plugin.getLogger().info("检测到 Vault Economy 服务注册，尝试重新挂钩经济来源…");
        plugin.refreshEconomySource();
    }

    @EventHandler
    public void onServiceUnregister(ServiceUnregisterEvent event) {
        if (event.getProvider().getService() != Economy.class) {
            return;
        }
        plugin.getLogger().warning("Vault Economy 服务被注销，重新评估经济来源…");
        plugin.refreshEconomySource();
    }
}
