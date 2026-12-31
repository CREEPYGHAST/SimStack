# SimStack · 双卡信号堆叠

把两张 SIM 卡的信号放进一个状态栏图标。上排是默认数据卡，下排是另一张卡。控制中心可以保留系统原生布局。

[下载 APK](https://github.com/CREEPYGHAST/SimStack/releases/latest) · [反馈问题](https://github.com/CREEPYGHAST/SimStack/issues)

**只在状态栏堆叠**　打开「双卡信号堆叠」，开启「状态栏」，关闭「控制中心」。两个开关默认都开启。锁屏和下拉过渡跟随状态栏，控制中心完全展开后按自己的开关显示。

![状态栏和控制中心均开启堆叠时的模拟预览](SimStack-preview.png)

## 兼容范围

- 目标机型及系统为小米 popsicle 国行 HyperOS 4，`OS4.0.8.0.XPBCNXM`，Android 17。其他机型和系统版本尚未验证。
- 需要支持现代 API 102 和远程偏好设置的 LSPosed。作用域仅选「系统界面」(`com.android.systemui`)。
- 包名为 `io.github.creepyghast.simstack`。功能参考 KeiMi 2.14.0+ca93103a 的双卡信号堆叠，使用 Java 和 Canvas 独立实现。无需安装 KeiMi，不包含 KeiMi 的代码或资源。

## 0.1.2 更新

修复默认数据卡从卡 2 切回卡 1 后，堆叠信号可能持续模糊的问题。原有的 5G 字号、字重和两个独立开关保持不变。

在目标系统上，宽度为 0 的图标可能只更新模糊半径记录，跳过实际的画面更新。现在副卡保留 1 个物理像素的布局宽度，绘制内容仍完全裁剪。两排信号共用状态图标容器上的绘制层，跟随原图标位置、缩放和透明度，避开单卡的模糊效果。没有新增 Hook、计时器或权限。

覆盖安装同一签名的 0.1.2 后重启手机。建议先连接 Wi-Fi，设卡 2 为默认数据卡，再切回卡 1，检查动画结束后的清晰度。断开 Wi-Fi 后再往返切换，检查上排信号和网络类型是否跟随当前数据卡。实机效果仍待确认。

## 0.1.1 更新

状态栏网络标识的字号从 6 dp 调到 7.5 dp，优先使用系统 MiSans Heavy 字体。5G 和 4G 靠近第一格上方，5G+ 和 5G++ 根据实际宽度避开信号格。控制中心仍保留双行布局。状态栏布局测试覆盖 5 种尺寸、5 种网络标识和左右两种布局方向。

源代码包不分发系统字体，预览用模拟画布绘制，桌面测试在缺少系统字体时使用替代字体。

## 安装和恢复

1. 若仍在使用 KeiMi，请先关闭它的状态栏堆叠、控制中心堆叠和可能接管信号位的三合一功能。也请停用其他修改同一位置的插件。
2. 安装签名 APK，在 LSPosed 中启用「双卡信号堆叠」，作用域仅勾选「系统界面」(`com.android.systemui`)。无需勾选系统框架、电话或设置。
3. 首次启用或更新 APK 后重启手机。两个选项默认开启。桌面设置页通过框架同步开关，正常情况下切换后会请求重新布局。若无变化，请重启后复查。显示已连接表示设置服务可用，无法证明目标进程内的 Hook 已生效。
4. 停用时，在 LSPosed 中禁用本模块并重启，需要时再卸载 APK。若系统界面反复崩溃，优先用当前 Root 管理器的安全模式临时停用模块，再关闭 SimStack。已授权此电脑 USB 调试的设备也可通过 ADB 卸载后重启。

```powershell
adb uninstall io.github.creepyghast.simstack
adb reboot
```

## 显示行为

- 状态栏、锁屏和下拉过渡使用同一开关。默认数据卡在上，另一张卡在下。系统隐藏网络类型时，模块也会隐藏。切换数据卡期间若暂时查不到默认卡，先沿用 SystemUI 顺序。
- 控制中心单独开关。两行标签读自系统图标的网络类型文本。运营商或系统没有提供文本时留空。为了给漫游、VoLTE、VoWiFi 等原生徽标留出空间，控制中心检测到这些标记时会回退系统样式。
- 只合并两个有效、可见、订阅 ID 不同的信号图标。飞行模式、卫星、未知信号资源、单卡和不支持的容器使用系统显示。系统已带原生堆叠布局或类时，跳过状态栏自绘。未来 ROM 的控制中心兼容性需按实际结构重新验证。
- 仅 Hook `MiuiStatusIconContainer.onMeasure(int,int)`。利用 SystemUI 已绑定的信号资源 ID、网络标签和颜色绘制，测量结束在 finally 中恢复宽度参数。保留两个原生绑定，退出堆叠时清除覆盖绘图、还原裁剪范围。没有轮询、联网或电话权限。异常时停用本次进程中的绘制。LSPosed 日志标签为 `SimStack`。
- 风格、字体、动画和图标间距以实机为准。此版本尚未完成实机验证，示意图使用 Java2D 测试适配器渲染，不是手机截图。未验证超级岛、锁屏切换和极窄布局下的所有过渡。

## 编译

使用完整 JDK 21、Android SDK Platform 37、Build Tools 36.0.0，设置 `JAVA_HOME` 和 `ANDROID_HOME`。工程包含 Gradle 9.4.1 Wrapper，AGP 9.2.1，依赖 libxposed API 和 Service 102.0.0。首次构建需要下载依赖。

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease :app:lintRelease
```

可安装的调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。Release 构建输出未签名 APK，可在 Android Studio 中使用自己的证书签名。正式发布的 APK 使用独立的签名证书。不同证书不能覆盖安装同包名的版本。如需改用自己的证书，应先卸载旧版，再安装并重新启用。

## 验证

在工程目录使用 Python 3.10 或更高版本和 JDK 21。第一条命令运行 81 项策略检查与 187 项模拟视图、切卡与文字布局检查。切卡用例模拟系统记录和绘制的模糊半径，覆盖连续往返切换、系统重建图标、动画变换及关闭控制中心堆叠。测试替身只在临时目录编译，不打入 APK。第二条命令需要将 Android Build Tools 中的 aapt2 加入 PATH，并提供目标系统包。

```powershell
python tests/test.py
python tests/verify_rom.py path/to/MiuiSystemUI.apk
```

已检查目标 ROM 的 system_ext 分区中的 `/priv-app/MiuiSystemUI/MiuiSystemUI.apk`，版本 `17.03.260226.r`，SHA-256 为 `6c6c11213ebce9513ab83ea268308007086e265abc4d1a45282b5f97daafa019`。4 个类中的 8 个成员、13 个移动信号视图、12 个图标资源和高度尺寸均存在。未发现原生堆叠类和布局。Release Lint 为 0 错误、6 条警告，均涉及 SystemUI 内部类和动态资源查找。

建议在双卡设备上依次检查两张卡交换默认数据、Wi-Fi 开关、深浅色、控制中心展开与收起、锁屏、飞行模式、禁用副卡及关闭两个开关后是否恢复。若出现问题，请记录 ROM 版本和 SimStack 日志，分享前去除号码、设备标识等个人信息。

