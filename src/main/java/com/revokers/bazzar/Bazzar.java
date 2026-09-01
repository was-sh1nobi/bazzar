package com.revokers.bazzar;

import com.revokers.bazzar.api.BackendClient;
import com.revokers.bazzar.auctionhouse.listener.AuctionListener;
import com.revokers.bazzar.auctionhouse.service.AuctionService;
import com.revokers.bazzar.balance.listener.BalanceListener;
import com.revokers.bazzar.commands.AuctionHouseCommand;
import com.revokers.bazzar.commands.BalanceCommand;
import com.revokers.bazzar.commands.ShopCommand;
import com.revokers.bazzar.auth.AuthListener;
import com.revokers.bazzar.auth.AuthService;
import com.revokers.bazzar.auth.commands.BazzarAuthCommand;
import com.revokers.bazzar.provenance.ProvenanceListener;
import com.revokers.bazzar.provenance.ProvenanceService;
import com.revokers.bazzar.shop.listener.ShopListener;
import com.revokers.bazzar.shop.model.ShopRepository;
import com.revokers.bazzar.shop.service.ShopService;
import com.revokers.bazzar.util.Env;
import com.revokers.bazzar.util.Messages;
import net.kyori.adventure.text.Component;
import org.bukkit.permissions.ServerOperator;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

public final class Bazzar extends JavaPlugin {

    private ShopRepository repository;
    private BackendClient backend;

    @Override
    public void onEnable() {
        getLogger().info("Bazzar enabled.");
        broadcast(Messages.info("Server is starting up. Welcome!"));

        saveDefaultConfig();

        Env env = new Env(this);
        String apiUrl = env.get("API_URL",
                getConfig().getString("ah-api-url", "http://localhost:8080"));
        String apiSecret = env.get("PLUGIN_SECRET", env.get("API_SECRET", ""));
        this.backend = new BackendClient(apiUrl, apiSecret);

        // Provenance (anti-abuse) - taint-only: no tag = SURVIVAL
        ProvenanceService provenance = new ProvenanceService(this);

        // Auth (UUID-based, mixed online/offline) - lazy on shop/ah/balance
        AuthService auth = new AuthService(this, backend);

        this.repository = new ShopRepository(this, backend);
        ShopService shopService = new ShopService(this, backend, provenance);

        AuctionService auctionService = new AuctionService(this, backend, provenance);

        Objects.requireNonNull(getServer().getPluginCommand("shop"))
                .setExecutor(new ShopCommand(this, backend, repository));
        Objects.requireNonNull(getServer().getPluginCommand("balance"))
                .setExecutor(new BalanceCommand(this, backend));
        Objects.requireNonNull(getServer().getPluginCommand("ah"))
                .setExecutor(new AuctionHouseCommand(auctionService));
        BazzarAuthCommand bazzarAuth = new BazzarAuthCommand(this, auth);
        Objects.requireNonNull(getServer().getPluginCommand("bazzar"))
                .setExecutor(bazzarAuth);
        Objects.requireNonNull(getServer().getPluginCommand("bazzar"))
                .setTabCompleter(bazzarAuth);
        getServer().getPluginManager().registerEvents(new ShopListener(this, repository, shopService, backend), this);
        getServer().getPluginManager().registerEvents(new AuctionListener(auctionService), this);
        getServer().getPluginManager().registerEvents(new BalanceListener(this, backend), this);
        getServer().getPluginManager().registerEvents(new ProvenanceListener(this, provenance), this);
        getServer().getPluginManager().registerEvents(new AuthListener(this, auth), this);
    }

    @Override
    public void onDisable() {
        getLogger().info("Bazzar disabled.");
        broadcast(Messages.info("Server is shutting down. Goodbye!"));
    }

    private void broadcast(Component msg) {
        getServer().getOnlinePlayers().stream()
                .filter(ServerOperator::isOp)
                .forEach(p -> p.sendMessage(msg));
    }
}