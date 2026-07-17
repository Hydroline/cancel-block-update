# cancel-block-update

基于 CBU 二改，仅用于自己服务器。禁用世界方块更新，支持限定区域。

当前仓库只维护 Minecraft 1.21.1 NeoForge 服务端版本，正式工程位于 [`neoforge/`](neoforge)。

## 构建

```powershell
Set-Location .\neoforge
\.\gradlew.bat clean build --no-daemon --console=plain
```

构建产物位于 `neoforge/build/libs/`。该版本不依赖 Fabric、Connector 或 Forgified Fabric API，客户端无需安装 CBU。

