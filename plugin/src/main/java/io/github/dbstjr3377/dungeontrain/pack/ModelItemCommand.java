package io.github.dbstjr3377.dungeontrain.pack;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 아트 확인용 /dtitem. 모델이나 아이템 표에 없는 id도 받는다. */
public final class ModelItemCommand implements TabExecutor {
    private static final String NAMESPACE = "dungeontrain";

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            return false;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("플레이어만 쓸 수 있습니다.", NamedTextColor.RED));
            return true;
        }
        String id = args[0];
        if (!id.matches("[a-z0-9_]+")) {
            sender.sendMessage(Component.text("id는 소문자, 숫자, 밑줄만 쓸 수 있습니다: " + id, NamedTextColor.RED));
            return true;
        }

        NamespacedKey model = new NamespacedKey(NAMESPACE, id);
        ItemStack item = ItemStack.of(Material.PAPER);
        item.editMeta(meta -> {
            meta.setItemModel(model);
            meta.itemName(Component.text(id));
        });

        if (player.getInventory().addItem(item).isEmpty()) {
            sender.sendMessage(Component.text("지급: " + model));
        } else {
            sender.sendMessage(Component.text("인벤토리가 가득 찼습니다.", NamedTextColor.RED));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of(); // 기본 동작인 플레이어 이름 추천을 막는다.
    }
}
