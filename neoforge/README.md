# Cancel Block Update for NeoForge

这是 CBU 的原生 NeoForge 1.21.1 版本，使用 NeoForge 21.1.234。该目录独立于根目录的 Fabric 版本，`common` 保存平台无关逻辑，`neoforge/adapter` 保存命令与交互适配，`neoforge/mixin` 保存更新拦截。

## 安装

将 `build/libs/cancel-block-update-neoforge-2.1.0.jar` 放入 NeoForge 服务端的 `mods` 目录。服务端不需要 Connector、Fabric API 或 Forgified Fabric API，客户端也不需要安装 CBU。

## 命令

- 普通玩家：`/cbu wand`、`/cbu pos1`、`/cbu pos2`、`/cbu region list [page]`、`/cbu region info [name]`、`/cbu region show [name]`
- 坐标选点：`/cbu pos1 <x> <z>`、`/cbu pos2 <x> <z>` 自动覆盖世界整片 Y；也可以使用 `/cbu pos1 <x> ~ <z>` 显式表示整片 Y，或使用 `/cbu pos1 <x> <y> <z>` 精确指定高度。坐标支持 `~` 相对当前位置。
- 木剑选点：普通左键/右键选择精确 Y；潜行左键设置世界最低 Y，潜行右键设置世界最高 Y，用于选择整片高度。
- OP：`/cbu region create <name>`、`/cbu region edit <name>`、`/cbu region redefine <name>`、`/cbu region delete <name>`、`/cbu region set <name> <rule> <on|off|inherit>`
- 区域例外区：先用木剑或 `/cbu pos1`、`/cbu pos2` 选择一个完全位于父区域内的盒子，再执行 `/cbu region exclude add` 自动识别父区域并生成名称；也可用 `/cbu region exclude add <区域名> [例外区名]` 显式指定。选区只要有一部分超出父区域就会被拒绝。例外区仍归属父区域，但其内部会回退到全局规则。可用 `/cbu region exclude list <区域名>`、`remove <区域名> <例外区名>`、`show <区域名> <例外区名>` 管理。
- 区域名称可省略：直接执行 `/cbu region create` 会自动生成 `cbu_创建者_时间_UUID` 格式的唯一名称。
- 区域列表默认每页 8 个，可使用 `/cbu region list <page>` 翻页。
- 编辑已有区域：执行 `/cbu region edit <name>` 会自动发木剑并加载原边界；之后直接用木剑或 `/cbu pos1`、`/cbu pos2` 修改两个点，两个点都修改后自动保存。
- 编辑父区域时，新边界必须完整包含它的所有例外区；例外区之间可以重叠。
- OP 全局管理：`/cbu global status`、`/cbu global set <rule> <on|off>`；`main` 是总开关，必须为 `on` 才会按区域和全局规则裁决，不等于全局禁止更新。
- 帮助：`/cbu help` 会说明总开关、全局默认规则和区域规则的优先级。
- 兼容旧入口：`/cancelblockupdate ...`

`/cbu wand` 会给予一把带标记的木剑。选点、创建、重定义和查看区域时，会向执行命令的玩家发送原版粒子边框；选区边框使用青色粒子，并持续显示到区域创建成功，已保存区域使用橙色粒子，不需要客户端安装 mod。

所有全局和区域规则都保存在世界的 SavedData 中；不再注册或读取 CBU 专用 gamerule。木剑选区和编辑会话只在服务器运行期间保存在内存中。

## 数据位置

- 全局和区域规则：世界存档的 `world/data/cancelblockupdate_state.dat`。
- 木剑选区和编辑会话：服务器内存，重启后清空；木剑本身的标记随物品 NBT 保存在玩家数据中。
- 当前没有 CBU 专用 `config` 文件。

## 构建

使用 Java 21 执行 `gradlew clean build`，产物位于 `build/libs/`。
