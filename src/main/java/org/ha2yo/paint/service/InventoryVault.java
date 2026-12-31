package org.ha2yo.paint.service;

import org.bukkit.NamespacedKey;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 도구를 쥐여 주려고 비운 인벤토리를 맡아 두는 하나뿐인 곳.
 *
 * 쓰는 곳마다 한 겹씩 쌓고, 어느 순서로 끝나든 맨 아래의 원래 인벤토리가 남는다.
 * 맨 아래 것은 파일로도 남겨 서버가 갑자기 꺼져도 다음 접속 때 돌려준다.
 * 어떤 경우든 잃는 쪽보다 겹치는 쪽을 택한다.
 */
public final class InventoryVault implements Listener {
    public enum Layer {
        /** 그리기 도구. 핫바만 바꾸므로 핫바만 되돌린다. */
        TOOLS,
        PANEL,
        CANVAS_PLACEMENT,
        ARTWORK_PLACEMENT,
        EXHIBIT_REMOVAL,
        STATION_PLACEMENT,
        STATION_EDIT
    }

    /** 파일로 남기는 곳. */
    public interface Shelf {
        /** 맡긴 것이 없으면 null. */
        Kept load(UUID playerId);

        void save(UUID playerId, Kept kept);

        void delete(UUID playerId);
    }

    /** 마지막 칸 다음은 커서에 들고 있던 것. */
    public record Kept(ItemStack[] items, ItemStack cursor, int heldSlot) {
    }

    /** hotbar면 핫바만 비웠던 것이고, 아니면 전부 비웠던 것이다. */
    private record Held(Layer layer, boolean hotbar, Kept before) {
    }

    private static final int HOTBAR = 9;
    private static final int STORAGE = 36;
    private static final NamespacedKey GIVEN = new NamespacedKey("paint", "given");

    private final Shelf shelf;
    private final Predicate<ItemStack> ours;
    private final Consumer<Runnable> nextTick;
    private final Map<UUID, List<Held>> stacks = new HashMap<>();
    /** 죽어 있는 동안 끝난 것. 부활하면 돌려준다. */
    private final Map<UUID, Set<Layer>> waiting = new HashMap<>();
    /** 돌려준 뒤 플레이어 저장까지 끝나야 파일을 지울 수 있는 사람. */
    private final ArrayDeque<UUID> returned = new ArrayDeque<>();
    private Consumer<Player> refill = player -> {
    };

    public InventoryVault(Shelf shelf, Predicate<ItemStack> ours, Consumer<Runnable> nextTick) {
        this.shelf = shelf;
        this.ours = ours;
        this.nextTick = nextTick;
    }

    /** 부활한 사람에게 쓰던 도구를 다시 쥐여 주는 방법. */
    public void refill(Consumer<Player> refill) {
        this.refill = refill;
    }

    /** Paint가 쥐여 준 아이템이라는 표시. 돌려줄 때 이 표시가 없는 것은 플레이어의 것으로 본다. */
    public static ItemStack mark(ItemStack item) {
        item.editPersistentDataContainer(data -> data.set(GIVEN, PersistentDataType.BYTE, (byte) 1));
        return item;
    }

    public static ItemStack marked(Material material) {
        return mark(new ItemStack(material));
    }

    public static boolean isPaintItem(ItemStack item) {
        return item != null && !item.isEmpty() && item.hasItemMeta()
                && item.getPersistentDataContainer().getKeys().stream().anyMatch(key -> key.getNamespace().equals("paint"));
    }

    public boolean holds(UUID playerId, Layer layer) {
        return index(playerId, layer) >= 0 && !waiting.getOrDefault(playerId, Set.of()).contains(layer);
    }

    public boolean holdsAny(UUID playerId) {
        return stacks.containsKey(playerId);
    }

    /** 지금 인벤토리를 맡고 자리를 비운다. 이미 맡고 있으면 아무것도 하지 않는다. */
    public void take(Player player, Layer layer) {
        UUID id = player.getUniqueId();
        Set<Layer> late = waiting.get(id);
        if (late != null && late.remove(layer)) {
            return;
        }
        if (index(id, layer) >= 0) {
            List<Held> stack = stacks.get(id);
            if (layer != Layer.TOOLS || stack.size() > 1 || hasOurs(player)) {
                return;
            }
            // 다른 플러그인이 이미 인벤토리를 되돌려 놓았다. 옛것을 정리하고 지금 것을 새로 맡는다.
            giveBack(player, layer);
        }
        Kept now = read(player);
        List<Held> stack = stacks.computeIfAbsent(id, one -> new ArrayList<>());
        if (stack.isEmpty()) {
            now = withoutOurs(now);
            returned.remove(id);
            shelf.save(id, now);
        }
        // 다른 겹 위에 쥐여 주는 도구는 전부 비운 것으로 다룬다. 아래 겹이 먼저 끝나면 핫바 밖도 되돌려야 한다.
        boolean hotbar = layer == Layer.TOOLS && stack.isEmpty();
        stack.add(new Held(layer, hotbar, now));
        ItemStack[] left = hotbar ? now.items().clone() : new ItemStack[now.items().length];
        Arrays.fill(left, 0, HOTBAR, null);
        write(player, new Kept(left, hotbar ? now.cursor() : null, now.heldSlot()));
    }

    /** 맡은 것을 돌려준다. 위에 다른 겹이 있으면 그 겹이 돌려줄 것을 바꿔 둔다. */
    public void giveBack(Player player, Layer layer) {
        UUID id = player.getUniqueId();
        int at = index(id, layer);
        if (at < 0) {
            return;
        }
        if (player.isDead()) {
            waiting.computeIfAbsent(id, one -> EnumSet.noneOf(Layer.class)).add(layer);
            return;
        }
        List<Held> stack = stacks.get(id);
        Held held = stack.remove(at);
        List<ItemStack> over = new ArrayList<>();
        if (at < stack.size()) {
            Held above = stack.get(at);
            Kept merged = undo(held, above.before(), over);
            stack.set(at, new Held(above.layer(), above.hotbar(), merged));
            if (at == 0) {
                shelf.save(id, merged);
            }
        } else {
            write(player, undo(held, read(player), over));
            player.updateInventory();
        }
        if (stack.isEmpty()) {
            stacks.remove(id);
            waiting.remove(id);
            if (!returned.contains(id)) {
                returned.add(id);
            }
        }
        drop(player, over);
    }

    /** 플레이어가 새로 얻은 것을 빈칸에 넣고, 자리가 없으면 발밑에 떨어뜨린다. */
    public static void put(Player player, Collection<ItemStack> items) {
        for (ItemStack item : items) {
            drop(player, player.getInventory().addItem(item).values());
        }
    }

    /** 나가거나 꺼질 때 모두 돌려주고 저장까지 마친다. */
    public void settle(Player player) {
        UUID id = player.getUniqueId();
        List<Held> stack = stacks.get(id);
        if (stack != null && player.isDead()) {
            // 죽은 몸에 넣어도 부활하면서 사라진다. 모두 합쳐 파일로 남기고 다음에 돌려준다.
            Kept all = read(player);
            List<ItemStack> over = new ArrayList<>();
            for (Held held : stack.reversed()) {
                all = undo(held, all, over);
            }
            shelf.save(id, all);
            drop(player, over);
            stacks.remove(id);
            waiting.remove(id);
            returned.remove(id);
            return;
        }
        while (stack != null && !stack.isEmpty()) {
            giveBack(player, stack.getLast().layer());
        }
        if (returned.remove(id)) {
            player.saveData();
            shelf.delete(id);
        }
    }

    /** 한 틱에 한 명씩 저장하고 파일을 지운다. 저장 전에 지우면 그 사이에 꺼졌을 때 잃는다. */
    public void tick(java.util.function.Function<UUID, Player> online) {
        for (UUID late : List.copyOf(waiting.keySet())) {
            Player player = online.apply(late);
            if (player != null && !player.isDead()) {
                respawned(player);
            }
        }
        UUID id = returned.poll();
        Player player = id == null ? null : online.apply(id);
        if (player != null) {
            player.saveData();
            shelf.delete(id);
        }
    }

    /** 지난번에 돌려주지 못한 것이 있으면 돌려준다. */
    public void recover(Player player) {
        UUID id = player.getUniqueId();
        if (stacks.containsKey(id) || returned.contains(id) || player.isDead()) {
            return;
        }
        Kept kept = shelf.load(id);
        if (kept == null) {
            return;
        }
        List<ItemStack> over = new ArrayList<>();
        write(player, merge(kept, read(player), over));
        player.updateInventory();
        drop(player, over);
        returned.add(id);
    }

    /** 맡은 것이 없는데 남아 있는 Paint 도구를 치운다. */
    public void clearStray(Player player) {
        if (holdsAny(player.getUniqueId()) || !hasOurs(player)) {
            return;
        }
        write(player, withoutOurs(read(player)));
        player.updateInventory();
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        recover(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        settle(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(ours);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        nextTick.accept(() -> respawned(player));
    }

    void respawned(Player player) {
        if (!player.isOnline()) {
            return;
        }
        Set<Layer> late = waiting.remove(player.getUniqueId());
        if (late != null) {
            late.forEach(layer -> giveBack(player, layer));
        }
        if (holdsAny(player.getUniqueId())) {
            refill.accept(player);
        }
        recover(player);
    }

    private int index(UUID playerId, Layer layer) {
        List<Held> stack = stacks.getOrDefault(playerId, List.of());
        for (int at = 0; at < stack.size(); at++) {
            if (stack.get(at).layer() == layer) {
                return at;
            }
        }
        return -1;
    }

    private Kept undo(Held held, Kept now, List<ItemStack> over) {
        if (!held.hotbar()) {
            return merge(held.before(), now, over);
        }
        Kept clean = withoutOurs(now);
        ItemStack[] items = clean.items();
        ItemStack[] hotbar = Arrays.copyOf(held.before().items(), HOTBAR);
        List<ItemStack> extra = beyond(Arrays.asList(hotbar), Arrays.asList(Arrays.copyOf(items, HOTBAR)));
        for (int slot = 0; slot < HOTBAR; slot++) {
            items[slot] = copy(hotbar[slot]);
        }
        fill(items, extra, over);
        return new Kept(items, clean.cursor(), held.before().heldSlot());
    }

    /** 맡은 것 + 그 사이에 새로 얻은 것. 맡은 것과 같은 아이템은 같은 개수만큼 이미 돌려준 것으로 본다. */
    private Kept merge(Kept before, Kept now, List<ItemStack> over) {
        ItemStack[] items = new ItemStack[now.items().length];
        for (int slot = 0; slot < before.items().length; slot++) {
            ItemStack item = copy(before.items()[slot]);
            if (slot < items.length) {
                items[slot] = item;
            } else if (item != null) {
                over.add(item);
            }
        }
        Kept clean = withoutOurs(now);
        fill(items, beyond(withCursor(before), withCursor(clean)), over);
        return new Kept(items, copy(before.cursor()), before.heldSlot());
    }

    private static List<ItemStack> withCursor(Kept kept) {
        List<ItemStack> all = new ArrayList<>(Arrays.asList(kept.items()));
        all.add(kept.cursor());
        return all;
    }

    /** found 가운데 known에 있는 만큼을 뺀 나머지. */
    private static List<ItemStack> beyond(List<ItemStack> known, List<ItemStack> found) {
        List<ItemStack> left = new ArrayList<>();
        known.stream().filter(item -> !blank(item)).forEach(item -> left.add(item.clone()));
        List<ItemStack> extra = new ArrayList<>();
        for (ItemStack item : found) {
            if (blank(item)) {
                continue;
            }
            int amount = item.getAmount();
            for (ItemStack one : left) {
                if (amount > 0 && !blank(one) && one.isSimilar(item)) {
                    int same = Math.min(amount, one.getAmount());
                    one.setAmount(one.getAmount() - same);
                    amount -= same;
                }
            }
            if (amount > 0) {
                ItemStack rest = item.clone();
                rest.setAmount(amount);
                extra.add(rest);
            }
        }
        return extra;
    }

    private static void fill(ItemStack[] items, List<ItemStack> extra, List<ItemStack> over) {
        int slot = 0;
        for (ItemStack item : extra) {
            while (slot < STORAGE && !blank(items[slot])) {
                slot++;
            }
            if (slot < STORAGE) {
                items[slot] = item;
            } else {
                over.add(item);
            }
        }
    }

    private boolean hasOurs(Player player) {
        return ours.test(player.getItemOnCursor()) || Arrays.stream(player.getInventory().getContents()).anyMatch(ours);
    }

    private Kept withoutOurs(Kept kept) {
        ItemStack[] items = kept.items().clone();
        for (int slot = 0; slot < items.length; slot++) {
            if (ours.test(items[slot])) {
                items[slot] = null;
            }
        }
        return new Kept(items, ours.test(kept.cursor()) ? null : kept.cursor(), kept.heldSlot());
    }

    private static Kept read(Player player) {
        ItemStack[] items = player.getInventory().getContents();
        ItemStack[] copies = new ItemStack[items.length];
        for (int slot = 0; slot < items.length; slot++) {
            copies[slot] = copy(items[slot]);
        }
        return new Kept(copies, copy(player.getItemOnCursor()), player.getInventory().getHeldItemSlot());
    }

    private static void write(Player player, Kept kept) {
        player.getInventory().setContents(kept.items());
        player.setItemOnCursor(kept.cursor());
        player.getInventory().setHeldItemSlot(kept.heldSlot());
    }

    private static void drop(Player player, Collection<ItemStack> items) {
        for (ItemStack item : items) {
            player.getWorld().dropItem(player.getLocation(), item);
        }
    }

    private static boolean blank(ItemStack item) {
        return item == null || item.isEmpty();
    }

    private static ItemStack copy(ItemStack item) {
        return blank(item) ? null : item.clone();
    }
}
