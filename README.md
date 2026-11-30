> **安装包下载**：前往 [Releases 最新版本页面](https://github.com/whlaien-9298/bp-diary/releases/latest) 下载 APK 安装包。
# 血压日记

一个本地优先的 Android 血压记录应用：拍下血压计照片，自动识别高压、低压和心率，核对后保存，并查看趋势、周报和就诊报告。

当前版本：**1.6.0**
## 应用截图

### 免责声明后界面
<img src="screenshots/after-disclaimer.png" width="280" alt="免责声明后界面" />

### 撤销删除提示
<img src="screenshots/delete-snackbar.png" width="280" alt="撤销删除提示" />

### 实际读数识别
<img src="screenshots/real-ocr-7seg.png" width="280" alt="实际读数识别" />

### 报告页面
<img src="screenshots/report-page.png" width="280" alt="报告页面" />

## 1.6.0 更新

- **全新应用图标**：白色背景 + 红色爱心 + 白色心电波形
- 自适应图标（圆形/方形启动器）、Android 13 单色主题图标和启动页同步更新
- 保持原有数据、签名和功能不变

## 1.5.0 新增

- 拍照识别成功后播放短促的「叮」提示音（系统静音或通知音量为 0 时不播放）
- 关于页和 PDF 报告页脚加入作者署名 **laien**
- 源码包注释、主要类头部和 `AppInfo` 中保留 `@author laien`

## 1.4.0 新增

- **首次启动免责声明**：必须阅读并勾选「我已阅读并理解以上内容」，点击「同意并继续」后才能进入应用
- 免责声明涵盖非医疗器械、读数核对、紧急就医、用药、数据备份、联网提示和提醒延迟等边界
- 同意状态保存在本机；卸载或清除应用数据后会再次显示

## 1.3.0 新增

- **测量提醒**：每天早晚两次系统通知，可分别调整时间
- **测量方法与注意事项**：测量前准备、坐姿、袖带位置、记录方法和就医提示
- **删除撤销**：删除后 15 秒内可在底部提示条点「撤销」恢复记录
- **就诊 PDF 报告**：按近 30 天 / 近 90 天 / 全部记录生成 A4 PDF，包含概览、趋势和明细表
- **每周数据报告**：本周平均、最高/最低、与上周对比、偏高次数和趋势图
- **联网健康小提示**：可选开启，从世界卫生组织中文《高血压》实况报道获取科普提示，并保留本地规则提示作为离线兜底

## 功能

- 拍照或从相册选择血压计照片，在设备端离线 OCR 识别
- **七段数码管 + 通用 OCR 双通道识别**，适配血压计屏幕和普通打印数字
- 自动识别高压（SYS）、低压（DIA）、心率（PUL）与照片中的测量日期时间
- OCR 会先识别全图，再自动裁剪文字区域做增强识别；识别失败可点击「重新识别」
- 识别出完整三项后播放「叮」提示音，确认保存前可先核对
- 识别结果可逐项手动校正；识别不全时可直接补填
- 记录测量时间、备注和原图
- **家庭自测 / 诊室测量标准切换**（默认家庭自测）
- 首页展示最近一次读数、7 天平均、本周记录数和 7/30 天趋势图
- 全部记录按日期分组，支持全部 / 近 7 天 / 近 30 天 / 偏高筛选
- 点击记录查看详情、编辑或删除；删除可撤销
- 导出当前筛选结果为 CSV（带 UTF-8 BOM，Excel 可直接打开中文）
- **完整备份 / 恢复**：把记录、备注和照片打包为 ZIP；恢复时自动跳过重复记录
- **测量提醒**：使用系统通知，省电策略下可能延迟几分钟
- **每周数据报告**：最近 7 天的平均、范围、与上周对比、偏高次数和趋势图
- **就诊 PDF 报告**：适合打印或发给医生，含分级和备注
- **测量方法说明**：内置家庭血压测量要点和注意事项

## 首次启动

首次安装或清除应用数据后打开，会先显示免责声明：

- 必须勾选确认，才能点击「同意并继续」
- 选择「不同意，退出」会关闭应用
- 同意后不再重复显示；清除数据或卸载重装后会再次显示

免责声明不替代医疗建议，应用只用于日常记录和趋势观察。

## 测量提醒

在首页「更多」→「测量提醒」中开启，默认早晨 07:00、晚上 19:00，可分别修改。

- 使用 `AlarmManager`；Android 12 及以上会询问「闹钟和提醒」权限以便准时通知，拒绝时回退到省电兼容模式，通知可能延迟
- Android 13 及以上首次开启还会请求通知权限
- 重启手机后会自动恢复提醒
- 关闭提醒后不再发送

## 每周报告与联网提示

「更多」→「本周数据报告」查看最近 7 天：

- 平均血压、最高/最低读数、偏高次数
- 与上一个 7 天周期对比
- 本周趋势图
- 健康小提示

**联网开关默认关闭。** 开启后，应用只访问世界卫生组织中文《高血压》实况报道页面获取公开科普内容；不会上传血压记录、照片或任何个人数据。网络不可用时自动显示本地规则提示。

来源：[WHO 中文《高血压》实况报道](https://www.who.int/zh/news-room/fact-sheets/detail/hypertension)

## 就诊 PDF 报告

「更多」→「就诊 PDF 报告」，选择时间范围后保存为 PDF：

- A4 版式，适合打印
- 包含读数概览、血压趋势图、逐条记录表、分级和备注
- 使用当前选择的家庭/诊室标准
- 通过系统文件选择器保存，不上传

## 血压标准

- **家庭自测（默认）**：通常以 ≥135/85 mmHg 作为偏高提示，正常参考值一般低于 130/80
- **诊室测量**：通常以 ≥140/90 mmHg 作为偏高提示，并按 1/2/3 级显示

在首页右上角「更多」菜单中切换。分级仅用于健康管理，不构成医疗诊断；请以医生意见和最新指南为准。

## 备份与恢复

- 「更多」→「备份数据」：导出一个 ZIP，包含全部记录、备注、测量时间和照片
- 「更多」→「恢复数据」：从 ZIP 合并恢复；已有相同时间、相同读数的记录会自动跳过
- 备份文件是普通 ZIP，**没有密码加密**，且包含健康数据，请存放在安全的位置
- 恢复不会删除现有记录；卸载应用会删除本地数据

## 隐私

- 不需要注册或登录
- 首次启动必须阅读并同意免责声明；同意状态仅保存在本机
- 血压记录、照片和 OCR 默认全部在本机处理，不上传
- OCR 使用 ML Kit 随 APK 打包的离线模型
- 数据库和照片保存在应用私有目录，系统备份已关闭
- **INTERNET 权限仅用于可选的「联网获取健康提示」**；该开关默认关闭，开启后只请求 WHO 公开科普页面，不上传任何记录
- 通知权限用于测量提醒；开机广播权限用于重启后恢复提醒；「闹钟和提醒」权限用于准时触发
- 备份文件由用户主动导出，是否保存到网盘/电脑由用户决定

## 安装

要求 Android 8.0（API 26）或更高版本。

APK 位于 `dist/BP-Diary-v1.6.0.apk`。传到手机后点击安装；首次安装需要在系统设置中允许对应的文件管理器或浏览器“安装未知应用”。

应用包名：`com.bpdiary.app`。从 1.0–1.5 覆盖安装可直接保留原有数据；升级后首次打开会显示一次免责声明。

## 使用

1. 打开应用，点击「拍照识别」，拍摄血压计屏幕；也可以从相册选择已有照片。
2. 等待 1–4 秒，识别到的数值会填入「本次读数」。
3. 核对高压、低压、心率；如果照片里带有日期时间，会填入并标记「已按照片时间填入」，可以手动修改。
4. 点击「保存记录」。之后可在首页查看趋势，或点击「查看全部」管理历史。
5. 在「更多」中可使用测量提醒、本周报告、测量方法、就诊 PDF、备份和 CSV 导出。

拍摄建议：让屏幕占满画面、保持水平、避免反光；数字清晰时识别成功率最高。

## 识别说明

- 优先识别血压计上常见的 `SYS` / `DIA` / `PUL`（或 `PULSE` / `HR`）标签，以及中文「高压 / 低压 / 心率」。
- **七段数码管识别**：对黑底亮色的大号 LCD/LED 数字，按三行数字块和七段笔画解码，可识别 `136`、`85`、`82` 这类血压计显示，并过滤较小的历史记录数字。
- 也支持 `120/80` 形式的数值对，以及常见的纵向三数字布局。
- 通用 OCR 模型以拉丁字符为主，中文标签识别的覆盖有限，主要依赖数字和几何布局；七段数码管模式不依赖通用 OCR。
- OCR 只负责给出候选值，**保存前请以血压计显示为准**。本应用不构成医疗诊断或治疗建议。

## 从源码构建

需要：JDK 21、Android SDK Platform 35、Build-Tools 35.0.0、Gradle 8.9。

```powershell
$env:JAVA_HOME = "C:\Android\jdk21"
$env:ANDROID_HOME = "C:\Android\sdk"
.\gradlew.bat testDebugUnitTest assembleRelease
```

`local.properties` 中的 `sdk.dir` 指向本机 SDK。Release 签名使用项目根目录的 `bp-release.jks`，密码在 `keystore.properties`。如果要长期发布更新，请妥善备份这两个文件；更换签名后无法覆盖安装旧版本。

主要代码：

- `app/src/main/java/com/bpdiary/app/ReviewActivity.java`：拍照/相册、OCR 流程、校对与保存
- `app/src/main/java/com/bpdiary/app/OcrEngine.java`：全图 OCR、文字区域裁剪、增强识别
- `app/src/main/java/com/bpdiary/app/SevenSegmentRecognizer.java`：血压计七段数码管识别
- `app/src/main/java/com/bpdiary/app/BpParser.java`：纯 Java 数值解析（含单元测试）
- `app/src/main/java/com/bpdiary/app/BpCategory.java`：家庭/诊室分级标准
- `app/src/main/java/com/bpdiary/app/BackupManager.java`：ZIP 备份与合并恢复
- `app/src/main/res/drawable/ic_launcher_foreground.xml`、`ic_splash.xml`：白底红色爱心图标
- `app/src/main/java/com/bpdiary/app/DisclaimerActivity.java`：首次启动免责声明与同意门槛
- `app/src/main/java/com/bpdiary/app/SuccessSound.java`：识别成功提示音
- `app/src/main/java/com/bpdiary/app/AppInfo.java`：应用名称、版本与作者署名
- `app/src/main/java/com/bpdiary/app/ReminderScheduler.java`、`ReminderReceiver.java`：测量提醒
- `app/src/main/java/com/bpdiary/app/ReportGenerator.java`：就诊 PDF 报告
- `app/src/main/java/com/bpdiary/app/WeeklyReportActivity.java`、`HealthTips.java`：周报与健康提示
- `app/src/main/java/com/bpdiary/app/DeleteUndo.java`：删除撤销
- `app/src/main/java/com/bpdiary/app/MainActivity.java`：首页、趋势、菜单、备份/PDF 入口
- `app/src/main/java/com/bpdiary/app/HistoryActivity.java`：筛选、历史、CSV 导出和撤销删除
- `app/src/main/java/com/bpdiary/app/TrendChartView.java`：自绘趋势图

## 验证

- `BpParserTest` 10 项：英文/中文标签、`120/80` 数值对、纵向数字、OCR 字符混淆、日期时间解析与无效输入
- `BpCategoryTest` 4 项：家庭/诊室阈值、低血压优先级、偏高判定
- `BackupManagerTest` 1 项 instrumentation：记录和照片备份/恢复、重复记录跳过
- `SevenSegmentRecognizerTest` 1 项 instrumentation：真实血压计照片（136/85，脉搏 82）的七段数字回归
- `ReportGeneratorTest` 1 项 instrumentation：生成 PDF 并渲染首页验证中文版式
- 已在 Android 11（API 30）模拟器上验证真实照片识别、周报、提醒时间调度、删除撤销、PDF 生成、测量方法弹窗和首次启动免责声明
- 免责声明同意后再次启动直接进入首页；清除数据后重新显示
- Release APK 签名 v2；提醒优先使用系统允许的精确闹钟，未授权时自动回退到省电兼容模式

## 作者

**laien**

源码中包含 `@author laien` 署名；关于页和 PDF 报告页脚也会显示作者信息。
