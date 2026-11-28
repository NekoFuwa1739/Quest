package jp.nekofuwa.quest;

import java.time.Clock;
import java.util.EnumMap;
import java.util.List;
import org.bukkit.*;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.*;
import org.bukkit.plugin.java.JavaPlugin;

public final class QuestPlugin extends JavaPlugin implements Listener {
    private record Rule(int target, int xp, NamespacedKey count, NamespacedKey claimed) {}
    private final EnumMap<Task, Rule> rules = new EnumMap<>(Task.class);
    private NamespacedKey dateKey;
    private final Clock clock = Clock.systemUTC();

    @Override public void onEnable() {
        saveDefaultConfig();
        dateKey = new NamespacedKey(this, "daily_date");
        for (Task task : Task.values()) {
            String path = "quests." + task.id;
            int target = getConfig().getInt(path + ".target");
            int xp = getConfig().getInt(path + ".xp");
            if (target < 1 || xp < 1 || xp > 10000)
                throw new IllegalArgumentException(path + " のtargetは1以上、xpは1〜10000で指定してください");
            rules.put(task, new Rule(target, xp, key(task, "count"), key(task, "claimed")));
        }
        getServer().getPluginManager().registerEvents(this, this);
    }

    private NamespacedKey key(Task task, String suffix) {
        return new NamespacedKey(this, "daily_" + task.id + "_" + suffix);
    }

    private Daily today(Player player) {
        Daily daily = Daily.current(clock);
        var data = player.getPersistentDataContainer();
        if (!Long.valueOf(daily.day()).equals(data.get(dateKey, PersistentDataType.LONG))) {
            for (Rule rule : rules.values()) {
                data.remove(rule.count());
                data.remove(rule.claimed());
            }
            data.set(dateKey, PersistentDataType.LONG, daily.day());
        }
        return daily;
    }

    private int count(Player p, Rule r) {
        return p.getPersistentDataContainer().getOrDefault(r.count(), PersistentDataType.INTEGER, 0);
    }

    private boolean claimed(Player p, Rule r) {
        return p.getPersistentDataContainer().has(r.claimed(), PersistentDataType.BYTE);
    }

    private void advance(Player p, Task task) {
        if (p.getGameMode() != GameMode.SURVIVAL && p.getGameMode() != GameMode.ADVENTURE) return;
        if (!today(p).tasks().contains(task)) return;
        Rule r = rules.get(task);
        int count = count(p, r);
        if (count >= r.target() || claimed(p, r)) return;
        p.getPersistentDataContainer().set(r.count(), PersistentDataType.INTEGER, count + 1);
        if (count + 1 == r.target()) p.sendMessage("§a達成！ " + task.title + " §f/quest で報酬を受け取れます。");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void harvest(BlockBreakEvent e) {
        if (e.getBlock().getType() == Material.WHEAT && e.getBlock().getBlockData() instanceof Ageable crop
                && crop.getAge() == crop.getMaximumAge()) advance(e.getPlayer(), Task.WHEAT);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void fish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH && e.getCaught() instanceof Item caught) {
            switch (caught.getItemStack().getType()) {
                case COD, SALMON, TROPICAL_FISH, PUFFERFISH -> advance(e.getPlayer(), Task.FISH);
                default -> { }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void kill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer != null && e.getEntity() instanceof Monster) advance(killer, Task.MONSTERS);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void shear(PlayerShearEntityEvent e) {
        if (e.getEntity() instanceof Sheep) advance(e.getPlayer(), Task.SHEEP);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player p) open(p);
        else sender.sendMessage("ゲーム内で /quest を実行してください。");
        return true;
    }

    String status(Player p, Task task) {
        Rule r = rules.get(task);
        if (claimed(p, r)) return "受取済み";
        if (count(p, r) >= r.target()) return "受取可能";
        return count(p, r) + " / " + r.target();
    }

    String reward(Task task) { return "経験値 " + rules.get(task).xp() + " ポイント"; }

    private void open(Player p) {
        Daily daily = today(p);
        if (getServer().getPluginManager().isPluginEnabled("floodgate") && BedrockMenu.show(this, p, daily)) return;
        Board board = new Board(daily);
        int slot = 3;
        for (Task task : daily.tasks()) {
            ItemStack item = new ItemStack(Material.valueOf(task.icon));
            var meta = item.getItemMeta();
            meta.setDisplayName("§f" + task.title);
            meta.setLore(List.of("§b" + status(p, task), "§e" + reward(task), "§7達成後クリックで受取"));
            item.setItemMeta(meta);
            board.inventory.setItem(slot++, item);
        }
        p.openInventory(board.inventory);
    }

    void select(Player p, Daily shown, Task task) {
        Daily active = today(p);
        if (!active.equals(shown)) {
            p.sendMessage("§e日付が変わりました。/quest で今日の内容を確認してください。");
            return;
        }
        Rule r = rules.get(task);
        if (!active.canClaim(shown, task, count(p, r), r.target(), claimed(p, r))) {
            p.sendMessage(task.title + " §b" + status(p, task));
            return;
        }
        p.getPersistentDataContainer().set(r.claimed(), PersistentDataType.BYTE, (byte) 1);
        p.giveExp(r.xp());
        p.saveData();
        p.sendMessage("§a" + reward(task) + " を受け取りました！");
    }

    private static final class Board implements InventoryHolder {
        final Daily daily;
        final Inventory inventory;
        Board(Daily daily) {
            this.daily = daily;
            inventory = Bukkit.createInventory(this, 9, "クエスト ｜ デイリー");
        }
        public Inventory getInventory() { return inventory; }
    }

    @EventHandler public void click(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Board board)) return;
        e.setCancelled(true);
        int index = e.getRawSlot() - 3;
        if (index < 0 || index >= board.daily.tasks().size() || !(e.getWhoClicked() instanceof Player p)) return;
        getServer().getScheduler().runTask(this, () -> {
            if (!p.isOnline() || p.getOpenInventory().getTopInventory().getHolder() != board) return;
            p.closeInventory();
            select(p, board.daily, board.daily.tasks().get(index));
        });
    }

    @EventHandler public void drag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Board) e.setCancelled(true);
    }
}
