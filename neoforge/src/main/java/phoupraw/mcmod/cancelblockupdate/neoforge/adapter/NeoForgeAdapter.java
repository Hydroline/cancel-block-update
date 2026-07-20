package phoupraw.mcmod.cancelblockupdate.neoforge.adapter;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import phoupraw.mcmod.cancelblockupdate.common.CancelBlockUpdate;
import phoupraw.mcmod.cancelblockupdate.common.config.CBURule;
import phoupraw.mcmod.cancelblockupdate.common.config.CBUState;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class NeoForgeAdapter {
    private static final String WAND_TAG = "CBUSelectionWand";
    private static final int PARTICLE_REFRESH_TICKS = 10;
    private static final int REGION_PAGE_SIZE = 8;
    private static final DateTimeFormatter REGION_NAME_TIME = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
      .withZone(ZoneId.systemDefault());
    private static final Map<UUID, Selection> SELECTIONS = new LinkedHashMap<>();
    private static final Map<UUID, String> EDITING_REGIONS = new LinkedHashMap<>();
    private static final Map<UUID, Integer> EDITED_POSITIONS = new LinkedHashMap<>();
    private static final ParticleOptions SELECTION_PARTICLE = new DustParticleOptions(new Vector3f(0.15f, 0.85f, 1.0f), 1.0f);
    private static final ParticleOptions REGION_PARTICLE = new DustParticleOptions(new Vector3f(1.0f, 0.55f, 0.1f), 1.0f);
    private static final ParticleOptions EXCLUSION_PARTICLE = new DustParticleOptions(new Vector3f(1.0f, 0.15f, 0.35f), 1.0f);

    private static final SuggestionProvider<CommandSourceStack> GLOBAL_RULE_SUGGESTIONS = (context, builder) ->
      SharedSuggestionProvider.suggest(Arrays.stream(CBURule.values()).map(CBURule::nameForCommand), builder);
    private static final SuggestionProvider<CommandSourceStack> REGION_RULE_SUGGESTIONS = (context, builder) ->
      SharedSuggestionProvider.suggest(CBURule.REGION_RULES.stream().map(CBURule::nameForCommand), builder);
    private static final SuggestionProvider<CommandSourceStack> REGION_NAME_SUGGESTIONS = (context, builder) ->
      SharedSuggestionProvider.suggest(CBUState.get(context.getSource().getLevel()).regions().stream().map(CBUState.Region::name), builder);

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        dispatcher.register(root("cbu"));
        dispatcher.register(root(CancelBlockUpdate.MOD_ID));
    }

    public static void selectFirstPosition(PlayerInteractEvent.LeftClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
          || !(event.getLevel() instanceof ServerLevel serverLevel)
          || !isWand(event.getItemStack())) {
            return;
        }
        BlockPos pos = player.isShiftKeyDown()
          ? new BlockPos(event.getPos().getX(), serverLevel.getMinBuildHeight(), event.getPos().getZ())
          : event.getPos();
        setSelection(player, serverLevel, pos, true, player.isShiftKeyDown());
        event.setCanceled(true);
    }

    public static void selectSecondPosition(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
          || !(event.getLevel() instanceof ServerLevel serverLevel)
          || !isWand(event.getItemStack())) {
            return;
        }
        BlockPos pos = player.isShiftKeyDown()
          ? new BlockPos(event.getPos().getX(), serverLevel.getMaxBuildHeight() - 1, event.getPos().getZ())
          : event.getPos();
        setSelection(player, serverLevel, pos, false, player.isShiftKeyDown());
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    public static void tick(MinecraftServer server) {
        if (server.getTickCount() % PARTICLE_REFRESH_TICKS != 0 || SELECTIONS.isEmpty()) {
            return;
        }
        SELECTIONS.entrySet().removeIf(entry -> {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Selection selection = entry.getValue();
            if (player == null) {
                EDITING_REGIONS.remove(entry.getKey());
                EDITED_POSITIONS.remove(entry.getKey());
                return true;
            }
            showSelection(player, selection);
            return false;
        });
    }

    private static boolean isWand(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        return stack.is(Items.WOODEN_SWORD)
          && customData != null
          && customData.contains(WAND_TAG)
          && customData.getUnsafe().getBoolean(WAND_TAG);
    }

    private static void setSelection(ServerPlayer player, ServerLevel world, BlockPos pos, boolean first) {
        setSelection(player, world, pos, first, false);
    }

    private static void setSelection(ServerPlayer player, ServerLevel world, BlockPos pos, boolean first, boolean fullHeight) {
        UUID uuid = player.getUUID();
        Selection old = SELECTIONS.get(uuid);
        Selection next = first
          ? new Selection(pos.immutable(), old == null ? null : old.second(), world.dimension().location().toString())
          : new Selection(old == null ? null : old.first(), pos.immutable(), world.dimension().location().toString());
        SELECTIONS.put(uuid, next);
        String suffix = fullHeight ? "（整片 Y）" : "";
        player.sendSystemMessage(actionMessage((first ? "已设置 pos1: " : "已设置 pos2: ") + formatPos(pos) + suffix), true);
        showSelection(player, next);
        String editingRegion = EDITING_REGIONS.get(uuid);
        if (editingRegion != null) {
            int mask = EDITED_POSITIONS.getOrDefault(uuid, 0) | (first ? 1 : 2);
            EDITED_POSITIONS.put(uuid, mask);
            if (mask == 3) {
                applyEditingRegion(player, next, editingRegion);
            }
        }
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> root(String name) {
        return Commands.literal(name)
          .then(Commands.literal("help").executes(NeoForgeAdapter::help))
          .then(Commands.literal("wand").executes(NeoForgeAdapter::giveWand))
          .then(positionCommand("pos1", true))
          .then(positionCommand("pos2", false))
          .then(regionCommands())
          .then(globalCommands());
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> positionCommand(String name, boolean first) {
        return Commands.literal(name)
          .executes(context -> setCommandPosition(context, first, null))
          .then(Commands.argument("coordinates", StringArgumentType.greedyString())
            .executes(context -> setCommandPosition(context, first, StringArgumentType.getString(context, "coordinates"))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> regionCommands() {
        return Commands.literal("region")
          .then(Commands.literal("create")
            .requires(source -> source.hasPermission(2))
            .executes(context -> createRegion(context, null))
            .then(Commands.argument("name", StringArgumentType.word())
              .executes(context -> createRegion(context, StringArgumentType.getString(context, "name")))))
          .then(Commands.literal("redefine")
            .requires(source -> source.hasPermission(2))
            .then(Commands.argument("name", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(NeoForgeAdapter::redefineRegion)))
          .then(Commands.literal("edit")
            .requires(source -> source.hasPermission(2))
            .then(Commands.argument("name", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(NeoForgeAdapter::startRegionEdit)))
          .then(Commands.literal("delete")
            .requires(source -> source.hasPermission(2))
            .then(Commands.argument("name", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(NeoForgeAdapter::deleteRegion)))
          .then(Commands.literal("list")
            .executes(context -> listRegions(context, 1))
            .then(Commands.argument("page", IntegerArgumentType.integer(1))
              .executes(context -> listRegions(context, IntegerArgumentType.getInteger(context, "page")))))
          .then(Commands.literal("info")
            .executes(NeoForgeAdapter::infoCurrentRegion)
            .then(Commands.argument("name", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(NeoForgeAdapter::infoNamedRegion)))
          .then(Commands.literal("show")
            .executes(NeoForgeAdapter::showCurrentRegion)
            .then(Commands.argument("name", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(NeoForgeAdapter::showNamedRegion)))
          .then(exclusionCommands())
          .then(Commands.literal("set")
            .requires(source -> source.hasPermission(2))
            .then(Commands.argument("name", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .then(Commands.argument("rule", StringArgumentType.word()).suggests(REGION_RULE_SUGGESTIONS)
                .then(Commands.argument("value", StringArgumentType.word())
                  .suggests((context, builder) -> SharedSuggestionProvider.suggest(new String[]{"on", "off", "inherit"}, builder))
                  .executes(NeoForgeAdapter::setRegionRule)))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> exclusionCommands() {
        return Commands.literal("exclude")
          .requires(source -> source.hasPermission(2))
          .then(Commands.literal("add")
            .executes(context -> addExclusion(context, null, null))
            .then(Commands.argument("region", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(context -> addExclusion(context, StringArgumentType.getString(context, "region"), null))
              .then(Commands.argument("name", StringArgumentType.word())
                .executes(context -> addExclusion(context, StringArgumentType.getString(context, "region"), StringArgumentType.getString(context, "name"))))))
          .then(Commands.literal("list")
            .then(Commands.argument("region", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .executes(NeoForgeAdapter::listExclusions)))
          .then(Commands.literal("remove")
            .then(Commands.argument("region", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .then(Commands.argument("name", StringArgumentType.word())
                .executes(NeoForgeAdapter::removeExclusion))))
          .then(Commands.literal("show")
            .then(Commands.argument("region", StringArgumentType.word()).suggests(REGION_NAME_SUGGESTIONS)
              .then(Commands.argument("name", StringArgumentType.word())
                .executes(NeoForgeAdapter::showExclusion))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> globalCommands() {
        return Commands.literal("global")
          .then(Commands.literal("status").executes(NeoForgeAdapter::globalStatus))
          .then(Commands.literal("set")
            .requires(source -> source.hasPermission(2))
            .then(Commands.argument("rule", StringArgumentType.word()).suggests(GLOBAL_RULE_SUGGESTIONS)
              .then(Commands.argument("value", StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(new String[]{"on", "off"}, builder))
                .executes(NeoForgeAdapter::setGlobalRule))));
    }

    private static int giveWand(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        giveWandTo(player);
        player.sendSystemMessage(message("左键设置 pos1，右键设置 pos2；潜行左键/右键选择整片 Y。选区粒子会持续显示到创建成功。", ChatFormatting.AQUA));
        return 1;
    }

    private static void giveWandTo(ServerPlayer player) {
        ItemStack wand = new ItemStack(Items.WOODEN_SWORD);
        wand.set(DataComponents.CUSTOM_NAME, Component.literal("CBU 区域选择木剑"));
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(WAND_TAG, true);
        wand.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        if (!player.getInventory().add(wand)) {
            player.drop(wand, false);
        }
    }

    private static int setCommandPosition(CommandContext<CommandSourceStack> context, boolean first, String coordinates) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        BlockPos position = coordinates == null
          ? player.blockPosition()
          : parsePosition(coordinates, player, first);
        setSelection(player, player.serverLevel(), position, first);
        return 1;
    }

    private static int createRegion(CommandContext<CommandSourceStack> context, String requestedName) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Selection selection = requireSelection(context, player);
        if (selection == null) return 0;
        CBUState state = CBUState.get(player.serverLevel());
        String name = requestedName == null ? generatedRegionName(player, state) : requestedName;
        CBUState.Region region = CBUState.Region.frozen(name, selection.dimension(), selection.first(), selection.second());
        if (!state.addRegion(region)) {
            sendError(context, "区域名称已存在，或与已有区域重叠。");
            return 0;
        }
        SELECTIONS.remove(player.getUUID());
        EDITING_REGIONS.remove(player.getUUID());
        EDITED_POSITIONS.remove(player.getUUID());
        sendSuccess(context, "已创建区域 " + name + "，默认冻结五类更新。", true);
        showRegion(player, region, REGION_PARTICLE);
        return 1;
    }

    private static int startRegionEdit(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(context, "name");
        CBUState.Region region = CBUState.get(player.serverLevel()).region(name);
        if (region == null) {
            sendError(context, "不存在区域 " + name + "。");
            return 0;
        }
        if (!region.dimension().equals(player.serverLevel().dimension().location().toString())) {
            sendError(context, "区域不在当前维度，无法直接编辑。");
            return 0;
        }
        Selection selection = new Selection(
          new BlockPos(region.minX(), region.minY(), region.minZ()),
          new BlockPos(region.maxX(), region.maxY(), region.maxZ()),
          region.dimension());
        SELECTIONS.put(player.getUUID(), selection);
        EDITING_REGIONS.put(player.getUUID(), name);
        EDITED_POSITIONS.put(player.getUUID(), 0);
        giveWandTo(player);
        sendSuccess(context, "已进入区域 " + name + " 的编辑模式，修改 pos1 和 pos2 后自动保存。", false);
        showSelection(player, selection);
        return 1;
    }

    private static int redefineRegion(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(context, "name");
        Selection selection = SELECTIONS.get(player.getUUID());
        if (selection == null || selection.first() == null || selection.second() == null) {
            return startRegionEdit(context);
        }
        if (!selection.dimension().equals(player.serverLevel().dimension().location().toString())) {
            sendError(context, "选区不在当前维度。");
            return 0;
        }
        CBUState state = CBUState.get(player.serverLevel());
        CBUState.Region current = state.region(name);
        if (current == null) {
            sendError(context, "不存在区域 " + name + "。");
            return 0;
        }
        if (!current.dimension().equals(selection.dimension())) {
            sendError(context, "区域和选区不在同一维度。");
            return 0;
        }
        CBUState.Region replacement = current.resized(selection.first(), selection.second());
        if (!replacement.containsAllExclusions()) {
            sendError(context, "新边界必须完整包含该区域的所有例外区。");
            return 0;
        }
        if (!state.redefineRegion(name, replacement)) {
            sendError(context, "新边界与其他区域重叠。");
            return 0;
        }
        clearEditing(player);
        sendSuccess(context, "已调整区域 " + name + "。", true);
        showRegion(player, replacement, REGION_PARTICLE);
        return 1;
    }

    private static void applyEditingRegion(ServerPlayer player, Selection selection, String name) {
        CBUState state = CBUState.get(player.serverLevel());
        CBUState.Region current = state.region(name);
        if (current == null) {
            player.sendSystemMessage(errorMessage("不存在区域 " + name + "。"));
            clearEditing(player);
            return;
        }
        if (!current.dimension().equals(selection.dimension())) {
            player.sendSystemMessage(errorMessage("区域和选区不在同一维度。"));
            return;
        }
        CBUState.Region replacement = current.resized(selection.first(), selection.second());
        if (!replacement.containsAllExclusions()) {
            player.sendSystemMessage(errorMessage("新边界必须完整包含该区域的所有例外区，请重新设置 pos1 或 pos2。"));
            return;
        }
        if (!state.redefineRegion(name, replacement)) {
            player.sendSystemMessage(errorMessage("新边界与其他区域重叠，请重新设置 pos1 或 pos2。"));
            return;
        }
        clearEditing(player);
        player.sendSystemMessage(successMessage("已自动保存区域 " + name + " 的新边界。"));
        showRegion(player, replacement, REGION_PARTICLE);
    }

    private static void clearEditing(ServerPlayer player) {
        UUID uuid = player.getUUID();
        SELECTIONS.remove(uuid);
        EDITING_REGIONS.remove(uuid);
        EDITED_POSITIONS.remove(uuid);
    }

    private static int deleteRegion(CommandContext<CommandSourceStack> context) {
        String name = StringArgumentType.getString(context, "name");
        CBUState state = CBUState.get(context.getSource().getLevel());
        if (!state.removeRegion(name)) {
            sendError(context, "不存在区域 " + name + "。");
            return 0;
        }
        if (context.getSource().getEntity() instanceof ServerPlayer player
          && name.equals(EDITING_REGIONS.get(player.getUUID()))) {
            clearEditing(player);
        }
        sendSuccess(context, "已删除区域 " + name + "。", true);
        return 1;
    }

    private static int listRegions(CommandContext<CommandSourceStack> context, int page) {
        CBUState state = CBUState.get(context.getSource().getLevel());
        List<CBUState.Region> regions = List.copyOf(state.regions());
        if (regions.isEmpty()) {
            sendFeedback(context, "当前没有区域。", false);
            return 1;
        }
        int pages = (regions.size() + REGION_PAGE_SIZE - 1) / REGION_PAGE_SIZE;
        if (page > pages) {
            sendError(context, "页码超出范围，当前共有 " + pages + " 页。");
            return 0;
        }
        int from = (page - 1) * REGION_PAGE_SIZE;
        int to = Math.min(from + REGION_PAGE_SIZE, regions.size());
        context.getSource().sendSuccess(() -> header("CBU 区域 · 第 " + page + "/" + pages + " 页", ChatFormatting.GOLD), false);
        for (CBUState.Region region : regions.subList(from, to)) {
            sendFeedback(context, "- " + region.name() + " [" + region.dimension() + "] " + bounds(region), false);
        }
        if (pages > 1) {
            sendFeedback(context, "使用 /cbu region list <页码> 查看其他页面。", false);
        }
        return to - from;
    }

    private static int infoCurrentRegion(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        CBUState.Region region = CBUState.get(player.serverLevel()).find(player.serverLevel(), player.blockPosition());
        if (region == null) {
            sendFeedback(context, "当前位置不在 CBU 区域内。", false);
            return 0;
        }
        sendRegionInfo(context, region);
        showRegion(player, region, REGION_PARTICLE);
        return 1;
    }

    private static int infoNamedRegion(CommandContext<CommandSourceStack> context) {
        String name = StringArgumentType.getString(context, "name");
        CBUState.Region region = CBUState.get(context.getSource().getLevel()).region(name);
        if (region == null) {
            sendError(context, "不存在区域 " + name + "。");
            return 0;
        }
        sendRegionInfo(context, region);
        if (context.getSource().getEntity() instanceof ServerPlayer player) {
            showRegion(player, region, REGION_PARTICLE);
        }
        return 1;
    }

    private static int showCurrentRegion(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        CBUState.Region region = CBUState.get(player.serverLevel()).find(player.serverLevel(), player.blockPosition());
        if (region == null) {
            sendError(context, "当前位置不在 CBU 区域内。");
            return 0;
        }
        showRegion(player, region, REGION_PARTICLE);
        sendSuccess(context, "已显示区域 " + region.name() + "。", false);
        return 1;
    }

    private static int showNamedRegion(CommandContext<CommandSourceStack> context) {
        String name = StringArgumentType.getString(context, "name");
        CBUState.Region region = CBUState.get(context.getSource().getLevel()).region(name);
        if (region == null) {
            sendError(context, "不存在区域 " + name + "。");
            return 0;
        }
        if (!(context.getSource().getEntity() instanceof ServerPlayer player)) {
            sendError(context, "只有玩家可以查看粒子边框。");
            return 0;
        }
        showRegion(player, region, REGION_PARTICLE);
        sendSuccess(context, "已显示区域 " + region.name() + "。", false);
        return 1;
    }

    private static int addExclusion(CommandContext<CommandSourceStack> context, String requestedRegionName, String requestedName) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Selection selection = requireSelection(context, player);
        if (selection == null) return 0;
        CBUState state = CBUState.get(player.serverLevel());
        CBUState.Region region = requestedRegionName == null
          ? findParentRegion(state, selection)
          : state.region(requestedRegionName);
        if (region == null) {
            sendError(context, requestedRegionName == null
              ? "选区没有被任何一个 CBU 区域完整包含，无法自动确定父区域。"
              : "不存在区域 " + requestedRegionName + "。");
            return 0;
        }
        if (!region.dimension().equals(selection.dimension())) {
            sendError(context, "例外区选区必须与父区域位于同一维度。");
            return 0;
        }
        String regionName = region.name();
        String name = requestedName == null ? generatedExclusionName(player, region) : requestedName;
        if (region.exclusion(name) != null) {
            sendError(context, "例外区名称已存在：" + name + "。");
            return 0;
        }
        CBUState.Region.Exclusion exclusion = CBUState.Region.Exclusion.of(name, selection.first(), selection.second());
        if (!region.contains(exclusion.min()) || !region.contains(exclusion.max())) {
            sendError(context, "例外区必须完整位于父区域 " + regionName + " 内。");
            return 0;
        }
        if (!state.addExclusion(regionName, exclusion)) {
            sendError(context, "无法添加例外区。");
            return 0;
        }
        clearEditing(player);
        sendSuccess(context, "已为区域 " + regionName + " 添加例外区 " + name + "。例外区仍归属该区域，但会回退全局规则。", true);
        showExclusion(player, region, exclusion);
        return 1;
    }

    private static CBUState.Region findParentRegion(CBUState state, Selection selection) {
        return state.regions().stream()
          .filter(region -> region.dimension().equals(selection.dimension()))
          .filter(region -> region.contains(selection.first()) && region.contains(selection.second()))
          .findFirst()
          .orElse(null);
    }

    private static int listExclusions(CommandContext<CommandSourceStack> context) {
        String regionName = StringArgumentType.getString(context, "region");
        CBUState.Region region = CBUState.get(context.getSource().getLevel()).region(regionName);
        if (region == null) {
            sendError(context, "不存在区域 " + regionName + "。");
            return 0;
        }
        if (region.exclusions().isEmpty()) {
            sendFeedback(context, "区域 " + regionName + " 当前没有例外区。", false);
            return 1;
        }
        context.getSource().sendSuccess(() -> header("区域 " + regionName + " 的例外区", ChatFormatting.LIGHT_PURPLE), false);
        for (CBUState.Region.Exclusion exclusion : region.exclusions()) {
            sendFeedback(context, "- " + exclusion.name() + " " + bounds(exclusion), false);
        }
        return region.exclusions().size();
    }

    private static int removeExclusion(CommandContext<CommandSourceStack> context) {
        String regionName = StringArgumentType.getString(context, "region");
        String name = StringArgumentType.getString(context, "name");
        if (!CBUState.get(context.getSource().getLevel()).removeExclusion(regionName, name)) {
            sendError(context, "不存在例外区 " + name + "，或区域不存在。");
            return 0;
        }
        sendSuccess(context, "已从区域 " + regionName + " 移除例外区 " + name + "。", true);
        return 1;
    }

    private static int showExclusion(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String regionName = StringArgumentType.getString(context, "region");
        String name = StringArgumentType.getString(context, "name");
        CBUState.Region region = CBUState.get(player.serverLevel()).region(regionName);
        if (region == null || region.exclusion(name) == null) {
            sendError(context, "不存在例外区 " + name + "，或区域不存在。");
            return 0;
        }
        showExclusion(player, region, region.exclusion(name));
        sendSuccess(context, "已显示例外区 " + name + "。", false);
        return 1;
    }

    private static void sendRegionInfo(CommandContext<CommandSourceStack> context, CBUState.Region region) {
        context.getSource().sendSuccess(() -> header("CBU 区域 · " + region.name(), ChatFormatting.GOLD), false);
        context.getSource().sendSuccess(() -> message("维度: " + region.dimension(), ChatFormatting.YELLOW), false);
        context.getSource().sendSuccess(() -> message("边界: " + bounds(region), ChatFormatting.AQUA), false);
        context.getSource().sendSuccess(() -> message("例外区: " + region.exclusions().size() + " 个（命中后回退全局规则）", ChatFormatting.LIGHT_PURPLE), false);
        for (CBURule rule : CBURule.REGION_RULES) {
            context.getSource().sendSuccess(() -> message(displayRule(rule) + ": " + display(region.rule(rule)), ChatFormatting.GREEN), false);
        }
    }

    private static int setRegionRule(CommandContext<CommandSourceStack> context) {
        String name = StringArgumentType.getString(context, "name");
        String ruleName = StringArgumentType.getString(context, "rule");
        String valueName = StringArgumentType.getString(context, "value");
        CBURule rule = CBURule.fromName(ruleName).orElse(null);
        boolean inherit = valueName.equalsIgnoreCase("inherit");
        Boolean value = inherit ? null : parseBoolean(valueName);
        if (rule == null || !rule.isRegionRule() || (!inherit && value == null)) {
            sendError(context, "值只能是 on、off 或 inherit，规则必须是区域规则。");
            return 0;
        }
        if (!CBUState.get(context.getSource().getLevel()).setRegionRule(name, rule, value)) {
            sendError(context, "不存在区域 " + name + "。");
            return 0;
        }
        sendFeedback(context, "已设置 " + name + " 的 " + displayRule(rule) + " = " + display(value) + "。", true);
        return 1;
    }

    private static int globalStatus(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        CBUState state = CBUState.get(level);
        sendFeedback(context, "CBU 全局配置：", false);
        sendFeedback(context, "总开关开启后才会按区域和全局规则裁决；它不等于全局禁止更新。", false);
        for (CBURule rule : CBURule.values()) {
            sendFeedback(context, displayRule(rule) + ": " + display(state.global(rule)), false);
        }
        return 1;
    }

    private static int setGlobalRule(CommandContext<CommandSourceStack> context) {
        String ruleName = StringArgumentType.getString(context, "rule");
        String valueName = StringArgumentType.getString(context, "value");
        CBURule rule = CBURule.fromName(ruleName).orElse(null);
        Boolean value = parseBoolean(valueName);
        if (rule == null || value == null) {
            sendError(context, "规则或值无效，值只能是 on 或 off。");
            return 0;
        }
        ServerLevel level = context.getSource().getLevel();
        CBUState.get(level).setGlobal(rule, value);
        sendFeedback(context, "已设置全局 " + displayRule(rule) + " = " + display(value) + "。", true);
        return 1;
    }

    private static int help(CommandContext<CommandSourceStack> context) {
        sendFeedback(context, "CBU 使用说明：", false);
        sendFeedback(context, "1. 总开关（main）必须开启；关闭时 CBU 完全不拦截更新，所有区域规则也不会生效。", false);
        sendFeedback(context, "2. 总开关开启后：区域的显式开启/关闭优先于全局同名规则；区域设为继承（inherit）时才使用全局规则。", false);
        sendFeedback(context, "3. 全局五项规则是区域外的默认行为。要实现“区域冻结、区域外正常”，保持总开关开启并将全局五项设为关闭。", false);
        sendFeedback(context, "4. 新建区域默认开启五项规则；用 /cbu region set <名称> <规则> <on|off|inherit> 调整。", false);
        sendFeedback(context, "5. 例外区仍归属父区域，但会回退全局规则。先选点，再用 /cbu region exclude add 自动识别父区域并生成名称。", false);
        sendFeedback(context, "6. 查看状态：/cbu global status；查看当前位置区域：/cbu region info；例外区列表：/cbu region exclude list <区域>。", false);
        return 1;
    }

    private static Selection requireSelection(CommandContext<CommandSourceStack> context, ServerPlayer player) {
        Selection selection = SELECTIONS.get(player.getUUID());
        if (selection == null || selection.first() == null || selection.second() == null) {
            sendError(context, "请先使用 /cbu pos1 和 /cbu pos2 选择区域。");
            return null;
        }
        if (!selection.dimension().equals(player.serverLevel().dimension().location().toString())) {
            sendError(context, "选区不在当前维度。");
            return null;
        }
        return selection;
    }

    private static void sendFeedback(CommandContext<CommandSourceStack> context, String message, boolean broadcast) {
        context.getSource().sendSuccess(() -> message(message, ChatFormatting.AQUA), broadcast);
    }

    private static void sendSuccess(CommandContext<CommandSourceStack> context, String message, boolean broadcast) {
        context.getSource().sendSuccess(() -> successMessage(message), broadcast);
    }

    private static void sendError(CommandContext<CommandSourceStack> context, String message) {
        context.getSource().sendFailure(errorMessage(message));
    }

    private static Component successMessage(String text) {
        return Component.literal("[CBU] ").withStyle(ChatFormatting.DARK_GREEN)
          .append(Component.literal(text).withStyle(ChatFormatting.GREEN));
    }

    private static Component errorMessage(String text) {
        return Component.literal("[CBU] ").withStyle(ChatFormatting.DARK_RED)
          .append(Component.literal(text).withStyle(ChatFormatting.RED));
    }

    private static Component header(String text, ChatFormatting color) {
        return Component.literal("[CBU] ").withStyle(ChatFormatting.DARK_AQUA)
          .append(Component.literal("--- ").withStyle(ChatFormatting.DARK_GRAY))
          .append(Component.literal(text).withStyle(color, ChatFormatting.BOLD))
          .append(Component.literal(" ---").withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component message(String text, ChatFormatting color) {
        return Component.literal("[CBU] ").withStyle(ChatFormatting.DARK_AQUA)
          .append(Component.literal(text).withStyle(color));
    }

    private static Component actionMessage(String text) {
        return Component.literal("[CBU] ").withStyle(ChatFormatting.DARK_AQUA)
          .append(Component.literal(text).withStyle(ChatFormatting.AQUA));
    }

    private static String bounds(CBUState.Region region) {
        return "(" + region.minX() + ", " + region.minY() + ", " + region.minZ() + ") -> ("
          + region.maxX() + ", " + region.maxY() + ", " + region.maxZ() + ")";
    }

    private static String bounds(CBUState.Region.Exclusion exclusion) {
        return "(" + exclusion.minX() + ", " + exclusion.minY() + ", " + exclusion.minZ() + ") -> ("
          + exclusion.maxX() + ", " + exclusion.maxY() + ", " + exclusion.maxZ() + ")";
    }

    private static String generatedRegionName(ServerPlayer player, CBUState state) {
        String owner = player.getGameProfile().getName().replaceAll("[^A-Za-z0-9_]", "_");
        String prefix = "cbu_" + owner + "_" + REGION_NAME_TIME.format(Instant.now()) + "_";
        String name;
        do {
            name = prefix + UUID.randomUUID().toString().substring(0, 8);
        } while (state.region(name) != null);
        return name;
    }

    private static String generatedExclusionName(ServerPlayer player, CBUState.Region region) {
        String owner = player.getGameProfile().getName().replaceAll("[^A-Za-z0-9_]", "_");
        String prefix = "exclude_" + owner + "_" + REGION_NAME_TIME.format(Instant.now()) + "_";
        String name;
        do {
            name = prefix + UUID.randomUUID().toString().substring(0, 8);
        } while (region.exclusion(name) != null);
        return name;
    }

    private static String formatPos(BlockPos pos) {
        return "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
    }

    private static BlockPos parsePosition(String input, ServerPlayer player, boolean first) throws CommandSyntaxException {
        String[] values = input.trim().split("\\s+");
        if (values.length != 2 && values.length != 3) {
            throw com.mojang.brigadier.exceptions.CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerInvalidDouble()
              .createWithContext(new com.mojang.brigadier.StringReader(input), "坐标格式应为 <x> <z>、<x> ~ <z> 或 <x> <y> <z>");
        }
        int x = parseCoordinate(values[0], player.getBlockX());
        int z = parseCoordinate(values[values.length - 1], player.getBlockZ());
        int y;
        if (values.length == 2 || values[1].equals("~")) {
            y = first ? player.level().getMinBuildHeight() : player.level().getMaxBuildHeight() - 1;
        } else {
            y = parseCoordinate(values[1], player.getBlockY());
        }
        return new BlockPos(x, y, z);
    }

    private static int parseCoordinate(String token, int base) throws CommandSyntaxException {
        try {
            if (token.startsWith("~")) {
                return base + (token.length() == 1 ? 0 : Integer.parseInt(token.substring(1)));
            }
            return Integer.parseInt(token);
        } catch (NumberFormatException exception) {
            throw com.mojang.brigadier.exceptions.CommandSyntaxException.BUILT_IN_EXCEPTIONS.readerInvalidInt()
              .createWithContext(new com.mojang.brigadier.StringReader(token), "坐标必须是整数或 ~ 相对坐标");
        }
    }

    private static void showSelection(ServerPlayer player, Selection selection) {
        if (selection.first() == null || selection.second() == null
          || !selection.dimension().equals(player.serverLevel().dimension().location().toString())) {
            return;
        }
        showBox(player, player.serverLevel(), selection.first(), selection.second(), SELECTION_PARTICLE);
    }

    private static void showRegion(ServerPlayer player, CBUState.Region region, ParticleOptions particle) {
        if (!region.dimension().equals(player.serverLevel().dimension().location().toString())) {
            player.sendSystemMessage(message("区域位于其他维度，无法在当前维度显示。", ChatFormatting.YELLOW));
            return;
        }
        showBox(player, player.serverLevel(), new BlockPos(region.minX(), region.minY(), region.minZ()),
          new BlockPos(region.maxX(), region.maxY(), region.maxZ()), particle);
    }

    private static void showExclusion(ServerPlayer player, CBUState.Region region, CBUState.Region.Exclusion exclusion) {
        if (!region.dimension().equals(player.serverLevel().dimension().location().toString())) {
            player.sendSystemMessage(message("例外区位于其他维度，无法在当前维度显示。", ChatFormatting.YELLOW));
            return;
        }
        showBox(player, player.serverLevel(), exclusion.min(), exclusion.max(), EXCLUSION_PARTICLE);
    }

    private static void showBox(ServerPlayer player, ServerLevel level, BlockPos first, BlockPos second, ParticleOptions particle) {
        int minX = Math.min(first.getX(), second.getX());
        int minY = Math.min(first.getY(), second.getY());
        int minZ = Math.min(first.getZ(), second.getZ());
        int maxX = Math.max(first.getX(), second.getX());
        int maxY = Math.max(first.getY(), second.getY());
        int maxZ = Math.max(first.getZ(), second.getZ());
        double[][] corners = {
          {minX + 0.5, minY + 0.5, minZ + 0.5}, {maxX + 0.5, minY + 0.5, minZ + 0.5},
          {minX + 0.5, minY + 0.5, maxZ + 0.5}, {maxX + 0.5, minY + 0.5, maxZ + 0.5},
          {minX + 0.5, maxY + 0.5, minZ + 0.5}, {maxX + 0.5, maxY + 0.5, minZ + 0.5},
          {minX + 0.5, maxY + 0.5, maxZ + 0.5}, {maxX + 0.5, maxY + 0.5, maxZ + 0.5}
        };
        int[][] edges = {
          {0, 1}, {0, 2}, {1, 3}, {2, 3}, {4, 5}, {4, 6}, {5, 7}, {6, 7},
          {0, 4}, {1, 5}, {2, 6}, {3, 7}
        };
        for (int[] edge : edges) {
            emitLine(player, level, particle, corners[edge[0]], corners[edge[1]]);
        }
    }

    private static void emitLine(ServerPlayer player, ServerLevel level, ParticleOptions particle, double[] from, double[] to) {
        double length = Math.sqrt(Math.pow(to[0] - from[0], 2) + Math.pow(to[1] - from[1], 2) + Math.pow(to[2] - from[2], 2));
        int samples = Math.max(2, Math.min(32, (int) Math.ceil(length / 2.0)));
        for (int index = 0; index < samples; index++) {
            double progress = index / (double) (samples - 1);
            double x = from[0] + (to[0] - from[0]) * progress;
            double y = from[1] + (to[1] - from[1]) * progress;
            double z = from[2] + (to[2] - from[2]) * progress;
            level.sendParticles(player, particle, true, x, y, z, 1, 0, 0, 0, 0);
        }
    }

    private static String display(Boolean value) {
        return value == null ? "继承（inherit）" : value ? "开启（on）" : "关闭（off）";
    }

    private static String displayRule(CBURule rule) {
        return switch (rule) {
            case MAIN -> "总开关（main）";
            case NO_BLOCK_UPDATE -> "禁止方块更新（no-block-update）";
            case NO_BLOCK_SCHEDULE -> "禁止方块计划刻（no-block-schedule）";
            case NO_FLUID_SCHEDULE -> "禁止流体计划刻（no-fluid-schedule）";
            case NO_PLACE_LIMIT -> "忽略放置限制（no-place-limit）";
            case NO_REPLACE -> "禁止方块替换（no-replace）";
        };
    }

    private static Boolean parseBoolean(String value) {
        if (value.equalsIgnoreCase("on") || value.equalsIgnoreCase("true")) return true;
        if (value.equalsIgnoreCase("off") || value.equalsIgnoreCase("false")) return false;
        return null;
    }

    private record Selection(BlockPos first, BlockPos second, String dimension) {
    }

    private NeoForgeAdapter() {
    }
}
