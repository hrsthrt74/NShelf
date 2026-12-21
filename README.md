# NShelf

> [!IMPORTANT]
> NShelf 是独立开发的第三方应用，与任天堂（Nintendo）及其关联公司无隶属或合作关系，也未获得其官方授权或认可。Nintendo Switch 等商标、游戏名称及图标的相关权利归各自权利人所有。

NShelf 是一款 Android 上的 Nintendo Switch 截图与视频传输工具。

**只需一次扫码，就可以自动下载媒体。**

> 注意：不支持 Nintendo Switch 2。

![NShelf](readme_assets/banner.webp)

## 截图预览

<p align="center">
  <img src="readme_assets/1.jpg" width="30%" alt="传输首页" />
  <img src="readme_assets/2.jpg" width="30%" alt="扫码连接 Switch" />
  <img src="readme_assets/3.jpg" width="30%" alt="在图库滑动卡带盒，查看截图" />
</p>

> 此处的游戏截图、游戏图标仅用于展示 NShelf 的功能。游戏画面及相关素材的版权归各自权利人所有，不属于本项目，也不在本项目的开源许可范围内。

## 亮点功能

- **简单传输**：扫描二维码后自动下载媒体。比官方操作流程更省心省时，还可以快速分享。
- **易用图库**：在内置图库里直接浏览截图与视频。滑动展示架选中一款游戏，就可筛选截图和视频。喜欢一次看完全部内容，也可以切换到平铺模式。
- **游戏识别**：离线识别游戏名，联网后还能下载游戏封面。

## 技术细节

本应用使用 [Mochi](https://github.com/feice11/mochi-compose) 为 UI 组件库。

<details>
<summary>传输与图库的工作原理</summary>

1. `WifiQrParser` 从二维码中解析热点信息，`HotspotClient` 负责连接 Switch。
2. `TransferViewModel` 通过 `SwitchApi` 获取本次分享的文件列表，下载后由 `MediaStoreSink` 写入系统媒体库。
3. `GalleryRepository` 读取相册，借助 `CaptureId` 从文件名中提取游戏编号。重命名文件可能影响游戏识别。
4. `GameCatalog` 在本地匹配游戏名，`GameIconLoader` 联网获取封面。封面主要来自社区项目 nlib，缺少封面不影响浏览和分享。

</details>

<details>
<summary>项目结构与技术栈</summary>

主要源码位于 `app/src/main/java/com/hrsthrt74/nshelf/`。

```text
nshelf/
├── MainActivity.kt     # 应用入口
├── NShelfApp.kt        # 主界面
├── data/               # 热点连接、文件传输、媒体读写与游戏识别
└── ui/
    ├── transfer/       # 传输首页与下载进度
    ├── scan/           # 相机预览与扫码
    ├── gallery/        # 卡带架、图库与媒体预览
    └── settings/       # 设置与帮助中心
```

| 模块 | 技术栈 |
| --- | --- |
| 界面 | Kotlin、Jetpack Compose、mochi-compose |
| 扫码 | CameraX、ML Kit Barcode Scanning |
| 网络传输 | OkHttp |
| 图片与视频预览 | Telephoto、Media3 ExoPlayer |
| 偏好设置 | DataStore Preferences |

依赖版本见 [libs.versions.toml](gradle/libs.versions.toml)，模块配置见 [app/build.gradle.kts](app/build.gradle.kts)。

</details>

## 开源许可

本项目基于 [GNU General Public License v3.0（GPL-3.0）](LICENSE) 开源。

### 游戏数据来源

- **游戏名**：根据 [TitleDB](https://github.com/blawar/titledb) 的中文、英文和日文数据整理。
- **游戏图标**：优先从 [nlib](https://api.nlib.cc) 获取，若获取失败则尝试 [Tinfoil Media](https://tinfoil.media/)。
