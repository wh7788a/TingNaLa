<p align="center">
  <img src="docs/cover.svg" alt="停哪啦 · 记下楼层、车位和照片，回程按车牌找" width="100%">
</p>

<h1 align="center">停哪啦 · TingNaLa</h1>
<p align="center">
  一款把每辆车的停车位置、车位照片和备注留在手机里的 Android 应用。<br>
  <small>A local-first parking tracker for Android with multi-vehicle history, photos and optional AMap integration.</small>
</p>

<p align="center">
  <a href="https://github.com/wh7788a/TingNaLa/releases/download/v1.1.2/TingNaLa-v1.1.2.apk"><img alt="下载 APK v1.1.2" src="https://img.shields.io/badge/下载_APK-v1.1.2-008167?style=for-the-badge&logo=android&logoColor=white"></a>
  <img alt="Android 8.0 及以上" src="https://img.shields.io/badge/Android-8.0%2B-173c37?style=for-the-badge">
  <a href="https://github.com/wh7788a/TingNaLa/releases"><img alt="GitHub 下载量" src="https://img.shields.io/github/downloads/wh7788a/TingNaLa/total?style=for-the-badge&color=008167&label=Downloads"></a>
</p>

<p align="center">
  <a href="https://github.com/wh7788a/TingNaLa/releases/latest"><b>最新版本与安装包</b></a> ·
  <a href="#两种地图效果">地图对比</a> ·
  <a href="#启用高德地图">高德设置</a> ·
  <a href="https://github.com/wh7788a/TingNaLa/issues">反馈问题</a>
</p>

停车时拍下「B2 层 · 018 号」旁的立柱，回程点**上次停车**，按车牌选车。走到车库附近，再对照照片和备注找到那一排。

> **仅限个人非商业安装与使用，必须保留并显示来源。** [阅读使用许可](LICENSE) · [查看引用信息](NOTICE.md)  
> 停哪啦（TingNaLa） · © 2026 wh7788a  
> https://github.com/wh7788a/TingNaLa

**首次使用无需注册、部署服务器或申请 Key。** 在 Android 8.0 及以上的 ARM 手机下载 [TingNaLa-v1.1.2.apk](https://github.com/wh7788a/TingNaLa/releases/download/v1.1.2/TingNaLa-v1.1.2.apk)，安装后允许应用在使用期间获取精确位置即可。

## 两种地图效果

首页默认只显示你所在的位置。点 **上次停车**，有记录的每辆在用车辆都会显示最近一次停车的位置。蓝色代表你，绿色代表车。

| 系统定位 · 默认开启 | 内嵌高德地图 · 按需开启 |
| :---: | :---: |
| <img src="docs/screenshots/overview.png" width="320" alt="系统定位的方位示意图，三辆车的图标在同一位置错开，车名下方显示车牌"> | <img src="docs/screenshots/amap-overview.png" width="320" alt="高德街道地图叠加当前位置和两辆车的最近停车点"> |
| 上北下南，按方向和距离找车 | 对照路口、建筑和附近地标找车 |

左图中三辆车与当前位置重合，列表显示 **0 米**。为了方便点选，图标会错开，连线指向记录坐标。右图中 MINI 距你 **149 米**，可以结合街道判断它在哪个方向。

| 功能 | 系统定位 | 内嵌高德地图 |
| --- | --- | --- |
| 准备工作 | 打开手机定位，授予位置权限 | 另需联网，填写自己的高德 Android Key 并同意启用 |
| 位置显示 | 经纬度和方位示意图，无街道底图 | 道路、建筑、地点和地址，地址获取失败时保留坐标 |
| 车位修正 | 使用手机定位结果，可重新定位 | 可拖动地图，把标记对准车位或入口 |
| 多车记录、照片、备注和历史 | 支持 | 支持 |
| 应用内距离 | 直线距离，需坐标系兼容 | 直线距离 |
| 跳转「高德找车」 | 支持，需安装高德地图 App | 支持，需安装高德地图 App |

**只想让高德带你走到车旁？** 手机已安装高德地图 App 就够了。选中一条停车记录，点 **高德找车**，停哪啦会把目的地交给高德地图规划步行路线。这个操作无需在停哪啦里填写 Key。应用内的连线和距离只表示相对位置，实际步行路线由高德地图提供。

> 以上及下方均为模拟器截图，车辆和车牌为演示数据。系统定位截图来自 v1.1.1，高德底图截图来自 v1.1。从 v1.1.1 起，应用在车名下方单独显示已填写的车牌。

## 记一次停车，再找到它

| ① 选车，记下车位 | ② 修正位置（可选） | ③ 查看车位，步行找车 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/park.png" width="245" alt="记停车面板，可选车辆、填写备注并添加图片"> | <img src="docs/screenshots/amap-adjust.png" width="245" alt="高德地图上拖动选点，底部显示地址和确认位置按钮"> | <img src="docs/screenshots/amap-find.png" width="245" alt="选车后在高德底图上显示车位、地点、直线距离和高德找车按钮"> |

1. **停车时**，点「记停车」。只有一辆车可以直接用「我的车」。地下车库建议写下楼层、区域和车位号，再拍一张带立柱编号或电梯口的照片。
2. **定位有偏差时**，点首页右下角的定位图标重试。已启用高德地图的用户还可以在「记停车」里点「在地图上修正位置」，拖动底图使绿色标记对准目标，再点「确认位置」。
3. **点「完成」才会保存**。只确认地图位置、取消或退出都不会增加历史记录。
4. **回程时**，点「上次停车」，点绿色图标或列表中的车辆，查看停车时间、照片、备注和距离。需要路线时点「高德找车」。点「返回首页」恢复为只显示自己。

## 多辆车，分别记

| 车辆管理 | 停车历史 | 系统定位下的找车详情 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/vehicles.png" width="245" alt="车辆管理提供 12 种车型图标和车牌输入框"> | <img src="docs/screenshots/history.png" width="245" alt="停车历史按车辆筛选，可搜索车牌及车位"> | <img src="docs/screenshots/find.png" width="245" alt="系统模式显示车牌、坐标、北门入口旁备注和高德找车按钮"> |

- 打开左上角 **☰ → 车辆管理**，从 12 种车辆图标中选择一种，填写车名和可选的车牌。车牌显示在车名下一行，补填后历史记录也会更新。
- 在 **停车历史** 里按车辆筛选，或直接搜车牌、地点、车位号和备注。轻点查看，长按可确认删除。删除某辆车的最新记录后，它的上一条记录会成为最新车位。
- 归档车辆会保留历史。恢复车辆后可以继续记录。

## 启用高德地图

想在停哪啦里直接看到街道、识别地址或拖动选点时，再进行下面的设置。

1. 在 [高德开放平台](https://lbs.amap.com/) 为应用申请 **Android 平台**的 Key。使用本仓库 Release 安装包时，填写下表信息，也可在「地图与定位」中复制。
2. 打开 **☰ → 地图与定位**，粘贴自己的 Key，点「启用高德地图」。阅读隐私说明后，如同意，点「同意并启用」。
3. 返回首页，联网加载地图。若底图未显示，检查网络、Key 的平台类型、包名和签名指纹是否一致。

| Release 安装包 | 配置值 |
| --- | --- |
| 包名 | `com.wanghua.parking` |
| 发布版 SHA1 | `56:28:76:F9:14:51:A8:DC:3F:3C:95:0A:84:BD:D5:1E:C9:B1:19:D1` |

**切回系统定位**时，点「清除 Key，切换到系统定位」。已保存的记录会保留。部分旧车位的坐标系与系统定位不同，方位或距离可能暂时无法显示，仍可打开「高德找车」。

## 隐私与换机

- 停哪啦没有自建后端。车辆、记录、备注和照片存放在手机上。系统定位由 Android 提供，手机可以正常联网。
- APK 不内置个人高德 Key。启用内嵌高德地图后，高德 SDK 会联网处理位置、选点、设备和网络信息，并使用所填 Key 对应的服务额度。停车照片和备注不会发送给高德 SDK。分享安装包不会带上你输入的 Key 或停车记录。
- **卸载或清除数据前先备份。** 从「☰ → 备份与恢复」导出 `.parking` 文件，妥善保存到应用以外的位置。备份含车辆、记录、备注和照片，未加密，不含 Key。导入时按记录 ID 去重，保留本机已有数据。

## 使用许可与署名

本项目公开源码，采用[个人非商业使用许可](LICENSE)。个人可下载安装，或从未经修改的源码构建供本人使用的版本。未经书面授权，禁止商用、集成、二次打包和再分发。分享给朋友时请发送本项目的官方链接。

v1.1.2 在 **☰ 菜单底部** 显示项目名、作者和原始链接。点击署名卡片即可离线查看许可全文、复制项目链接。使用时须保留这些信息，具体引用格式见 [NOTICE.md](NOTICE.md)。第三方 SDK 和地图内容适用各自的许可。

<details>
<summary>查看 v1.1.2 菜单署名和离线许可截图</summary>

<p align="center">
  <img src="docs/screenshots/menu.png" width="280" alt="停哪啦菜单底部的项目名称、作者和地址">
  <img src="docs/screenshots/license.png" width="280" alt="应用内的个人非商业使用许可">
</p>

</details>

## 从源码构建

使用原生 Kotlin、SQLite 和高德 Android SDK。Windows x64 环境需安装 Python 3.10+ 并可使用 `curl.exe`。在仓库根目录运行以下命令。

```powershell
python prepare.py
python build.py
```

- 准备脚本下载构建工具与依赖，在本机 `private/` 目录创建签名证书和密码。请保管好该目录，切勿提交。使用各依赖时请遵守相应许可。
- 安装包生成在 `build/parking.apk`，同时复制到上级目录的 `output/停哪啦-1.1.2.apk`。发布包支持 `arm64-v8a` 和 `armeabi-v7a`。
- 自行签名时，请用构建输出的证书 SHA1 申请 Key。设置页展示的是 GitHub 发布包的指纹。不同签名无法直接覆盖安装，换包前请先备份。
- `python build.py --test` 额外生成 `build/emulator.apk`，供 x86 模拟器测试系统定位，该包不包含高德 ARM 原生库。

---

如果停哪啦帮你少绕了一圈停车场，欢迎点一个 **Star ⭐**。也欢迎在 [Issues](https://github.com/wh7788a/TingNaLa/issues) 留下机型、Android 版本和复现步骤。上传截图前请遮住车牌、精确位置和 Key。
