package jp.nekofuwa.quest;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;

final class BedrockMenu {
    static boolean show(QuestPlugin plugin, Player player, Daily daily) {
        UUID id = player.getUniqueId();
        FloodgateApi api = FloodgateApi.getInstance();
        if (!api.isFloodgatePlayer(id)) return false;
        var form = SimpleForm.builder().title("クエスト ｜ デイリー")
                .content("毎日 0:00（日本時間）更新\n達成したクエストをタップして報酬を受け取ろう！");
        for (Task task : daily.tasks()) {
            form.button(task.title + "  " + plugin.status(player, task) + "\n" + plugin.reward(task));
        }
        form.validResultHandler(response -> {
            int index = response.clickedButtonId();
            if (index < 0 || index >= daily.tasks().size()) return;
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) plugin.select(player, daily, daily.tasks().get(index));
            });
        });
        return api.sendForm(id, form.build());
    }
}
